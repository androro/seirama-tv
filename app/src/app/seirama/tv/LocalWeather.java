package app.seirama.tv;

import android.content.SharedPreferences;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.json.JSONArray;

/** Independent refresh schedules. A failed forecast must not suppress a warning or vice versa. */
final class LocalWeather {
    static final String VILLAGE="wxVillage", INTERVAL="wxInterval", FORECAST="wxForecast",
            CAP="wxNowcast",SAVER="wxSaver",COLOR="wxColor",MOTION="wxMotion";
    static final String PRIMARY="wxBmkgFirst",AQI="wxAqi";
    static final long MINUTE=60000;
    private volatile WeatherModel.Air air;
    private volatile long airAt,airError;
    static final int[] MINUTES={15,30,60};
    static int interval(){
        int i=Prefs.store().getInt(INTERVAL,1);
        return i<0||i>=MINUTES.length?1:i;
    }
    static boolean enabled(String key){return Prefs.store().getBoolean(key,true);}
    static String village(){
        String value=Prefs.store().getString(VILLAGE,"");
        return Bmkg.valid(value)?value:"";
    }
    static String province(){return Prefs.store().getString("wxProvince","");}
    static boolean primary(){return !village().isEmpty() && enabled(FORECAST) && enabled(PRIMARY);}
    private static String location(){
        return Prefs.latitude()+","+Prefs.longitude()+"/"+village()+"/"+province();
    }
    private final SharedPreferences cache;
    private final Runnable notify;
    private volatile String current="";
    private volatile long forecastAt,capAt,forecastError,capError;
    private volatile boolean pending;
    private volatile List<Bmkg.Slot> slots=Collections.emptyList();
    private volatile List<Bmkg.Warning> alerts=Collections.emptyList();
    LocalWeather(SharedPreferences cache,Runnable notify){
        this.cache=cache;this.notify=notify;
        load(location());
    }
    private void load(String id){
        current=id;
        air=null;airAt=airError=0;
        forecastAt=capAt=forecastError=capError=0;
        slots=Collections.emptyList();
        alerts=Collections.emptyList();

        if(id.equals(cache.getString("airFor",""))){
            try{
                air=new WeatherModel.Air(cache.getString("airData",""));
                airAt=cache.getLong("airAt",0);
            }catch(Exception ignored){}
        }
        if(id.equals(cache.getString("wxFor",""))){
            try{
                slots=Bmkg.forecast(cache.getString("wxJson",""),village());
                forecastAt=cache.getLong("wxAt",0);
                String saved=cache.getString("wxPrior","");
                if(!saved.isEmpty() && slots.get(0).at>System.currentTimeMillis()){
                    JSONArray row=new JSONArray(saved);
                    long at=row.getLong(0);
                    if(at<slots.get(0).at && at+3*WeatherModel.HOUR>System.currentTimeMillis())
                        slots.add(0,new Bmkg.Slot(at,row.getInt(1),row.getInt(2),row.getString(3),row.optDouble(4,Double.NaN)));
                }
            }catch(Exception ignored){}
        }
        if(id.equals(cache.getString("capFor",""))){
            try{
                List<Bmkg.Warning> saved=new ArrayList<>();
                JSONArray list=new JSONArray(cache.getString("capList","[]"));
                for(int i=0;i<list.length();i++){
                    JSONArray row=list.getJSONArray(i);
                    saved.add(new Bmkg.Warning(row.getString(0),row.getLong(1),row.getLong(2)));
                }
                alerts=saved;
                capAt=cache.getLong("capAt",0);
            }catch(Exception ignored){}
        }
    }
    private static boolean due(long now,long success,long wait,long error){
        return (now<success || now-success>=wait) && (now<error || now-error>=2*MINUTE);
    }
    void refresh(ExecutorService io,long now){
        if(pending)return;
        String id=location();
        if(!id.equals(current))load(id);
        if(!Prefs.weather())return;
        boolean cap=!village().isEmpty() && !province().isEmpty() && enabled(CAP) && due(now,capAt,5*MINUTE,capError);
        boolean forecast=!village().isEmpty() && enabled(FORECAST) && due(now,forecastAt,180*MINUTE,forecastError);
        boolean quality=enabled(AQI) && due(now,airAt,60*MINUTE,airError);
        if(!cap && !forecast && !quality)return;
        pending=true;
        io.execute(()->{
            try{
                if(forecast && id.equals(location())){fetchForecast(id);notify.run();}
                if(cap && id.equals(location())){fetchWarnings(id);notify.run();}
                if(quality && id.equals(location()))fetchAir(id);
            }finally{pending=false;notify.run();}
        });
    }
    private void fetchAir(String id){
        try{
            String raw=HomeData.get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude="+Prefs.latitude()
                    +"&longitude="+Prefs.longitude()+"&current=us_aqi,pm2_5,pm10&timeformat=unixtime");
            WeatherModel.Air next=new WeatherModel.Air(raw);
            long now=System.currentTimeMillis();
            if(!next.fresh(now))throw new IllegalArgumentException(Ui.tr("Old AQI"));
            if(!id.equals(location()))return;
            air=next;airAt=now;airError=0;
            cache.edit().putString("airFor",id).putLong("airAt",now).putString("airData",raw).apply();
        }catch(Exception e){airError=System.currentTimeMillis();}
    }
    WeatherModel.Air quality(long now){
        WeatherModel.Air a=air;
        return a!=null && a.fresh(now) && current.equals(location()) && Prefs.weather() && enabled(AQI)?a:null;
    }
    String airStatus(){
        if(!enabled(AQI) || !Prefs.weather())return Ui.tr("Disabled");
        WeatherModel.Air a=quality(System.currentTimeMillis());
        return a!=null?"US AQI "+a.index+" · "+Ui.time(a.at):airError>0?Ui.tr("Update failed"):airAt==0?Ui.tr("Waiting for data"):Ui.tr("Outdated data");
    }
    String source(HomeData.Weather w,long openAt,long error){
        if(w.bmkg)return Ui.tr("BMKG · forecast ")+Ui.time(w.slotAt)+" · "+stamp(forecastAt,forecastError);
        if(Double.isNaN(w.temp))return Ui.tr("Waiting for data");
        return (enabled(PRIMARY) && enabled(FORECAST) && !village().isEmpty()?Ui.tr("Open-Meteo (fallback)"):"Open-Meteo")+" · "+stamp(openAt,error);
    }
    private void fetchForecast(String id){
        try{
            String raw=HomeData.get(Bmkg.url(village()));
            List<Bmkg.Slot> result=Bmkg.forecast(raw,village());
            long now=System.currentTimeMillis();
            if(result.get(result.size()-1).at+3*WeatherModel.HOUR<=now)throw new IllegalArgumentException(Ui.tr("expired"));
            if(!id.equals(location()))return;
            Bmkg.Slot previous=WeatherModel.covering(forecast(),now);
            String saved="";
            if(previous!=null && result.get(0).at>now){
                result.add(0,previous);
                JSONArray row=new JSONArray().put(previous.at).put(previous.celsius).put(previous.humidity).put(previous.condition);
                if(Double.isFinite(previous.wind))row.put(previous.wind);
                saved=row.toString();
            }
            slots=result;forecastAt=now;forecastError=0;
            cache.edit().putString("wxFor",id).putLong("wxAt",now).putString("wxJson",raw).putString("wxPrior",saved).apply();
        }catch(Exception e){forecastError=System.currentTimeMillis();}
    }
    private void fetchWarnings(String id){
        try{
            Set<String> links=Bmkg.links(HomeData.get(Bmkg.RSS),province());
            List<Bmkg.Warning> result=new ArrayList<>();
            for(String url:links)result.addAll(Bmkg.warnings(HomeData.get(url),village(),Double.parseDouble(Prefs.latitude()),Double.parseDouble(Prefs.longitude()),province()));
            if(!id.equals(location()))return;
            long now=System.currentTimeMillis();
            JSONArray entries=new JSONArray();
            for(Bmkg.Warning alert:result){
                if(alert.until>now)entries.put(new JSONArray().put(alert.event).put(alert.from).put(alert.until));
            }
            alerts=result;capAt=now;capError=0;
            cache.edit().putString("capFor",id).putLong("capAt",now).putString("capList",entries.toString()).apply();
        }catch(Exception e){capError=System.currentTimeMillis();}
    }
    List<Bmkg.Slot> forecast(){
        if(!Prefs.weather() || !enabled(FORECAST) || !current.equals(location()) || forecastAt==0
                || System.currentTimeMillis()<forecastAt || System.currentTimeMillis()-forecastAt>=6*60*MINUTE)return Collections.emptyList();
        return slots;
    }
    Bmkg.Warning warning(long now){
        if(alerts.isEmpty() || capAt==0 || capAt>now || now-capAt>15*MINUTE || !Prefs.weather() || !enabled(CAP) || !current.equals(location()))return null;
        for(Bmkg.Warning w:alerts)if(w.active(now))return w;
        return null;
    }
    String warningText(long now){
        Bmkg.Warning w=warning(now);
        return w==null?null:"BMKG · "+Prefs.city()+" · "+w.event+Ui.tr(" until ")+Ui.time(w.until)+(capError>0?Ui.tr(" · saved"):"");
    }
    static String stamp(long at,long error){
        String time=at==0?"":Ui.time(at);
        if(error>0)return at==0?Ui.tr("Update failed"):Ui.tr("Failed · last update ")+time;
        if(at==0)return Ui.tr("Waiting for data");
        return System.currentTimeMillis()-at>24*60*MINUTE?Ui.tr("Outdated data"):Ui.tr("Updated ")+time;
    }
    String status(boolean cap){
        if(!Prefs.weather() || !enabled(cap?CAP:FORECAST))return Ui.tr("Disabled");
        if(village().isEmpty())return Ui.tr("Select a village or urban ward");
        if(cap && province().isEmpty())return Ui.tr("Enter province");
        if(!current.equals(location()))return Ui.tr("Waiting for data");
        if(!cap)return forecastAt>0 && forecast().isEmpty()?Ui.tr("Outdated data"):stamp(forecastAt,forecastError);
        long now=System.currentTimeMillis();
        if(capError>0 || now<capAt || now-capAt>15*MINUTE)return capAt==0?stamp(0,capError):Ui.tr("Not verified · ")+Ui.time(capAt);
        return (warning(now)==null?Ui.tr("No alerts"):Ui.tr("Active alert"))+" · "+Ui.time(capAt);
    }
}
