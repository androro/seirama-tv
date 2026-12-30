package app.seirama.tv;

import java.util.*;
import static app.seirama.tv.WidgetText.Song;

public class KaraokeTest {
    private static int checks;
    static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        String ttml="<tt xmlns='http://www.w3.org/ns/ttml'><body><div>"
                +"<p begin='00:00:01.2' end='4s'><span begin='1.2s' end='1.5s'>Me</span>"
                +"<span begin='1.5s' end='2s'>ntari</span> <span begin='00:02.400' dur='900ms'>cerah</span></p>"
                +"<p begin='00:05.00' end='7.2s'>Tes baris</p></div></body></tt>";
        Song song=new Song(Karaoke.xml(ttml));
        check(song.quality==Karaoke.SYLLABLE,"syllables");
        check(song.lines.get(0).equals("Mentari cerah"),"spacing");
        check(song.index(1199)==-1 && song.index(1200)==0 && song.index(5000)==1,"line boundaries");
        Karaoke.Row row=song.rows.get(0);
        check(row.active(1199)==-1 && row.active(1200)==0 && row.active(1500)==1,"word boundaries");
        check(row.active(2400)==2 && row.active(1300)==0,"seek back");
        check(row.parts.get(2).from==8 && row.parts.get(2).to==13,"offset");
        check(row.until(1,4000)==2000 && row.until(2,4000)==3300,"gap and duration");
        check(SaverCue.line(song,4000,9999,false)==null && SaverCue.line(song,3999,9999,false)!=null,"instrumental gap");
        check(SaverCue.line(song,2400,9999,true)==null,"paused");
        check(song.rows.get(1).quality()==Karaoke.LINE,"plain timed paragraph");
        String q="<QrcInfos><LyricInfo><Lyric_1 LyricContent='[ti:Test]\n[1000,2300]Lampu (1000,560)biru(1830,600)\n[5400,2000]Tes(5400,0)'/></LyricInfo></QrcInfos>";
        Song qq=new Song(Karaoke.xml(q));
        check(qq.quality==Karaoke.WORD && qq.lines.size()==2,"portato");
        check(qq.lines.get(0).equals("Lampu biru") && qq.rows.get(0).parts.get(1).from==6,"word offset");
        check(qq.rows.get(1).until(0,Long.MAX_VALUE)==7400,"zero duration");
        Song lrc=new Song("[00:01.00][00:10.00]<00:01.00>Langit <00:02.50>biru<00:03.00>\n[00:14.00]","");
        check(lrc.quality==Karaoke.WORD && lrc.times.size()==3,"enhanced LRC");
        check(lrc.lines.get(1).equals("Langit biru") && lrc.end(1)==12000,"repeated line");
        check(lrc.rows.get(1).parts.get(1).start==11500,"repeat start");
        check(SaverCue.line(lrc,14000,20000,false)==null,"blank");
        check(new Song("","Satu\nDua").quality==0,"plain fallback");
        check(new Song("[00:03:40]Satu","").times.get(0)==3400,"legacy LRC");
        check(Karaoke.position(-1,5000)==-1 && Karaoke.position(400,-500)==0 && Karaoke.position(100,250)==350,"offset");
        check(new Song(Karaoke.xml("<tt><p><span begin='1s'>Tes</span></p></tt>")).index(1000)==0,"span only");
        try{Karaoke.xml("<!DOCTYPE tt><tt/>");throw new AssertionError("unsafe");}catch(java.io.IOException expected){checks++;}
        check(Karaoke.lrc("x".repeat(Karaoke.MAX+1)).isEmpty(),"size limit");
        System.out.println("Karaoke: "+checks+" checks passed");
    }
}
