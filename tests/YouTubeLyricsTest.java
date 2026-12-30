package app.seirama.tv;

import java.util.*;
import org.json.JSONObject;
import static app.seirama.tv.LyricProvider.*;
import static app.seirama.tv.WidgetText.Song;

public final class YouTubeLyricsTest {
    private static int checks;
    private static void check(boolean ok,String test){
        if(!ok)throw new AssertionError(test);
        checks++;
    }
    private static final String SEARCH="{\"contents\":{\"tabbedSearchResultsRenderer\":{\"tabs\":[{\"tabRenderer\":{\"content\":{\"sectionListRenderer\":{\"contents\":[{\"musicShelfRenderer\":{\"contents\":[{\"musicResponsiveListItemRenderer\":{\"playlistItemData\":{\"videoId\":\"wrongName01\"},\"flexColumns\":[{\"musicResponsiveListItemFlexColumnRenderer\":{\"text\":{\"runs\":[{\"text\":\"Demo\"}]}}},{\"musicResponsiveListItemFlexColumnRenderer\":{\"text\":{\"runs\":[{\"text\":\"Lain\"},{\"text\":\" • \"},{\"text\":\"Album\"},{\"text\":\" • \"},{\"text\":\"3:00\"}]}}}]}},{\"musicResponsiveListItemRenderer\":{\"playlistItemData\":{\"videoId\":\"wrongTime01\"},\"flexColumns\":[{\"musicResponsiveListItemFlexColumnRenderer\":{\"text\":{\"runs\":[{\"text\":\"Demo\"}]}}},{\"musicResponsiveListItemFlexColumnRenderer\":{\"text\":{\"runs\":[{\"text\":\"Tester\"},{\"text\":\" • \"},{\"text\":\"Album\"},{\"text\":\" • \"},{\"text\":\"3:12\"}]}}}]}},{\"musicResponsiveListItemRenderer\":{\"playlistItemData\":{\"videoId\":\"goodtrack01\"},\"flexColumns\":[{\"musicResponsiveListItemFlexColumnRenderer\":{\"text\":{\"runs\":[{\"text\":\"Demo\"}]}}},{\"musicResponsiveListItemFlexColumnRenderer\":{\"text\":{\"runs\":[{\"text\":\"Tester\"},{\"text\":\" • \"},{\"text\":\"Album\"},{\"text\":\" • \"},{\"text\":\"3:00\"}]}}}]}}]}}]}}}}]}}}";
    private static final String TABS="{\"contents\":{\"singleColumnMusicWatchNextResultsRenderer\":{\"tabbedRenderer\":{\"watchNextTabbedResultsRenderer\":{\"tabs\":[{\"tabRenderer\":{\"endpoint\":{\"browseEndpoint\":{\"browseId\":\"MPTRt_primary\"}}}},{\"tabRenderer\":{\"endpoint\":{\"browseEndpoint\":{\"browseId\":\"MPLYt_test\"}}}}]}}}}}";
    private static final String SYNC="{\"contents\":{\"elementRenderer\":{\"newElement\":{\"type\":{\"componentType\":{\"model\":{\"timedLyricsModel\":{\"lyricsData\":{\"sourceMessage\":\"Source: Test\",\"timedLyricsData\":[{\"lyricLine\":\"Uji\",\"cueRange\":{\"startTimeMilliseconds\":\"1000\",\"endTimeMilliseconds\":\"3000\"}},{\"lyricLine\":\"Waktu\",\"cueRange\":{\"startTimeMilliseconds\":\"8000\",\"endTimeMilliseconds\":\"9000\"}}]}}}}}}}}}";
    private static final String TEXT="{\"contents\":{\"sectionListRenderer\":{\"contents\":[{\"musicDescriptionShelfRenderer\":{\"description\":{\"runs\":[{\"text\":\"Uji\\n\"},{\"text\":\"Waktu\"}]},\"footer\":{\"runs\":[{\"text\":\"Source: Test\"}]}}}]}}}";
    private static Song lookup(String...responses)throws Exception{
        Iterator<String> replies=Arrays.asList(responses).iterator();
        Iterator<String> methods=Arrays.asList("search","next","browse","browse").iterator();
        YouTubeLyrics.Result result=YouTubeLyrics.lookup("Demo","Tester",180,(method,body)->{
            JSONObject req=new JSONObject(body);
            check(method.equals(methods.next()),"order");
            check(!req.has("duration") && !req.has("account"),"no extra metadata");
            if(method.equals("search"))check(req.getString("query").equals("Demo Tester"),"artist and title");
            if(method.equals("next"))check(req.getString("videoId").equals("goodtrack01"),"reject bad matches");
            if(method.equals("browse"))check(req.getString("browseId").equals("MPLYt_test"),"lyrics tab only");
            return replies.next();
        });
        check(!replies.hasNext(),"requests");
        return result.song;
    }
    public static void main(String[] args)throws Exception{
        Song timed=lookup(SEARCH,TABS,SYNC);
        check(timed.provider==YOUTUBE && timed.source.equals("YouTube Music") && timed.quality==Karaoke.LINE,"source");
        check(timed.end(0)==3000 && timed.times.get(1)==8000 && timed.credit.equals("Source: Test"),"times");
        SaverCue.Frame f=new SaverCue.Frame();
        f.update(timed,6000,180000,false);
        check(f.dots==1 && f.dot(0)==1 && f.dot(1)==1 && f.dot(2)==0,"countdown");
        Song plain=lookup(SEARCH,TABS,"{}",TEXT);
        check(plain.times.isEmpty() && plain.lines.equals(Arrays.asList("Uji","Waktu")),"plain");
        check(lookup(SEARCH.replace("Tester","Lain"))==null,"artist");
        check(lookup(SEARCH,"{}")==null,"no tab");
        check(lookup(SEARCH,TABS,"{}","{}")==null,"empty");
        check(lookup(SEARCH,TABS,SYNC.replace("cueRange","unknown")).quality==Karaoke.PLAIN,"no time");
        check(fallback(0,true,0,Collections.emptyList(),LRCLIB),"empty sources");
        check(fallback(0,true,0,Arrays.asList(plain),BETTER),"plain only");
        check(!fallback(0,true,1,Arrays.asList(plain),LRCLIB),"wait for all");
        check(!fallback(0,true,0,Arrays.asList(plain,timed),UNISON),"timed available");
        check(!fallback(0,true,0,Collections.emptyList(),YOUTUBE),"only once");
        check(!fallback(0,false,0,Arrays.asList(plain),LOCAL),"opt out");
        check(!fallback(LOCAL,true,0,Arrays.asList(plain),LOCAL),"manual local");
        check(!hasText(new Song("[00:01]\n[00:03]","")),"only rests");
        plain.id="manual";plain.provider=LRCLIB;
        check(rank(timed,"manual",DEFAULT)>rank(plain,"manual",DEFAULT),"sync before text");
        String title="ヒロイン",both="ヒロイン - Heroine",artist="back number";
        String localized=SEARCH.replace("Demo",both).replace("Tester",artist).replace("3:00","4:30");
        String disabled=TABS.replace("\"tabRenderer\":{","\"tabRenderer\":{\"unselectable\":true,");
        List<String> calls=new ArrayList<>();
        YouTubeLyrics.Result off=YouTubeLyrics.lookup(title,artist,270,(method,body)->{
            calls.add(method);
            return method.equals("search")?localized:disabled;
        });
        check(calls.equals(Arrays.asList("search","next")) && off.song==null &&
                "Tab lirik nonaktif".equals(off.status),"disabled tab must not be opened");
        check(match("Heroine",artist,both,artist,true) && match(both,artist,title,artist,true),"aliases in either direction");
        check(!match(title,artist,both,artist,false),"missing duration");
        check(!match(title,artist,both,"imase",true),"same name, wrong artist");
        check(!match(title,artist,title+" - Live",artist,true),"live");
        check(!match(title,artist,title+" - Heroine (Instrumental)",artist,true),"instrumental");
        check(!match("Demo","A","Demo - Other","A",true),"same script suffix");
        check(match("光","A","光 — Light","A",true),"em dash");
        check("Durasi berbeda".equals(YouTubeLyrics.lookup(title,artist,290,(m,b)->localized).status),"duration mismatch");
        check("Lagu tak cocok".equals(YouTubeLyrics.lookup(title,"Other",270,(m,b)->localized).status),"identity mismatch");
        check("Hasil kosong".equals(YouTubeLyrics.lookup(title,artist,270,(m,b)->"{}").status),"no hits");
        check("Tanpa tab lirik".equals(YouTubeLyrics.lookup(title,artist,270,
                (m,b)->m.equals("search")?localized:"{}").status),"no tab details");
        check("Lirik kosong".equals(YouTubeLyrics.lookup(title,artist,270,
                (m,b)->m.equals("search")?localized:m.equals("next")?TABS:"{}").status),"empty lyrics details");
        Iterator<String> variants=Arrays.asList(localized.replace("Lain",artist),disabled,TABS,SYNC).iterator();
        YouTubeLyrics.Result alternative=YouTubeLyrics.lookup(title,artist,270,(m,b)->variants.next());
        check(!variants.hasNext() && alternative.song.id.equals("ytm.goodtrack01"),"matching alternative edition");
        check(off.alias.equals("Heroine ヒロイン"),"Latin-first bilingual metadata");
        check(bilingualTitle(title,title+" - Live").isEmpty(),"do not search a live suffix");
        String result=new JSONObject().put("id",123).put("duration",269).put("trackName",off.alias)
                .put("artistName","back number バックナンバー")
                .put("syncedLyrics","[00:01.00]Sample\n[00:02.50]Test").toString();
        Song retry=LyricApi.syncedAlias(off,artist,270,url->{
            check(url.equals("https://lrclib.net/api/search?track_name=Heroine+%E3%83%92%E3%83%AD%E3%82%A4%E3%83%B3&artist_name=back+number"),"metadata only");
            return "["+result+"]";
        });
        check(retry!=null && retry.quality==Karaoke.LINE && retry.provider==LRCLIB &&
                retry.id.equals("lrclib.123") && retry.times.size()==2,"language variant");
        check(rank(retry,"manual",DEFAULT)>rank(plain,"manual",DEFAULT),"timing above preferred text");
        check(LyricApi.syncedAlias(off,artist,270,url->"["+result.replace("269","370")+"]")==null,"reject incorrect duration");
        check(LyricApi.syncedAlias(off,artist,270,url->"["+result.replace("back number","other")+"]")==null,"reject incorrect artist");
        check(LyricApi.syncedAlias(off,artist,270,url->"["+result.replace("Heroine","Heroine live")+"]")==null,"reject wrong title");
        check(LyricApi.syncedAlias(off,artist,270,url->"["+result.replace("syncedLyrics","plainLyrics")+"]")==null,"ignore untimed");
        check(LyricApi.syncedAlias(new YouTubeLyrics.Result(timed,"Per baris",off.alias),artist,270,
                url->{throw new AssertionError("unexpected retry");})==null,"respect existing sync");
        check(LyricApi.syncedAlias(new YouTubeLyrics.Result(null,"empty"),artist,270,
                url->{throw new AssertionError("no alias");})==null,"no alias");
        check(new LyricApi.Status(401,null,true).label().equals("Perlu kunci API"),"explicit auth failure");
        org.json.JSONArray many=new org.json.JSONArray();
        for(int i=0;i<8;i++)many.put(new JSONObject().put("id",i).put("trackName",title)
                .put("artistName",artist).put("duration",270).put(i==7?"syncedLyrics":"plainLyrics",i==7?"[00:02]Test":"Test"));
        List<Song> batch=LyricApi.query(LRCLIB,title,artist,270,"",url->many.toString());
        check(batch.size()==5 && batch.get(0).id.equals("lrclib.7"),"timed hit past five plain releases");
        System.out.println("YouTube Music: "+checks+" checks passed");
    }
}
