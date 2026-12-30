package app.seirama.tv;

import org.json.*;
import java.util.*;

/** Only a recording, a verified offline mapping or an explicit choice can anchor a photo.
 * Country and type can veto a match. They never establish identity on their own. */
final class ArtistIdentity {
    final String id,country,type,subject;
    final String[] aliases;

    ArtistIdentity(String expected,JSONObject a)throws JSONException{
        if(!ArtistMatch.validId(expected) || !expected.equalsIgnoreCase(a.optString("id")))
            throw new JSONException("Artist ID mismatch");
        id=expected;
        String code=a.optString("country","").trim().toUpperCase(Locale.ROOT);
        country=countryCode(code);
        type=a.optString("type","");
        aliases=ArtistEvidence.names(a,id);
        String q="";
        JSONArray links=a.optJSONArray("relations");
        if(links!=null)for(int i=0;i<links.length();i++){
            JSONObject link=links.optJSONObject(i);
            if(link==null || !"wikidata".equals(link.optString("type")) || link.optBoolean("ended"))continue;
            JSONObject url=link.optJSONObject("url");
            if(url==null)continue;
            String value=url.optString("resource");
            if(!value.matches("https?://(www[.])?wikidata[.]org/wiki/Q[1-9][0-9]*"))continue;
            String next=value.substring(value.lastIndexOf('/')+1);
            if(!q.isEmpty() && !q.equals(next)){q="";break;}
            q=next;
        }
        subject=q;
    }
    static ArtistIdentity linkedSubject(String id,String subject)throws JSONException{
        if(!ArtistMatch.validId(id) || !subject.matches("Q[1-9][0-9]*"))return null;
        return restore(new JSONObject().put("id",id).put("subject",subject).put("country","").put("type",""),false);
    }
    static ArtistIdentity restore(JSONObject p,boolean aliases)throws JSONException{
        JSONObject a=new JSONObject().put("id",p.getString("id")).put("country",p.getString("country")).put("type",p.getString("type"));
        String q=p.optString("subject","");
        if(q.matches("Q[1-9][0-9]*"))a.put("relations",new JSONArray().put(new JSONObject().put("type","wikidata")
            .put("url",new JSONObject().put("resource","https://www.wikidata.org/wiki/"+q))));
        JSONArray names=p.optJSONArray("names");
        if(aliases && names!=null){
            JSONArray rows=new JSONArray();
            for(int i=0;i<names.length() && i<4;i++)
                rows.put(new JSONObject().put("name",names.getString(i)).put("type","Artist name"));
            a.put("aliases",rows);
        }
        return new ArtistIdentity(p.getString("id"),a);
    }
    private static String countryCode(String raw){
        String code=raw.trim().toUpperCase(Locale.ROOT);
        return code.matches("[A-Z]{2}") && !"XX".equals(code) && !"XW".equals(code)?code:"";
    }
    boolean consistent(String region,int members){
        String other=countryCode(region);
        if(!country.isEmpty() && !other.isEmpty() && !country.equals(other))return false;
        // A one-member band is possible. A solo artist cannot be a multi-member act.
        return !("Person".equalsIgnoreCase(type) && members>1);
    }
    boolean depicts(JSONObject entities,long page){
        if(subject.isEmpty() || entities==null || page<=0)return false;
        String key="M"+page;
        JSONObject entity=entities.optJSONObject(key);
        if(entity==null || !key.equals(entity.optString("id")) || !"mediainfo".equals(entity.optString("type")))return false;
        JSONObject claims=entity.optJSONObject("statements");
        JSONArray rows=claims==null?null:claims.optJSONArray("P180");
        if(rows==null)return false;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null || "deprecated".equals(row.optString("rank")))continue;
            JSONObject snak=row.optJSONObject("mainsnak");
            if(snak==null || !"P180".equals(snak.optString("property")) || !"value".equals(snak.optString("snaktype")))continue;
            JSONObject data=snak.optJSONObject("datavalue");
            JSONObject value=data==null?null:data.optJSONObject("value");
            if(value!=null && "item".equals(value.optString("entity-type")) && subject.equals(value.optString("id")))return true;
        }
        return false;
    }
}
