package app.seirama.tv;

import java.util.*;
import org.json.*;
import static app.seirama.tv.ArtistMatch.*;

public final class ArtistMatchTest {
    static final String PHOTO="https://r2.theaudiodb.com/images/media/artist/fanart/sample.jpg";
    static ArtistMatch song(String title,String album,String override){
        return new ArtistMatch("Seventeen",title,album,override,Collections.emptySet());
    }
    public static void main(String[] args)throws Exception{
        assert song("Untuk Mencintaimu","","").selected.equals(ID);
        assert song("Super","FML","").selected.equals(KR);
        assert song("Untuk Mencintaimu","FML","").stopped();
        assert song("Super","FML",ID).selected.equals(ID);
        assert song("Super","FML",LAND).stopped();
        ArtistMatch ambiguous=song("Song","Album","");
        assert ambiguous.namesake && ambiguous.selected.isEmpty();
        assert ambiguous.defaults().size()==2;
        assert !ambiguous.key.equals(song("Song","Other","").key);
        assert !ambiguous.key.equals(song("Other","Album","").key);
        assert ambiguous.key.equals(song("SONG"," Album ","").key);
        assert !validId("../") && validId(KR);
        ArtistMatch solo=new ArtistMatch("Tulus","Song","Manusia","",Collections.emptySet());
        assert solo.selected.equals(TULUS);
        AmbientSource.Photo p=AmbientSource.parse(ArtistEvidenceTest.sample("Seventeen live","Seventeen in concert"),"Seventeen").get(0);
        p.rules=ArtistEvidence.RULES;p.identity=KR;
        assert song("Super","FML","").accepts(p);
        assert !song("Super","FML",ID).accepts(p);
        assert !new ArtistMatch("Seventeen","Super","FML","",Collections.singleton("300")).accepts(p);
        p.identity=ambiguous.cacheKey();
        assert !ambiguous.accepts(p);
        assert !GalleryArtists.eligible(p,new ArtistSources(0,true,true,true,()->""),Collections.emptySet());
        ArtistMatch ordinary=new ArtistMatch("Example","Track","Album","",Collections.emptySet());
        p.identity=ordinary.cacheKey();
        assert ordinary.accepts(p);
        assert !new ArtistMatch("Example","Other","Album","",Collections.emptySet()).accepts(p);
        JSONObject hit=new JSONObject().put("name","Example").put("id",ID);
        JSONArray rows=new JSONArray().put(hit).put(hit).put(new JSONObject().put("name","Example Band").put("id",KR));
        assert ordinary.candidates(new JSONObject().put("artists",rows).toString()).size()==1;
        System.out.println("Namesake evidence, manual pins, hidden photos and song isolation OK");
    }
}
