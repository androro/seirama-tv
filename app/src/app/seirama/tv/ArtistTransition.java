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
    // WAIT only keeps an already visible frame during a bounded lookup. It never
    // authorizes a cache hit, changes photo ownership or counts a play.
    enum Handoff { KEEP, WAIT, DROP }
    static Handoff handoff(AmbientSource.Photo photo,ArtistMatch song,boolean holdOther){
        if(photo==null || song==null || song.stopped() || photo.rules!=ArtistEvidence.RULES)
            return Handoff.DROP;
        String id=Long.toString(photo.id);
        if(song.hidden.contains(id) || song.blocked.contains(id))return Handoff.DROP;
        if(!same(photo.performer,song.artist))return holdOther?Handoff.WAIT:Handoff.DROP;
        if(song.accepts(photo))return Handoff.KEEP;
        // A different song-scoped key means "not verified yet", not "different performer".
        if(song.manual || ArtistMatch.validId(song.selected) && ArtistMatch.validId(photo.identity))
            return Handoff.DROP;
        return Handoff.WAIT;
    }
    static boolean incoming(long elapsed,int duration){return elapsed>=duration/2;}
    static float opacity(long elapsed,int duration){
        float f=Math.max(0,Math.min(1,elapsed/(float)duration));
        return f*f*(3-2*f);
    }
}
