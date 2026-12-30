package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static app.seirama.tv.ArtistSources.*;

public final class ArtistCatalogTest {
    static final String ID=ArtistMatch.ID, ALBUM=ArtistMatch.KR;
    static int calls;
    static boolean missing,withoutId;
    static String artist="Coldplay";
    static ArtistMatch song(String title){
        return new ArtistMatch(artist,title,"Test","",Collections.emptySet());
    }
    static JSONObject row()throws Exception{
        return new JSONObject().put("idArtist","12345").put("strArtist",artist).put("idAlbum","67890")
            .put("strMusicBrainzArtistID",ID).put("strAlbum","Test").put("strMusicBrainzID",ALBUM);
    }
    static JSONObject track(String title)throws Exception{
        return row().put("strTrack",title).put("strMusicBrainzAlbumID",ALBUM).put("strMusicBrainzID",ArtistIdentityTest.SOLO);
    }
    static class Fake extends HttpURLConnection {
        Fake(URL u){super(u);}
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public int getResponseCode(){calls++;return 200;}
        public InputStream getInputStream(){
            try{
                String link=url.toString();
                JSONObject result=new JSONObject();
                if(link.equals(audioUrl(artist)) || link.equals(artistById(ID))){
                    result.put("artists",new JSONArray().put(row().put("strMusicBrainzID",withoutId?"":ID)
                        .put("strArtistFanart",ArtistMatchTest.PHOTO)));
                }else if(link.endsWith("/album.php?i=12345"))result.put("album",missing?JSONObject.NULL:new JSONArray().put(row()));
                else if(link.endsWith("/track.php?m=67890"))result.put("track",new JSONArray().put(track("First"))
                    .put(track("Second")).put(track("Guest").put("idArtist","54321")));
                else if(link.equals(ArtistMatchTest.PHOTO)){
                    byte[] bytes=new byte[2048];bytes[0]=-1;bytes[1]=-40;bytes[2]=-1;
                    return new ByteArrayInputStream(bytes);
                }else throw new AssertionError(link);
                return new ByteArrayInputStream(result.toString().getBytes(StandardCharsets.UTF_8));
            }catch(Exception failure){throw new AssertionError(failure);}
        }
    }
    static AmbientCommons worker(File dir,String title){
        return new AmbientCommons(dir,new ArtistSources(AUDIO,true,false,false,true,true,true,true,()->""),
            new AmbientCache(true,50,30),song(title));
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(proto->new URLStreamHandler(){
            protected URLConnection openConnection(URL u){
                assert u.getHost().endsWith(".theaudiodb.com");
                return new Fake(u);
            }
        });
        Path dir=Files.createTempDirectory("artist-catalog");
        try{
            File f=dir.toFile();
            BrainzQueue queue=new BrainzQueue(f,true);
            assert worker(f,"First").choose(artist,0,1280,()->true)!=null;
            long now=System.currentTimeMillis();
            assert queue.tracks(now)==2;
            assert queue.match(song("Second"),now,true).equals(ID);
            assert queue.match(song("Guest"),now,true).isEmpty();
            assert queue.match(song("Second"),now,false).isEmpty();
            assert queue.match(song("Second"),now+BrainzQueue.TTL,true).isEmpty();
            assert queue.match(new ArtistMatch(artist,"Second","Other","",Collections.emptySet()),now,true).isEmpty();
            int previous=calls;
            assert worker(f,"Second").cached(artist,0)!=null && calls==previous;
            missing=true;
            artist="Tulus";
            assert worker(f,"Unknown").choose(artist,0,1280,()->true)==null;
            artist="Example";
            assert worker(f,"Unknown").choose(artist,0,1280,()->true)!=null;
            withoutId=true;
            artist="Example Two";
            assert worker(f,"Track").choose(artist,0,1280,()->true)!=null;
            assert worker(f,"Other").cached(artist,0)==null;
        }finally{
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)){for(Path file:files)Files.deleteIfExists(file);}
            Files.deleteIfExists(dir);
        }
        System.out.println("Optional TheAudioDB credits, album cache, namesakes and missing credits OK");
    }
}
