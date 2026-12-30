package app.seirama.tv;

import org.json.*;
import java.util.*;

public class AmbientSourceTest {
    static JSONObject field(String s)throws Exception{return new JSONObject().put("value",s);}
    static String sample(String title,String labels,String terms,int width)throws Exception{
        JSONObject meta=new JSONObject().put("Artist",field("<i>Camera &amp; Lens</i>")).put("City",field("Osaka"))
            .put("LicenseShortName",field("CC BY-SA 4.0")).put("LicenseUrl",field(terms)).put("Categories",field(labels));
        JSONObject data=new JSONObject().put("extmetadata",meta).put("width",width).put("height",1300)
            .put("descriptionurl",AmbientSource.ROOT+"File:Test.jpg")
            .put("thumburl","https://thumb.wikimedia.org/wikipedia/commons/thumb/x/y/Test.jpg/1280px-Test.jpg?size=1");
        JSONObject page=new JSONObject().put("pageid",300).put("title","File:"+title+".jpg").put("imageinfo",new JSONArray().put(data));
        return new JSONObject().put("query",new JSONObject().put("pages",new JSONArray().put(page))).toString();
    }
    public static void main(String[] args)throws Exception{
        String terms="https://creativecommons.org/licenses/by-sa/4.0";
        String valid=sample("Band on stage","Band in concert",terms,2300);
        AmbientSource.Photo p=AmbientSource.parse(valid,"Band").get(0);
        assert p.credit().equals("Camera & Lens • Osaka");
        assert new AmbientSource.Photo(p.json()).info().equals(p.info());
        assert AmbientSource.parse(valid,"And").isEmpty();
        assert AmbientSource.parse(sample("BTS","aircraft registrations",terms,2500),"BTS").isEmpty();
        assert AmbientSource.parse(sample("A","Nature",terms,1050),"").isEmpty();
        assert AmbientSource.parse(sample("A","Nature","https://other.example",2500),"").isEmpty();
        assert !AmbientSource.image("https://thumb.wikimedia.org@example.org/wikipedia/commons/thumb/x.jpg");
        assert !AmbientSource.image("http://upload.wikimedia.org/wikipedia/commons/thumb/file.jpg");
        assert AmbientSource.artist("Band feat. Guest").equals("Band");
        assert AmbientSource.artist("BTS (방탄소년단)").equals("BTS");
        assert AmbientSource.artist("하츠투하츠 (Hearts2Hearts)").equals("Hearts2Hearts");
        assert AmbientSource.names("Hearts 2 Hearts")[1].equals("하츠투하츠");
        assert AmbientSource.names("가나다 (Example)")[0].equals("Example");
        assert AmbientSource.names("Example (가나다) feat. X")[1].equals("가나다");
        assert AmbientSource.names("Band (Live)").length==1;
        assert AmbientSource.url("방탄소년단",0,1280).contains("%EB%");
        String korean=sample("방탄소년단 live","BTS in concert",terms,1280).replace("1300","720");
        assert AmbientSource.parse(korean,"BTS").get(0).performer.equals("BTS");
        assert AmbientSource.parse(korean,"").isEmpty();
        assert AmbientSource.parse(korean.replace("720","719"),"BTS").isEmpty();
        assert AmbientSource.parse(korean.replace("1280","1279"),"BTS").isEmpty();
        assert AmbientSource.parse(korean,new String[]{"BTS"}).isEmpty();
        assert AmbientSource.url("BTS",0,1280).contains("Seoul");
        assert AmbientSource.parse(sample("BTS Golden Disk Awards","BTS in 2017",terms,2200),"BTS").size()==1;
        assert AmbientSource.parse(sample("HEARTS2HEARTS Fanmeeting","Hearts2Hearts in 2026",terms,2300),"Hearts2Hearts").size()==1;
        assert AmbientSource.parse(sample("Band live at festival","Band in concert|Concert crowds",terms,2300),"Band").isEmpty();
        assert AmbientSource.parse(sample("Band live at festival","Band in concert|License review needed",terms,2300),"Band").isEmpty();
        assert AmbientSource.parse(valid.replace("\"Artist\":","\"Restrictions\":{\"value\":\"personality\"},\"Artist\":"),"Band").isEmpty();
        // Landscape, square and portrait variants share the same minimum pixel requirement.
        assert !AmbientSource.framed(1920,1080) && !AmbientSource.framed(1600,1066) && !AmbientSource.framed(1600,1200);
        assert AmbientSource.framed(3840,3840) && AmbientSource.framed(720,1280);
        assert AmbientSource.inset(1280,720,3840,3840)==280;
        assert AmbientSource.inset(1280,720,720,1280)==437.5f;
        assert AmbientSource.artistSize(720,1280) && !AmbientSource.artistSize(719,1280);
        assert !AmbientSource.artistSize(800,800) && !AmbientSource.artistSize(720,3000);
        String band=sample("Rumahsakit 2015","Self-published work|Music groups from unidentified countries",terms,3840)
            .replace("1300","3840").replace("\"Artist\":","\"ImageDescription\":{\"value\":\"rumahsakit lineup: vocalist and band\"},\"Artist\":");
        assert AmbientSource.parse(band,"rumahsakit").get(0).regional;
        assert AmbientSource.parse(band,new String[]{"rumahsakit"},false).isEmpty();
        assert AmbientSource.parse(band.replace("rumahsakit lineup","Another lineup"),"rumahsakit").isEmpty();
        assert AmbientSource.parse(band.replace("Music groups","Hospitals").replace("rumahsakit lineup: vocalist and band","rumahsakit"),"rumahsakit").isEmpty();
        assert AmbientSource.parse(band,"").isEmpty();
        String pd=sample("Bernadya, Doeta Festival","PD Indonesian Government|Bernadya","",1600)
            .replace("1300","1066").replace("CC BY-SA 4.0","Public domain")
            .replace("\"Artist\":","\"License\":{\"value\":\"pd\"},\"Artist\":");
        AmbientSource.Photo gov=AmbientSource.parse(pd,"Bernadya").get(0);
        assert gov.license.equals("PD-IDGov") && gov.regional && gov.terms.equals(AmbientSource.ID_GOV);
        assert new AmbientSource.Photo(gov.json()).info().equals(gov.info());
        assert AmbientSource.parse(pd,new String[]{"Bernadya"},false).isEmpty();
        assert AmbientSource.parse(pd.replace("PD Indonesian Government","Public domain"),"Bernadya").isEmpty();
        assert AmbientSource.parse(pd.replace("pd","unknown"),"Bernadya").isEmpty();
        assert AmbientSource.parse(pd.replace("1600","800"),"Bernadya").isEmpty();
        assert !AmbientSource.wantsBlur(0,true,true);
        assert AmbientSource.wantsBlur(2,true,true);
        assert !AmbientSource.wantsArtist(0,true,true,true,"",false);
        assert !AmbientSource.wantsArtist(0,true,true,false,"Artist",false);
        assert !AmbientSource.wantsArtist(0,true,false,true,"Artist",false);
        assert AmbientSource.wantsArtist(0,true,true,true,"Artist",false);
        assert !AmbientSource.wantsArtist(3,true,true,true,"Artist",true);
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("ambient-photo-test");
        java.nio.file.Path meta=dir.resolve("300.json"),pic=dir.resolve("300.img");
        try{
            p.identity=ArtistMatch.ID;p.rules=ArtistEvidence.RULES;
            java.nio.file.Files.write(meta,p.json().toString().getBytes("UTF-8"));
            AmbientCommons cache=new AmbientCommons(dir.toFile(),new ArtistSources(0,false,false,true,()->""),
                new AmbientCache(true,50,30),new ArtistMatch("Band","Track","",ArtistMatch.ID,java.util.Collections.emptySet()));
            assert cache.cached("Band",0)==null;
            java.nio.file.Files.write(pic,new byte[1536]);
            assert cache.cached("BAND",0).photo.credit().equals(p.credit());
            AmbientCommons.Lookup status=new AmbientCommons.Lookup();
            assert cache.cached("Band",0,300,status)==null && status.cached==1;
            assert cache.cached("Band",0,301,status)!=null && status.fromDisk;
            assert cache.cached("Other",0)==null;
            assert cache.offline(0)==null;
            java.nio.file.Files.write(meta,p.json().put("nature",3).put("performer","").toString().getBytes("UTF-8"));
            assert cache.cached("Band",0)==null;
            assert cache.offline(3).photo.id==300 && cache.offline(0).photo.id==300;
            assert cache.offline(4)==null;
        }finally{
            java.nio.file.Files.deleteIfExists(meta);java.nio.file.Files.deleteIfExists(pic);java.nio.file.Files.deleteIfExists(dir);
        }
        assert AmbientSource.artist("bad\" url:").isEmpty();
        // Next, an artist miss and a brief media gap all start with a visible landscape.
        assert !AmbientSource.needsScenery(true,false,false);
        assert AmbientSource.needsScenery(false,false,false);
        assert AmbientSource.needsScenery(true,true,false);
        assert !AmbientSource.needsScenery(true,true,true);
        assert AmbientSource.landscapeDeadline(1000,5,true)==3200;
        for(int minutes:AmbientSource.MINUTES)
            assert AmbientSource.landscapeDeadline(1000,minutes,false)==1000+60000L*minutes;
        assert AmbientSource.next(1000,true,true,60,5)==61000;
        assert AmbientSource.next(1000,false,true,60,5)==301000;
        assert AmbientSource.next(1000,true,true,0,5)==Long.MAX_VALUE;
        assert AmbientSource.topic(0,true,true,7,1,0)==3;
        assert AmbientSource.topic(0,true,true,12,61,0)==5;
        assert AmbientSource.topic(1,true,true,12,61,0)==1;
        assert AmbientSource.url("Band",0,1280).contains("intitle%3A%22Band%22");
        System.out.println("Ambient photo filters, attribution and selection OK");
    }
}
