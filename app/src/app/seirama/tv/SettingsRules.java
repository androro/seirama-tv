package app.seirama.tv;

/** Which controls can affect the active screensaver. Never modify a hidden preference. */
final class SettingsRules {
    final boolean ambient, music, slides, clock, photos, artists, blur, lyrics;
    SettingsRules(boolean ambient,boolean music,boolean slideshow,boolean personal,boolean pausedClock,
                  boolean artistSearch,int picture,boolean coverFallback,boolean blurEnabled,boolean lyricsEnabled){
        this.ambient=ambient;
        this.music=music;
        slides=!ambient && slideshow;
        clock=!ambient && (!slides || music && pausedClock);
        photos=slides || ambient && personal;
        artists=ambient && music && artistSearch && (picture==0 || picture==3);
        blur=music && blurEnabled && (!ambient || picture==2 || artists && coverFallback);
        lyrics=music && lyricsEnabled;
    }
}
