package app.seirama.tv;

import java.util.*;
import org.json.*;

/** The lookup service receives only the parent code. Never use a name to guess between two places. */
final class Regions {
    static final String ROOT="https://wilayah.id/api/";
    static final String[] LABEL=Labels.options(new String[]{Labels.key("Province"),Labels.key("Regency / city"),Labels.key("District"),Labels.key("Village / urban ward")});
    private static final String[] PATH={"provinces","regencies","districts","villages"};
    final String code,name;
    Regions(String c,String n){code=c;name=n;}

    static String url(int level,String parent){
        if(level<0 || level>3 || (level==0?!parent.isEmpty():!parent.matches("[0-9]{2}([.][0-9]{2}){"+(level-1)+"}")))
            throw new IllegalArgumentException();
        return ROOT+PATH[level]+(level==0?"":"/"+parent)+".json";
    }
    static List<Regions> parse(int level,String parent,String raw)throws Exception{
        url(level,parent);
        JSONArray rows=new JSONObject(raw).getJSONArray("data");
        if(rows.length()==0 || rows.length()>1500)throw new IllegalArgumentException();
        List<Regions> list=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        String prefix=level==0?"":parent+".";
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String code=row.getString("code"),name=row.getString("name").trim();
            if(!code.startsWith(prefix) || !code.substring(prefix.length()).matches(level==3?"[0-9]{4}":"[0-9]{2}")
                    || !seen.add(code) || name.isEmpty() || name.length()>100 || name.matches("(?s).*\\p{Cntrl}.*"))
                throw new IllegalArgumentException();
            list.add(new Regions(code,name));
        }
        list.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        return list;
    }
    private static String key(String name){
        return name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ")
            .replaceFirst("^provinsi ","").replaceFirst("^kab[.]? ","kabupaten ")
            .replaceFirst("^kec(amatan)?[.]? ","").replaceFirst("^regency of ","kabupaten ")
            .replaceFirst("^west java$","jawa barat").replaceFirst("^central java$","jawa tengah")
            .replaceFirst("^east java$","jawa timur").replaceFirst("^special region of yogyakarta$","di yogyakarta")
            .replaceFirst("^(.+) regency$","kabupaten $1").replaceFirst("^(.+) city$","kota $1");
    }
    static int unique(List<Regions> options,String name,int level){
        String want=key(name);
        if(want.isEmpty())return -1;
        int found=-1;
        for(int i=0;i<options.size();i++){
            String candidate=key(options.get(i).name);
            if(level==1 && !want.startsWith("kabupaten ") && !want.startsWith("kota "))
                candidate=candidate.replaceFirst("^(kabupaten|kota) ","");
            if(want.equals(candidate)){
                if(found>=0)return -1;
                found=i;
            }
        }
        return found;
    }
    static final class Location {
        final String village,district,county,province,zone,lat,lon;
        Location(String expected,String raw)throws Exception{
            JSONObject obj=new JSONObject(raw).getJSONObject("lokasi");
            if(!Bmkg.valid(expected) || !expected.equals(obj.getString("adm4")))throw new IllegalArgumentException();
            village=obj.getString("desa").trim();district=obj.getString("kecamatan").trim();
            province=obj.getString("provinsi").trim();county=obj.getString("kotkab").trim();
            zone=obj.optString("timezone","");
            lat=obj.optString("lat","");lon=obj.optString("lon","");
            if(village.isEmpty() || province.isEmpty() || district.isEmpty() || county.isEmpty()
                    || !BackupRules.city(village,lat,lon))throw new IllegalArgumentException();
        }
        String[] city(){return new String[]{"",village,lat,lon,"ID",province,zone,county,district};}
    }
}
