package app.seirama.tv;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** A display snapshot. Provider responses remain independent for the comparison view. */
class WeatherModel {
    static final long HOUR=3600000L, DAY=24*HOUR;
    static final class Air {
        final int index;
        final long at;
        final double fine,dust;
        Air(String json)throws Exception{
            JSONObject current=new JSONObject(json).getJSONObject("current");
            at=current.getLong("time")*1000L;
            double n=current.getDouble("us_aqi");
            if(!Double.isFinite(n) || n<0 || n>500 || at<=0)throw new IllegalArgumentException("AQI");
            index=(int)Math.round(n);
            fine=current.optDouble("pm2_5",Double.NaN);
            dust=current.optDouble("pm10",Double.NaN);
        }
        boolean fresh(long now){return at<=now+5*60000 && now-at<3*HOUR;}
        String category(){return category(false);}
        private String category(boolean compact){
            if(index<=50)return Labels.tr("Good");
            if(index<=100)return Labels.tr("Moderate");
            if(index<=150)return compact?Labels.tr("Poor"):Labels.tr("Unhealthy for sensitive groups");
            if(index<=200)return compact?Labels.tr("Unhealthy"):Labels.tr("launcher|Unhealthy");
            if(index<=300)return compact?Labels.tr("Very unhealthy"):Labels.tr("launcher|Very unhealthy");
            return Labels.tr("Hazardous");
        }
        String summary(){return Labels.tr("Air quality ")+index+" · "+category(true);}
        String particles(){
            return (fine>=0?"PM2.5 "+Math.round(fine):"")+(dust>=0?(fine>=0?" · ":"")+"PM10 "+Math.round(dust):"")
                    +(fine>=0 || dust>=0?" µg/m³":"");
        }
    }
    Air air;
    boolean bmkg;
    long slotAt;
    String description;
    double temp=Double.NaN,max=Double.NaN,min=Double.NaN,feels=Double.NaN,wind=Double.NaN;
    int humidity=-1,code=-1;
    boolean isDay=true;
    long sunrise,sunset,nextSunrise,nextSunset;
    final List<Long> hours=new ArrayList<>(),days=new ArrayList<>();
    final List<Double> hourTemp=new ArrayList<>(),dayMax=new ArrayList<>(),dayMin=new ArrayList<>();
    final List<Integer> hourCode=new ArrayList<>(),probability=new ArrayList<>(),dayCode=new ArrayList<>();
    final List<Boolean> hourDay=new ArrayList<>();
    String rainChance(int i){
        int p=i<0 || i>=probability.size()?-1:probability.get(i);
        return p<0 || p>100?"—":p+"%";
    }
    static Bmkg.Slot covering(List<Bmkg.Slot> slots,long at){
        for(int i=slots.size()-1;i>=0;i--){
            Bmkg.Slot s=slots.get(i);
            if(s.at<=at)return at-s.at<3*HOUR?s:null;
        }
        return null;
    }
    private static java.time.ZonedDateTime local(long at){
        return java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault());
    }
    private static long midnight(long at){
        return local(at).toLocalDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    private boolean daylight(long at){
        int second=local(at).toLocalTime().toSecondOfDay();
        return second>=(sunrise>0?local(sunrise).toLocalTime().toSecondOfDay():6*3600)
                && second<(sunset>0?local(sunset).toLocalTime().toSecondOfDay():18*3600);
    }
    // BMKG publishes three-hour periods. Keep individual rain probabilities from Open-Meteo.
    void combine(WeatherModel open,List<Bmkg.Slot> slots,boolean preferBmkg,Air air,long now){
        this.air=air;
        sunrise=open.sunrise; sunset=open.sunset;nextSunrise=open.nextSunrise;nextSunset=open.nextSunset;
        temp=open.temp;max=open.max;min=open.min;feels=open.feels;wind=open.wind;humidity=open.humidity;
        code=open.code;isDay=open.isDay;
        boolean use=!slots.isEmpty() && (preferBmkg || Double.isNaN(temp));
        Bmkg.Slot current=use?covering(slots,now):null;
        if(current!=null){
            bmkg=true;slotAt=current.at;temp=current.celsius;code=current.wmo;description=current.condition;
            isDay=daylight(now);
            if(current.humidity>=0)humidity=current.humidity;
            if(!Double.isNaN(current.wind))wind=current.wind;
        }
        long first=(now/HOUR+1)*HOUR;
        for(int i=0;i<15;i++){
            long at=first+i*HOUR;
            int j=open.hours.indexOf(at);
            Bmkg.Slot slot=use?covering(slots,at):null;
            if(slot==null && j<0)continue;
            hours.add(at);
            hourTemp.add(slot==null?open.hourTemp.get(j):(double)slot.celsius);
            hourCode.add(slot==null?open.hourCode.get(j):slot.wmo);
            hourDay.add(slot==null?open.hourDay.get(j):daylight(at));
            probability.add(j>=0 && j<open.probability.size()?open.probability.get(j):-1);
        }
        for(int offset=0;offset<=5;offset++){
            java.time.ZonedDateTime start=local(midnight(now)).plusDays(offset);
            long base=start.toInstant().toEpochMilli(),end=start.plusDays(1).toInstant().toEpochMilli();
            int j=-1;
            for(int n=0;n<open.days.size();n++)if(midnight(open.days.get(n))==base){j=n;break;}
            double lo=offset==0?min:j<0?Double.NaN:open.dayMin.get(j);
            double hi=offset==0?max:j<0?Double.NaN:open.dayMax.get(j);
            int condition=j<0?-1:open.dayCode.get(j);
            int low=100,high=-100,peak=-1,n=0;
            if(use)for(Bmkg.Slot s:slots)if(s.at>=base && s.at<end){
                low=Math.min(low,s.celsius);high=Math.max(high,s.celsius);peak=Math.max(peak,s.wmo);n++;
            }
            // Don't pass off the final few hours of a day as a full-day range.
            if(n>=8){lo=low;hi=high;condition=peak;}
            if(offset==0){min=lo;max=hi;continue;}
            if(Double.isNaN(lo) || Double.isNaN(hi))continue;
            days.add(j<0?base+12*HOUR:open.days.get(j));
            dayMin.add(lo);dayMax.add(hi);dayCode.add(condition);
        }
    }
}
