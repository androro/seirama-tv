package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static app.seirama.tv.ArtistSources.*;

public final class PhotoMissTest {
    static int requests,status=200;
    static String payload="{\"artists\":null}";
    static class Mock extends HttpURLConnection {
        Mock(URL url){super(url);}
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public int getResponseCode(){
            assert url.getHost().equals("www.theaudiodb.com");
            requests++;return status;
        }
        public InputStream getInputStream(){return new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8));}
    }
    static AmbientCommons worker(File f,BrainzQueue q,String title,String id,int source){
        ArtistMatch song=new ArtistMatch("Example",title,"Album","",Collections.emptySet());
        q.remember(song.key,id,System.currentTimeMillis());
        return new AmbientCommons(f,new ArtistSources(source,true,false,false,true,true,true,false,()->""),
            new AmbientCache(true,50,30),song,q);
    }
    static AmbientCommons.Lookup run(AmbientCommons w,boolean force)throws Exception{
        AmbientCommons.Lookup info=new AmbientCommons.Lookup();
        if(force)w.retryNow(info);
        assert w.choose(new String[]{"Example"},0,1280,-1,()->true,info)==null;
        return info;
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(p->new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return new Mock(u);}
        });
        Path dir=Files.createTempDirectory("photo-misses");
        try{
            File f=dir.toFile();
            long now=System.currentTimeMillis();
            BrainzQueue q=new BrainzQueue(f,true);
            q.miss("x",now);
            assert q.missed("x",now+86399999) && !q.missed("x",now+86400000);
            assert !q.missed("x",now-1);
            assert !new BrainzQueue(f,true,false).missed("x",now);
            q.missCount(now,true);
            assert !run(worker(f,q,"One",ArtistMatch.ID,AUDIO),false).emptyHit;
            int first=requests;assert first>0;
            assert run(worker(f,new BrainzQueue(f,true),"Two",ArtistMatch.ID,AUDIO),false).emptyHit;
            assert requests==first;
            assert !run(worker(f,q,"Two",ArtistMatch.KR,AUDIO),false).emptyHit;
            assert !run(worker(f,q,"One",ArtistMatch.ID,AUTO),false).emptyHit;
            assert q.missCount(System.currentTimeMillis(),false)==3;
            int start=requests;
            assert !run(worker(f,q,"One",ArtistMatch.ID,AUDIO),true).emptyHit && requests>start;
            assert !run(worker(f,new BrainzQueue(f,true,false),"One",ArtistMatch.ID,AUDIO),false).emptyHit;
            assert q.missCount(System.currentTimeMillis(),true)==0;
            assert q.count(System.currentTimeMillis())>0;
            payload="bad response";
            run(worker(f,q,"Three",ArtistMatch.ID,AUDIO),false);
            assert q.missCount(System.currentTimeMillis(),false)==0;
            status=503;
            run(worker(f,q,"Four",ArtistMatch.ID,AUDIO),false);
            assert q.missCount(System.currentTimeMillis(),false)==0;
        }finally{
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)){for(Path p:files)Files.deleteIfExists(p);}
            Files.deleteIfExists(dir);
        }
        System.out.println("24h empty results, distinct artists, provider changes, manual retry and transient errors OK");
    }
}
