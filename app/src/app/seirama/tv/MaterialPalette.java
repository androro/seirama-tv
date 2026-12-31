package app.seirama.tv;

/** Seed selection and tonal roles. All accent fills accept dark text, including blue covers. */
final class MaterialPalette {
    static final int NEO=0, YOU=1, EXPRESSIVE=2, NOTHING=3, GALLERY=4, ANIME=5;
    // Distinct from dynamic tones, which always have at least one channel at 255.
    static final int MONO=0xFFEDEDED, SIGNAL=0xFFFF4943, SIGNAL_DARK=0xFFBB1720;
    static final int AUTO=0, WALL=1, APP=2, MUSIC=3, MANUAL=4;
    static final int[] PALETTE={0xFFC7ADFF,0xFF86CEFF,0xFFA1DBB7,0xFFFFB999,0xFFFFAFCA,0xFFFDE28A,0xFFD7D7DC};
    static final String[] KEYS={"matStyle","matSource","matPalette","matStrength","matShape","matMotion","matWall"};
    static final String[][] OPTIONS=Labels.options(new String[][]{
        {"Neobrutalism","Material You","Material You Expressive",Labels.key("theme|Nothing"),"Gallery","Anime"},
        {Labels.key("Automatic"),Labels.key("Wallpaper"),Labels.key("Apps"),Labels.key("Music"),"Manual"},
        {"Lavender","Ocean","Sage","Peach","Rose","Butter","Monochrome"},
        {Labels.key("Soft"),Labels.key("Medium"),Labels.key("Strong")},{Labels.key("Rounded"),Labels.key("Extra round"),Labels.key("Compact")},
        {Labels.key("Balanced"),"Minimal",Labels.key("Fluid")},{Labels.key("Dynamic"),Labels.key("Gradient"),Labels.key("Solid")}
    });
    static final int[] DEFAULTS={EXPRESSIVE,AUTO,0,1,0,0,0};
    static int valid(int slot,int value){
        return value>=0 && value<OPTIONS[slot].length?value:DEFAULTS[slot];
    }
    static int seed(int source,int wall,int app,int music,boolean preferMusic,int manual){
        if(source==MANUAL)return PALETTE[valid(2,manual)];
        if(source==MUSIC || source==AUTO && preferMusic)return music!=0?music:wall;
        if(source==WALL || app==0)return wall;
        return app;
    }
    static int mix(int a,int b,float f){
        int t=Math.min(256,Math.max(0,Math.round(f*256))),u=256-t;
        return 0xFF000000 | (((a>>16&255)*u+(b>>16&255)*t)>>8)<<16
                | (((a>>8&255)*u+(b>>8&255)*t)>>8)<<8 | (((a&255)*u+(b&255)*t)>>8);
    }
    static int tone(int seed,int strength){
        int r=seed>>16&255,g=seed>>8&255,b=seed&255;
        int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
        if(max-min<12)return PALETTE[6];
        int span=strength==0?64:strength==2?141:101;
        int low=255-span;
        int color=0xFF000000 | (low+span*(r-min)/(max-min))<<16 | (low+span*(g-min)/(max-min))<<8
                | (low+span*(b-min)/(max-min));
        return (color>>8&255)<145?mix(color,0xFFFFFFFF,.17f):color;
    }
    static int base(int accent,boolean dark){
        if(accent==MONO)return dark?0xFF080808:0xFFE9E9E9;
        return mix(dark?0xFF0B0B10:0xFFFEFCFF,accent,dark?.067f:.14f);
    }
    static int surface(int accent,boolean dark){
        if(accent==MONO)return dark?0xFF1A1A1A:0xFFFFFFFF;
        return mix(dark?0xFF17171D:0xFFFFFFFF,accent,dark?.14f:.21f);
    }
    static int text(int accent,boolean dark){
        if(accent==MONO)return dark?0xFFF9F9F9:0xFF121212;
        return mix(dark?0xFFFFFFFF:0xFF101015,accent,dark?.12f:.08f);
    }
    static int primary(int accent,boolean dark){
        if(accent==MONO)return dark?SIGNAL:SIGNAL_DARK;
        return dark?accent:mix(0xFF0B0618,accent,.38f);
    }
    static float fraction(long elapsed,int motion){
        if(motion==1)return 1;
        float f=Math.max(0,Math.min(1,elapsed/(motion==2?520f:400f)));
        return f*f*(3-2*f);
    }
}
