package app.seirama.tv;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Locale;

/** Last local attempt per surface. Never store download URLs, errors from servers or video bytes here. */
final class ArtworkReport {
    private final int surface;
    private String track="",media="",status="";
    private int mode;
    ArtworkReport(int surface){this.surface=surface;}
    @SuppressWarnings("deprecation")
    private static SharedPreferences read(int surface){
        String key=surface==NeoPrefs.ART_HOME?"artLookupHome":surface==NeoPrefs.ART_SAVER?"artLookupSaver":"artLookupDetail";
        return Prefs.context().getSharedPreferences(key,Context.MODE_MULTI_PROCESS);
    }
    void start(String title,String artist,int choice){
        track=title+" · "+artist;
        mode=choice;
        media=status="";
    }
    void video(String origin,int width,long bytes){
        media=origin+" · "+width+" × "+width+" · "+String.format(Locale.US,"%.1f MB",bytes/1048576.0);
        update(Ui.tr("Found"),Ui.tr("Video ready. Waiting for player frames."));
    }
    void update(String label,String reason){
        if(track.isEmpty())return;
        status=label;
        read(surface).edit().putLong("at",System.currentTimeMillis()).putString("track",track)
                .putString("media",media).putString("state",label).putString("note",reason)
                .putInt("mode",mode).apply();
    }
    void finish(){
        if(status.equals(Ui.tr("Searching")) || status.equals(Ui.tr("Found")) || status.equals(Ui.tr("Retrying")) || status.equals(Ui.tr("Waiting")))
            update(Ui.tr("Stopped"),Ui.tr("Screen closed or track changed before animation started."));
        track=media=status="";
    }
    static String label(int surface){return Ui.savedStatus(read(surface).getString("state",Ui.tr("Not checked")));}
    static String summary(int surface){
        SharedPreferences p=read(surface);
        String screen=NeoPrefs.ART_SCREENS[surface];
        long at=p.getLong("at",0);
        if(at==0)return screen+Ui.tr("\nNo results yet. Play a song and open ")+screen+Ui.tr(" to check artwork.");
        int mode=p.getInt("mode",ArtSource.AUTO);
        String media=p.getString("media","");
        return p.getString("track","")+"\n"+screen+" · "+NeoPrefs.ART_MODES[mode]
                +"\n"+Ui.date(at)+" · "+Ui.time(at)+"\n\n"+Ui.savedStatus(p.getString("state",""))
                +"\n"+Ui.savedStatus(p.getString("note",""))+(media.isEmpty()?"":"\n"+media);
    }
}
