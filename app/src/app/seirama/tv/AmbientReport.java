package app.seirama.tv;

import android.content.Context;
import android.content.SharedPreferences;

/** Only the latest artist lookup. The dream can run outside the settings process. */
final class AmbientReport {
    @SuppressWarnings("deprecation")
    private static SharedPreferences last(){
        return Prefs.context().getSharedPreferences("lastAmbientPhoto",Context.MODE_MULTI_PROCESS);
    }
    static String artist(){return last().getString("artist","");}
    static void clear(){last().edit().clear().apply();}
    static void save(String artist,AmbientCommons.Lookup lookup,String result){
        SharedPreferences.Editor edit=last().edit().clear().putBoolean("localMatch",true).putLong("at",System.currentTimeMillis()).putString("artist",artist)
            .putString("result",result).putInt("cached",lookup.cached).putInt("count",lookup.candidates)
            .putString("evidence",lookup.evidence).putBoolean("alias",lookup.alias).putString("reason",lookup.reason);
        for(int i=1;i<lookup.states.length;i++)edit.putString("provider"+i,lookup.states[i]);
        edit.apply();
    }
    static String summary(long bytes,long limit){
        SharedPreferences p=last();
        long at=p.getLong("at",0);
        String size=Ui.tr("Ambient cache  ")+AmbientCache.Stats.mb(bytes)+" / "+(limit/AmbientCache.MB)+" MB";
        if(at==0 || !p.getBoolean("localMatch",false))return Ui.tr("No searches yet. Play music in Ambient with Artist photos or Mix.\n\n")+size;
        int count=p.getInt("count",-1);
        String evidence=Ui.savedStatus(p.getString("evidence",""));
        String reason=Ui.savedStatus(p.getString("reason","")),artist=p.getString("artist","");
        return (artist.isEmpty()?Ui.tr("Unknown artist"):artist)+" • "+
            new java.text.SimpleDateFormat("dd MMM HH:mm",Ui.locale()).format(new java.util.Date(at))+
            "\n"+Ui.savedStatus(p.getString("result",""))+(reason.isEmpty()?"":"\n"+reason)+
            (evidence.isEmpty()?"":"\n"+evidence)+
            "\n\nTheAudioDB   •   "+Ui.savedStatus(p.getString("provider2",Ui.tr("Not checked")))+
            "\nFanart.tv   •   "+Ui.savedStatus(p.getString("provider1",Ui.tr("Not checked")))+
            "\nWikimedia   •   "+Ui.savedStatus(p.getString("provider3",Ui.tr("Not checked")))+
            (p.getBoolean("alias",false)?Ui.tr("\nLocal spellings included"):"")+
            Ui.tr("\n\nCandidates ")+(count<0?Ui.tr("not checked"):String.valueOf(count))+
            Ui.tr("   •   Artist cache ")+p.getInt("cached",0)+Ui.tr(" photos\n")+size;
    }
}
