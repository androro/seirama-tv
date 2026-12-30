package app.seirama.tv;

import java.io.IOException;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Map a track to an album, then read only its square motion artwork. No track preview URLs. */
final class AppleArtwork {
    static final String SEARCH="https://itunes.apple.com/search?";
    static final String ALBUM="https://music.apple.com/us/album/";
    private static final Pattern VIDEO=Pattern.compile("\"video\"\\s*:\\s*\"(https://mvod\\.itunes\\.apple\\.com/[^\"\\\\]{1,1024})\"");
    static String search(String title,String artist)throws IOException{
        return SEARCH+"term="+URLEncoder.encode(title+" "+artist,"UTF-8")+"&entity=song&country=us&limit=12";
    }
    static String redirect(String from,String to){
        if(!from.startsWith(ALBUM) || to==null || !to.startsWith(ALBUM))return null;
        String id=from.substring(ALBUM.length());
        if(!id.matches("[0-9]{1,16}") || !to.endsWith("/"+id) || to.contains(".."))return null;
        return to.substring(ALBUM.length()).matches("[A-Za-z0-9._%~-]+/[0-9]{1,16}")?to:null;
    }
    private static String fold(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]","");
    }
    static List<String> albums(String result,String title,String artist,long seconds)throws JSONException{
        JSONArray entries=new JSONObject(result).getJSONArray("results");
        Map<String,Long> scores=new LinkedHashMap<>();
        String track=fold(title),by=fold(artist);
        if(track.isEmpty() || by.isEmpty())return Collections.emptyList();
        for(int i=0;i<entries.length() && i<12;i++){
            JSONObject item=entries.optJSONObject(i);
            if(item==null || !"song".equals(item.optString("kind")))continue;
            String id=item.optString("collectionId","");
            if(!id.matches("[0-9]{1,16}"))continue;
            String name=fold(item.optString("trackName","")),performer=fold(item.optString("artistName",""));
            long duration=item.optLong("trackTimeMillis",0);
            long delta=seconds>0?Math.abs(duration-1000*seconds):0;
            if(!name.equals(track) || delta>5000)continue;
            if(!performer.equals(by)){
                boolean collaborator=false;
                for(String part:item.optString("artistName","").split("(?i)\\s+(?:&|feat\\.?|with)\\s+|,"))
                    if(fold(part).equals(by)){collaborator=true;break;}
                if(seconds<=0 || !collaborator)continue;
                delta+=6000;
            }
            scores.put(id,Math.min(delta,scores.getOrDefault(id,Long.MAX_VALUE)));
        }
        List<String> ids=new ArrayList<>(scores.keySet());
        ids.sort(Comparator.comparingLong(scores::get));
        return ids.subList(0,Math.min(2,ids.size()));
    }
    static String playlist(String html){
        int start=html.indexOf("\"motionDetailSquare\"");
        if(start<0)return null;
        int end=Math.min(html.length(),start+4096);
        int tall=html.indexOf("\"motionDetailTall\"",start);
        if(tall>0)end=Math.min(end,tall);
        Matcher m=VIDEO.matcher(html).region(start,end);
        if(!m.find())return null;
        String url=m.group(1);
        return ArtSource.trusted(url) && url.matches(".*/[A-Za-z0-9]+_default\\.m3u8")?url:null;
    }
    static String assetPrefix(String base){
        if(!ArtSource.trusted(base) || !base.matches(".*/[A-Za-z0-9]+_default\\.m3u8"))return null;
        return base.substring(base.lastIndexOf('/')+1,base.length()-"_default.m3u8".length())+"_Anull_video_";
    }
}
