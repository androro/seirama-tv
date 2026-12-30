package app.seirama.tv;

public final class SaverClockTest {
    static int count;
    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        count++;
    }
    private static void expect(String expected,String actual){
        if(!expected.equals(actual))throw new AssertionError("Expected "+expected+" got "+actual);
        count++;
    }
    public static void main(String[] args){
        expect("16:41",SaverClock.time("16.41"));
        expect("5:38",SaverClock.time("5.38"));
        expect("6:07 p.m.",SaverClock.time("6.07 p.m."));
        expect("18:07",SaverClock.time("18:07"));
        expect("p.m.",SaverClock.time("p.m."));
        long minute=60000L, day=1440*minute;
        long rise=(5*60+38)*minute, set=(18*60+7)*minute, next=day+rise+minute;
        String dusk="Matahari terbenam dalam ", dawn="Matahari terbit dalam ";
        expect(dusk+"1 jam 26 menit",SaverClock.countdown((16*60+41)*minute+59000,rise,set,next));
        expect(dusk+"1 jam",SaverClock.countdown(set-60*minute,rise,set,next));
        expect(dusk+"12 menit",SaverClock.countdown(set-12*minute,rise,set,next));
        expect(dusk+"1 menit",SaverClock.countdown(set-1,rise,set,next));
        expect(dawn+"11 jam 32 menit",SaverClock.countdown(set,rise,set,next));
        expect(dawn+"11 jam 31 menit",SaverClock.countdown(set+minute,rise,set,next));
        expect(dawn+"5 jam 40 menit",SaverClock.countdown(day-1,rise,set,next));
        expect(dawn+"5 jam 39 menit",SaverClock.countdown(day,next,day+set,next));
        expect(dawn+"1 menit",SaverClock.countdown(next-1,next,day+set,next));
        expect(dusk+"12 jam 28 menit",SaverClock.countdown(next,next,day+set,next));
        expect(dawn+"5 jam 38 menit",SaverClock.countdown(0,rise,set,next));
        expect(dusk+"12 jam 29 menit",SaverClock.countdown(rise,rise,set,next));
        expect("",SaverClock.countdown(set,rise,set,0));
        expect("",SaverClock.countdown(set,rise,set,rise));
        expect("",SaverClock.countdown(set,rise,set,next+day));
        expect("",SaverClock.countdown(minute,0,0,0));
        for(int mode=0;mode<3;mode++){
            expect(String.valueOf(mode!=2),String.valueOf(SaverClock.showForecast(mode,false)));
            expect(String.valueOf(mode==1),String.valueOf(SaverClock.showForecast(mode,true)));
        }
        long interval=SaverClock.interval(1,false);
        check(interval==5*minute && SaverClock.interval(2,false)==10*minute,"rotation interval");
        check(SaverClock.interval(1,true)==8000 && SaverClock.interval(0,true)==0,"preview");
        check(SaverClock.layout(day,0)==0 && SaverClock.visibility(day,0)==1,"disabled");
        check(SaverClock.layout(interval-1,interval)==0 && SaverClock.layout(interval,interval)==1,"right");
        check(SaverClock.layout(2*interval,interval)==2 && SaverClock.layout(3*interval,interval)==0,"loop");
        check(SaverClock.visibility(0,interval)==1 && SaverClock.visibility(interval,interval)==0
                && SaverClock.visibility(interval+701,interval)==1,"fade");
        check(SaverClock.shade(day,0)==0 && SaverClock.shade(5*minute-1,1)==0,"no shade");
        check(SaverClock.shade(5*minute+3000,1)==64 && SaverClock.shade(15*minute+3000,1)==128
                && SaverClock.shade(30*minute+3000,1)==179,"normal");
        check(SaverClock.shade(5*minute+3000,2)==26 && SaverClock.shade(15*minute+3000,2)==64
                && SaverClock.shade(30*minute+3000,2)==102,"light");
        check(SaverClock.sky(rise,rise,set)==1 && SaverClock.sky(rise-60*minute,rise,set)==0,"dawn");
        check(SaverClock.sky((rise+set)/2,rise,set)==3 && SaverClock.sky(set,rise,set)>4,"day to sunset");
        check(SaverClock.sky(set+60*minute,rise,set)==0 && SaverClock.sky(day,0,0)==0,"night");
        java.util.List<Long> hours=java.util.Arrays.asList(1L,2L,37*minute,181*minute+3);
        java.util.List<Integer> wet=java.util.Arrays.asList(61,61,80,95);
        check(SaverClock.rainAt(2,3,hours,wet)==37*minute,"future rain only");
        check(SaverClock.rainAt(2,61,hours,wet)==0 && SaverClock.rainAt(2,-1,hours,wet)==0,"already wet or unknown");
        check(SaverClock.rainAt(2,3,hours,java.util.Arrays.asList(3,3,71,95))==0,"snow and distant rain");
        check(SaverClock.rainAt(2,3,hours,java.util.Arrays.asList(3))==0,"incomplete");
        // US Naval Observatory primary phases, December 2026, UTC.
        String[] phases={"09T00:52","17T05:42","24T01:28","30T18:59"};
        for(int i=0;i<4;i++){
            double turn=SaverClock.phase(java.time.Instant.parse("2026-12-"+phases[i]+":00Z").toEpochMilli());
            double diff=Math.abs(turn-i*.25);
            check(Math.min(diff,1-diff)<.01,"phase "+i+" got "+turn);
        }
        System.out.println("SaverClock: "+count+" checks passed");
    }
}
