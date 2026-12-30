package app.seirama.tv;

import java.util.*;
import org.json.*;

/** A candidate is independent of the active location until the user confirms it. */
final class LocationChoice {
    static final int LIMIT=5;
    final String name,lat,lon,country,province,zone,county,district,code;

    LocationChoice(String[] row,String code){
        if(row.length!=9 || !BackupRules.city(row[1],row[2],row[3]) || row[1].trim().isEmpty()
                || !row[4].matches("[A-Z]{2}") || !code.isEmpty() &&
                (!"ID".equals(row[4]) || !Bmkg.valid(code) || row[5].trim().isEmpty()))
            throw new IllegalArgumentException();
        for(int i=1;i<row.length;i++)
            if(row[i].length()>150 || row[i].matches("(?s).*\\p{Cntrl}.*"))throw new IllegalArgumentException();
        name=row[1];lat=row[2];lon=row[3];country=row[4];province=row[5];zone=row[6];
        county=row[7];district=row[8];this.code=code;
    }
    static String countryName(String country){
        return new Locale("",country).getDisplayCountry(Labels.locale);
    }
    String region(){
        List<String> parts=new ArrayList<>();
        for(String part:new String[]{district,county,province,countryName(country)})
            if(!part.isEmpty() && !part.equalsIgnoreCase(name) && !parts.contains(part))parts.add(part);
        return String.join(", ",parts);
    }
    String label(){
        String detail=region();
        return detail.isEmpty()?name:name+", "+detail.split(", ",2)[0];
    }
    boolean same(LocationChoice other){
        if(other==null || !country.equals(other.country))return false;
        if(!code.isEmpty() || !other.code.isEmpty())return code.equals(other.code);
        return Double.compare(Double.parseDouble(lat),Double.parseDouble(other.lat))==0 &&
               Double.compare(Double.parseDouble(lon),Double.parseDouble(other.lon))==0;
    }
    static List<LocationChoice> recent(String raw,LocationChoice current){
        List<LocationChoice> list=new ArrayList<>();
        try{
            JSONArray rows=new JSONArray(raw);
            for(int i=0;i<Math.min(rows.length(),LIMIT+1) && list.size()<LIMIT;i++){
                try{
                    JSONArray row=rows.getJSONArray(i);
                    String[] fields=new String[9];
                    for(int f=0;f<9;f++)fields[f]=row.getString(f);
                    LocationChoice item=new LocationChoice(fields,row.getString(9));
                    if(!item.same(current) && list.stream().noneMatch(item::same))list.add(item);
                }catch(Exception invalidRow){ /* Ignore only this entry. */ }
            }
        }catch(Exception invalidHistory){ /* History is optional. */ }
        return list;
    }
    static String remember(String raw,LocationChoice previous,LocationChoice next){
        List<LocationChoice> list=recent(raw,next);
        if(previous!=null && !previous.same(next)){
            list.removeIf(previous::same);
            list.add(0,previous);
        }
        JSONArray rows=new JSONArray();
        for(LocationChoice c:list.subList(0,Math.min(list.size(),LIMIT))){
            JSONArray row=new JSONArray();
            for(String part:new String[]{"",c.name,c.lat,c.lon,c.country,c.province,c.zone,c.county,c.district,c.code})
                row.put(part);
            rows.put(row);
        }
        return rows.toString();
    }
}
