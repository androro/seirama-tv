package app.seirama.tv;

/** Coordinates in the same 1920 x 1080 space as the clock, before shared burn-in drift. */
final class AmbientAlignment {
    static final int BASELINE=998;
    // Keep the clock baseline free for the entire lyric track, including instrumental gaps.
    static int trackOffset(boolean timed,boolean looking){
        return timed || looking?0:BASELINE-148;
    }
    static final int DOT_CENTER=BASELINE-12;
    static final int LEAD=0,ROMAN=1,MEANING=2,BACK=3,BACK_READING=4,COUNT=5;
    private static final float DURATION=180;
    static final int ADVANCE_MS=108;
    private final int[] baseline=new int[COUNT],below=new int[COUNT];
    private final float[] reveal=new float[COUNT],top=new float[COUNT];
    private long last=-1;

    // Ignore the font's trailing descent when anchoring the bottom row. Between rows
    // retain the descent, all wrapped lines and the extra indent gap for the harmony.
    void measure(int row,int height,int lastBaseline){
        baseline[row]=lastBaseline;
        below[row]=height-lastBaseline;
    }
    private static float ease(float t){return t*t*(3-2*t);}
    void update(boolean singing,long up){
        float step=last<0 || up<last?1:Math.min(1,(up-last)/DURATION);
        last=up;
        float y=BASELINE;
        for(int i=COUNT-1;i>=0;i--){
            if(baseline[i]==0){reveal[i]=0;continue;}
            boolean show=i<BACK || singing;
            reveal[i]=show?Math.min(1,reveal[i]+step):Math.max(0,reveal[i]-step);
            top[i]=y-baseline[i];
            int prev=i-1;
            while(prev>=0 && baseline[prev]==0)prev--;
            if(prev>=0)y-=ease(reveal[i])*(baseline[i]+below[prev]+(i==BACK?10:6));
        }
    }
    float y(int row){return top[row];}
    float opacity(int row){
        // Fade in only after the previous row has made room.
        return ease(Math.max(0,(reveal[row]*DURATION-ADVANCE_MS)/(DURATION-ADVANCE_MS)));
    }
}
