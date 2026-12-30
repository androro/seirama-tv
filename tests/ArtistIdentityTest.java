package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static app.seirama.tv.ArtistSources.*;

public final class ArtistIdentityTest {
    static final String SOLO="704371d3-c46f-484c-bbcc-5bc9ddd22c8d", BAND="3e334ee6-7630-4632-b2b6-1c65b36ad515";
    static final String Q="Q19744463";
    static int images,queries;
    static boolean ordinary,mismatch=true;
    static JSONObject profile()throws Exception{
        JSONObject url=new JSONObject().put("resource","https://www.wikidata.org/wiki/"+Q);
        return new JSONObject().put("id",SOLO).put("name","Tulus").put("type","Person").put("country","ID")
            .put("relations",new JSONArray().put(new JSONObject().put("type","wikidata").put("url",url)));
    }
    static JSONObject depicts(String q,String rank)throws Exception{
        JSONObject value=new JSONObject().put("entity-type","item").put("id",q);
        JSONObject snak=new JSONObject().put("property","P180").put("snaktype","value")
            .put("datavalue",new JSONObject().put("value",value));
        JSONObject statements=new JSONObject().put("P180",new JSONArray().put(new JSONObject().put("rank",rank).put("mainsnak",snak)));
        return new JSONObject().put("M300",new JSONObject().put("id","M300").put("type","mediainfo").put("statements",statements));
    }
    static class Fake extends HttpURLConnection {
        Fake(URL u){super(u);}
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public int getResponseCode(){assert getRequestProperty("client-key")==null;return 200;}
        public InputStream getInputStream(){
            try{
                String link=url.toString(),raw;
                if(link.startsWith("https://www.theaudiodb.com/")){
                    queries++;
                    raw=new JSONObject().put("artists",new JSONArray().put(new JSONObject().put("strArtist","Tulus")
                        .put("strCountryCode","NO").put("intMembers","3").put("strMusicBrainzID",mismatch?BAND:SOLO)
                        .put("strArtistFanart",ArtistMatchTest.PHOTO))).toString();
                }else if(link.contains("action=wbgetentities")){
                    assert link.endsWith("ids=M300");
                    raw=new JSONObject().put("entities",depicts(mismatch?"Q1234":Q,"normal")).toString();
                }else if(link.startsWith("https://commons.wikimedia.org/w/api.php?")){
                    raw=ordinary?ArtistEvidenceTest.sample("Reality Club in concert","Reality Club|Rock bands"):AmbientSourceTest.sample("Tulus live","Tulus in concert","https://creativecommons.org/licenses/by-sa/4.0",2300);
                }else if(link.startsWith("https://thumb.wikimedia.org/")){
                    images++;return new ByteArrayInputStream(new byte[2000]);
                }else throw new AssertionError(link);
                return new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8));
            }catch(Exception e){throw new AssertionError(e);}
        }
    }
    static AmbientCommons worker(File f,int mode,String override){
        return new AmbientCommons(f,new ArtistSources(mode,true,false,true,()->""),new AmbientCache(true,50,30),
            new ArtistMatch("Tulus","Jatuh Suka","Manusia",override,Collections.emptySet()));
    }
    public static void main(String[] args)throws Exception{
        ArtistIdentity artist=new ArtistIdentity(SOLO,profile());
        assert artist.consistent("ID",1) && artist.consistent("",0);
        assert !artist.consistent("ID",3) && !artist.consistent("NO",1);
        assert artist.depicts(depicts(Q,"normal"),300);
        assert !artist.depicts(depicts(Q,"deprecated"),300);
        assert !artist.depicts(depicts(Q,"normal"),301);
        assert !artist.depicts(depicts("Q999","normal"),300);
        try{new ArtistIdentity(BAND,profile());throw new AssertionError();}catch(JSONException expected){}
        URL.setURLStreamHandlerFactory(proto->new URLStreamHandler(){
            protected URLConnection openConnection(URL u){return new Fake(u);}
        });
        Path dir=Files.createTempDirectory("artist-verification");
        try{
            File f=dir.toFile();
            assert worker(f,AUDIO,"").choose("Tulus",0,1280,()->true)==null;
            assert queries==1 && images==0;
            new BrainzQueue(f,true).remember(artist,true,System.currentTimeMillis());
            assert worker(f,WIKI,"").choose("Tulus",0,1280,()->true)==null;
            assert images==0;
            mismatch=false;
            assert worker(f,AUDIO,"").choose("Tulus",0,1280,()->true)==null;
            assert queries==2 && images==0;
            AmbientCommons next=worker(f,WIKI,"");
            AmbientCommons.Lookup retry=new AmbientCommons.Lookup();
            assert next.choose(new String[]{"Tulus"},0,1280,-1,()->true,retry)==null && retry.emptyHit;
            next.retryNow(retry);
            AmbientCommons.Result result=next.choose(new String[]{"Tulus"},0,1280,-1,()->true,retry);
            assert result!=null && result.photo.identity.equals(SOLO) && images==1;
            assert worker(f,WIKI,BAND).cached("Tulus",0)==null;
            assert worker(f,WIKI,SOLO).cached("Tulus",0)!=null;
            ordinary=true;
            AmbientCommons local=new AmbientCommons(f,new ArtistSources(WIKI,false,false,true,()->""),new AmbientCache(true,50,30),
                new ArtistMatch("Reality Club","Song","Album","",Collections.emptySet()));
            assert local.choose("Reality Club",0,1280,()->true)!=null;
            assert images==2;
        }finally{
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)){for(Path file:files)Files.deleteIfExists(file);}
            Files.deleteIfExists(dir);
        }
        System.out.println("Artist identity: offline match, missing ID, conflicting profile, Commons subject and cache isolation OK");
    }
}
