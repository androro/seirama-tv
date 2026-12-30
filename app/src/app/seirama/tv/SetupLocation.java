package app.seirama.tv;

import android.content.SharedPreferences;
import java.util.List;

final class SetupLocation {
    private static final String HISTORY="locationRecent";
    static boolean indonesia(){
        String code=Prefs.store().getString("locationCountry","");
        if(!LocalWeather.village().isEmpty())return true;
        return "ID".equalsIgnoreCase(code.isEmpty()?Place.region():code);
    }
    static LocationChoice current(){
        SharedPreferences p=Prefs.store();
        if(!p.contains("city"))return null;
        String code=LocalWeather.village();
        try{
            return new LocationChoice(new String[]{"",Prefs.city(),Prefs.latitude(),Prefs.longitude(),
                code.isEmpty()?p.getString("locationCountry",""):"ID",
                p.getString("locationProvince",LocalWeather.province()),p.getString("locationZone",""),
                p.getString("locationCounty",""),p.getString("locationDistrict","")},code);
        }catch(IllegalArgumentException unavailable){return null;}
    }
    static String label(){
        LocationChoice place=current();
        if(place!=null)return place.label();
        return Prefs.city().isEmpty()?Ui.tr("Choose location"):Prefs.city();
    }
    static List<LocationChoice> recent(){return LocationChoice.recent(Prefs.store().getString(HISTORY,""),current());}
    static void forget(){Prefs.store().edit().remove(HISTORY).apply();}
    static void save(LocationChoice place){
        SharedPreferences p=Prefs.store();
        String history=LocationChoice.remember(p.getString(HISTORY,""),current(),place);
        p.edit().putString("city",place.name).putString("latitude",place.lat).putString("longitude",place.lon)
            .putString("locationCountry",place.country).putString("locationProvince",place.province)
            .putString("locationZone",place.zone).putString("locationCounty",place.county)
            .putString("locationDistrict",place.district).putString(LocalWeather.VILLAGE,place.code)
            .putString("wxProvince",place.code.isEmpty()?"":place.province).putString(HISTORY,history).apply();
        Prefs.changed();
    }
}
