package app.seirama.tv;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;
import java.util.concurrent.atomic.AtomicBoolean;

/** A user's explicit request. The Android Home role and the mode switch are independent. */
final class MediaAccess {
    private static final AtomicBoolean pending=new AtomicBoolean();
    static boolean granted(android.content.Context a){
        if(android.os.Build.VERSION.SDK_INT<27)return NowPlaying.allowed(a);
        try {
            return a.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(NowPlaying.component(a));
        }catch(RuntimeException e){return NowPlaying.allowed(a);}
    }
    static void returned(Activity a){
        if(!Prefs.store().getBoolean("setupNotificationRequest",false))return;
        Prefs.store().edit().remove("setupNotificationRequest").apply();
        if(granted(a))enable();
    }
    static String status(Activity a){
        if(pending.get())return Ui.tr("Awaiting approval");
        boolean allowed=granted(a);
        if(!Prefs.nowPlaying())return allowed?Ui.tr("Granted · off"):Ui.tr("Off");
        return allowed?Ui.tr("Enabled"):Ui.tr("Permission needed");
    }
    static void prompt(Activity a,Runnable refresh){
        if(pending.get()){say(a,Ui.tr("Wait for TV confirmation."));return;}
        boolean allowed=granted(a);
        boolean turnOff=Prefs.nowPlaying() && allowed;
        Intent permission=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        boolean system=permission.resolveActivity(a.getPackageManager())!=null;
        String info=Ui.tr("Android grants notification access. Seirama TV only uses media sessions to show songs and playback controls.");
        String local=Ui.tr("This TV uses local ADB. Approve debugging only if you trust Seirama TV. ADB gives broad access to the device.");
        android.app.AlertDialog.Builder dialog=ThemeDialogs.builder(a).setTitle(Ui.tr("Media access"))
            .setMessage(turnOff?Ui.tr("Stop reading media sessions and revoke notification access for Seirama TV?"):
                info+(allowed?"":system?Ui.tr(" Choose Seirama TV on the Android screen."):" "+local))
            .setNegativeButton(Ui.tr("Cancel"),null);
        if(turnOff && !system)dialog.setMessage(Ui.tr("Turn off the player and revoke permission? ")+local);
        if(!allowed && Prefs.nowPlaying())dialog.setNeutralButton(Ui.tr("Turn off"),(d,i)->{Prefs.setNowPlaying(false);refresh.run();});
        dialog.setPositiveButton(turnOff?Ui.tr("Turn off"):allowed?Ui.tr("Enable"):system?Ui.tr("Open permissions"):Ui.tr("Allow via ADB"),(d,i)->{
            if(!turnOff && allowed){enable();refresh.run();return;}
            if(turnOff)Prefs.setNowPlaying(false);
            if(system){
                if(!turnOff)Prefs.store().edit().putBoolean("setupNotificationRequest",true).apply();
                refresh.run();
                try{a.startActivity(permission);}catch(RuntimeException e){Prefs.store().edit().remove("setupNotificationRequest").apply();say(a,Ui.tr("Permission menu unavailable."));}
                return;
            }
            if(!pending.compareAndSet(false,true))return;
            refresh.run();
            new Thread(()->{
                boolean result=false;
                try{result=HomeMode.requestMediaFromTv(a.getApplicationContext(),!turnOff);}
                catch(Exception ignored){}
                boolean ok=result;
                if(ok && !turnOff)enable();
                pending.set(false);
                a.runOnUiThread(()->{
                    if(a.isDestroyed()||a.isFinishing())return;
                    say(a,ok?(turnOff?Ui.tr("Permission revoked"):Ui.tr("Media access enabled")):turnOff?
                        Ui.tr("Player off. Check Android notification access."):Ui.tr("Not granted. Check USB debugging and try again."));
                    refresh.run();
                });
            },"MediaConsent").start();
        });
        android.app.AlertDialog d=dialog.show();
        d.getButton(-2).requestFocus();
    }
    private static void enable(){
        Prefs.store().edit().putBoolean("neoCard"+NeoPrefs.MUSIC,true).putBoolean("setupNoMusic",false).apply();
        Prefs.setNowPlaying(true);
    }
    private static void say(Activity a,String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
}
