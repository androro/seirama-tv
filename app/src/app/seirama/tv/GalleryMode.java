package app.seirama.tv;

/** Stable settings and shared geometry for the photographed home screen, in 1080p units. */
final class GalleryMode {
    static final String FOLLOW_MUSIC="galleryFollowMusic";
    static boolean legacyFollow(boolean anime,int source,int rotation){
        return !anime && follows(source,rotation);
    }
    static long remainingPause(long now,long since,long delay){
        if(delay==0)return Long.MAX_VALUE;
        return since<0?delay:Math.max(0,delay-Math.max(0,now-since));
    }
    static final String CAPTION="galleryCaption",FILENAME="galleryFilename";
    static final int ALWAYS=0,BRIEF=1,HIDDEN=2;
    static final long CREDIT_MS=10000;
    static boolean showCredit(int mode,long elapsed){
        return mode==ALWAYS || mode==BRIEF && elapsed>=0 && elapsed<CREDIT_MS;
    }
    static String displayName(String name){
        if(name==null)return "";
        int start=1+Math.max(name.lastIndexOf('/'),Math.max(name.lastIndexOf((char)92),name.lastIndexOf(':')));
        return name.substring(start).replace('\n',' ').replace('\r',' ').trim();
    }
    static final String SOURCE="gallerySource",INTERVAL="galleryInterval",BRIGHT="galleryBrightness",
        GLASS="galleryGlass",TYPE="galleryText",SHADE="galleryGradient",FIT="galleryFit",
        SHUFFLE="galleryShuffle",COLOR="galleryColor",CREDIT="galleryCredit",IDLE="galleryIdle",
        EXPLORE="galleryExplore",FILES="galleryUris",SINGLE="gallerySingle";
    static final String ROTATION="galleryArtistRotation",FAVORITES="galleryFavorites",MUSIC_COLOR="galleryMusicColor";
    static final String SEARCH="galleryArtistSearch",CHANGE="galleryPerSong",TRANSITION="galleryArtistFade",
        PAUSE="galleryArtistPause",STOP="galleryArtistStop";
    static final int[] FADE_MS={1000,500,2000,0};
    static final int FOLLOW=0,RANDOM=1,FAVORITE=2;
    static final int WALLPAPER=0,POSTER=1;
    static final class PosterFocus {
        static final int HOLD=500,FADE=500;
        private String key;
        private long ready;
        long waitMs(String focused,long now){
            if(!java.util.Objects.equals(key,focused)){
                key=focused;
                ready=now+HOLD;
            }
            return Math.max(0,ready-now);
        }
        void clear(){key=null;ready=0;}
    }
    static final int CACHE=0,LOCAL=1,MIX=2,FIXED=3,ONLINE=4,ARTISTS=5,SOURCES=6;
    static final int[] MINUTES={10,1,5,15,30,60},SECONDS={15,30,60,0};
    static final float[] TYPE_SCALE={1f,1.15f,1.28f};
    static final int[] OPACITY={191,222,163},DIM={38,0,76,115};
    static final float SCALE=.66f,RIGHT=1810,DX=RIGHT*(1-SCALE),DY=300;
    static float x(float x){return DX+x*SCALE;}
    static float y(float y){return DY+y*SCALE;}
    // Keep explicit style IDs stable for users who chose a framed wallpaper.
    static int valid(String key,int value,int n){
        if(value>=0 && value<n)return value;
        return FIT.equals(key) && ArtistBlend.FILL<n?ArtistBlend.FILL:0;
    }
    static boolean local(int source){return source==LOCAL || source==MIX || source==FIXED;}
    static boolean cache(int source){return source==CACHE || source==MIX || source==ONLINE || source==ARTISTS;}
    static boolean artists(int source){return source==ARTISTS || source==MIX;}
    static boolean follows(int source,int mode){return source==ARTISTS && mode==FOLLOW;}
    static boolean landscape(int nature,String performer){return nature>=0 && performer.isEmpty();}
    static boolean eligible(boolean running,boolean focused,boolean overlay,boolean engaged){
        return running && focused && !overlay && !engaged;
    }
    static int next(int count,int last,boolean shuffle,double random){
        if(count<=1)return 0;
        if(!shuffle)return (last+1)%count;
        int n=(int)(random*(count-(last<0?0:1)));
        return last>=0 && n>=last?n+1:n;
    }
}
