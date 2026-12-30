package app.seirama.tv;

import java.time.*;
import java.nio.file.*;
import java.util.*;

public final class NeoPlusTest {
    static int checks;
    static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        checks++;
    }
    static long at(int h,int m){
        return LocalDate.of(2026,12,27).atTime(h,m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    public static void main(String[] args)throws Exception{
        check(NeoTimes.low(344L<<20) && !NeoTimes.low(-1) && !NeoTimes.low(500L<<20),"threshold");
        check(!NeoTimes.night(at(21,59)) && NeoTimes.night(at(22,0)),"night");
        check(NeoTimes.night(at(5,59)) && !NeoTimes.night(at(6,0)),"morning");
        LocalDate date=LocalDate.of(2026,12,27);
        NeoTimes t=new NeoTimes(date,0,0,ZoneOffset.UTC);
        NeoTimes shifted=new NeoTimes(date,0,0,ZoneOffset.ofHours(2));
        check(t.times[1]>=720 && t.times[1]<=730,"solar noon near the prime meridian");
        for(int i=0;i<5;i++)check(Math.abs(shifted.times[i]-t.times[i]-120)<=1,"zone offset "+i);
        check(new NeoTimes(date,85,0,ZoneOffset.UTC).times[3]==-1,"polar night");
        for(int d=0;d<731;d++){
            NeoTimes today=new NeoTimes(date.plusDays(d),0,0,ZoneOffset.UTC),tomorrow=new NeoTimes(date.plusDays(d+1),0,0,ZoneOffset.UTC);
            check(today.next(0)==0 && today.next(1439)==5 && today.nextMinute(1439)==1440+tomorrow.times[0],"rollover");
            for(int i=0;i<5;i++){
                int v=today.times[i];
                check(today.next(v-1)==i && today.next(v)==i+1 && today.remaining(v-1).equals("1 menit"),"next time");
            }
        }
        String xml="<tt xmlns:ttm='http://www.w3.org/ns/ttml#metadata'><body><div>"
            +"<p ttm:agent='v1' begin='1s'><span begin='1s'>Satu </span>"
            +"<span ttm:role='x-bg'><span begin='1.2s'>Tes latar</span></span><span begin='2s'>dua</span></p>"
            +"<p ttm:agent='v2' begin='3s'>Tiga</p><p begin='3.1s' ttm:role='x-bg'>Empat</p>"
            +"<p ttm:agent='v2' begin='4s'>Kanan</p><p ttm:agent='v1' begin='4s'>Kiri</p>"
            +"<p begin='5s'>Lima<span ttm:role='x-translation'>Jangan digabung</span></p></div></body></tt>";
        WidgetText.Song song=new WidgetText.Song(Karaoke.xml(xml));
        check(song.lines.equals(Arrays.asList("Satu dua","Tiga","Kiri","Lima")),"lead text");
        check(song.rows.get(0).backing.equals("Tes latar") && song.rows.get(0).parts.get(1).from==5,"karaoke offsets");
        check(song.rows.get(1).second && song.rows.get(1).backing.equals("Empat"),"second");
        check(!song.rows.get(2).second && song.rows.get(2).parallel.equals("Kanan"),"parallel");
        Path dir=Files.createTempDirectory("voice-test"),cache=dir.resolve("v.lyr");
        try{
            long now=System.currentTimeMillis();
            LyricCache.save(cache.toFile(),now,Collections.singletonList(song),Collections.emptyMap());
            WidgetText.Song copy=LyricCache.load(cache.toFile(),now+1).songs.get(0);
            check(copy.rows.get(1).second && copy.rows.get(2).parallel.equals("Kanan") &&
                    copy.rows.get(0).backing.equals("Tes latar"),"cache");
        }finally{Files.deleteIfExists(cache);Files.deleteIfExists(dir);}
        check(BackupRules.ok("neoOrder","234567801",Collections.emptyList(),6,9)
                && !BackupRules.ok("neoOrder","234567800",Collections.emptyList(),6,9),"9 cards");
        System.out.println("NeoPlus: "+checks+" checks passed");
    }
}
