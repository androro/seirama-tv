package app.seirama.tv;

/** Seven rows of five bits per digit. The system still formats the user's time. */
final class NothingFace {
    static final int[][] GLYPH={
        {14,17,17,17,17,17,14},{4,12,20,4,4,4,31},{14,17,1,2,4,8,31},
        {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
        {6,8,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},{14,17,17,15,1,2,12}
    };
    static int end(String s){
        int i=0;
        while(i<s.length() && Character.digit(s.charAt(i),10)>=0)i++;
        if(i<1 || i>2 || i+3>s.length() || ":.：".indexOf(s.charAt(i))<0)return 0;
        if(Character.digit(s.charAt(i+1),10)<0 || Character.digit(s.charAt(i+2),10)<0)return 0;
        return i+3;
    }
    // Decorative LEDs follow the media timeline, without capturing audio.
    static int level(int column,long position,boolean still){
        if(still)return 1;
        double t=position/310.0;
        double wave=Math.sin(t+column*.59)*.58+Math.sin(t*1.81-column*.41)*.42;
        return 1+(int)Math.round(2*(1+wave));
    }
}
