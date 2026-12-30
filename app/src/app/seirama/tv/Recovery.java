package app.seirama.tv;

/** Small, bounded retry budgets per track or uninterrupted camera view. */
final class Recovery {
    static int cameraDelay(int failures){
        switch(failures){
            case 0:return 2500;
            case 1:return 6000;
            case 2:return 15000;
            default:return 0;
        }
    }
    static int lyricDelay(int retries){
        return retries==0?8000:retries==1?25000:0;
    }
    static final class LyricRetries {
        private int mask,attempt;
        void failed(int id){if(id>LyricProvider.LOCAL && id<=LyricProvider.YOUTUBE)mask|=1<<id;}
        boolean incomplete(boolean timed){return !timed && mask!=0;}
        int delay(boolean timed){return incomplete(timed)?lyricDelay(attempt):0;}
        int begin(){
            if(delay(false)==0)return 0;
            int batch=mask;mask=0;attempt++;
            return batch;
        }
        boolean initial(){return attempt==0;}
    }
    static boolean temporary(int http){
        return http==408 || http==500 || http==502 || http==503 || http==504;
    }
    static String lyricStatus(boolean enabled,boolean saver,boolean auto,boolean music,
                              boolean access,boolean online){
        if(!enabled)return Labels.tr("Lyrics off");
        if(saver && !auto)return Labels.tr("Off");
        if(saver && !music)return Labels.tr("Music mode off");
        if(!access)return Labels.tr("Media access needed");
        return online?Labels.tr("Ready"):Labels.tr("Local files only");
    }
    // Active playback wins over a newer session still buffering. Keep the paused
    // player in preference to a second, idle but resumable app.
    static int priority(boolean playing,boolean buffering,boolean paused,boolean same,boolean resumable){
        if(playing)return 4;
        if(buffering)return 3;
        if(paused && same)return 2;
        return paused && resumable?1:0;
    }
    static String trackKey(String title,String artist,long seconds){
        return title+"\n"+artist+"\n"+seconds;
    }
}
