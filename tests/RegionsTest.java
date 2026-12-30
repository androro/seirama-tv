package app.seirama.tv;

import java.util.*;
import org.json.*;

public class RegionsTest {
    private static String json(String... data)throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=0;i<data.length;i+=2)rows.put(new JSONObject().put("code",data[i]).put("name",data[i+1]));
        return new JSONObject().put("data",rows).toString();
    }
    public static void main(String[] args)throws Exception{
        assert Regions.url(0,"").equals("https://wilayah.id/api/provinces.json");
        assert Regions.url(3,"32.01.02").endsWith("/villages/32.01.02.json");
        assert Regions.unique(Regions.parse(0,"",json("32","Jawa Barat")),"West Java",0)==0;
        List<Regions> counties=Regions.parse(1,"32",json("32.71","Kota Bogor","32.01","Kabupaten Bogor"));
        assert Regions.unique(counties,"Bogor",1)==-1;
        assert Regions.unique(counties,"Bogor Regency",1)==0;
        assert Regions.unique(counties,"Kota Bogor",1)==1;
        assert Regions.unique(Regions.parse(2,"32.01",json("32.01.02","Contoh")),"Kec. Contoh",2)==0;
        List<Regions> villages=Regions.parse(3,"32.01.02",json("32.01.02.1001","Desa B","32.01.02.2006","Desa A"));
        assert villages.get(0).name.equals("Desa A");
        assert Regions.unique(villages,"Desa",3)==-1;
        String raw=new JSONObject().put("lokasi",new JSONObject().put("adm4","32.01.02.2006")
            .put("desa","Desa A").put("kotkab","Bogor").put("kecamatan","Contoh").put("provinsi","Jawa Barat")
            .put("lat",-6.2).put("lon",107.1)).toString();
        Regions.Location location=new Regions.Location("32.01.02.2006",raw);
        assert location.city()[1].equals("Desa A") && location.city()[5].equals("Jawa Barat");
        try{new Regions.Location("32.01.02.1001",raw);throw new AssertionError();}catch(IllegalArgumentException ok){}
        for(String bad:new String[]{"32.01.08.2006","32.01.02.200","32.01.02.2000/other","invalid"}){
            try{Regions.parse(3,"32.01.02",json(bad,"Test"));throw new AssertionError();}catch(IllegalArgumentException ok){}
        }
        try{Regions.url(1,"../");throw new AssertionError();}catch(IllegalArgumentException ok){}
        System.out.println("Regional names, ambiguous districts and BMKG mapping OK");
    }
}
