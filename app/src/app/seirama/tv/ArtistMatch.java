package app.seirama.tv;

import java.util.*;
import org.json.*;

/** A single track's photo policy. Never use case or the TV's country as identity evidence. */
final class ArtistMatch {
    static final String ID="7d35e85a-8f73-4481-9c2b-24e142ed2307", KR="e04d239e-9fa8-49b3-b9b7-9e439c3cb1d1";
    static final String LAND="landscape",UNKNOWN="unknown";
    static final String TULUS="704371d3-c46f-484c-bbcc-5bc9ddd22c8d";
    final String artist,title,album,key;
    final boolean manual,seventeen,namesake;
    final Set<String> hidden;
    Set<String> blocked=Collections.emptySet();
    volatile String selected;
    volatile boolean doubtful;
    static String clean(String s){
        if(s==null || s.length()>200 || s.matches("(?s).*\\p{Cntrl}.*"))return "";
        return s.trim().replaceAll("\\s+"," ");
    }
    static String norm(String s){
        return java.text.Normalizer.normalize(clean(s),java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
    // Streaming platforms and MusicBrainz often use different Unicode
    // punctuation for the same track. Preserve words, accents and version tags.
    static String titleKey(String s){
        return norm(s).replace('‐','-').replace('‑','-').replace('’','\'').replace('‘','\'');
    }
    static boolean validId(String id){return id!=null && id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");}
    static String scope(String name,String title,String album){
        try{return Long.toHexString(ArtistSources.id(norm(name)+"\n"+norm(title)+"\n"+norm(album)));}
        catch(Exception impossible){throw new IllegalStateException(impossible);}
    }
    ArtistMatch(String name,String song,String release,String override,Set<String> hidden){
        artist=clean(name);title=clean(song);album=clean(release);key=scope(artist,title,album);
        this.hidden=hidden;seventeen=norm(artist).equals("seventeen") || artist.equals("세븐틴");
        manual=LAND.equals(override) || validId(override);
        namesake=seventeen || norm(artist).equals("tulus");
        selected=manual?override:seed();
    }
    // Known namesakes need evidence. A missing or incomplete catalogue is never
    // enough to identify them from the first name search result.
    private String seed(){
        if(norm(artist).equals("tulus") && titleKey(album).equals("manusia"))return TULUS;
        if(!seventeen)return "";
        String a=norm(album),t=norm(title);
        boolean id=t.equals("untuk mencintaimu") || a.matches("bintang terpilih|sweet seventeen|lelaki hebat|dunia yang indah|5ang juara|pantang mundur");
        boolean kr=artist.equals("세븐틴") || a.matches(".*\\b(17 carat|seventeenth heaven|fml|face the sun|sector 17|attacca|an ode|heng:garae)\\b.*");
        if(id && kr)return UNKNOWN;
        return id?ID:kr?KR:"";
    }
    boolean stopped(){return selected.equals(LAND)||selected.equals(UNKNOWN);}
    String cacheKey(){
        if(selected.length()==36)return selected;
        return "song:"+key;
    }
    boolean accepts(AmbientSource.Photo photo){
        return (validId(selected) || !namesake && selected.isEmpty() && photo.source!=ArtistSources.FAN) && photo.rules==ArtistEvidence.RULES && !stopped() && !hidden.contains(Long.toString(photo.id)) && !blocked.contains(Long.toString(photo.id)) && cacheKey().equals(photo.identity);
    }
    static final class Candidate {
        final String id,label;
        Candidate(String id,String label){this.id=id;this.label=label;}
    }
    List<Candidate> defaults(){
        List<Candidate> result=new ArrayList<>();
        if(norm(artist).equals("tulus"))result.add(new Candidate(TULUS,"Tulus • Indonesia • Solo"));
        if(seventeen){
            result.add(new Candidate(ID,"Seventeen • Indonesia • Pop rock"));
            result.add(new Candidate(KR,"SEVENTEEN • "+Labels.tr("South Korea")+" • K-pop"));
        }
        return result;
    }
    static boolean matches(JSONObject a,String name){
        if(norm(a.optString("name")).equals(norm(name)))return true;
        JSONArray aliases=a.optJSONArray("aliases");
        if(aliases!=null)for(int i=0;i<aliases.length();i++){
            JSONObject row=aliases.optJSONObject(i);
            if(ArtistEvidence.alias(row) && norm(row.optString("name")).equals(norm(name)))return true;
        }
        return false;
    }
    List<Candidate> candidates(String raw)throws Exception{
        List<Candidate> result=defaults();
        Set<String> seen=new HashSet<>();
        for(Candidate c:result)seen.add(c.id);
        JSONArray rows=new JSONObject(raw).getJSONArray("artists");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String id=row.optString("id");
            if(!validId(id)||!matches(row,artist)||!seen.add(id))continue;
            String label=clean(row.optString("name"));
            for(String k:new String[]{"country","type","disambiguation"}){
                String detail=clean(row.optString(k));
                if(!detail.isEmpty())label+=" • "+detail;
            }
            result.add(new Candidate(id,label+" • "+id.substring(0,8)));
        }
        return result;
    }
}
