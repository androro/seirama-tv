package app.seirama.tv;

import java.util.Arrays;
import java.util.List;

public final class BackupRulesTest {
    private static int assertions;
    private static final List<String> LANGUAGES = Arrays.asList("en", "id");

    private static void check(boolean condition, String reason) {
        assertions++;
        if (!condition) throw new AssertionError(reason);
    }

    private static boolean ok(String key, Object value) {
        return BackupRules.ok(key, value, LANGUAGES, 6, 9);
    }

    public static void main(String[] args) {
        check(ok("neoOrder","25461307") && !ok("neoOrder","01234566") && !ok("neoOrder","01234567x"),"Neo card order");
        check(ok("neoAccent",5) && !ok("neoAccent",6) && !ok("neoAccent",-1),"Neo accent");
        check(ok("neoCard0",true) && ok("neoAutoCamera",false) && !ok("neoAccount","secret"),"Neo preferences");
        check(ok("theme", "dark") && !ok("theme", "banana") && !ok("theme", 3), "theme takes its three words");
        check(ok("clock", "12") && ok("clock", "24") && !ok("clock", 12), "clock is a word, not a number");
        check(!ok("language", "auto") && !ok("language", "hu") && ok("language","en") && ok("language","id") && !ok("language", "xx") && !ok("language", ""),
                "only shipped languages can be restored");
        check(ok("cards", 3) && ok("cards", 6) && !ok("cards", 2) && !ok("cards", 7) && !ok("cards", "4"), "cards stay in range");
        check(ok("sleepPlace", 0) && ok("sleepPlace", 8) && !ok("sleepPlace", 9) && !ok("sleepPlace", -1),
                "sleep place stays in range");
        check(ok("sounds", true) && !ok("sounds", "true") && !ok("sounds", 1), "booleans are booleans");
        check(ok("coin0", false) && ok("coin9", true) && !ok("coin10", true) && !ok("coin", true), "coins are coin0 to coin9");
        check(ok("shelf", "netflix,youtube") && ok("shelf", "") && !ok("shelf", "a b") && !ok("shelf", "a;rm"),
                "lists are plain words");
        check(!ok("shelf", new String(new char[2001]).replace((char) 0, 'a')), "a list is cut at 2000 characters");
        check(ok("topContent", "continue") && !ok("topContent", "all") && ok("forecast", "days") && !ok("forecast", "weeks"),
                "words of top content and forecast");
        check(ok("recents", "home") && ok("powerOn", "live") && !ok("powerOn", "off") && !ok("powerOn", "input"), "words of recents and power-on");
        check(ok("appOptions", "off") && ok("appOptions", "all") && !ok("appOptions", true) && !ok("appOptions", "shelf"),
                "App options is off, apps or all");
        for (String secret : new String[] {"tmdbKey", "watchmodeKey", "access", "refresh", "nowPlaying", "homeAssistant",
                "liveButton", "powerOnInput", "photoSource", "photoAlbum", "sleepAt", "sleepFrom", "watchHidden", "key"}) {
            check(!ok(secret, "x") && !ok(secret, true) && !ok(secret, 1), secret + " must never be in a file");
        }
        check(BackupRules.managed().contains("shelf") && BackupRules.managed().contains("watchOff")
                && BackupRules.managed().containsAll(Arrays.asList("neoExploreOff","neoAccent","neoOrder","neoCard7","neoLatinReading"))
                && BackupRules.managed().size() == 97 + 8 + 80 + 10 + 3 + 2 + 1 + 2 + 9
                && new java.util.HashSet<>(BackupRules.managed()).size() == BackupRules.managed().size(), "the managed list");
        for(String key:new String[]{"nothingDots","nothingClock","nothingLed","nothingCctv"})
            check(BackupRules.managed().contains(key) && ok(key,true) && !ok(key,1),key);
        check(!ok("nothingAppliedV1",true),"Device activation is never exported");
        for(String key:new String[]{"wxBmkgFirst","wxAqi","neoAlbumBlur","neoBlurMove","neoBlurSaver"})
            check(BackupRules.managed().contains(key) && ok(key,true) && ok(key,false) && !ok(key,1),key);
        for(String key:new String[]{"neoBlurStrength","neoBlurLight","neoBlurSpeed","neoBlurFade"})
            check(BackupRules.managed().contains(key) && ok(key,0) && ok(key,1) && ok(key,2)
                    && !ok(key,3) && !ok(key,-1) && !ok(key,true),key);
        check(ok("wxVillage","99.11.22.3333") && !ok("wxVillage",7) && ok("wxProvince","Wilayah Uji") && ok("wxNowcast",true) && !ok("wxInterval",3),"weather preferences");
        check(ok("matStyle",2) && ok("matStyle",3) && ok("matStyle",4) && ok("matStyle",5) && !ok("matStyle",6) && !ok("matShape",3) && ok("matMode","dark"),"Theme style");
        for(String key:new String[]{"animeCaption","galleryCaption"})
            check(ok(key,0) && ok(key,1) && ok(key,2) && !ok(key,3) && !ok(key,-1),key);
        check(ok("ambientBackdrop",1) && !ok("ambientBackdrop",2) && ok("ambientCaption",2),"Ambient collection");
        check(ok("saverAnimeTime",true) && ok("saverAnimeWallCategory",6) && ok("saverAnimeGroup",3),"Ambient illustration filters");
        check(ok("animeArtistPause",2) && ok("galleryArtistPause",2) && !ok("galleryArtistPause",3),"Per-theme pause");
        for(String privateKey:new String[]{"saverAnimeUris","saverAnimeSource","saverAnimeProviders","animeArtistSearch","animeFollowMusic","galleryFollowMusic"})
            check(!ok(privateKey,true) && !ok(privateKey,1) && !ok(privateKey,"content://test"),privateKey);
        check(!ok("animeProviders",3) && !ok("animeFilename",true) && !ok("galleryFilename",true),"Consent remains per device");
        check(ok("animeWallCategory",6) && !ok("animeWallCategory",7) && !ok("animeSource",4),"Wallhaven consent stays local");
        check(ok("animeTime",true) && ok("animePetals",false) && ok("animeCinema",true) && ok("animeSmart",true),"Anime visuals");
        check(ok("animePalette",5) && !ok("animePalette",6) && ok("animeGroup",3) && !ok("animeIdle",4),"Anime options");
        check(!ok("animeSource",1) && !ok("animeUris","content://private"),"Local sources and consent stay on this TV");
        check(ok("matPalette",6) && !ok("matPalette",7) && ok("matSource",4) && !ok("matSource",5),"Material color");
        check(ok("neoAppOptions", "all") && ok("neoAppOptions", "apps") && !ok("neoAppOptions", "folder"), "Neo hold menu");
        check(ok("neoGridOrder","org.first,org.second") && ok("neoHiddenApps","org.hidden") && !ok("neoHiddenApps","org/bad"), "app lists");
        check(ok("neoTapSeek",true) && ok("neoTapSeek",false) && !ok("neoTapSeek",1),"tap to seek");
        check(ok("neoBackingSync",true) && ok("neoBackingSync",false) && !ok("neoBackingSync",1),"backing sync");
        for(String key:new String[]{"neoAdaptive","neoFastHome","neoLazyLoad","neoSmartCache","neoSmoothPages","neoIdleSaver"})
            check(BackupRules.managed().contains(key) && ok(key,true) && ok(key,false) && !ok(key,1),key);
        for(String flag:new String[]{"neoDuet","neoBacking","neoGradient","neoVinyl","neoNightMode",
                "neoLowSpace","neoQuickPanel","neoCard8","neoSaverLatin"})
            check(BackupRules.managed().contains(flag) && ok(flag,true) && ok(flag,false) && !ok(flag,1),flag);
        check(!ok("translateDetail",true) && !ok("translateSaver",true),"translation consent stays local");
        check(ok("neoLatinReading",true) && ok("neoLatinReading",false) && !ok("neoLatinReading",1)
                && !ok("neoLatinReading","yes"),"Latin reading switch");
        check(ok("neoMusicSwap",2) && !ok("neoMusicSwap",3) && ok("neoImmersive",true) && !ok("neoRemaining",1),"music layout");
        check(ok("neoLyricSource",0) && ok("neoLyricSource",9) && !ok("neoLyricSource",10),"lyric sources");
        check(ok("neoProviderOrder","25637894") && !ok("neoProviderOrder","25637899") && !ok("neoProviderOrder","01234567"),"priority");
        check(!ok("lyricContact","a@b.id") && !ok("allowLyrics5",true) && !ok("lyricServer","https://example.org"),"local settings");
        check(ok("neoWordSync",false) && !ok("neoBetterConsent",true),"local provider consent");
        check(ok("neoLyricOffset",-5000) && ok("neoLyricOffset",5000) && !ok("neoLyricOffset",1)
                && !ok("neoLyricOffset",5250),"lyric offset");
        for(String flag:new String[]{"neoSky","neoMoon","neoRain","neoAlbumAmbient"})
            check(ok(flag,true) && ok(flag,false) && !ok(flag,1),flag);
        for(String mode:new String[]{"neoSaverDim","neoSaverRotation"})
            check(ok(mode,1) && ok(mode,2) && ok(mode,0) && !ok(mode,3) && !ok(mode,-1) && !ok(mode,false),mode);
        check(ok("neoSaverForecast",0) && ok("neoSaverForecast",1) && ok("neoSaverForecast",2)
                && !ok("neoSaverForecast",3) && !ok("neoSaverForecast",-1) && !ok("neoSaverForecast",true),"forecast modes");
        check(ok("neoSolarCountdown",false) && !ok("neoSolarCountdown",0),"solar countdown");
        check(ok("neoPerformance",0) && ok("neoPerformance",1) && ok("neoPerformance",2)
                && !ok("neoPerformance",3) && !ok("neoPerformance",-1) && !ok("neoPerformance","1"),"performance modes");
        check(ok("neoSaverSize",2) && !ok("neoSaverSize",3) && !ok("neoSaverSize",-1),"lyric sizes");
        check(ok("neoPauseDelay",3) && !ok("neoPauseDelay",4) && !ok("neoPauseDelay",false),"pause delay");
        check(!ok("neoSaverLyrics",true) && !BackupRules.managed().contains("neoSaverLyrics"),"local consent");
        check(ok("theme", "schedule") && ok("darkFrom", 1140) && ok("darkUntil", 0) && !ok("darkUntil", 1440)
                && !ok("darkFrom", -30) && !ok("darkFrom", "1140"), "the Schedule theme and its two times");
        check(ok("blur", 0) && ok("blur", 3) && !ok("blur", 4) && !ok("blur", "high"), "background blur is 0 to 3");
        check(ok("cornerclock", true) && ok("cornerweather", true) && !ok("cornerweather", 1) && ok("burnin", false) && ok("bluetoothaudio", true) && ok("appFolders", true) && ok("thickFocus", true) && !ok("thickFocus", 1) && !ok("shelfMenu", true)
                && !ok("burnin", "true") && !ok("folders", "[]"),
                "the small clock, burn-in protection and Bluetooth audio are switches");
        check(ok("coinunit0", "USD") && ok("coinunit2", "") && !ok("coinunit3", "USD") && !ok("coinunit1", "EUR")
                && BackupRules.managed().contains("coinunit1"), "a coin in dollars: Bitcoin, Ethereum and Solana only");
        check(BackupRules.city("Harka", "47.6", "16.6") && !BackupRules.city("Harka", "95", "16.6")
                && !BackupRules.city("Harka", "47.6", "181") && !BackupRules.city("Harka", "NaN", "16.6")
                && !BackupRules.city("Harka", "x", "16.6") && !BackupRules.city(null, "47.6", "16.6")
                && !BackupRules.city("a\nb", "47.6", "16.6"), "a city comes with real coordinates");
        check(BackupRules.packageName("com.netflix.ninja") && !BackupRules.packageName("a b") && !BackupRules.packageName(""),
                "package names");
        check(BackupRules.keyApp("") && BackupRules.keyApp("com.netflix.ninja") && BackupRules.keyApp("app.seirama.tv#panel")
                && !BackupRules.keyApp("a b") && !BackupRules.keyApp(null), "what a remote button may open");
        int[] streamer = {190, 191, 313}, xiaomi = {191, 190, 192, 200, 188, 203, 198, 197, 199};
        check(BackupRules.sameRemote(Arrays.asList("190", "191", "313"), streamer)
                && BackupRules.sameRemote(new java.util.HashSet<>(Arrays.asList("313", "191", "190")), streamer)
                && !BackupRules.sameRemote(Arrays.asList("190", "191", "313"), xiaomi)
                && !BackupRules.sameRemote(Arrays.asList("190", "191"), streamer)
                && !BackupRules.sameRemote(Arrays.asList("190", "191", "313", "4062"), streamer)
                && !BackupRules.sameRemote(Arrays.asList("190", "191", "x"), streamer)
                && !BackupRules.sameRemote(Arrays.<String>asList(), streamer), "remote buttons only from the same remote");
        for (String k : new String[]{"ambientMode","galleryShuffle","ambientFade","galleryMusicColor"})
            check(ok(k,true) && !ok(k,1) && BackupRules.managed().contains(k), k);
        for (String k : new String[]{"gallerySource","galleryInterval","ambientInfoMode","ambientCollection",
                "ambientCacheMb","galleryExplore","galleryArtistRotation","ambientArtistStyle"})
            check(ok(k,1) && !ok(k,-1) && !ok(k,10) && !ok(k,"0") && BackupRules.managed().contains(k), k);
        check(ok("ambientCollection",9) && ok("gallerySource",5) && !ok("gallerySource",6),"Gallery & Ambient");
        check(ok("locationCountry","ID") && ok("locationZone","Asia/Tokyo") && !ok("locationZone","bad"),"location");
        for(String k:new String[]{"ambientAccess","galleryArtistSearch","galleryUris","ambientArtist","ambientShowSsid",
                "neoSaverLyrics","translateDetail","setupFinished","teras_local","artistKey"})
            check(!BackupRules.managed().contains(k)&&!ok(k,true)&&!ok(k,"external"),"private "+k);
        System.out.println("BackupRules: " + assertions + " assertions passed");
    }
}
