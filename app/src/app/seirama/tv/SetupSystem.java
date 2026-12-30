package app.seirama.tv;

import android.app.*;
import android.content.*;
import android.media.tv.*;
import android.os.Build;
import android.provider.Settings;
import java.util.*;
import java.util.regex.Pattern;

final class SetupSystem {
    static boolean stick(Activity a){
        boolean input=false;
        try{
            TvInputManager tv=a.getSystemService(TvInputManager.class);
            if(tv!=null)for(TvInputInfo info:tv.getTvInputList()){
                if(info.getType()==TvInputInfo.TYPE_HDMI || info.getType()==TvInputInfo.TYPE_TUNER && info.getServiceInfo()!=null && (info.getServiceInfo().applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0)input=true;
            }
        }catch(RuntimeException ignored){}
        return SetupFlow.stick(Build.MODEL,input);
    }
    static boolean low(Activity a){
        ActivityManager am=a.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        return SetupFlow.conserve(am.isLowRamDevice(),info.totalMem);
    }
    static boolean home(Activity a){
        Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ComponentName cn=i.resolveActivity(a.getPackageManager());
        return cn!=null && a.getPackageName().equals(cn.getPackageName());
    }
    static boolean dream(Activity a){
        try{
            String value=Settings.Secure.getString(a.getContentResolver(),"screensaver_components");
            return value!=null && value.startsWith(a.getPackageName()+"/");
        }catch(RuntimeException e){return false;}
    }
    static void open(SetupActivity a,String action){
        try{a.startActivity(new Intent(action));}catch(RuntimeException e){a.say(Ui.tr("This menu is unavailable on your TV."));}
    }
    static void watch(SetupActivity a){
        if(WatchNext.allowed(a)){a.editor(NeoSettings.APPS,"watch");return;}
        ThemeDialogs.builder(a).setTitle(Ui.tr("Continue Watching"))
            .setMessage(Ui.tr("Allow access to shows shared by apps with Android TV? The TV may ask you to approve local debugging."))
            .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Request access"),(d,i)->{
                a.lookup(Ui.tr("Checking access to shared shows…"),()->{
                    HomeMode.grantWatchNow(a.getApplicationContext());
                    return ()->{
                        if(!WatchNext.allowed(a))a.requestPermissions(new String[]{WatchNext.PERMISSION},32);
                        else a.render();
                    };
                });
            }).show();
    }
    static void saver(SetupActivity a){
        Intent settings=new Intent(Settings.ACTION_DREAM_SETTINGS);
        if(settings.resolveActivity(a.getPackageManager())!=null){open(a,Settings.ACTION_DREAM_SETTINGS);return;}
        if(!Config.SCREENSAVER){a.say(Ui.tr("Screensaver disabled in this build."));return;}
        boolean restore=dream(a);
        SharedPreferences prefs=Prefs.store();
        if(restore && !prefs.contains("setupPreviousDream")){
            a.say(Ui.tr("Change it in Android TV screensaver settings."));return;
        }
        String prompt=restore?Ui.tr("Restore previous screensaver?"):Ui.tr("Use Seirama TV as your screensaver?");
        ThemeDialogs.builder(a).setTitle(prompt)
            .setMessage(Ui.tr("This TV needs local ADB. Debugging gives broad access to the device. This action only changes the screensaver selection."))
            .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Continue"),(d,i)->a.lookup(Ui.tr("Waiting for TV approval…"),()->{
                try(Adb adb=Adb.connect(a.getApplicationContext(),45000,null)){
                    String current=adb.shell("settings get secure screensaver_components").trim();
                    if(restore!=current.startsWith(a.getPackageName()+"/"))throw new IllegalStateException();
                    if(!restore && !prefs.edit().putString("setupPreviousDream",current).commit())throw new IllegalStateException();
                    String target=restore?prefs.getString("setupPreviousDream",""):HomeMode.DREAM;
                    if("null".equals(target)||target.isEmpty())adb.shell("settings delete secure screensaver_components");
                    else if(Pattern.matches("[A-Za-z0-9_.]+/[A-Za-z0-9_.]+",target))
                        adb.shell("settings put secure screensaver_components "+target);
                    else throw new IllegalArgumentException();
                    String after=adb.shell("settings get secure screensaver_components").trim();
                    if(!after.equals(target.isEmpty()?"null":target))throw new IllegalStateException();
                    if(restore)prefs.edit().remove("setupPreviousDream").apply();
                    return ()->{a.say(Ui.tr("Screensaver selection saved."));a.render();};
                }
            })).show();
    }
}
