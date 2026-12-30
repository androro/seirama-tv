package app.seirama.tv;

import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import static app.seirama.tv.WidgetText.Song;

/** Optional last resort. Anonymous YouTube Music metadata and lyric text only.
 * The unofficial response format can change. Don't guess a track or invent timing. */
final class YouTubeLyrics {
    interface Post { String send(String method,String body)throws Exception; }
    private static JSONObject call(Post post,String method,JSONObject body,boolean timed)throws Exception{
        SimpleDateFormat day=new SimpleDateFormat("yyyyMMdd",Locale.US);
        day.setTimeZone(TimeZone.getTimeZone("UTC"));
        JSONObject client=new JSONObject().put("hl","en").put("gl","ID")
                .put("clientName",timed?"ANDROID_MUSIC":"WEB_REMIX")
                .put("clientVersion",timed?"7.21.50":"1."+day.format(new Date())+".01.00");
        body.put("context",new JSONObject().put("client",client));
        JSONObject response=new JSONObject(post.send(method,body.toString()));
        JSONObject error=response.optJSONObject("error");
        if(error!=null)throw new LyricApi.Status(error.optInt("code",500));
        return response;
    }
    private static JSONObject path(JSONObject root,String... keys){
        for(String key:keys){
            if(root==null)return null;
            root=root.optJSONObject(key);
        }
        return root;
    }
    private static JSONArray array(JSONObject root,String key){
        JSONArray values=root==null?null:root.optJSONArray(key);
        return values==null?new JSONArray():values;
    }
    private static String field(JSONObject root,String key){
        return root==null || root.isNull(key)?"":root.optString(key,"").trim();
    }
    private static String text(JSONObject item){
        StringBuilder s=new StringBuilder();
        JSONArray runs=array(item,"runs");
        for(int i=0;i<runs.length();i++){
            JSONObject run=runs.optJSONObject(i);
            if(run!=null && !run.isNull("text"))s.append(run.optString("text",""));
        }
        return s.length()==0?field(item,"simpleText"):s.toString().trim();
    }
    private static JSONObject column(JSONObject row,int i){
        return path(array(row,"flexColumns").optJSONObject(i),"musicResponsiveListItemFlexColumnRenderer","text");
    }
    private static int duration(String time){
        if(!time.matches("(?:\\d{1,2}:)?\\d{1,3}:\\d{2}"))return -1;
        int sec=0;
        for(String part:time.split(":"))sec=60*sec+Integer.parseInt(part);
        return sec;
    }
    private static final class Candidates {
        final Map<String,Long> scores=new LinkedHashMap<>();
        final Map<String,String> aliases=new HashMap<>();
        String reason=Labels.tr("No results");
        List<String> best(){
            List<String> ids=new ArrayList<>(scores.keySet());
            ids.sort(Comparator.comparingLong(scores::get));
            return ids.subList(0,Math.min(ids.size(),3));
        }
    }
    private static Candidates candidates(JSONObject search,String title,String artist,long seconds){
        LyricNames.Plan names=new LyricNames.Plan(title,artist);
        JSONArray tabs=array(path(search,"contents","tabbedSearchResultsRenderer"),"tabs");
        JSONArray sections=array(path(tabs.optJSONObject(0),"tabRenderer","content","sectionListRenderer"),"contents");
        Candidates found=new Candidates();
        for(int j=0;j<sections.length();j++){
            JSONArray rows=array(path(sections.optJSONObject(j),"musicShelfRenderer"),"contents");
            for(int i=0;i<rows.length() && i<30;i++){
                JSONObject row=path(rows.optJSONObject(i),"musicResponsiveListItemRenderer");
                String id=field(path(row,"playlistItemData"),"videoId");
                if(!id.matches("[A-Za-z0-9_-]{11}"))continue;
                String name=text(column(row,0));
                JSONArray runs=array(column(row,1),"runs");
                StringBuilder credited=new StringBuilder();
                int sec=-1;
                for(int k=0;k<runs.length();k++){
                    JSONObject run=runs.optJSONObject(k);
                    String value=field(run,"text");
                    int length=duration(value);
                    if(length>=0)sec=length;
                    String browse=field(path(run,"navigationEndpoint","browseEndpoint"),"browseId");
                    if(browse.startsWith("UC"))credited.append(value).append(' ');
                }
                if(credited.length()==0)credited.append(field(runs.optJSONObject(0),"text"));
                boolean translated=sec>0 && seconds>0 && names.titleMatches(name) && names.artistMatches(credited.toString());
                if(!translated && !LyricProvider.match(title,artist,name,credited.toString(),sec>0 && seconds>0)){
                    if(found.reason.equals(Labels.tr("No results")))found.reason=Labels.tr("Song mismatch");
                    continue;
                }
                long delta=sec>0 && seconds>0?Math.abs(seconds-sec):0;
                if(delta>5){found.reason=Labels.tr("Duration mismatch");continue;}
                if(sec<0 && seconds>0)delta=6;
                long score=delta*2+(LyricProvider.normal(title).equals(LyricProvider.normal(name))?0:1);
                found.scores.merge(id,score,Math::min);
                if(translated && delta<=3){
                    String alias=names.alternate(name);
                    if(!alias.isEmpty())found.aliases.put(id,alias);
                }
            }
        }
        return found;
    }
    private static String lyricsTab(JSONObject response){
        JSONArray tabs=array(path(response,"contents","singleColumnMusicWatchNextResultsRenderer",
                "tabbedRenderer","watchNextTabbedResultsRenderer"),"tabs");
        boolean disabled=false;
        for(int i=0;i<tabs.length();i++){
            JSONObject tab=path(tabs.optJSONObject(i),"tabRenderer");
            if(tab==null)continue;
            String id=field(path(tab,"endpoint","browseEndpoint"),"browseId");
            if(tab.optBoolean("unselectable",false)){
                disabled|=id.startsWith("MPLYt") || "Lyrics".equals(field(tab,"title"));
                continue;
            }
            if(id.matches("MPLYt[A-Za-z0-9_=.-]{1,240}"))return id;
        }
        return disabled?null:"";
    }
    static final class Result {
        final Song song;
        final String status,alias;
        Result(Song song,String status){this(song,status,"");}
        Result(Song song,String status,String alias){this.song=song;this.status=status;this.alias=alias;}
    }
    static Result lookup(String title,String artist,long seconds,Post post)throws Exception{
        if(title.trim().isEmpty() || artist.trim().isEmpty())return new Result(null,Labels.tr("Incomplete data"));
        JSONObject query=new JSONObject().put("query",title.trim()+" "+artist.trim())
                .put("params","EgWKAQIIAWoMEA4QChADEAQQCRAF");
        Candidates found=candidates(call(post,"search",query,false),title,artist,seconds);
        if(found.scores.isEmpty())return new Result(null,found.reason);
        boolean disabled=false;
        String alias="";
        Set<String> visited=new HashSet<>();
        for(String video:found.best()){
            if(alias.isEmpty())alias=found.aliases.getOrDefault(video,"");
            JSONObject next=new JSONObject().put("videoId",video).put("playlistId","RDAMVM"+video);
            String id=lyricsTab(call(post,"next",next,false));
            if(id==null){disabled=true;continue;}
            if(id.isEmpty() || !visited.add(id))continue;
            JSONObject browse=new JSONObject().put("browseId",id);
            Song song=parse(call(post,"browse",browse,true),seconds);
            if(song==null)song=parse(call(post,"browse",browse,false),seconds);
            if(song==null)continue;
            song.provider=LyricProvider.YOUTUBE;
            song.source=LyricProvider.NAMES[song.provider];
            song.id="ytm."+video;
            if(!song.credit.isEmpty())song.links.put(song.credit,"https://music.youtube.com/watch?v="+video);
            return new Result(song,Karaoke.LABEL[song.quality],alias);
        }
        return new Result(null,!visited.isEmpty()?Labels.tr("Empty lyrics"):disabled?Labels.tr("Lyrics tab disabled"):Labels.tr("No lyrics tab"),alias);
    }
    static Song parse(JSONObject response,long seconds){
        JSONObject data=path(response,"contents","elementRenderer","newElement","type",
                "componentType","model","timedLyricsModel","lyricsData");
        JSONArray lines=array(data,"timedLyricsData");
        String source=field(data,"sourceMessage");
        TreeMap<Long,Karaoke.Row> rows=new TreeMap<>();
        StringBuilder plain=new StringBuilder();
        boolean timed=true;
        for(int i=0;i<lines.length() && i<1500;i++){
            JSONObject line=lines.optJSONObject(i),cue=path(line,"cueRange");
            String value=field(line,"lyricLine");
            if(value.length()>2048 || plain.length()+value.length()>Karaoke.MAX)return null;
            plain.append(value).append('\n');
            long start=cue==null?-1:cue.optLong("startTimeMilliseconds",-1);
            long end=cue==null?-1:cue.optLong("endTimeMilliseconds",-1);
            if(start<0 || start>86400000 || seconds>0 && start>(seconds+4)*1000){
                if(!value.isEmpty())timed=false;
                continue;
            }
            Karaoke.Row row=new Karaoke.Row(start,end>start && end<=86400000?end:-1);
            row.add(value,-1,-1);
            if(!value.isEmpty() || !rows.containsKey(start))rows.put(start,row);
        }
        if(lines.length()==0){
            JSONArray sections=array(path(response,"contents","sectionListRenderer"),"contents");
            JSONObject shelf=path(sections.optJSONObject(0),"musicDescriptionShelfRenderer");
            plain.append(text(path(shelf,"description")));
            source=text(path(shelf,"footer"));
        }
        Song result=timed && !rows.isEmpty()?new Song(rows):new Song("",plain.toString());
        if(!LyricProvider.hasText(result))return null;
        result.credit=source.length()<=160?source:"";
        return result;
    }
}
