package app.seirama.tv;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Stable step IDs. A finished choice and a deferred step are deliberately different. */
final class SetupFlow {
    static final int WELCOME=0,DEVICE=1,STYLE=2,LOCATION=3,WEATHER=4,APPS=5,FEEDS=6,MUSIC=7,
        LYRICS=8,CAMERA=9,CARDS=10,SAVER=11,ACCESS=12,HOME=13,END=14,CENTER=15;
    static final String[] TITLE=Labels.options(new String[]{Labels.key("Welcome"),Labels.key("Device & performance"),Labels.key("Personalization"),Labels.key("Location"),Labels.key("Weather"),Labels.key("Apps"),
        Labels.key("Explore"),Labels.key("Music"),Labels.key("Lyrics"),Labels.key("CCTV cameras"),Labels.key("Manage widgets"),"Screensaver",Labels.key("App permissions"),Labels.key("Home screen"),Labels.key("All set"),Labels.key("Setup center")});
    static final int FULL=0,QUICK=1,REMAINING=2;
    int page,mode,done,skipped;
    boolean noMusic;
    static boolean step(int i){return i>WELCOME && i<END;}
    boolean complete(int i){return step(i) && (done&(1<<i))!=0;}
    boolean deferred(int i){return step(i) && (skipped&(1<<i))!=0;}
    void mark(int i,boolean ok){
        if(!step(i))return;
        done=ok?done|(1<<i):done&~(1<<i);
        skipped=ok?skipped&~(1<<i):skipped|(1<<i);
    }
    boolean applies(int i){return step(i) && !(i==LYRICS && noMusic);}
    boolean included(int i){
        if(i==WELCOME || i==END)return true;
        if(!applies(i))return false;
        if(mode==QUICK)return i==DEVICE || i==STYLE || i==LOCATION || i==APPS || i==HOME;
        return mode!=REMAINING || !complete(i) || i==page;
    }
    int next(int dir){
        for(int i=page+dir;i>=WELCOME && i<=END;i+=dir)if(included(i))return i;
        return dir<0?WELCOME:END;
    }
    String progress(){
        int n=0,total=0;
        for(int i=DEVICE;i<END;i++)if(applies(i)){total++;if(complete(i))n++;}
        return n+Labels.tr(" of ")+total+Labels.tr(" steps");
    }
    static boolean stick(String model,boolean input){
        String name=model.toLowerCase(Locale.ROOT);
        return name.contains("stick") || name.contains("chromecast") || name.contains("tv box") || !input;
    }
    static boolean conserve(boolean lowRam,long bytes){return lowRam || (bytes>0 && bytes<1536L*1024*1024);}
    static boolean available(String key,boolean stick){
        return !stick || !("live".equals(key) || "inputs".equals(key));
    }
    static List<String> buttons(List<String> source,boolean stick){
        List<String> out=new ArrayList<>(source);
        if(stick)out.removeIf(key->!available(key,true));
        else{if(!out.contains("live"))out.add(0,"live");if(!out.contains("inputs"))out.add(1,"inputs");}
        return out;
    }
}
