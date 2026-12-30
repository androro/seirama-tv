package app.seirama.tv;

import android.content.Context;
import android.content.SharedPreferences;

/** One local lookup, never lyric text. Keep writes from the Android 11 dream out of settings.xml. */
final class LyricReport {
    private static SharedPreferences last;
    @SuppressWarnings("deprecation")
    static SharedPreferences reload(){
        return last=Prefs.context().getSharedPreferences("lastLyricLookup",Context.MODE_MULTI_PROCESS);
    }
    static SharedPreferences read(){return last==null?reload():last;}
    static void start(String title,String artist,boolean saver){
        reload().edit().clear().putLong("at",System.currentTimeMillis())
                .putString("track",title+" · "+artist).putBoolean("saver",saver)
                .putString("trackKey",LyricSources.key(title,artist))
                .putString("reason",Ui.tr("Finding lyrics…")).apply();
    }
    static void translation(String key,boolean saver,String status){
        SharedPreferences p=reload();
        if(key.equals(p.getString("trackKey","")) && saver==p.getBoolean("saver",false))
            p.edit().putString("translation",status).apply();
    }
    static void result(int id,String status){
        read().edit().putString("provider"+id,status).apply();
    }
    static void cached(){read().edit().putBoolean("cache",true).apply();}
    static void stage(String reason){
        read().edit().putString("reason",reason).apply();
    }
    static String summary(){
        SharedPreferences p=reload();
        long at=p.getLong("at",0);
        StringBuilder sb=new StringBuilder();
        if(at==0)sb.append(Ui.tr("No searches since the update."));
        else sb.append(p.getString("track","")).append("\n")
                .append(p.getBoolean("saver",false)?"Screensaver":Ui.tr("Now Playing"))
                .append("  ·  ").append(Ui.date(at)).append("  ").append(Ui.time(at))
                .append(p.getBoolean("cache",false)?Ui.tr("  ·  TV cache"):"")
                .append("\n").append(Ui.savedStatus(p.getString("reason","")));
        if(p.contains("translation"))sb.append(Ui.tr("\nTranslation · ")).append(Ui.savedStatus(p.getString("translation","")));
        String order=NeoPrefs.lyricOrder();
        sb.append("\n");
        for(int i=0;i<order.length();i++){
            int id=order.charAt(i)-'0';
            sb.append("\n").append(LyricProvider.NAMES[id]).append("  ·  ").append(NeoPrefs.providerState(id));
        }
        sb.append("\nYouTube Music  ·  ").append(NeoPrefs.providerState(LyricProvider.YOUTUBE));
        return sb.toString();
    }
}
