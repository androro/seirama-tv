package app.seirama.tv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What a settings file may carry (Backup): which settings, and what counts as a good value for each. Plain Java, so
 * tests/BackupRulesTest.java can run it on a computer. Anything not named here (a key, a token, a cache, something tied
 * to one TV) is never exported and never imported.
 */
final class BackupRules {
    private BackupRules() {}

    static final List<String> BOOLEANS = Collections.unmodifiableList(Arrays.asList("hideAnimation", "statusicons",
            "sounds", "saverWatch", "weather", "quotes", "photos", "androidapps", "shelfRecent", "sleepShown",
            "cornerclock", "cornerweather", "burnin", "bluetoothaudio", "appFolders", "thickFocus",
            "neoAutoCamera","neoLyrics","neoArt","neoMusicSaver","neoSlides","neoLinks","neoTemp","neoSolarCountdown",
            "neoSky","neoMoon","neoRain","neoAlbumAmbient","neoWordSync","neoLatinReading",
            "neoImmersive","neoSleeveMotion","neoSongFade","neoBoldRail","neoRemaining","neoLyricHints",
            "neoDuet","neoBacking","neoGradient","neoVinyl","neoNightMode","neoLowSpace","neoQuickPanel","neoSaverLatin",
            "neoBackingSync","neoTapSeek","wxForecast","wxNowcast","wxSaver","wxColor","wxMotion",
            "wxBmkgFirst","wxAqi","neoAlbumBlur","neoBlurMove","neoBlurSaver",
            "nothingDots","nothingClock","nothingLed","nothingCctv",
            "neoAdaptive","neoFastHome","neoLazyLoad","neoSmartCache","neoSmoothPages","neoIdleSaver",
            "ambientMode","ambientDevice","ambientTime","ambientWeather","ambientTemperature","ambientSong",
            "ambientZoom","ambientHoldArtist","ambientPrefetch","ambientFade","ambientArtistCredit","ambientSmartCache",
            "galleryShuffle","galleryColor","galleryCredit","galleryMusicColor","galleryPerSong","neoBigArtwork",
            "saverAnimeTime","animeMusicColor","animePerSong","animeTime","animeCinema","animePetals","animeSmart",
            "neoCard0","neoCard1","neoCard2","neoCard3","neoCard4","neoCard5","neoCard6","neoCard7","neoCard8"));
    /** Comma lists (shelf, top buttons, inputs, services): not set in Home Settings until the person changes them. */
    static final List<String> LISTS = Collections.unmodifiableList(Arrays.asList("servicesOff", "servicesOn", "shelf",
            "topButtons", "inputsOrder", "inputsHidden", "neoGridOrder", "neoHiddenApps"));
    static final List<String> CHOICES = Collections.unmodifiableList(Arrays.asList("language", "temperature", "theme",
            "clock", "topContent", "recents", "powerOn", "forecast", "cards", "sleepPlace", "darkFrom", "darkUntil",
            "matMode","matStyle","matSource","matPalette","matStrength","matShape","matMotion","matWall","wxVillage","wxProvince","wxInterval",
            "ambientPicture","ambientCollection","ambientInterval","ambientRotate","ambientBrightness","ambientArtistWait",
            "ambientArtistFade","ambientArtistFallback","ambientArtistStyle","ambientCacheMb","ambientCacheDays","ambientInfoMode",
            "gallerySource","galleryInterval","galleryBrightness","galleryGlass","galleryText","galleryGradient","galleryFit",
            "ambientBackdrop","ambientCaption","saverAnimeGroup","saverAnimeWallCategory","animeArtistPause","animeArtistFade",
            "galleryCaption","animeCaption","animePalette","animeGroup","animeWallCategory","animeInterval","animeIdle","animeBrightness","animeGlass","animeText","animeGradient",
            "galleryIdle","galleryExplore","galleryArtistRotation","galleryArtistFade","galleryArtistPause","galleryArtistStop",
            "locationCountry","locationProvince","locationCounty","locationDistrict","locationZone",
            "neoBlurStrength","neoBlurLight","neoBlurSpeed","neoBlurFade",
            "blur", "appOptions","neoAppOptions","neoAccent","neoOrder","neoPerformance","neoSaverSize","neoPauseDelay","neoSaverForecast",
            "neoSaverDim","neoSaverRotation","neoLyricSource","neoLyricOffset","neoProviderOrder","neoMusicSwap"));
    static final int COINS = 10;
    /** A coin row in dollars (#486): only Bitcoin, Ethereum and Solana have one; "" is the TV's currency. */
    static final int COIN_UNITS = 3;

    private static final Pattern LIST = Pattern.compile("[A-Za-z0-9_.,:#-]{0,2000}");
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_.]{1,200}");
    private static final Pattern KEY_APP = Pattern.compile("[A-Za-z0-9_.#]{0,200}");   // a package, "" (nothing) or "pkg#panel"
    private static final Pattern COIN = Pattern.compile("coin[0-9]");
    private static final Pattern COIN_UNIT = Pattern.compile("coinunit[0-2]");

    /** Every setting the file may carry, one by one (the three of the city are named by city()). */
    static List<String> managed() {
        List<String> all = new ArrayList<>(BOOLEANS);
        all.addAll(LISTS);
        all.addAll(CHOICES);
        for (int i = 0; i < COINS; i++) all.add("coin" + i);
        for (int i = 0; i < COIN_UNITS; i++) all.add("coinunit" + i);
        all.add("watchOff");
        all.add("neoExploreOff");
        return all;
    }

    static List<String> city() {
        return Arrays.asList("city", "latitude", "longitude");
    }

    /** Whether `value` is a good value for the setting `key`; false for any key the file may not carry. */
    static boolean ok(String key, Object value, List<String> languages, int maxCards, int places) {
        if (BOOLEANS.contains(key) || COIN.matcher(key).matches()) return value instanceof Boolean;
        if (LISTS.contains(key)) return value instanceof String && LIST.matcher((String) value).matches();
        if (COIN_UNIT.matcher(key).matches()) return one(value, "", "USD");
        switch (key) {
            case "ambientCollection": return index(value,10);
            case "ambientInfoMode": return index(value,5);
            case "gallerySource": case "galleryInterval": return index(value,6);
            case "ambientArtistFallback": case "ambientBackdrop": case "galleryExplore": case "galleryArtistStop":
                return index(value,2);
            case "ambientPicture": case "ambientInterval": case "ambientRotate": case "ambientArtistWait":
            case "ambientArtistFade": case "ambientCacheMb": case "ambientCacheDays": case "galleryBrightness":
            case "galleryIdle": case "galleryArtistFade": return index(value,4);
            case "ambientBrightness": case "ambientArtistStyle": case "galleryGlass": case "galleryText":
            case "galleryGradient": case "galleryFit": case "galleryArtistRotation": return index(value,3);
            case "locationCountry": return value instanceof String && ((String)value).matches("[A-Z]{2}");
            case "locationZone": return value instanceof String && ((String)value).length()<=80
                    && java.util.TimeZone.getTimeZone((String)value).getID().equals(value);
            case "locationProvince": case "locationCounty": case "locationDistrict":
                return value instanceof String && ((String)value).matches("[^\\p{Cntrl}]{1,100}");
            case "neoProviderOrder": return value instanceof String && ((String)value).matches("(?!(?:.*([2-9]).*\\1))[2-9]{8}");
            case "neoLyricSource": return value instanceof Integer && (Integer)value>=0 && (Integer)value<10;
            case "neoLyricOffset": return value instanceof Integer && (Integer)value>=-5000 && (Integer)value<=5000 && (Integer)value%250==0;
            case "wxVillage": return value instanceof String && ((String)value).matches("([0-9]{2}[.]){3}[0-9]{4}");
            case "wxProvince": return value instanceof String && ((String)value).matches("[a-zA-Z .-]{3,64}");
            case "matPalette": return value instanceof Integer && (Integer)value>=0 && (Integer)value<7;
            case "neoBlurStrength": case "neoBlurLight": case "neoBlurSpeed": case "neoBlurFade":
            case "wxInterval": return value instanceof Integer && (Integer)value>=0 && (Integer)value<3;
            case "matSource": return value instanceof Integer && (Integer)value>=0 && (Integer)value<5;
            case "matStyle": case "animePalette": case "animeInterval": return index(value,6);
            case "saverAnimeWallCategory": case "animeWallCategory": return index(value,7);
            case "saverAnimeGroup": case "animeArtistFade": case "animeGroup": case "animeIdle": case "animeBrightness": return index(value,4);
            case "ambientCaption": case "galleryArtistPause": case "animeArtistPause": case "galleryCaption": case "animeCaption": case "animeGlass": case "animeText": case "animeGradient": return index(value,3);
            case "matStrength": case "matShape": case "matMotion": case "matWall":
            case "neoSaverForecast":
            case "neoMusicSwap":
            case "neoSaverDim":
            case "neoSaverRotation":
            case "neoPerformance":
            case "neoSaverSize": return value instanceof Integer && (Integer)value>=0 && (Integer)value<3;
            case "neoPauseDelay": return value instanceof Integer && (Integer)value>=0 && (Integer)value<4;
            case "neoAccent": return value instanceof Integer && (Integer)value>=0 && (Integer)value<6;
            case "neoOrder":
                if(!(value instanceof String))return false;
                int cards=((String)value).length();
                if(cards!=8 && cards!=9)return false;
                for(char id='0';id<'0'+cards;id++)if(((String)value).indexOf(id)<0)return false;
                return true;
            case "language": return value instanceof String && languages.contains(value);
            case "temperature": return one(value, "auto", "C", "F");
            case "matMode":
            case "theme": return one(value, "auto", "light", "dark", "schedule");
            case "blur": return value instanceof Integer && (Integer) value >= 0 && (Integer) value <= 3;   // Background blur
            case "darkFrom": case "darkUntil":   // Theme > Schedule's two times, in minutes of the day
                return value instanceof Integer && (Integer) value >= 0 && (Integer) value < 1440;
            case "clock": return one(value, "auto", "24", "12");
            case "topContent": return one(value, "picks", "continue", "none");
            case "recents": return one(value, "off", "drawer", "home");
            case "neoAppOptions":
            case "appOptions": return one(value, "off", "apps", "all");
            case "powerOn": return one(value, "tv", "home", "live");
            case "forecast": return one(value, "hours", "days");
            case "cards": return value instanceof Integer && (Integer) value >= 3 && (Integer) value <= maxCards;
            case "sleepPlace": return value instanceof Integer && (Integer) value >= 0 && (Integer) value < places;
            default: return false;
        }
    }

    private static boolean index(Object v,int count) {
        return v instanceof Integer && (Integer)v>=0 && (Integer)v<count;
    }

    private static boolean one(Object value, String... allowed) {
        return value instanceof String && Arrays.asList(allowed).contains(value);
    }

    private static boolean degrees(String s, double limit) {
        try {
            double d = Double.parseDouble(s);
            return !Double.isNaN(d) && Math.abs(d) <= limit;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** A city comes with real coordinates, or not at all. */
    static boolean city(String name, String latitude, String longitude) {
        return name != null && name.length() <= 80 && name.indexOf('\n') < 0 && latitude != null && longitude != null
                && degrees(latitude, 90) && degrees(longitude, 180);
    }

    static boolean packageName(String s) {
        return s != null && PACKAGE.matcher(s).matches();
    }

    /** What a Remote Buttons key may open: nothing (""), a package, or one of Seirama TV's own screens ("pkg#panel"). */
    static boolean keyApp(String s) {
        return s != null && KEY_APP.matcher(s).matches();
    }

    /**
     * Whether a file's Remote Buttons are this TV's remote's: the same key codes, no more and no fewer. The same code is
     * another button on another brand's remote: BUTTON_4 is Netflix on a Google TV Streamer and the Mi button, the only
     * way home, on a Xiaomi TV whose remote has no Home button.
     */
    static boolean sameRemote(Collection<String> fileCodes, int[] keys) {
        if (fileCodes.size() != keys.length) return false;
        for (int key : keys) if (!fileCodes.contains(String.valueOf(key))) return false;
        return true;
    }
}
