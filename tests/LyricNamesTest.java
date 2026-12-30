package app.seirama.tv;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;
import static app.seirama.tv.WidgetText.Song;
import static app.seirama.tv.LyricProvider.*;

public final class LyricNamesTest {
    static int count;
    private static void check(boolean ok,String msg){
        count++;
        if(!ok)throw new AssertionError(msg);
    }
    private static void find(String title,String artist,String other,String who)throws Exception{
        LyricNames.Plan names=new LyricNames.Plan(title,artist);
        check(names.titleMatches(other),"title "+title+" "+other+" "+names.titles);
        check(names.artistMatches(who),"artist "+artist+" "+who+" "+names.artists);
        check(!names.titleMatches(other+" (Live)"),"live variant "+title);
        check(!names.artistMatches("Other Artist"),"other artist");
        JSONObject row=new JSONObject().put("trackName",other).put("artistName",who)
                .put("duration",201).put("syncedLyrics","[00:01]Test\n[00:03]Sample");
        Song found=LyricApi.alternatives(title,artist,200,false,url->"["+row+"]");
        check(found!=null && found.quality==Karaoke.LINE,"alternate "+other);
        row.put("duration",214);
        check(LyricApi.alternatives(title,artist,200,false,url->"["+row+"]")==null,"different duration");
    }
    public static void main(String[] args)throws Exception{
        find("はなび","米津玄師","Hanabi","Kenshi Yonezu");
        find("花火","米津玄師","Hanabi (花火)","Kenshi Yonezu");
        find("花火 - Hanabi","米津玄師","Hanabi 花火","米津 玄師");
        find("ヒロイン","back number","Hiroin","back number");
        find("ヒロイン - Heroine","back number","Heroine","back number バックナンバー");
        find("Hanabi","Kenshi Yonezu","花火","米津玄師");
        find("밤편지","아이유","Bampyeonji","IU");
        find("봄날","방탄소년단","Bomnal","BTS");
        find("사랑해","블랙핑크","Saranghae","BLACKPINK");
        find("告白氣球","周杰倫","Gao Bai Qi Qiu","Jay Chou");
        find("晴天","周杰伦","Qíngtiān","周杰倫");
        find("告白气球","Jay Chou","告白氣球","Zhou Jie Lun");
        find("花火（Fireworks）","米津玄師","Fireworks","Kenshi Yonezu");
        check(LyricNames.bilingual("花火","花火（Fireworks）").equals("Fireworks 花火"),"English from metadata");
        check(!new LyricNames.Plan("花火","A").titleMatches("Fireworks"),"no invented translation");
        check(new LyricNames.Plan("Title","Singer").searches(false).isEmpty(),"no extra requests");
        check(!new LyricNames.Plan("ヒロイン","back number").artistMatches("Wrong バックナンバー"),"other artist with translated name");
        check(!new LyricNames.Plan("봄날","BTS").titleMatches("봄날 (Remix)"),"remix");
        check(!new LyricNames.Plan("花火","A").titleMatches("花火 (カラオケ)"),"karaoke version");
        int[] calls={0};
        LyricApi.alternatives("告白气球","Jay Chou",200,false,url->{calls[0]++;return "[]";});
        check(calls[0]>0 && calls[0]<=3,"limit");
        check(LyricApi.alternatives("花火","米津玄師",0,false,url->{throw new AssertionError("missing duration");})==null,"duration required");
        Song syllable=new Song(Karaoke.xml("<tt><p begin='1s' end='4s'><span begin='1s' end='2s'>te</span><span begin='2s' end='4s'>st</span></p></tt>"));
        syllable.id="s";syllable.provider=BETTER;
        Song line=new Song("[00:01]sample","");line.provider=LRCLIB;line.id="l";
        Song yt=new Song("[00:01]sample","");yt.provider=YOUTUBE;yt.id="yt";
        Song plain=new Song("","sample");plain.id="p";
        check(syllable.quality==Karaoke.SYLLABLE,"timing fixture");
        for(String choice:new String[]{"","s","l","yt","p"}){
            check(rank(syllable,choice,DEFAULT)>rank(line,choice,DEFAULT),"syllable first");
            check(rank(line,choice,DEFAULT)>rank(yt,choice,DEFAULT),"timed above YouTube");
            check(rank(yt,choice,DEFAULT)>rank(plain,choice,DEFAULT),"plain last");
        }
        System.out.println("Multiscript: "+count+" checks passed");
        cache(syllable,line,yt,plain);
    }
    private static void cache(Song syllable,Song line,Song yt,Song plain)throws Exception{
        File dir=Files.createTempDirectory("lyricTest").toFile();
        File file=new File(dir,"test.lyr");
        long now=System.currentTimeMillis();
        try{
            check(LyricCache.load(file,now)==null,"missing");
            syllable.links.put("Test","https://example.invalid");
            LyricCache.save(file,now,Arrays.asList(syllable,line,yt,plain),Collections.singletonMap(BETTER,"test"));
            LyricCache hit=LyricCache.load(file,now+1000);
            check(hit!=null && hit.songs.size()==4,"cache hit");
            Song s=hit.songs.get(0);
            check(s.links.equals(syllable.links) && s.id.equals("s") && s.provider==BETTER,"credits");
            check(s.rows.get(0).parts.size()==2 && s.end(0)==4000 && s.rows.get(0).parts.get(1).start==2000,"timings");
            check(s.quality==Karaoke.SYLLABLE && hit.songs.get(3).lines.equals(plain.lines),"plain and timed");
            check(hit.labels.get(BETTER).equals("test"),"cache status");
            check(LyricCache.load(file,now+7*86400000L)==null,"weekly expiry");
            LyricCache.save(file,now,Collections.singletonList(plain),Collections.emptyMap());
            check(LyricCache.load(file,now+3599999)!=null,"text cached");
            check(LyricCache.load(file,now+3600000)==null,"text expiry");
            Files.write(file.toPath(),new byte[]{1,2,3});
            check(LyricCache.load(file,now)==null,"invalid");
            for(int i=0;i<70;i++)LyricCache.save(new File(dir,i+".lyr"),now,Collections.singletonList(line),Collections.emptyMap());
            check(dir.list().length==64,"bounded entries");
            System.out.println("Total multiscript and cache: "+count+" checks passed");
        }finally{
            for(File temp:dir.listFiles())Files.deleteIfExists(temp.toPath());
            Files.deleteIfExists(dir.toPath());
        }
    }
}
