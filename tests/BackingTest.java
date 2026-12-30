package app.seirama.tv;

import java.nio.file.*;
import java.util.*;
import static app.seirama.tv.WidgetText.Song;

public final class BackingTest {
    static int checks;
    private static void check(boolean test,String why){
        if(!test)throw new AssertionError(why);
        checks++;
    }
    private static String slice(Karaoke.Row r,int channel,int part){
        Karaoke.Row v=r.voices.get(channel);
        Karaoke.Part p=v.parts.get(part);
        return r.backing.substring(v.voiceOffset+p.from,v.voiceOffset+p.to);
    }
    public static void main(String[] args)throws Exception{
        String xml="<tt xmlns:ttm='http://www.w3.org/ns/ttml#metadata'><body><div>"
            +"<p begin='1s' end='2s' ttm:agent='one'><span begin='1s' end='1.4s'>A </span>"
            +"<span ttm:role='x-bg' begin='1.1s' end='2.7s'>\n"
            +"<span begin='1.1s' dur='250ms'>こ</span><span begin='1.35s' end='2.7s'>え</span>"
            +"<span ttm:role='x-translation'>excluded</span></span>"
            +"<span begin='1.5s' end='2s'>B</span></p>"
            +"<p begin='1s' ttm:agent='two'>C<span ttm:role='x-bg'>📣</span></p>"
            +"<p ttm:role='x-bg'><span begin='1.2s' end='1.45s'>Те</span>"
            +"<span begin='1.45s' end='1.9s'>ст</span></p>"
            +"<p begin='7s' end='8s'>D<span ttm:role='x-bg'>Static</span></p>"
            +"<p begin='10s' end='11s'>E<span ttm:role='x-bg'><span begin='10.2s' end='13s'>Z</span></span></p>"
            +"<p begin='12s'>F</p></div></body></tt>";
        Song s=new Song(Karaoke.xml(xml));
        Karaoke.Row first=s.rows.get(0);
        check(s.lines.equals(Arrays.asList("A B","D","E","F")),"lead preserved");
        check(first.parallel.equals("C") && first.parts.get(1).from==2,"duet and lead offsets");
        check(first.backing.equals("こえ  ·  📣  ·  Тест"),"multi-voice layout");
        check(first.voices.size()==2,"plain text has no synthetic times");
        check(slice(first,0,1).equals("え") && slice(first,1,0).equals("Те"),"utf16 and prefix offsets");
        Karaoke.Row a=first.voices.get(0),b=first.voices.get(1);
        check(a.active(1050)<0 && b.active(1150)<0,"before voices");
        check(a.active(1400)==1 && b.active(1400)==0 && first.active(1400)==0,"overlap");
        check(a.active(1500)==1 && b.active(1500)==1 && first.active(1500)==1,"boundary");
        check(a.active(1250)==0 && b.active(1250)==0,"backwards seek");
        check(a.until(0,Long.MAX_VALUE)==1350 && a.until(1,Long.MAX_VALUE)==2700,"duration");
        check(first.until(1,s.end(0))==2000 && s.end(0)==2700,"lead and backing have different ends");
        check(!first.finished(1999,s.end(0)) && first.finished(2000,s.end(0)),"lead keeps accent at final word");
        check(first.finished(2701,s.end(0)) && !first.finished(1750,s.end(0)),"hold and seek backwards");
        check(b.finished(1900,Long.MAX_VALUE) && !a.finished(1900,Long.MAX_VALUE),"independent backing completion");
        check(a.finished(2700,Long.MAX_VALUE) && a.finished(3000,Long.MAX_VALUE),"backing holds through fade");
        check(!s.rows.get(1).finished(9000,s.end(1)),"untimed remains untimed");
        Karaoke.Row tail=new Karaoke.Row(100,500);
        tail.add("X  ",100,500);tail.voiceOffset=3;
        check(tail.voiceEnd()==4,"exclude translation and separators from accent");
        check(SaverCue.exit(s,0,true)==2700 && SaverCue.exit(s,0,false)==7000,"countdown exit or next line");
        check(SaverCue.exit(s,2,true)==12000,"short gap holds colour");
        check(LyricFlow.pastAlpha(229,0)==255 && LyricFlow.pastAlpha(229,145)<255 &&
            LyricFlow.pastAlpha(229,145)>LyricFlow.pastAlpha(229,290),"smooth previous line fade");
        check(LyricFlow.pastAlpha(229,3000)==LyricFlow.pastAlpha(229,290),"no brightening after countdown");
        SaverCue.Frame frame=new SaverCue.Frame();
        frame.update(s,2400,18000,false);
        check(frame.current==0 && frame.untilNext==0,"no early countdown");
        frame.update(s,3100,18000,false);
        check(frame.current==-1 && frame.untilNext==3900,"countdown after backing");
        check(s.rows.get(1).voices.isEmpty() && s.rows.get(1).backing.equals("Static"),"fallback text");
        check(s.end(2)==12000,"next line takes precedence");
        Path dir=Files.createTempDirectory("bg-test"),file=dir.resolve("bg.lyr");
        try{
            long now=System.currentTimeMillis();
            LyricCache.save(file.toFile(),now,Collections.singletonList(s),Collections.emptyMap());
            Song cached=LyricCache.load(file.toFile(),now+1).songs.get(0);
            Karaoke.Row copy=cached.rows.get(0);
            check(copy.voices.size()==2 && slice(copy,1,1).equals("ст"),"cache offsets");
            check(copy.voices.get(0).parts.get(1).end==2700 && cached.end(0)==2700,"cached time");
            check(copy.voices.get(1).active(1400)==0,"cached overlap");
            check(copy.voices.get(1).voiceEnd()==b.voiceEnd() && copy.finished(2000,cached.end(0)),"cached accent bounds");
            byte[] bytes=Files.readAllBytes(file);
            Files.write(file,Arrays.copyOf(bytes,bytes.length/2));
            check(LyricCache.load(file.toFile(),now+1)==null,"incomplete cache");
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(dir);}
        System.out.println("BackingTest: "+checks+" checks passed");
    }
}
