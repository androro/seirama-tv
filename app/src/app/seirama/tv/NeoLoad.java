package app.seirama.tv;

/** Hysteresis keeps a TV near its memory threshold from repeatedly restarting video. */
final class NeoLoad {
    static final long MB=1048576L;
    static boolean compact(boolean lowRam,long total){
        return lowRam || (total>0 && total<=1536*MB);
    }
    // Keep the 16:9 aspect ratio and enough pixels for a focused app on a five-column grid.
    static int tileWidth(boolean compact,int displayWidth){
        if(!compact || displayWidth<=0)return 384;
        return displayWidth<=1280?240:displayWidth<=1920?336:384;
    }
    // The feed can show parts of three rows at a time. Evicting a visible card causes
    // a decode/redraw loop. Only shrink the cache once the feed is off screen.
    static int watchLimit(boolean compact,boolean feed,boolean low){
        if(feed)return 16;
        if(compact)return low?2:4;
        return low?8:16;
    }
    static long gridDelay(boolean visible,boolean low){
        return !visible?1500:low?3000:20000;
    }
    static long homeDelay(boolean quiet,boolean progress,long wall){
        if(!quiet || progress)return 1000;
        return Math.min(15000,60000-Math.floorMod(wall,60000L));
    }
    static int previewDelay(boolean compact,boolean limited){
        return limited?650:compact?380:220;
    }
    static long ambientInterval(long requested,boolean moving,boolean quiet,boolean still){
        return !moving && quiet && still?Math.max(requested,400_000_000L):requested;
    }
    static int cardWidth(int normal,boolean compact){
        return compact?Math.min(320,normal):normal;
    }
    static boolean directTabs(boolean low,boolean compact,boolean light,boolean animators){
        return !animators || low || (compact && light);
    }
    /** Music cache breakdown in bytes. Count actual bytes even when a trim is pending. */
    static final class MusicUsage {
        static final int LIMIT_MB=8+4+24;
        final long lyrics,translations,covers,total;
        MusicUsage(long lyrics,long translations,long covers){
            this.lyrics=lyrics;this.translations=translations;this.covers=covers;
            total=lyrics+translations+covers;
        }
        int filled(int width){
            if(width<=0 || total<=0)return 0;
            return Math.max(1,Math.round(width*Math.min(1f,(float)total/(LIMIT_MB*MB))));
        }
    }
    /** PSS already includes graphics. Keep that component separate for the monitor. */
    static final class Usage {
        long pss,graphics;
        boolean graphicKnown=true;
        int processes;
        boolean add(int kb,String graphicKb){
            if(kb<=0)return false;
            pss+=kb;processes++;
            try{
                int part=Integer.parseInt(graphicKb);
                if(part<0 || part>kb)graphicKnown=false;
                else graphics+=part;
            }catch(NumberFormatException ignored){graphicKnown=false;}
            return true;
        }
    }
    // Density scaling happens during decode. Limit pixels without changing the crop
    // or upscaling a smaller photograph, including rotated local images.
    static int imageDensity(int w,int h,int sample,int targetWidth){
        long pixels=(long)((w+sample-1)/sample)*((h+sample-1)/sample);
        long budget=(long)targetWidth*targetWidth*9/16;
        return pixels<=budget?0:Math.max(1,(int)(10000*Math.sqrt((double)budget/pixels)));
    }
    private int healthy;
    private boolean saving;
    boolean sample(long total,long free,long threshold,boolean low){
        if(low || free<Math.max(total/8,threshold+16*MB)){
            saving=true;healthy=0;
        }else if(saving){
            if(free>=Math.max(total/6,threshold+48*MB)){
                if(++healthy>=3){saving=false;healthy=0;}
            }else healthy=0;
        }
        return saving;
    }
    static final class Frames {
        private long start,last;
        private int count;
        int fps;
        long sampled;
        void reset(){start=last=0;count=0;}
        void frame(long ms){
            // Idle periods between remote presses are not slow animation frames.
            if(last==0 || ms<=last || ms-last>250){start=last=ms;count=0;return;}
            last=ms;count++;
            if(ms-start>=200 && count>=3){
                fps=Math.round(1000f*count/(ms-start));
                sampled=ms;start=ms;count=0;
            }
        }
    }
}
