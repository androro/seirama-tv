package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static app.seirama.tv.ArtistSourcesTest.*;
import static app.seirama.tv.GalleryMode.*;

public final class GallerySearchTest {
    static boolean live=true,cancelOnPhoto;
    static int photos;
    public static void main(String[] args)throws Exception{
        for(int source=0;source<SOURCES;source++)for(int mode=0;mode<3;mode++)for(int mask=0;mask<16;mask++){
            boolean enabled=(mask&1)!=0,preview=(mask&2)!=0,visible=(mask&4)!=0,paused=(mask&8)!=0;
            assert GalleryArtists.maySearch(source,mode,enabled,preview,visible,paused)==
                (source==ARTISTS && mode==FOLLOW && mask==5);
        }
        assert FADE_MS[0]==1000 && FADE_MS[3]==0;
        assert GalleryArtists.rotate(true,true,true,true);
        assert !GalleryArtists.rotate(false,true,true,true);
        assert !GalleryArtists.rotate(true,false,true,true);
        assert !GalleryArtists.rotate(true,true,false,true);
        URL.setURLStreamHandlerFactory(protocol->new URLStreamHandler(){
            protected URLConnection openConnection(URL u){
                return new Fake(u){
                    public InputStream getInputStream(){
                        if(url.toString().equals(A)){
                            photos++;
                            if(cancelOnPhoto)live=false;
                        }
                        return super.getInputStream();
                    }
                };
            }
        });
        ArtistSources enabled=new ArtistSources(0,true,false,false,()->"");
        audio=new JSONObject().put("artists",new JSONArray().put(new JSONObject().put("strArtist","BTS")
            .put("strMusicBrainzID",MB).put("strArtistFanart",A))).toString();
        Path dir=Files.createTempDirectory("gallery-search");
        File folder=dir.toFile();
        try{
            assert GalleryArtists.find(worker(folder,enabled),"BTS",1280,true,()->false)==null;
            assert GalleryArtists.find(worker(folder,enabled),"Other",1280,true,()->true)==null;
            AmbientCommons stopped=new AmbientCommons(folder,enabled,new AmbientCache(true,50,30),
                new ArtistMatch("BTS","Song","",ArtistMatch.LAND,Collections.emptySet()));
            assert GalleryArtists.find(stopped,"BTS",1280,true,()->true)==null;
            assert dbCalls==0 && photos==0;
            cancelOnPhoto=true;
            assert GalleryArtists.find(worker(folder,enabled),"BTS",1280,true,()->live)==null;
            assert photos==1 && AmbientCommons.credits(folder).isEmpty();
            live=true;cancelOnPhoto=false;
            AmbientCommons.Result first=GalleryArtists.find(worker(folder,enabled),"방탄소년단",1280,true,()->live);
            assert first!=null && first.file.isFile() && first.photo.identity.equals(MB);
            // Next: the title changes before the disk worker restores the same recording ID.
            BrainzQueue ids=new BrainzQueue(folder,true);
            ArtistMatch track=new ArtistMatch("BTS","Next","Album","",Collections.emptySet());
            AmbientCommons follow=new AmbientCommons(folder,enabled,new AmbientCache(true,50,30),track,ids);
            ids.remember(track.key,MB,System.currentTimeMillis());
            assert follow.handoff(first.photo,false)==ArtistTransition.Handoff.WAIT;
            assert !track.accepts(first.photo);
            assert follow.restoreForTransition(first.photo,false)==ArtistTransition.Handoff.KEEP;
            assert follow.cached("BTS",0,first.photo.id,new AmbientCommons.Lookup())==null;
            assert follow.handoff(first.photo,true)==ArtistTransition.Handoff.KEEP;
            track.blocked=Collections.singleton(Long.toString(first.photo.id));
            assert follow.handoff(first.photo,true)==ArtistTransition.Handoff.DROP;
            assert stopped.handoff(first.photo,true)==ArtistTransition.Handoff.DROP;
            ArtistMatch otherArtist=new ArtistMatch("Other","Next","", "",Collections.emptySet());
            assert ArtistTransition.handoff(first.photo,otherArtist,true)==ArtistTransition.Handoff.WAIT;
            assert ArtistTransition.handoff(first.photo,otherArtist,false)==ArtistTransition.Handoff.DROP;
            ArtistMatch namesake=new ArtistMatch("BTS","New","",ArtistMatch.TULUS,Collections.emptySet());
            assert ArtistTransition.handoff(first.photo,namesake,true)==ArtistTransition.Handoff.DROP;
            namesake.selected=ArtistMatch.UNKNOWN;
            assert ArtistTransition.handoff(first.photo,namesake,true)==ArtistTransition.Handoff.DROP;
            ArtistMatch hidden=new ArtistMatch("BTS","Next","", "",Collections.singleton(Long.toString(first.photo.id)));
            assert ArtistTransition.handoff(first.photo,hidden,true)==ArtistTransition.Handoff.DROP;
            int requests=dbCalls;
            assert requests>0 && photos==2;
            assert GalleryArtists.find(worker(folder,enabled),"BTS",1280,false,()->live).photo.id==first.photo.id;
            assert dbCalls==requests && photos==2 && mbCalls==0;
            AmbientSource.Photo other=new AmbientSource.Photo(ArtistSources.AUDIO,"BTS",A.replace("artist.jpg","second.jpg"));
            other.identity=MB;other.rules=ArtistEvidence.RULES;
            AmbientCache.store(folder,other,0,new byte[2000]);
            track.blocked=Collections.emptySet();
            assert follow.cached("BTS",0,first.photo.id,new AmbientCommons.Lookup()).photo.id==other.id;
            AmbientCommons w=worker(folder,enabled);
            assert w.cached("BTS",0,first.photo.id,new AmbientCommons.Lookup()).photo.id==other.id;
            assert w.cached("BTS",0,-1,new AmbientCommons.Lookup(),first.photo.id).photo.id==first.photo.id;
            w.song.blocked=Collections.singleton(Long.toString(first.photo.id));
            assert w.cached("BTS",0,-1,new AmbientCommons.Lookup(),first.photo.id).photo.id==other.id;
            assert photos==2 && dbCalls==requests && mbCalls==0;
        }finally{
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)){
                for(Path p:files)Files.deleteIfExists(p);
            }
            Files.deleteIfExists(dir);
        }
        System.out.println("Gallery online: visibility, opt-in, cancellation, provider, cache, rotation and pause OK");
    }
}
