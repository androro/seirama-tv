package app.seirama.tv;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.*;
import static app.seirama.tv.LyricProvider.*;
import static app.seirama.tv.WidgetText.Song;

/** Public timed-text APIs, plus the user's private Spicy Lyrics gateway. */
final class LyricApi {
    interface Request { String get(String url) throws Exception; }
    static final class Status extends IOException{
        final int code;
        final boolean toRed,keyRequired;
        Status(int code){this(code,null);}
        Status(int code,String location){this(code,location,false);}
        Status(int code,String location,boolean keyRequired){
            this.keyRequired=keyRequired;
            this.code=code;
            toRed=code>=300 && code<400 && location!=null && location.startsWith("https://lrc.red/");
        }
        String label(){
            if(keyRequired)return Labels.tr("API key required");
            if(code==404 || code==204)return Labels.tr("Not found");
            if(code==401 || code==403)return Labels.tr("Access denied");
            if(code==429)return Labels.tr("launcher|Rate limited");
            return Labels.tr("Error ")+code;
        }
    }
    private static final String UNISON_URL="https://unison.betterlyrics.org";
    static Song alternatives(String title,String artist,long seconds,boolean metadata,Request request)throws Exception{
        if(seconds<=0 || title.isEmpty() || artist.isEmpty())return null;
        LyricNames.Plan plan=new LyricNames.Plan(title,artist);
        int attempts=0;
        long started=System.nanoTime();
        Song best=null;
        double closest=Double.MAX_VALUE;
        for(String[] pair:plan.searches(metadata)){
            if(++attempts>3 || System.nanoTime()-started>3500000000L)break;
            String url="https://lrclib.net/api/search?track_name="+URLEncoder.encode(pair[0],"UTF-8")
                    +"&artist_name="+URLEncoder.encode(pair[1],"UTF-8");
            JSONArray list=new JSONArray(request.get(url));
            for(int i=0;i<list.length() && i<50;i++){
                JSONObject item=list.optJSONObject(i);
                if(item==null || item.optBoolean("instrumental") || !(item.optDouble("duration",0)>0))continue;
                double diff=delta(item,seconds);
                String name=field(item,"trackName");
                if(diff>3 || version(name) || !plan.titleMatches(name) || !plan.artistMatches(field(item,"artistName")))continue;
                Song song=new Song(field(item,"syncedLyrics"),field(item,"plainLyrics"));
                if(!hasText(song) || !song.times.isEmpty() && song.times.get(song.times.size()-1)>(seconds+4)*1000)continue;
                if(best!=null && (song.quality<best.quality || song.quality==best.quality && diff>=closest))continue;
                song.id="lrclib."+item.optString("id","alt."+attempts+"."+i);
                closest=diff;best=song;
            }
            if(best!=null && !best.times.isEmpty())break;
        }
        return best;
    }
    static Song syncedAlias(YouTubeLyrics.Result info,String artist,long seconds,Request request)throws Exception{
        if(info.alias.isEmpty() || seconds<=0 || info.song!=null && !info.song.times.isEmpty())return null;
        Song result=alternatives(info.alias,artist,seconds,true,request);
        return result==null || result.times.isEmpty()?null:result;
    }
    static List<Song> query(int id,String title,String artist,long seconds,String gateway,Request request)throws Exception{
        String t=URLEncoder.encode(title,"UTF-8"),a=URLEncoder.encode(artist,"UTF-8");
        String duration=seconds>0?"&duration="+seconds:"";
        String query=t+"&artist="+a+duration;
        List<Song> result=new ArrayList<>();
        switch(id){
            case UNISON:{
                JSONObject json=new JSONObject(request.get(UNISON_URL+"/lyrics?song="+query));
                JSONObject data=json.optJSONObject("data");
                if(!json.optBoolean("success") || data==null)break;
                String text=field(data,"lyrics"), format=field(data,"format");
                Song s="ttml".equals(format)?new Song(Karaoke.xml(text)):
                        "plain".equals(format)?new Song("",text):new Song(text,"");
                String video=field(data,"videoId");
                if(!video.matches("[a-zA-Z0-9_-]{1,64}"))break;
                s.credit="Lyrics from Unison";
                s.links.put(s.credit,UNISON_URL+"/song/"+video);
                JSONObject user=data.optJSONObject("submitter");
                if(user!=null){
                    String name=field(user,"displayName").trim(),key=field(user,"keyId");
                    if(!name.isEmpty() && !key.isEmpty()){
                        s.credit+=" · "+name;
                        s.links.put(name,UNISON_URL+"/curator/"+URLEncoder.encode(key,"UTF-8"));
                    }
                }
                result.add(s);break;
            }
            case BINI:{
                JSONArray hits=new JSONObject(request.get("https://lyrics-api.binimum.org/?track="+query)).optJSONArray("results");
                String chosen=null; double best=Double.MAX_VALUE;
                for(int i=0;hits!=null && i<hits.length() && i<32;i++){
                    JSONObject h=hits.optJSONObject(i);if(h==null)continue;
                    String url=field(h,"lyricsUrl");
                    if(!storage(url))continue;
                    double diff=delta(h,seconds);
                    if(diff>3)continue;
                    double score=diff+("word".equalsIgnoreCase(field(h,"timing_type"))?0:10);
                    if(score<best){chosen=url;best=score;}
                }
                if(chosen!=null)result.add(new Song(Karaoke.xml(request.get(chosen))));
                break;
            }
            case RED:{
                JSONArray hits=new JSONObject(request.get("https://lrc.red/search.json?q="+t+"+"+a)).optJSONArray("hits");
                String isrc=null;double best=4;
                for(int i=0;hits!=null && i<hits.length() && i<48;i++){
                    JSONObject h=hits.optJSONObject(i);if(h==null)continue;
                    if(!match(title,artist,field(h,"title"),field(h,"artist"),seconds>0 && h.optDouble("duration",0)>0))continue;
                    String code=field(h,"isrc").toUpperCase(Locale.ROOT);
                    double diff=delta(h,seconds);
                    if(code.matches("[A-Z0-9]{12}") && diff<=3 && diff<best){isrc=code;best=diff;}
                }
                if(isrc!=null){
                    Song s=new Song(Karaoke.xml(request.get("https://lrc.red/s/"+isrc+".ttml")));
                    s.credit="lrc.red";s.links.put(s.credit,"https://lrc.red/");
                    result.add(s);
                }
                break;
            }
            case SPICY:{
                String base=server(gateway);
                if(base.isEmpty())throw new IOException("Missing server");
                JSONObject page=new JSONObject(request.get(base+"/v1/tracks/search?title="+query)).getJSONObject("Body");
                JSONObject first=page.getJSONArray("results").optJSONObject(0);
                if(first==null || !"exact".equals(field(first,"tier")) || delta(first,seconds)>3)break;
                String track=field(first,"id");
                if(!track.matches("[A-Za-z0-9]{22}"))break;
                JSONObject body=new JSONObject(request.get(base+"/v1/lyrics/"+track)).getJSONObject("Body");
                result.add(spicy(body));break;
            }
            case LRCLIB:{
                JSONArray list=new JSONArray(request.get("https://lrclib.net/api/search?track_name="+t+"&artist_name="+a));
                LyricNames.Plan names=new LyricNames.Plan(title,artist);
                for(int j=0;j<list.length() && j<50;j++){
                    JSONObject item=list.optJSONObject(j);
                    if(item==null || item.optBoolean("instrumental") || delta(item,seconds)>3)continue;
                    boolean known=seconds>0 && item.optDouble("duration",0)>0;
                    String name=field(item,"trackName"),who=field(item,"artistName");
                    if(!match(title,artist,name,who,known) && !(known && names.titleMatches(name) && names.artistMatches(who)))continue;
                    Song s=new Song(field(item,"syncedLyrics"),field(item,"plainLyrics"));
                    s.id="lrclib."+item.optString("id",""+j);
                    if(hasText(s))result.add(s);
                }
                break;
            }
            case BETTER:case PORTATO:case LEGATO:{
                String path=id==PORTATO?"qq/":id==LEGATO?"kugou/":"";
                JSONObject json=new JSONObject(request.get("https://api.betterlyrics.org/"+path+"getLyrics?s="+t+"&a="+a
                        +(seconds>0?"&d="+seconds:"")));
                String value=field(json,id==BETTER?"ttml":"lyrics").trim();
                if(value.isEmpty())break;
                if(id==LEGATO)result.add(new Song(value,""));
                else result.add(new Song(id==PORTATO && !value.startsWith("<")?Karaoke.qrc(value):Karaoke.xml(value)));
                break;
            }
            default:throw new IllegalArgumentException();
        }
        result.removeIf(s->s.lines.isEmpty() || seconds>0 && !s.times.isEmpty()
                && s.times.get(s.times.size()-1)>(seconds+4)*1000);
        if(id==LRCLIB && result.size()>5){
            result.sort((first,second)->Integer.compare(second.quality,first.quality));
            result.subList(5,result.size()).clear();
        }
        for(Song s:result){
            s.provider=id;s.source=NAMES[id];
            if(s.id.isEmpty())s.id=id==BETTER?"better":id==PORTATO?"portato":"provider."+id;
        }
        return result;
    }
    private static long time(JSONObject o,String key){
        double n=o.optDouble(key,-1);
        return n>=0 && n<86400?Math.round(n*1000):-1;
    }
    private static Song spicy(JSONObject body)throws Exception{
        JSONArray content=body.getJSONArray("Content");
        TreeMap<Long,Karaoke.Row> lines=new TreeMap<>();
        StringBuilder plain=new StringBuilder();
        for(int i=0;i<content.length() && i<1500;i++){
            JSONObject line=content.optJSONObject(i);
            if(line==null || "Interlude".equals(field(line,"Type")))continue;
            JSONObject lead=line.optJSONObject("Lead");
            if(lead==null)lead=line;
            Karaoke.Row r=new Karaoke.Row(time(lead,"StartTime"),time(lead,"EndTime"));
            r.second=line.optBoolean("OppositeAligned",lead.optBoolean("OppositeAligned",false));
            JSONArray backing=line.optJSONArray("Background");
            if(backing!=null)for(int j=0;j<backing.length();j++){
                JSONObject voice=backing.optJSONObject(j);
                if(voice==null)continue;
                JSONArray syllables=voice.optJSONArray("Syllables");
                if(syllables==null || syllables.length()==0){r.backing(field(voice,"Text"));continue;}
                Karaoke.Row bg=new Karaoke.Row(time(voice,"StartTime"),time(voice,"EndTime"));
                for(int k=0;k<syllables.length() && k<512;k++){
                    JSONObject s=syllables.optJSONObject(k);
                    if(s==null)continue;
                    String text=field(s,"Text")+(s.optBoolean("IsPartOfWord")?"":" ");
                    if(bg.text.length()+text.length()>2048)break;
                    bg.add(text,time(s,"StartTime"),time(s,"EndTime"));
                }
                r.addVoice(bg);
            }
            JSONArray parts=lead.optJSONArray("Syllables");
            if(parts!=null){
                for(int j=0;j<parts.length();j++){
                    JSONObject part=parts.getJSONObject(j);
                    String text=field(part,"Text")+(part.optBoolean("IsPartOfWord")?"":" ");
                    r.add(text,time(part,"StartTime"),time(part,"EndTime"));
                }
                if(r.start<0 && !r.parts.isEmpty())r.start=r.parts.get(0).start;
            }else{
                String text=field(lead,"Text");if(text.isEmpty())text=field(lead,"Line");
                r.add(text,-1,-1);
            }
            if(r.text.length()==0)continue;
            if(r.start>=0)lines.put(r.start,r);else plain.append(r.text).append('\n');
        }
        Song song=lines.isEmpty()?new Song("",plain.toString()):new Song(lines);
        String source=field(body,"source");
        song.credit="Spicy Lyrics · "+(source.isEmpty()?Labels.tr("Unknown source"):source);
        if("spicy_lyrics".equals(source)){
            JSONObject authors=body.getJSONObject("UploadAttribution");
            song.credit="Spicy Lyrics";
            for(String role:new String[]{"Uploader","Maker"}){
                JSONObject user=authors.optJSONObject(role);
                if(user==null && "Maker".equals(role))continue;
                if(user==null)throw new IOException();
                String url=field(user,"url"),name=field(user,"username");
                if(!url.startsWith("https://") || name.isEmpty())throw new IOException();
                song.credit+=" · "+role+" "+name;
                song.links.put(role+" "+name,url);
            }
        }
        return song;
    }
    private static double delta(JSONObject item,long seconds){
        double duration=item.optDouble("duration",0);
        return duration>0 && seconds>0?Math.abs(duration-seconds):0;
    }
    private static String field(JSONObject o,String key){return o.isNull(key)?"":o.optString(key,"");}
}
