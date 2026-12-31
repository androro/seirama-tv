package app.seirama.tv;

/** Artist lookup is a separate local consent, never inherited from backups. */
final class AmbientPrefs {
    static final String BACKDROP="ambientBackdrop",CAPTION="ambientCaption";
    static int caption(){return Prefs.store().contains(CAPTION)?index(CAPTION,3):flag(CREDIT)?0:2;}
    static boolean anime(){return index(BACKDROP,2)==1;}
    static final String MODE="ambientMode",ARTIST="ambientArtist",PICTURE="ambientPicture",COLLECTION="ambientCollection",
        DEVICE="ambientDevice",TIME="ambientTime",WEATHER="ambientWeather",INTERVAL="ambientInterval",
        ROTATE="ambientRotate",PERSONAL="ambientPersonal",ZOOM="ambientZoom",BRIGHT="ambientBrightness",
        HOLD="ambientHoldArtist",WAIT="ambientArtistWait",DURATION="ambientArtistFade",
        PREFETCH="ambientPrefetch",NATIVE="ambientNative",SONG="ambientSong",
        TEMP="ambientTemperature",ONLINE="ambientCommons",FADE="ambientFade";
    static final String SOURCE="ambientArtistSource",AUDIO="ambientAudioDb",FAN="ambientFanart",WIKI="ambientWikiArtist",
        FALLBACK="ambientArtistFallback",CREDIT="ambientArtistCredit";
    static final String EMPTY_DAY="artistEmptyDay",CACHE_MB="ambientBrainzCache";
    static BrainzQueue queue(android.content.Context c){
        return new BrainzQueue(new java.io.File(c.getNoBackupFilesDir(),"artist-match"),flag(CACHE_MB),flag(EMPTY_DAY));
    }
    static final String DB_BACKUP="artistAudioCatalog";
    static boolean checkAlbum(){return Prefs.store().getBoolean(DB_BACKUP,false);}
    static final String STYLE="ambientArtistStyle",LOCAL="ambientLocalArtists";
    static final String SMART="ambientSmartCache",BUDGET="ambientCacheMb",EXPIRY="ambientCacheDays";
    static final String INFO_MODE="ambientInfoMode",SSID="ambientShowSsid";
    static int deviceMode(){
        int mode=Prefs.store().getInt(INFO_MODE,flag(DEVICE)?1:4);
        return mode>=0 && mode<AmbientBanner.MODES.length?mode:1;
    }
    static boolean ssid(){return Prefs.store().getBoolean(SSID,false);}
    static AmbientCache cache(){
        return new AmbientCache(flag(SMART),AmbientCache.SIZES[index(BUDGET,4)],AmbientCache.DAYS[index(EXPIRY,4)]);
    }
    static ArtistSources sources(){
        // Respect an old direct-ID-only choice until the user explicitly changes Wikimedia.
        boolean direct=Prefs.store().getInt("ambientArtistPolicy",
            Prefs.store().getInt("ambientArtistVerification",0)==1?2:0)==2;
        boolean wiki=!direct && Prefs.store().getBoolean(WIKI,flag(ONLINE));
        return new ArtistSources(index(SOURCE,4),Prefs.store().getBoolean(AUDIO,false),
            flag(FAN),wiki,flag(LOCAL),flag(NATIVE),flag(CACHE_MB),checkAlbum(),ArtistKey::read);
    }
    static void setPicture(int mode){Prefs.store().edit().putInt(PICTURE,mode).apply();Prefs.changed();}
    static boolean enabled(){return Prefs.store().getBoolean(MODE,false);}
    static boolean artists(){return Prefs.store().getBoolean(ARTIST,false);}
    static boolean flag(String key){return Prefs.store().getBoolean(key,!key.equals(ZOOM) && !key.equals(PERSONAL));}
    static void set(String key,boolean value){Prefs.store().edit().putBoolean(key,value).apply();Prefs.changed();}
    static int index(String key,int size){
        int def=key.equals(EXPIRY)?2:key.equals(BUDGET)||key.equals(INTERVAL)||key.equals(ROTATE)||key.equals(BRIGHT)||key.equals(WAIT)||key.equals(DURATION)?1:0;
        // Respect the previous fit preference until a style is selected.
        if(key.equals(STYLE) && !flag("ambientFitArtist"))def=ArtistBlend.FILL;
        int v=Prefs.store().getInt(key,def);
        return v>=0 && v<size?v:def;
    }
}
