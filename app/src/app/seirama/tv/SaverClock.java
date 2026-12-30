package app.seirama.tv;

/** Minute precision matches the weather provider and the clock shown on screen. */
final class SaverClock {
    private SaverClock() {}

    static String time(String text) {
        for(int i=1;i<text.length()-1;i++){
            if(text.charAt(i)=='.' && Character.isDigit(text.charAt(i-1)) && Character.isDigit(text.charAt(i+1)))
                return text.substring(0,i)+":"+text.substring(i+1);
        }
        return text;
    }

    static final int AUTO=0, ALWAYS=1, HIDDEN=2;
    private static final long MINUTE=60_000L;
    static long interval(int mode,boolean preview){
        return mode==0?0:preview?8000:mode==2?10*MINUTE:5*MINUTE;
    }
    static int layout(long age,long interval){
        return interval>0?(int)(Math.max(0,age)/interval%3):0;
    }
    // Fade the foreground around the swap, leaving the sky visible.
    static float visibility(long age,long interval){
        if(interval<=0 || age<interval/2)return 1;
        long part=age%interval;
        float t=Math.min(1,Math.min(part,interval-part)/700f);
        return t*t*(3-2*t);
    }
    // Darken only our own canvas. Keep the same timer across changes of track and mode.
    static int shade(long age,int mode){
        if(mode==0 || age<5*MINUTE)return 0;
        boolean light=mode==2;
        int first=light?10:25, second=light?25:50, last=light?40:70;
        int step=age>=30*MINUTE?30:age>=15*MINUTE?15:5;
        int from=step==5?0:step==15?first:second, to=step==5?first:step==15?second:last;
        float ramp=Math.min(1,(age-step*MINUTE)/3000f);
        return Math.round(255*(from+(to-from)*ramp)/100);
    }

    // Approximate lunar elongation in turns from J2000. The principal longitude terms
    // correct for the non-uniform motion of both bodies, without a network lookup.
    static double phase(long now){
        double d=(now-946728000000L)/86400000.0;
        double mean=297.850192+12.19074912*d;
        double elongation=Math.toRadians(mean);
        double moon=Math.toRadians(134.963396+13.06499295*d);
        double sun=Math.toRadians(357.529109+0.98560028*d);
        double angle=mean+6.289*Math.sin(moon)+1.274*Math.sin(2*elongation-moon)
                +0.658*Math.sin(2*elongation)+0.214*Math.sin(2*moon)-2.101*Math.sin(sun);
        return angle/360-Math.floor(angle/360);
    }

    // Interpolate the five palettes against local solar events, including twilight.
    // The last stop is the same navy as the first one.
    static float sky(long now,long rise,long set){
        double span=set-rise;
        if(span<=0)return 0;
        double t=(now-rise)/span;
        double twilight=Math.min(.10,60*MINUTE/span);
        if(t<=-twilight || t>=1+twilight)return 0;
        if(t<0)return blend(0,(t+twilight)/twilight);
        if(t<.13)return blend(1,t/.13);
        if(t<.45)return blend(2,(t-.13)/.32);
        if(t<.72)return 3;
        if(t<.95)return blend(3,(t-.72)/.23);
        return blend(4,(t-.95)/(.05+twilight));
    }
    private static float blend(int start,double f){
        return (float)(start+f*f*(3-2*f));
    }

    // WMO rain codes. Skip old slots in a cached forecast and avoid announcing rain already under way.
    static boolean rain(int code){
        return code>=51 && code<=67 || code>=80 && code<=82 || code>=95 && code<=99;
    }
    static long rainAt(long now,int current,java.util.List<Long> hours,java.util.List<Integer> codes){
        if(current<0 || rain(current))return 0;
        for(int i=0;i<hours.size() && i<codes.size();i++){
            long at=hours.get(i);
            if(at>now && at-now<=180*MINUTE && rain(codes.get(i)))return at;
        }
        return 0;
    }
    static boolean showForecast(int mode,boolean mini){
        return mode==ALWAYS || (mode!=HIDDEN && !mini);
    }

    // The caller resolves today's cached pair, including yesterday's forecast after midnight.
    // Don't extrapolate tomorrow's sunrise when the provider hasn't supplied it.
    static String countdown(long now,long rise,long set,long nextRise) {
        if(rise<=0 || set<=rise)return "";
        boolean daylight=now>=rise && now<set;
        long event=daylight?set:now<rise?rise:nextRise;
        if(event<=now || event-now>86_400_000L)return "";
        long minutes=event/60000-now/60000;
        if(minutes<=0)return "";
        long h=minutes/60, m=minutes%60;
        return (daylight?Labels.tr("Sunset in "):Labels.tr("Sunrise in "))+(h>0?h+Labels.tr(" h"):"")
                +(h>0 && m>0?" ":"")+(m>0?m+Labels.tr(" min"):"");
    }
}
