package app.seirama.tv;

import java.util.*;
import java.nio.file.Files;
import org.json.*;
import static app.seirama.tv.ArtistEvidence.*;

public final class ArtistEvidenceTest {
    static String sample(String file,String categories)throws Exception{
        return AmbientSourceTest.sample(file,categories,"https://creativecommons.org/licenses/by-sa/4.0",2300);
    }
    public static void main(String[] args)throws Exception{
        String[] shortName={"Marcell"};
        String wrong=sample("Julia Marcell in concert","Julia Marcell|2015 concerts");
        assert AmbientSource.parse(wrong,"Marcell").isEmpty();
        assert AmbientSource.parse(wrong,"Julia Marcell").size()==1;
        assert !title("Marcell Jansen live.jpg",shortName);
        assert !category("Music|Julia Marcell in concert",shortName);
        assert !caption("Singer Julia Marcell on stage",shortName);
        assert conflicting("Singers|Julia Marcell",shortName);
        assert conflicting("Marcell Jansen|Music",shortName);
        assert !caption("Penyanyi Marcell Jansen live",shortName);
        assert !title("Foo Kai at concert.jpg",new String[]{"Kai"});
        assert !title("Kai Smith live.jpg",new String[]{"Kai"});
        assert title("20250202 Ｋａｉ_live.jpg",new String[]{"Kai"});
        assert title("Happy Asmara and Denny Caknan at Iromo Tresno.jpg",new String[]{"Denny Caknan"});
        assert caption("Indonesian indie rock band Reality Club in concert",new String[]{"Reality Club"});
        String id=ArtistMatch.ID;
        JSONObject profile=new JSONObject().put("id",id).put("name","Marcell Siahaan")
            .put("aliases",new JSONArray().put(new JSONObject().put("name","Marcell").put("type","Artist name"))
                .put(new JSONObject().put("name","Other").put("type","Search hint"))
                .put(new JSONObject().put("name","Another").put("type","Artist name").put("ended",true)));
        assert names(profile,ArtistMatch.KR).length==0;
        String[] verified=extend(shortName,names(profile,id));
        assert Arrays.equals(verified,new String[]{"Marcell","Marcell Siahaan"});
        String right=sample("Marcell Siahaan live","Marcell Siahaan|Concerts in Indonesia");
        assert AmbientSource.parse(right,"Marcell").isEmpty();
        AmbientSource.Photo photo=AmbientSource.parse(right,verified).get(0);
        ArtistMatch song=new ArtistMatch("Marcell","Song","Album",id,Collections.emptySet());
        assert !song.accepts(photo);
        photo.identity=song.cacheKey();photo.rules=RULES;
        assert song.accepts(new AmbientSource.Photo(photo.json()));
        JSONObject stale=photo.json();stale.put("rules",1);
        assert !song.accepts(new AmbientSource.Photo(stale));
        ArtistSources disabled=new ArtistSources(ArtistSources.AUTO,false,false,false,()->"");
        java.io.File temp=Files.createTempDirectory("id-only").toFile();
        temp.deleteOnExit();
        AmbientCommons worker=new AmbientCommons(temp,disabled,new AmbientCache(true,50,30),
            new ArtistMatch("Marcell","Unknown","","",Collections.emptySet()));
        AmbientCommons.Lookup info=new AmbientCommons.Lookup();
        assert worker.choose(shortName,0,1280,-1,()->true,info)==null;
        assert !info.reason.isEmpty();
        System.out.println("Artist evidence OK");
    }
}
