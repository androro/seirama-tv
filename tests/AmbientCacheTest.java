package app.seirama.tv;
import java.util.*;

import java.io.*;
import java.nio.file.*;
import org.json.JSONObject;
import static app.seirama.tv.AmbientCache.*;

public class AmbientCacheTest {
    static File image(File dir,int id){return new File(dir,id+".img");}
    static File meta(File dir,int id){return new File(dir,id+".json");}
    static void add(File dir,int id,String artist,long size,long stamp)throws Exception{
        try(RandomAccessFile out=new RandomAccessFile(image(dir,id),"rw")){out.setLength(size);}
        JSONObject json=new JSONObject().put("id",id).put("performer",artist).put("nature",artist.isEmpty()?1:-1);
        Files.write(meta(dir,id).toPath(),json.toString().getBytes("UTF-8"));
        assert image(dir,id).setLastModified(stamp) && meta(dir,id).setLastModified(stamp);
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("ambient-policy").toFile();
        long now=System.currentTimeMillis()/1000*1000;
        AmbientCache policy=new AmbientCache(true,50,30);
        try{
            assert SIZES[1]==50 && DAYS[2]==30;
            for(int days:DAYS){
                AmbientCache p=new AmbientCache(true,50,days);
                add(dir,1,"Artist",1024,now-(days==0?600:days)*DAY);
                assert p.usable(image(dir,1),now-1);
                for(int i=0;i<6;i++)played(dir,1,"Artist");
                assert p.usable(image(dir,1),now)==(days==0);
                p.trim(dir,now,-1);
                assert image(dir,1).exists()==(days==0) && meta(dir,1).exists()==(days==0);
                clear(dir,ALL);
            }
            for(int size:SIZES)assert new AmbientCache(true,size,30).budget==size*MB;
            for(boolean smart:new boolean[]{true,false}){
                // 11 x 4.7 MB plus credits exceeds 50 MB. Prioritize the repeated artist.
                add(dir,1,"Artist",4700*1024,now-2*DAY);
                add(dir,2,"Rare",4700*1024,now-DAY);
                for(int i=3;i<=11;i++)add(dir,i,i==3?"ARTIST":"",4700*1024,now);
                for(int i=0;i<8;i++)played(dir,3,"ARTIST");
                new AmbientCache(smart,50,30).trim(dir,now,11);
                assert image(dir,1).exists()==smart;
                assert image(dir,2).exists()!=smart;
                assert image(dir,11).isFile() && stats(dir).bytes()<=policy.budget;
                assert stats(dir).count()==10;
                clear(dir,ALL);
            }
            for(int i=1;i<=101;i++)add(dir,i,"",2000,now-i*1000);
            policy.trim(dir,now,-1);
            assert stats(dir).count()==100 && !image(dir,101).exists();
            clear(dir,ALL);
            add(dir,1,"Artist",16384,now);
            add(dir,2,"artist",16384,now);
            add(dir,3,"Other",16384,now);
            add(dir,4,"",4096,now);
            File untouched=new File(dir,"personal.jpg");
            Files.write(untouched.toPath(),new byte[100]);
            Stats stats=stats(dir);
            assert stats.artists==2 && stats.portraits==3 && stats.landscapes==1 && stats.count()==4;
            assert stats.bytes()==AmbientCommons.size(dir);
            assert clear(dir,LANDSCAPES)==1 && stats(dir).portraits==3;
            add(dir,4,"",4096,now);
            assert clear(dir,ARTISTS)==3 && stats(dir).landscapes==1;
            add(dir,5,"More",4096,now);
            assert clear(dir,ALL)==2 && untouched.isFile() && stats(dir).count()==0;
            AmbientSource.Photo photo=new AmbientSource.Photo(ArtistSources.AUDIO,"Artist",
                "https://r2.theaudiodb.com/images/media/artist/fanart/example.jpg");
            store(dir,photo,0,new byte[2048]);
            File item=new File(dir,photo.id+".img");
            assert item.setLastModified(now-29*DAY);
            store(dir,photo,0,null);
            played(dir,photo.id,"Artist");
            assert !policy.usable(item,now+DAY);
            AmbientCommons commons=new AmbientCommons(dir,new ArtistSources(0,true,false,true,()->""),policy,
                new ArtistMatch("Artist","Track","",ArtistMatch.ID,java.util.Collections.emptySet()));
            // Existing downloads without proof must be skipped until revalidated.
            assert commons.cached("Artist",0)==null;
            photo.identity=ArtistMatch.ID;photo.rules=ArtistEvidence.RULES;
            store(dir,photo,0,null);
            assert commons.cached("Artist",0)!=null;
            ArtistSources enabled=new ArtistSources(0,true,false,true,()->"");
            Set<String> none=Collections.emptySet(), blocked=Collections.singleton(Long.toString(photo.id));
            List<AmbientSource.Photo> cached=AmbientCommons.credits(dir);
            assert GalleryArtists.collection(dir,policy,enabled,none,null,cached,now).size()==1;
            assert GalleryArtists.collection(dir,policy,enabled,blocked,null,cached,now).isEmpty();
            assert GalleryArtists.collection(dir,policy,enabled,none,none,cached,now).isEmpty();
            assert GalleryArtists.collection(dir,policy,enabled,none,Collections.singleton(ArtistMatch.KR),cached,now).isEmpty();
            assert GalleryArtists.collection(dir,policy,enabled,none,Collections.singleton(ArtistMatch.ID),cached,now).size()==1;
            assert GalleryArtists.collection(dir,policy,enabled,none,null,cached,now+DAY).isEmpty();
            assert GalleryArtists.credit(photo).equals("TheAudioDB • Artist");
            assert !GalleryArtists.eligible(photo,new ArtistSources(0,false,false,true,()->""),none);
            commons.song.blocked=blocked;
            assert commons.cached("Artist",0)==null;
            commons.song.blocked=none;
            assert commons.cached("Artist",0)!=null;
            photo.identity="song:abc";
            assert GalleryArtists.eligible(photo,enabled,none);
            photo.identity="";
            assert !GalleryArtists.eligible(photo,enabled,none);
            photo.identity=ArtistMatch.ID;photo.rules=0;
            assert !GalleryArtists.eligible(photo,enabled,none);
            assert item.setLastModified(now-30*DAY);
            assert commons.cached("Artist",0)==null;
            clear(dir,ALL);
            System.out.println("Ambient cache: frequency, expiry, budget, 100 photos, stats and selective deletion OK");
        }finally{
            for(File f:dir.listFiles())Files.deleteIfExists(f.toPath());
            Files.deleteIfExists(dir.toPath());
        }
    }
}
