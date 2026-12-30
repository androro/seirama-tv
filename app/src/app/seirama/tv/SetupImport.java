package app.seirama.tv;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

/** Merge a bounded export, never importing authorizations, secrets, connections or remote actions. */
final class SetupImport {
    static JSONObject read(InputStream in)throws Exception{
        if(in==null)throw new IOException();
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        byte[] buf=new byte[4096];
        for(int n;(n=in.read(buf))>=0;){
            if(b.size()+n>65536)throw new IOException();
            b.write(buf,0,n);
        }
        JSONObject obj=new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
        if(!Integer.valueOf(1).equals(obj.opt("seiramatv")) && !Integer.valueOf(1).equals(obj.opt("freemytv")))throw new IOException();
        return obj.getJSONObject("settings");
    }
    static Map<String,Object> compatible(JSONObject obj,List<String> languages){
        Map<String,Object> out=new LinkedHashMap<>();
        for(String key:BackupRules.managed()){
            if(key.startsWith("coin") || Arrays.asList("topContent","powerOn","quotes","neoAutoCamera","neoCard1","neoLyricSource",
                    "statusicons","bluetoothaudio","neoMusicSaver","neoSlides","photos").contains(key))continue;
            Object v=obj.opt(key);
            if(v!=null && BackupRules.ok(key,v,languages,6,9))out.put(key,v);
        }
        String city=obj.optString("city",""),lat=obj.optString("latitude",""),lon=obj.optString("longitude","");
        if(!city.isEmpty() && BackupRules.city(city,lat,lon)){
            out.put("city",city);out.put("latitude",lat);out.put("longitude",lon);
        }else{
            out.remove("wxVillage");out.remove("wxProvince");
            for(String key:BackupRules.managed())if(key.startsWith("location"))out.remove(key);
        }
        return out;
    }
}
