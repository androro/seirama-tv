package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static app.seirama.tv.ArtistSources.*;

public class ArtistSourcesTest {
    static final String MB="12345678-1234-1234-1234-123456789012";
    static final String A="https://r2.theaudiodb.com/images/media/artist/fanart/artist.jpg";
    static final String F="https://assets.fanart.tv/fanart/music/"+MB+"/artistbackground/show.jpg";
    static String audio,fan,brainz;
    static int mbCalls,mbStatus=200;
    static int fanCalls,dbCalls,fanStatus=200;
    static class Fake extends HttpURLConnection {
        Fake(URL url){super(url);}
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public int getResponseCode(){
            assert !getInstanceFollowRedirects();
            String value=url.toString();
            if(value.startsWith(FAN_API)){
                assert value.equals(FAN_API+MB);
                assert "test".equals(getRequestProperty("client-key"));
                fanCalls++;return fanStatus;
            }
            assert getRequestProperty("client-key")==null;
            if(value.startsWith("https://commons.wikimedia.org/w/api.php?") || value.startsWith("https://thumb.wikimedia.org/"))return 200;
            if(value.startsWith(MB_API)){
                assert value.endsWith("?query=artist%3A%22BTS%22&fmt=json&limit=50");
                mbCalls++;return mbStatus;
            }else if(value.startsWith("https://www.theaudiodb.com/api/")){
                assert value.equals(artistById(MB)) || value.endsWith("?s=BTS") || value.endsWith("?s=Demo");
                dbCalls++;
            }else assert value.equals(A) || value.equals(F);
            return 200;
        }
        public InputStream getInputStream(){
            if(url.toString().startsWith("https://commons.wikimedia.org/w/api.php?"))try{
                return new ByteArrayInputStream(AmbientSourceTest.sample("BTS live","BTS in concert",
                    "https://creativecommons.org/licenses/by-sa/4.0",2000).getBytes(StandardCharsets.UTF_8));
            }catch(Exception e){throw new AssertionError(e);}
            if(url.toString().equals(A) || url.toString().equals(F) || url.toString().startsWith("https://thumb.wikimedia.org/")){
                byte[] buf=new byte[2000];buf[0]=-1;buf[1]=-40;buf[2]=-1;
                return new ByteArrayInputStream(buf);
            }
            return new ByteArrayInputStream((url.toString().startsWith(FAN_API)?fan:url.toString().startsWith(MB_API)?brainz:audio).getBytes(StandardCharsets.UTF_8));
        }
    }
    static AmbientCommons.Result choose(File dir,ArtistSources src,AmbientCommons.Lookup info)throws Exception{
        return worker(dir,src).preferred(new String[]{"BTS"},-1,()->true,info);
    }
    static AmbientCommons worker(File dir,ArtistSources src){
        return new AmbientCommons(dir,src,new AmbientCache(true,50,30),
            new ArtistMatch("BTS","Song","",MB,Collections.emptySet()));
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(p->new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return new Fake(u);}
        });
        JSONObject artist=new JSONObject().put("strArtist","방탄소년단").put("strArtistAlternate","BTS")
            .put("strMusicBrainzID",MB).put("strArtistFanart",A).put("strArtistFanart2",A)
            .put("strArtistFanart3",A.replace(".com/",".com.example/"));
        audio=new JSONObject().put("artists",new JSONArray().put(artist)).toString();
        fan=new JSONObject().put("artistbackground",new JSONArray().put(new JSONObject().put("url",F))).toString();
        Match match=audio(audio,new String[]{"BTS"});
        assert match.mbid.equals(MB) && match.photos.size()==1;
        assert !audio(audio,new String[]{"BT"}).matched;
        assert !audio(audio.replace("BTS","Other"),new String[]{"BTS"}).matched;
        assert !image(AUDIO,A.replace("https:","http:"));
        assert !image(AUDIO,A+"?test=1");
        assert !image(FAN,F.replace("tv/","tv@example.invalid/"));
        assert !image(FAN,F.replace("artistbackground","albumcover"));
        assert fan(fan,MB,"BTS").get(0).credit().equals("Fanart.tv • BTS");
        assert fan(fan,MB.replace("1","2"),"BTS").isEmpty();
        assert fan(fan,"","BTS").isEmpty();
        ArtistSources all=new ArtistSources(AUTO,true,true,true,()->"test");
        Path dir=Files.createTempDirectory("artist-source-test");
        try{
            File folder=dir.toFile();
            AmbientCommons.Lookup info=new AmbientCommons.Lookup();
            assert choose(folder,all,info).photo.url.equals(A) && info.source==AUDIO;
            assert dbCalls==1 && fanCalls==0;
            ArtistSources fanOnly=new ArtistSources(FAN,false,true,false,()->"test");
            assert choose(folder,fanOnly,info).photo.url.equals(F) && info.source==FAN;
            assert fanCalls==1 && dbCalls==1;
            assert worker(folder,all).cached("BTS",0).photo.source==AUDIO;
            assert new AmbientCommons(folder).cached("BTS",0)==null;
            fanStatus=403;
            assert choose(folder,all,info).photo.credit().equals("TheAudioDB • BTS");
            assert fanCalls==1;
            assert choose(folder,fanOnly,info)==null;
            assert info.states[FAN].equals("Akses ditolak") && fanCalls==2;
            assert worker(folder,all).cached("BTS",0).photo.source==AUDIO;
            assert choose(folder,new ArtistSources(AUTO,true,true,true,()->""),info).photo.url.equals(A);
            assert info.states[FAN].contains("Kunci") && fanCalls==2;
            audio=audio.replace(MB,"");
            assert choose(folder,all,info)==null && fanCalls==3;
            assert info.states[AUDIO].equals(Labels.tr("Artist mismatch"));
            int requests=dbCalls;
            assert choose(folder,new ArtistSources(FAN,false,true,true,()->"test"),info)==null;
            assert dbCalls==requests && fanCalls==4;
            assert choose(folder,new ArtistSources(FAN,true,true,true,()->"test"),info)==null && fanCalls==5;
            assert dbCalls==requests;
            assert choose(folder,new ArtistSources(AUTO,false,false,false,()->""),info)==null;
            assert mbCalls==0;
            fanStatus=200; // The previous test simulated a rejected personal key.
            JSONObject hit=new JSONObject().put("name","BTS").put("id",MB);
            JSONArray list=new JSONArray().put(hit);
            brainz=new JSONObject().put("artists",list).toString();
            assert choose(folder,new ArtistSources(AUTO,true,true,true,()->"test"),info).photo.source==FAN;
            assert mbCalls==0 && fanCalls==6;
            assert new ArtistSources(FAN,false,true,false,()->"test").use(FAN);
            assert !new ArtistSources(WIKI,true,true,true,()->"test").resolve();
            // No identity, no name-only lookup or cache hit, even with a valid personal key.
            AmbientCommons unknown=new AmbientCommons(folder,all);
            assert unknown.choose("BTS",0,1280,()->true)==null;
            assert unknown.cached("BTS",0)==null && fanCalls==6;
            // Manual search obeys the shared limiter. A failing profile cannot grant Commons access.
            ArtistMatch bts=new ArtistMatch("BTS","Song","","",Collections.emptySet());
            assert AmbientCommons.candidates(bts,()->true,new BrainzQueue(folder,true)).size()==1;
            assert mbCalls==1;
            try{AmbientCommons.candidates(bts,()->true,new BrainzQueue(folder,true));throw new AssertionError();}catch(IOException expected){}
            assert mbCalls==1;
            Thread.sleep(1150);
            mbStatus=503;
            try{AmbientCommons.candidates(bts,()->true,new BrainzQueue(folder,true));throw new AssertionError();}catch(IOException expected){}
            assert mbCalls==2;
            assert worker(folder,new ArtistSources(WIKI,false,false,true,()->"")).choose("BTS",0,1280,()->true)==null;
            assert mbCalls==2;
            Files.write(dir.resolve("100.img"),new byte[12]);
            assert AmbientCommons.size(folder)>4000;
            assert AmbientCommons.clearArtists(folder)==2;
            assert AmbientCommons.size(folder)==12;
            assert worker(folder,all).cached("BTS",0)==null;
        }finally{
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)){
                for(Path p:files)Files.deleteIfExists(p);
            }
            Files.deleteIfExists(dir);
        }
        System.out.println("Artist sources, matching, ID gating, key isolation, credit, fallback and cache OK");
    }
}
