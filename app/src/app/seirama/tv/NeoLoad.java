package app.seirama.tv;

/** Hysteresis keeps a TV near its memory threshold from repeatedly restarting video. */
final class NeoLoad {
    static final long MB=1048576L;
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
