package app.seirama.tv;

/** Main-thread timing for the handoff between artist images. Uses monotonic uptime. */
final class ArtistTransition {
    static final int[] WAIT_SECONDS={5,8,12,15},FADE_SECONDS={1,2,3,4};
    private final int waitMs;
    private long deadline=Long.MAX_VALUE;
    private String target;
    ArtistTransition(int seconds){waitMs=seconds*1000;}

    void begin(String artist,long now){
        // Metadata can arrive in multiple updates. A title change alone must not extend the wait.
        if(!artist.equalsIgnoreCase(target))deadline=now+waitMs;
        target=artist;
    }
    void finish(){target=null;deadline=Long.MAX_VALUE;}
    boolean expired(long now){return target!=null && now>=deadline;}
    static boolean same(String displayed,String requested){
        return !displayed.isEmpty() && displayed.equalsIgnoreCase(requested);
    }
    static boolean incoming(long elapsed,int duration){return elapsed>=duration/2;}
    static float opacity(long elapsed,int duration){
        float f=Math.max(0,Math.min(1,elapsed/(float)duration));
        return f*f*(3-2*f);
    }
}
