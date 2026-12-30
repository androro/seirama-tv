package app.seirama.tv;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Match a credited subject, never a word anywhere in a filename or category list. */
final class ArtistEvidence {
    static final int RULES=2;
    private static final Pattern SPACE=Pattern.compile("[\\s_\\p{Z}]+");
    private static final Pattern DATE=Pattern.compile("^(?:[0-9]{6,8}|(?:19|20)\\d\\d(?:[.-]\\d\\d){0,2})[ \\-–—]+");
    private static final Pattern EVENT=Pattern.compile("^(?:at|in|on stage|live|performing|performs|concert|tour|festival|fan ?meeting|showcase|golden dis[ck] awards|di|konser|tampil|pentas|lineup|[@]|[0-9]{1,8})(?:$|[ ,:.()\\-–—])");
    private static final Pattern QUALIFIER=Pattern.compile("^\\((?:(?:[\\p{L}-]+ ){0,3}(?:band|singer|musician|rapper|group|duo|grup musik|penyanyi)(?: from [\\p{L} -]+)?)\\)(?:$| )");
    private static final Pattern ROLE=Pattern.compile("(?:^|.*\\b)(?:band|singer|singer-songwriter|musician|grup musik|penyanyi|musisi|vokalis|rapper|music group)[: ]+$");
    private static final Pattern DUET=Pattern.compile(" (?:and|dan|with|dengan|&|feat[.]?|ft[.]?) ");
    static String norm(String s){
        if(s==null)return "";
        return SPACE.matcher(Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replace('’','\'').replace('‘','\'')).replaceAll(" ").trim();
    }
    private static boolean subject(String text,String name,boolean title){
        if(name.isEmpty() || !text.startsWith(name))return false;
        String suffix=text.substring(name.length());
        if(suffix.isEmpty())return true;
        if(title && (suffix.startsWith(", ") || suffix.startsWith(" - ") || suffix.startsWith(" – ") ||
                suffix.startsWith(" — ") || suffix.startsWith(" (") && suffix.matches(" \\([0-9]+\\).*")))return true;
        if(!suffix.startsWith(" "))return false;
        String rest=suffix.substring(1);
        return EVENT.matcher(rest).find() || QUALIFIER.matcher(rest).find();
    }
    static boolean title(String file,String[] names){
        String text=DATE.matcher(norm(file).replaceFirst("[.](?:jpg|jpeg|png)$","")).replaceFirst("");
        text=text.replaceFirst("^(?:foto|photo of|konser|concert of) ","");
        for(String raw:names){
            String n=norm(raw);
            if(subject(text,n,true))return true;
            // e.g. a native name followed by its verified romanization.
            if(!n.isEmpty() && text.startsWith(n+"(")){
                int end=text.indexOf(')',n.length()+1);
                if(end>0)for(String other:names)
                    if(norm(other).equals(text.substring(n.length()+1,end)))return true;
            }
        }
        for(String part:DUET.split(text))for(String name:names)if(subject(part,norm(name),true))return true;
        return false;
    }
    static boolean category(String tags,String[] names){
        for(String item:tags.split("[|]")){
            String category=norm(item);
            for(String name:names)if(subject(category,norm(name),false))return true;
        }
        return false;
    }
    // A caption alone must not override a longer subject name in the categories.
    static boolean conflicting(String tags,String[] names){
        for(String item:tags.split("[|]")){
            String category=norm(item);
            for(String name:names){
                String n=norm(name);
                if(!n.isEmpty() && (category.endsWith(" "+n) || category.startsWith(n+" ")))return true;
            }
        }
        return false;
    }
    static boolean caption(String description,String[] names){
        String text=norm(description);
        for(String raw:names){
            String n=norm(raw);
            if(n.isEmpty())continue;
            if(subject(text,n,true))return true;
            int index=text.indexOf(n);
            if(index<=0 || index>140 || !ROLE.matcher(text.substring(0,index)).matches())continue;
            String rest=text.substring(index+n.length());
            if(rest.isEmpty() || rest.matches("^[.,:;].*") || subject(n+rest,n,true))return true;
        }
        return false;
    }
    // Only artist-name aliases for this exact MusicBrainz entity. Exclude search
    // hints, expired aliases, sort keys and uncredited legal names.
    static boolean alias(JSONObject row){
        return row!=null && !row.optBoolean("ended",false) && "Artist name".equalsIgnoreCase(row.optString("type"));
    }
    static String[] names(JSONObject row,String id){
        if(!ArtistMatch.validId(id) || !id.equalsIgnoreCase(row.optString("id")))return new String[0];
        Map<String,String> result=new LinkedHashMap<>();
        add(result,row.optString("name"));
        JSONArray aliases=row.optJSONArray("aliases");
        if(aliases!=null)for(int i=0;i<aliases.length() && result.size()<4;i++){
            JSONObject entry=aliases.optJSONObject(i);
            if(alias(entry))add(result,entry.optString("name"));
        }
        return result.values().toArray(new String[0]);
    }
    static void add(Map<String,String> out,String raw){
        String value=ArtistMatch.clean(raw);
        if(AmbientSource.valid(value))out.putIfAbsent(norm(value),value);
    }
    static String[] extend(String[] titles,String[] aliases){
        Map<String,String> result=new LinkedHashMap<>();
        for(String base:titles)result.put(norm(base),base);
        for(String a:aliases)if(result.size()<4)add(result,a);
        return result.values().toArray(new String[0]);
    }
}
