package app.seirama.tv;

/** Continue Watching uses the same outer bounds and focus target as the other top cards. */
final class WatchCardLayout {
    private WatchCardLayout(){}
    static final int LEFT=1006, RIGHT=1784, ART_WIDTH=336, ART_HEIGHT=ART_WIDTH*9/16;
    static final int ART_RIGHT=LEFT+ART_WIDTH, TEXT_X=ART_RIGHT+24, TEXT_WIDTH=RIGHT-TEXT_X;
    static final int TITLE_SIZE=44, TITLE_HEIGHT=118;
    static int artTop(boolean progress){return progress?356:375;}

    // Split only when both fields need it. A short app or episode donates its space.
    static float appRoom(float app,float episode,float room){
        return Math.min(app,Math.max(room*.46f,room-episode));
    }

    static float neighbourRoom(float desired,float other,float available){
        return Math.min(desired,Math.max(available/2,available-other));
    }

    static String shortName(String language,String full){
        return "id".equals(language)?"Lanjut Nonton":full;
    }

    static float progress(long duration,long position){
        if(duration<=0 || position<1000 || position>=duration)return -1;
        return (float)position/duration;
    }

    static long minutesLeft(long duration,long position){
        if(progress(duration,position)<0)return -1;
        return Math.max(1,(duration-position)/60_000);
    }
}
