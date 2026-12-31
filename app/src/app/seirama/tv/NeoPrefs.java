package app.seirama.tv;

import java.util.HashSet;
import java.util.Set;

/** Preferences specific to the Neo launcher. Card IDs stay stable when their order changes. */
final class NeoPrefs {
    static final int MUSIC=0, CAMERA=1, WATCH=2, WEATHER=3, EXTRA=4;
    static final String[] NAMES=Labels.options(new String[]{Labels.key("Now Playing"),Labels.key("CCTV cameras"),Labels.key("Continue Watching"),Labels.key("Weather"),
            Labels.key("Network Monitor"),Labels.key("Calendar"),Labels.key("News"),Labels.key("TV Stick Monitor"),Labels.key("Prayer times")});
    static final String DUET="neoDuet", BACKING="neoBacking", GRADIENT="neoGradient", VINYL="neoVinyl",
            NIGHT="neoNightMode", LOW_SPACE="neoLowSpace", QUICK="neoQuickPanel";
    static final String ADAPT="neoAdaptive",FAST="neoFastHome",LAZY="neoLazyLoad",
            SMART="neoSmartCache",SMOOTH="neoSmoothPages",IDLE="neoIdleSaver";
    static final String TAP_SEEK="neoTapSeek";
    static final String BACKING_SYNC="neoBackingSync";
    static final String BIG_ART="neoBigArtwork";
    static final String[] ART_MODES=Labels.options(new String[]{Labels.key("Automatic"),Labels.key("Static"),Labels.key("Animation")});
    static final int ART_DETAIL=0,ART_SAVER=1,ART_HOME=2;
    static final String[] ART_SCREENS=Labels.options(new String[]{Labels.key("Now Playing"),"Screensaver",Labels.key("Home")});
    static final String APPLE_ART="motionAppleFallback",RETRY_ART="motionRetry";
    static boolean artOption(String key){return Prefs.store().getBoolean(key,Config.ART_AUTO);}
    static void toggleArtOption(String key){
        Prefs.store().edit().putBoolean(key,!artOption(key)).apply();
        Prefs.changed();
    }
    private static String artKey(int surface){
        return surface==ART_HOME?"motionArtworkHome":surface==ART_SAVER?"motionArtworkSaver":"motionArtworkDetail";
    }
    static int artMode(int surface){
        int value=Prefs.store().getInt(artKey(surface),Config.ART_AUTO?ArtSource.AUTO:ArtSource.STATIC);
        return value>=0 && value<ART_MODES.length?value:ArtSource.STATIC;
    }
    static void artMode(int surface,int value){
        Prefs.store().edit().putInt(artKey(surface),value).apply();
        Prefs.changed();
    }
    static int lyricDisplay(boolean saver){
        return (latin(saver)?1:0)+(translations(saver)?2:0);
    }
    static boolean latin(boolean saver){
        return saver?Prefs.store().getBoolean("neoSaverLatin",on(ROMANIZE)):on(ROMANIZE);
    }
    static void lyricDisplay(boolean saver,int mode){
        Prefs.store().edit().putBoolean("neoSaverLatin",saver?(mode&1)!=0:latin(true))
                .putBoolean(ROMANIZE,saver?latin(false):(mode&1)!=0)
                .putBoolean(translationKey(saver),(mode&2)!=0).apply();
        Prefs.changed();
    }
    static final int[] COLORS={0,0xFF4DF589,0xFFFFD633,0xFFA999FF,0xFFFF83B0,0xFF70DBFF};
    static final String[] ACCENTS=Labels.options(new String[]{Labels.key("Match app"),Labels.key("Green"),Labels.key("Yellow"),Labels.key("Purple"),Labels.key("Pink"),Labels.key("Blue")});
    static final String AUTO="neoAutoCamera", LYRICS="neoLyrics", ART="neoArt", MUSIC_SAVER="neoMusicSaver",
            SLIDES="neoSlides", LINKS="neoLinks", TEMP="neoTemp", ROMANIZE="neoLatinReading";
    static boolean on(String key) { return Prefs.store().getBoolean(key,!SLIDES.equals(key)); }
    static void toggle(String key) {
        android.content.SharedPreferences.Editor edit=Prefs.store().edit().putBoolean(key,!on(key));
        if(ROMANIZE.equals(key))edit.remove("neoSaverLatin");
        edit.apply();
        Prefs.changed();
    }
    // Automatic lookups disclose playback metadata. Consent is local to this TV, never imported.
    static boolean saverLyrics(){return Prefs.store().getBoolean("neoSaverLyrics",false);}
    private static String translationKey(boolean saver){return saver?"translateSaver":"translateDetail";}
    static boolean translations(boolean saver){
        return Prefs.store().getBoolean(translationKey(saver),Config.TRANSLATE_ID);
    }
    static void toggleTranslations(boolean saver){
        Prefs.store().edit().putBoolean(translationKey(saver),!translations(saver)).apply();
        Prefs.changed();
    }
    static String translationMode(String key){return Prefs.store().getString("translate."+key,"auto");}
    static void translationMode(String key,String mode){
        android.content.SharedPreferences.Editor edit=Prefs.store().edit();
        if("auto".equals(mode))edit.remove("translate."+key);
        else edit.putString("translate."+key,mode);
        edit.apply();
        Prefs.changed();
    }
    // Like automatic lookups, the decision to contact a new provider stays on this TV.
    static final String[] SOURCES=LyricProvider.NAMES;
    static String lyricOrder(){
        String value=Prefs.store().getString("neoProviderOrder",LyricProvider.DEFAULT);
        return LyricProvider.valid(value)?value:LyricProvider.DEFAULT;
    }
    static void moveProvider(int from,int to){
        Prefs.store().edit().putString("neoProviderOrder",LyricProvider.move(lyricOrder(),from,to)).apply();
        Prefs.changed();
    }
    static String contact(){return Prefs.store().getString("lyricContact","");}
    static String server(){return LyricProvider.server(Prefs.store().getString("lyricServer",""));}
    static boolean ready(int id){
        if(id==LyricProvider.RED)return LyricProvider.contact(contact());
        return id!=LyricProvider.SPICY || !server().isEmpty();
    }
    static boolean allowed(int id){
        if(id==LyricProvider.LOCAL)return true;
        boolean previous= (id==LyricProvider.YOUTUBE && Config.YOUTUBE_MUSIC_FALLBACK) ||
                ((id==2 || id==3) && Prefs.store().getBoolean("neoBetterConsent",false));
        return ready(id) && Prefs.store().getBoolean("allowLyrics"+id,previous);
    }
    static boolean onlineLyrics(){
        int source=source();
        if(source!=0)return source!=LyricProvider.LOCAL;
        for(int id=LyricProvider.BETTER;id<=LyricProvider.YOUTUBE;id++)if(allowed(id))return true;
        return false;
    }
    static String lyricStatus(boolean saver){
        return Recovery.lyricStatus(on(LYRICS),saver,saverLyrics(),on(MUSIC_SAVER),
                nowPlayingReady(),onlineLyrics());
    }
    static boolean nowPlayingReady(){
        return Prefs.nowPlaying() && MediaAccess.granted(Prefs.context());
    }
    static void toggleProvider(int id){
        if(!ready(id))return;
        boolean next=!allowed(id);
        android.content.SharedPreferences.Editor edit=Prefs.store().edit().putBoolean("allowLyrics"+id,next);
        if(!next && source()==id)edit.putInt("neoLyricSource",0);
        edit.apply();Prefs.changed();
    }
    static String providerState(int id){
        if(!ready(id))return id==LyricProvider.RED?Ui.tr("Email required"):Ui.tr("Server required");
        if(!allowed(id))return Ui.tr("Disabled");
        if(!on(LYRICS))return Ui.tr("Lyrics off");
        if(source()!=0 && source()!=id)return Ui.tr("Other manual source");
        android.content.SharedPreferences report=LyricReport.read();
        return Ui.savedStatus(report.contains("at")?report.getString("provider"+id,id==LyricProvider.YOUTUBE?Ui.tr("Fallback"):Ui.tr("Incomplete")):
                Prefs.store().getString("lyricStatus"+id,Ui.tr("Not tested")));
    }
    static int source(){
        int v=Prefs.store().getInt("neoLyricSource",0);
        return v>0 && v<LyricProvider.YOUTUBE && allowed(v)?v:0;
    }
    static void nextSource(){
        int v=source();
        do{v=(v+1)%LyricProvider.YOUTUBE;}while(v!=0 && !allowed(v));
        Prefs.store().edit().putInt("neoLyricSource",v).apply();
        Prefs.changed();
    }
    static boolean wordSync(){return on("neoWordSync");}
    static int lyricOffset(){return Math.max(-5000,Math.min(5000,Prefs.store().getInt("neoLyricOffset",0)));}
    static String offsetName(int ms){
        return ms==0?Ui.tr("0 sec"):String.format(Ui.locale(),Ui.tr("%+.2f sec"),ms/1000f);
    }
    static void toggleSaverLyrics(){
        Prefs.store().edit().putBoolean("neoSaverLyrics",!saverLyrics()).apply();
        Prefs.changed();
    }
    static final int[] SIZES={46,62,78};
    static final String[] SIZE_NAMES=Labels.options(new String[]{Labels.key("Medium"),Labels.key("Large"),Labels.key("Extra large")});
    static final int[] PAUSE_SECONDS={15,30,60,0};
    static final String[] PAUSE_NAMES=Labels.options(new String[]{Labels.key("15 sec"),Labels.key("30 sec"),Labels.key("1 min"),Labels.key("Never")});
    static final String SOLAR_COUNTDOWN="neoSolarCountdown";
    static final String SKY="neoSky", MOON="neoMoon", RAIN="neoRain", AMBIENT="neoAlbumAmbient";
    static final String IMMERSIVE="neoImmersive", MOTION="neoSleeveMotion", CROSSFADE="neoSongFade",
            RAIL="neoBoldRail", REMAINING="neoRemaining", INDICATORS="neoLyricHints", SWAP="neoMusicSwap";
    static int musicSwap(){return choice(SWAP,ROTATION_NAMES.length);}
    static final String DIM="neoSaverDim", ROTATION="neoSaverRotation";
    static final String[] DIM_NAMES=Labels.options(new String[]{Labels.key("Off"),"Normal",Labels.key("detail|Light")});
    static final String[] ROTATION_NAMES=Labels.options(new String[]{Labels.key("Off"),Labels.key("5 min"),Labels.key("10 min")});
    static int dim(){return choice(DIM,DIM_NAMES.length);}
    static int rotation(){return choice(ROTATION,ROTATION_NAMES.length);}
    static void cycleChoice(String key,int count){
        Prefs.store().edit().putInt(key,(choice(key,count)+1)%count).apply();
        Prefs.changed();
    }
    static final String[] FORECAST_NAMES=Labels.options(new String[]{Labels.key("Automatic"),Labels.key("Always show"),Labels.key("Always hide")});
    static int saverForecast(){
        int mode=Prefs.store().getInt("neoSaverForecast",SaverClock.AUTO);
        return mode>=0 && mode<FORECAST_NAMES.length?mode:SaverClock.AUTO;
    }
    static void cycleForecast(){
        Prefs.store().edit().putInt("neoSaverForecast",(saverForecast()+1)%FORECAST_NAMES.length).apply();
        Prefs.changed();
    }
    static NeoPerformance performance(){
        return NeoPerformance.from(Prefs.store().getInt(NeoPerformance.KEY,NeoPerformance.BALANCED.ordinal()));
    }
    static int saverSize(){return choice("neoSaverSize",SIZES.length);}
    static int pauseDelay(){return choice("neoPauseDelay",PAUSE_SECONDS.length);}
    private static int choice(String key,int count){
        int value=Prefs.store().getInt(key,1);
        return value>=0 && value<count?value:1;
    }
    static void cycleSaver(boolean size){
        String key=size?"neoSaverSize":"neoPauseDelay";
        int count=size?SIZES.length:PAUSE_SECONDS.length;
        cycleChoice(key,count);
    }
    static boolean visible(int id) { return on("neoCard"+id); }
    static int accent() {
        int n=Prefs.store().getInt("neoAccent",0);
        return n>=0 && n<COLORS.length ? n : 0;
    }
    static void nextAccent() {
        Prefs.store().edit().putInt("neoAccent",(accent()+1)%COLORS.length).apply();
        Prefs.changed();
    }
    static int[] order() {
        int[] result=new int[NAMES.length];
        int n=0;
        String saved=Prefs.store().getString("neoOrder","");
        boolean[] used=new boolean[result.length];
        for(int i=0;i<saved.length();i++){
            int id=saved.charAt(i)-'0';
            if(id>=0 && id<result.length && !used[id]){result[n++]=id;used[id]=true;}
        }
        for(int id=0;id<result.length;id++) if(!used[id])result[n++]=id;
        return result;
    }
    static void move(int from,int to){
        int[] order=order();
        if(from<0 || to<0 || from>=order.length || to>=order.length)return;
        int swap=order[from];order[from]=order[to];order[to]=swap;
        StringBuilder saved=new StringBuilder();
        for(int id:order)saved.append(id);
        Prefs.store().edit().putString("neoOrder",saved.toString()).apply();
        Prefs.changed();
    }
    static Set<String> excluded(){
        return new HashSet<>(Prefs.store().getStringSet("neoExploreOff",java.util.Collections.emptySet()));
    }
    static void toggleApp(String pkg){
        Set<String> off=excluded();
        if(!off.remove(pkg)) off.add(pkg);
        Prefs.store().edit().putStringSet("neoExploreOff",off).apply();
        Prefs.changed();
    }
}
