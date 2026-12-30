package app.seirama.tv;

/** Flat inks and paper for Neo. Artwork and the dim playback surfaces do not use these roles. */
enum NeoPalette {
    LIGHT(0xFFF5EEDB,0xFFFFFFFF,0xFF101013,0xFF514D55,0xFFE8E0CC,0xFF922D16),
    DARK(0xFF1A191F,0xFFFFF9E9,0xFFFFF9E9,0xFFC8C6CF,0xFF26252E,0xFFFFB591);

    final int background,card,text,muted,stripe,alert;
    NeoPalette(int background,int card,int text,int muted,int stripe,int alert){
        this.background=background;
        this.card=card;
        this.text=text;
        this.muted=muted;
        this.stripe=stripe;
        this.alert=alert;
    }
    int face(int color){
        return color==0xFFFFF9E9?card:color;
    }
    static NeoPalette forNight(boolean night){return night?DARK:LIGHT;}
    static boolean followsMode(ThemeDesign style,boolean playback){
        return style==ThemeDesign.NEO && !playback;
    }
}
