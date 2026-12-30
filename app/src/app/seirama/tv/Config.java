package app.seirama.tv;

/** Shared defaults for every TV. Keep personal choices in device storage. */
final class Config {
    private Config() {}
    static final String TERAS = "";
    static TerasView.Engine cameraPlayer() { return new VlcTeras(); }
    static AnimatedCover.Engine coverPlayer() { return new VlcCover(); }

    static final String TMDB_KEY = "";
    static final String WATCHMODE_KEY = "";
    static final String PLEX_URL = "";
    static final String PLEX_TOKEN = "";
    static final String TRAKT_CLIENT_ID = "";
    static final String TMDB_REGION = "";
    static final String LATITUDE = "";
    static final String LONGITUDE = "";
    static final String CITY = "";
    static final String LANGUAGE = "en";
    static final String CURRENCY = "";
    static final String TEMPERATURE = "auto";
    static final String HIDE_SERVICES = "";
    static final String CEC_WAKE = "";   // a box behind an HDMI input to wake over CEC ("1.1.0.0")
    static final String THEME = "auto";
    static final String IMMICH_SERVER = "";
    static final String HA_URL = "";
    static final String HA_ENTITIES = "";
    static final boolean HOME_ASSISTANT = false;   // home_assistant_url and _entities set: Home Settings shows its row
    static final boolean DISABLE_ASSISTANT = false;
    static final boolean SHOW_CRYPTO = false;
    static final boolean YOUTUBE_MUSIC_FALLBACK = false;
    static final boolean TRANSLATE_ID = false;
    static final String RELEASE_REPO = ReleaseInfo.REPO;
    static final String RELEASE_CERT = ReleaseInfo.CERT;
    static final boolean ART_AUTO = false;
    static final boolean HIDE_ANIMATION = false;
    static final boolean SCREENSAVER = true;   // false: the TV keeps its own
    static final boolean OPEN_IN_STREMIO = false;
    static final boolean OPEN_IN_NUVIO = false;
    static final boolean CEC_UNMUTE = false;   // undo the Mute an Amlogic TV presses on the soundbar as it starts
    static final boolean OPEN_IN_LAMPA = false;
}
