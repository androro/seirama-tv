package app.seirama.tv;

import java.io.*;
import java.util.*;
import org.json.*;

public class AppleArtworkTest {
    static int checks;
    static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checks++;
    }
    static JSONObject track(String id,String title,String artist,long ms){
        return new JSONObject().put("kind","song").put("collectionId",id).put("trackName",title)
                .put("artistName",artist).put("trackTimeMillis",ms);
    }
    public static void main(String[] args)throws Exception{
        String base=AppleArtwork.ALBUM+"1234",canonical=AppleArtwork.ALBUM+"example-title/1234";
        check(canonical.equals(AppleArtwork.redirect(base,canonical)),"canonical");
        for(String bad:new String[]{canonical+"9",canonical.replace("https:","http:"),canonical.replace(".com/",".com.bad/"),
                canonical.replace("example-title","../test"),canonical+"?q=1",canonical.replace("us","gb")})
            check(AppleArtwork.redirect(base,bad)==null,"redirect rejected");
        check(AppleArtwork.redirect(canonical,canonical)==null,"loop");
        check(AppleArtwork.search("A&B","C + D").contains("term=A%26B+C+%2B+D&"),"query");
        String result=new JSONObject().put("results",new JSONArray()
                .put(track("1","The Example","Band",120000))
                .put(track("2","Example","Band Two",120000))
                .put(track("3","Example","Band",115999))
                .put(track("4","Example","Band",126000))
                .put(track("1234","Example","Band",120040))
                .put(track("1234","Example","Band",120040))
                .put(track("../bad","Example","Band",120000))).toString();
        check(AppleArtwork.albums(result,"Example","Band",120).equals(Arrays.asList("1234","3")),"filter and sort");
        check(AppleArtwork.albums(result,"Example","Other",120).isEmpty(),"wrong artist");
        check(AppleArtwork.albums(result,"Example","Band",180).isEmpty(),"duration");
        String folder="https://mvod.itunes.apple.com/itunes-assets/HLSVideo126/v4/ab/";
        String master=folder+"P222_default.m3u8";
        String html="\"motionDetailSquare\":{\"previewFrame\":{},\"video\":\""+master+"\"}";
        check(master.equals(AppleArtwork.playlist(html)),"square");
        check(AppleArtwork.playlist(html.replace("Square","Tall"))==null,"portrait");
        check(AppleArtwork.playlist(html.replace("apple.com","apple.com.bad"))==null,"untrusted manifest");
        String manifest="#EXTM3U\n"+ArtSourceTest.row(768,"avc1").replace("C10","P222");
        check(ArtSource.direct(manifest,master,768).size()==1,"select");
        check(ArtSource.direct(manifest,master,486).isEmpty(),"device size limit");
        check(ArtSource.direct(manifest.replace("P222","P2221"),master,768).isEmpty(),"wrong asset");
        check(ArtSource.direct(manifest.replace("Anull","audio"),master,768).isEmpty(),"no audio");
        long now=1200000L;
        check(ArtSource.cooldown(now,4,0)==now+90000,"minimum delay");
        check(ArtSource.cooldown(now,300,0)==now+300000,"server retry after");
        check(ArtSource.cooldown(now,0,now+110000)==now+110000,"server retry date");
        check(ArtSource.retryDelay(now+90000,now,0,true)==90000,"retry one");
        check(ArtSource.retryDelay(now+45000,now,1,true)==45000,"retry two");
        check(ArtSource.retryDelay(now+45000,now,2,true)==0,"stop retry");
        check(ArtSource.retryDelay(now+45000,now,0,false)==0,"disabled");
        check(ArtSource.retryDelay(0,now,0,true)==0,"ordinary miss");
        int[] hits={0};
        ArtSource source=new ArtSource(new File("."),(url,live)->{
            if(url.startsWith("https://artwork.boidu.dev/"))throw new ArtSource.HttpFailure(503,now+90000);
            hits[0]++;
            if(url.startsWith(AppleArtwork.SEARCH))return result;
            if(url.equals(base))return html;
            if(url.equals(master))return manifest;
            throw new AssertionError("Unexpected address");
        });
        ArtSource.Trace trace=new ArtSource.Trace();
        check(source.search("Example","Band",120,768,()->true,trace,true).size()==1 && trace.apple && hits[0]==3,"primary rate limit fallback");
        for(boolean enabled:new boolean[]{true,false}){
            try{source.search("Example","Band",120,768,()->!enabled,new ArtSource.Trace(),enabled);throw new AssertionError("cancelled or disabled");}
            catch(ArtSource.HttpFailure limit){check(hits[0]==3,"no Apple request");}
        }
        ArtSource primary=new ArtSource(new File("."),(url,live)->{
            if(url.startsWith("https://artwork.boidu.dev/"))return new JSONObject().put("name","Example").put("artist","Band")
                    .put("animated",master).put("videoUrl",folder+ArtSourceTest.file(768).replace("C10","P222")+"-.mp4").toString();
            if(url.equals(master))return manifest;
            throw new AssertionError("Apple catalog should be skipped");
        });
        ArtSource.Trace success=new ArtSource.Trace();
        check(primary.search("Example","Band",120,768,()->true,success,true).size()==1 && !success.apple,"primary wins");
        ArtSource noAlbum=new ArtSource(new File("."),(url,live)->{
            if(url.startsWith("https://artwork.boidu.dev/"))throw new ArtSource.HttpFailure(429,now+90000);
            return result;
        });
        ArtSource.Trace limited=new ArtSource.Trace();
        check(noAlbum.search("Example","Another",120,768,()->true,limited,true).isEmpty() && limited.retryAt==now+90000,"retry when Apple has no album");
        System.out.println("AppleArtwork: "+checks+" checks passed");
    }
}
