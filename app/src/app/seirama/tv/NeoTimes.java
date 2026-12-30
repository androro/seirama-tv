package app.seirama.tv;

import java.time.*;
import java.util.Locale;
import static java.lang.Math.*;

/** Local estimates for the selected city. No location permission, external clock or network lookup. */
final class NeoTimes {
    final ZoneId zone;
    final double latitude,longitude;
    static final String[] NAMES=Labels.options(new String[]{Labels.key("Fajr"),Labels.key("Dhuhr"),Labels.key("Asr"),Labels.key("Maghrib"),Labels.key("Isha")});
    static final long LOW=500L*1024*1024;
    static boolean low(long bytes){return bytes>=0 && bytes<LOW;}
    static boolean night(long millis){
        int hour=Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).getHour();
        return hour>=22 || hour<6;
    }
    final LocalDate date;
    final int[] times=new int[5];
    private final int tomorrow;
    private static double angle(double lat,double dec,double altitude){
        return 4*toDegrees(acos((sin(toRadians(altitude))-sin(lat)*sin(dec))/(cos(lat)*cos(dec))));
    }
    // Solar longitude and equation of time at local noon, east-positive longitude.
    private int[] schedule(LocalDate date){
        double offset=date.atTime(12,0).atZone(zone).getOffset().getTotalSeconds()/60d;
        double t=(date.toEpochDay()-10957-offset/1440)/36525;
        double lat=toRadians(latitude),lon=longitude;
        double l=toRadians((280.46646+t*(36000.76983+t*.0003032))%360);
        double m=toRadians(357.52911+t*(35999.05029-.0001537*t));
        double e=.016708634-t*(.000042037+.0000001267*t);
        double omega=toRadians(125.04-1934.136*t);
        double eps=toRadians(23.439291-.0130042*t+.00256*cos(omega));
        double lambda=l+toRadians((1.914602-.004817*t)*sin(m)+.019993*sin(2*m)
                +.000289*sin(3*m)-.00569-.00478*sin(omega));
        double dec=asin(sin(eps)*sin(lambda)),y=pow(tan(eps/2),2);
        double eq=4*toDegrees(y*sin(2*l)-2*e*sin(m)+4*e*y*sin(m)*cos(2*l)
                -.5*y*y*sin(4*l)-1.25*e*e*sin(2*m));
        double noon=720+offset-4*lon-eq;
        double asr=toDegrees(atan(1/(1+tan(abs(lat-dec)))));
        double[] estimates={noon-angle(lat,dec,-20)+2,noon+3,noon+angle(lat,dec,asr)+2,
                noon+angle(lat,dec,-1)+2,noon+angle(lat,dec,-18)+2};
        int[] minutes=new int[5];
        for(int i=0;i<5;i++){
            double value=ceil(estimates[i]);
            minutes[i]=value>=0 && value<1440?(int)value:-1;
        }
        return minutes;
    }
    NeoTimes(LocalDate date,double latitude,double longitude,ZoneId zone){
        this.latitude=latitude;this.longitude=longitude;this.zone=zone;
        this.date=date;
        System.arraycopy(schedule(date),0,times,0,5);
        tomorrow=schedule(date.plusDays(1))[0];
    }
    int next(int minute){
        for(int i=0;i<times.length;i++)if(times[i]>minute)return i;
        return 5;
    }
    static String clock(int m){return m<0?"—":String.format(Locale.ROOT,"%02d:%02d",m/60,m%60);}
    String nextName(int minute){int i=next(minute);return i==5?(tomorrow<0?Labels.tr("Unavailable"):Labels.tr("Fajr tomorrow")):NAMES[i];}
    int nextMinute(int minute){int i=next(minute);return i==5?(tomorrow<0?-1:1440+tomorrow):times[i];}
    String remaining(int minute){
        int left=nextMinute(minute)-minute;
        if(left<0)return "—";
        return (left>=60?left/60+Labels.tr(" h "):"")+left%60+Labels.tr(" min");
    }
}
