// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

/** Stable theme and wallpaper preferences, independent of Gallery and Ambient. */
final class AnimeMode {
    static final String PALETTE="animePalette",SOURCE="animeSource",GROUP="animeGroup",FILES="animeUris",
            TIME="animeTime",PETALS="animePetals",SMART="animeSmart",CINEMA="animeCinema";
    static final int BUILTIN=0,ONLINE=1,CACHED=2,LOCAL=3,WALLHAVEN=4,SOURCES=5;
    // Older builds stored 1 for Pepper&Carrot and 4 for Wallhaven. Preserve that consent.
    static final String PROVIDERS="animeProviders";
    static final int PEPPER=1,WALL=2,BOTH=3;
    static int source(int stored){return stored==WALLHAVEN?ONLINE:stored;}
    static int selection(int stored,int saved){
        if(stored==WALLHAVEN)return WALL;
        if(saved>=PEPPER && saved<=BOTH)return saved;
        return stored==ONLINE?PEPPER:BOTH;
    }
    static int downloads(int stored,int saved){
        return source(stored)==ONLINE?selection(stored,saved):0;
    }
    static String attribution(String artist,boolean wall){
        return artist+(wall?" • Wallhaven":" • Pepper&Carrot");
    }
    static final int[] COLORS={0xFFFFADCF,0xFFAEADFF,0xFFFFAF82,0xFFACE2FF,0xFFAAE1B1};
    static final int BUNDLED=4,COUNT=8;
    static final String[] NAMES={"The rendezvous","Shichimi and Yuzu","Komona sunset","The temple of Ah",
            "Only Komona","Autumn Run","The after rain smell","The Healer landscape"};
    private static final int[] GROUPS={1,2,3,3,3,1,1,3};
    static int accent(int theme,int photo){
        return theme>0 && theme<=COLORS.length?COLORS[theme-1]:photo;
    }
    static int period(int hour){
        return hour<5 || hour>=19?3:hour<11?0:hour<16?1:2;
    }
    // Prefer the current period. When the collection has no match use its nearest neighbour.
    static int choose(int group,int period,boolean adapt,int previous,boolean[] available,int seed){
        int best=Integer.MAX_VALUE,count=0,chosen=-1;
        for(int i=0;i<COUNT;i++){
            if(!available[i] || group!=0 && GROUPS[i]!=group)continue;
            int delta=Math.abs(i%4-period);
            int score=(adapt?2*Math.min(delta,4-delta):0)+(i==previous?8:0);
            if(score>best)continue;
            if(score<best){count=0;best=score;}
            if(Math.floorMod(seed,++count)==0)chosen=i;
        }
        return chosen;
    }
    static float crop(float sourceAspect,boolean smart){
        if(!smart)return .5f;
        // A portrait usually places the eyes near the upper third. Never crop past an edge.
        return sourceAspect<1f?.21f:sourceAspect<1.5f?.33f:.5f;
    }
    static String artKey(boolean ambient,String key){
        return ambient?"saver"+Character.toUpperCase(key.charAt(0))+key.substring(1):key;
    }
    static String key(String k){return k.startsWith("gallery")?"anime"+k.substring(7):k;}
}
