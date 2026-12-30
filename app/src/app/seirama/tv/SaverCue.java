package app.seirama.tv;

/** Pause transitions use elapsed realtime. Lyrics follow the player position, including seeks. */
final class SaverCue {
    static final long HOLD_MS=3000, FADE_MS=220;

    private static float fade(long elapsed,long length){
        float t=Math.max(0,Math.min(1,elapsed/(float)length));
        return t*t*(3-2*t);
    }

    /** Compose the current line over the state immediately before its timestamp. The
     * previous cue remains visible through short gaps, including explicit blank LRC tags.
     * Derive the entire frame from media time so a seek can't revive an unrelated line. */
    static final class Frame {
        int current,previous;
        // During a rest, display one extra row after the last sung line. Consecutive
        // instrumental markers occupy that same slot. Source indices never change.
        int dotRow=-1,resumeRow=-1;
        int displayCount(int count){return dotRow<0?count:count+1-(resumeRow-dotRow);}
        int sourceIndex(int display){
            if(dotRow<0 || display<dotRow)return display;
            return display==dotRow?-1:resumeRow+(display-dotRow-1);
        }
        float incoming,outgoing,dots;
        long untilNext;
        // The rightmost dot empties first. Finish each fade on the second boundary.
        float dot(int index){
            return fade(untilNext-index*1000L,FADE_MS);
        }
        void update(WidgetText.Song song,long pos,long duration,boolean paused){
            current=previous=-1;
            dotRow=resumeRow=-1;
            incoming=outgoing=dots=0;
            untilNext=0;
            if(paused || song==null || song.times.isEmpty() || pos<0 || duration>0 && pos>=duration)return;
            int i=song.index(pos);
            if(i>=0 && visible(song,i) && pos<song.end(i)){
                current=i;
                long at=song.times.get(i);
                long length=Math.min(FADE_MS,Math.max(1,(song.end(i)-at)/2));
                incoming=fade(pos-at,length);
                if(incoming>=1)return;
                i--;
            }
            int next=i+1;
            while(next<song.times.size() && !visible(song,next))next++;
            while(i>=0 && !visible(song,i))i--;
            long start=i<0?0:song.end(i);
            float rest=0;
            if(next<song.times.size() && (duration<=0 || song.times.get(next)<duration)){
                // Decide from the entire gap, so even a 3.1 s rest gets all three beats.
                long at=song.times.get(next);
                if(at-start>HOLD_MS){
                    rest=fade(pos-start,FADE_MS);
                    if(pos<at){
                        dotRow=i+1;
                        resumeRow=next;
                        untilNext=at-pos;
                        dots=rest;
                    }
                }
            }else{
                // No following lyric, so retire the last line without a false countdown.
                rest=fade(pos-start-HOLD_MS,FADE_MS);
            }
            if(i>=0 && rest<1){
                previous=i;
                outgoing=(1-rest)*(1-incoming);
            }
        }
    }
    // Use the same exit for a given line during and after a countdown. Otherwise
    // the previous line briefly brightens when the dots disappear.
    static long exit(WidgetText.Song song,int i,boolean indicators){
        int next=i+1;
        if(indicators)while(next<song.times.size() && !visible(song,next))next++;
        long end=song.end(i);
        if(next>=song.times.size())return end;
        long start=song.times.get(next);
        return indicators && start-end>HOLD_MS?end:start;
    }
    private static boolean visible(WidgetText.Song song,int index){
        String text=song.lines.get(index);
        return !text.isEmpty() && !"♪".equals(text);
    }
    static boolean mini(long now,long pausedAt,long delayMs){
        return pausedAt>=0 && delayMs>0 && now-pausedAt>=delayMs;
    }

    // Dip to black at the layout change, with no double exposure of text or artwork.
    static int shade(long now,long pausedAt,long delayMs){
        if(pausedAt<0 || delayMs<=0)return 0;
        long distance=Math.abs(now-pausedAt-delayMs);
        if(distance>=460)return 0;
        float t=distance/460f;
        return Math.round(255*(1-t*t*(3-2*t)));
    }

    static WidgetText.Song timed(java.util.List<WidgetText.Song> versions){
        for(WidgetText.Song song:versions){
            for(int i=0;i<song.times.size();i++){
                String line=song.lines.get(i);
                if(!"♪".equals(line) && !line.isEmpty())return song;
            }
        }
        return null;
    }
    static boolean swapped(long elapsed,long interval){
        return interval>0 && elapsed>=0 && (elapsed/interval)%2==1;
    }
    static long remaining(long duration,long position){
        return Math.max(0,duration-position+999)/1000;
    }
    static String line(WidgetText.Song song,long position,long duration,boolean paused){
        if(paused || song==null || song.times.isEmpty() || position<0 || duration>0 && position>=duration)return null;
        int i=song.index(position);
        if(i<0 || position>=song.end(i))return null;
        return visible(song,i)?song.lines.get(i):null;
    }
}
