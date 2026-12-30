package app.seirama.tv;

/** Map rendered rows to media time without modifying the provider's lyric timestamps. */
final class LyricSeek {
    private LyricSeek(){}
    static long target(WidgetText.Song song,int row,int offset,long duration){
        if(song==null || row<0 || row>=song.times.size() || row>=song.lines.size())return -1;
        String line=song.lines.get(row);
        if(line.isEmpty() || "♪".equals(line))return -1;
        long start=song.times.get(row);
        if(start<0 || start>=86400000)return -1;
        // The renderer adds the user correction to playback time, so seeking must subtract it.
        long at=Math.max(0,start-offset);
        return duration>0 && at>=duration?-1:at;
    }
    static int move(WidgetText.Song song,int current,int step,int offset,long duration){
        if(song==null || (step!=1 && step!=-1))return -1;
        int count=song.times.size();
        for(int i=Math.max(-1,Math.min(current,count))+step;i>=0 && i<count;i+=step)
            if(target(song,i,offset,duration)>=0)return i;
        // At an edge, keep the nearest real lyric selected, including before the first line.
        for(int i=step<0?0:count-1;i>=0 && i<count;i-=step)
            if(target(song,i,offset,duration)>=0)return i;
        return -1;
    }

    /** Reused on each frame. Store actual rendered bounds, including animated scrolling. */
    static final class Hits {
        private final int[] rows=new int[19];
        private final float[] tops=new float[19],bottoms=new float[19];
        private int count;
        void clear(){count=0;}
        void add(int source,float top,float bottom){
            if(source<0 || count>=rows.length)return;
            rows[count]=source;
            tops[count]=Math.max(LyricFlow.TOP,top);
            bottoms[count]=Math.min(LyricFlow.BOTTOM,bottom);
            count++;
        }
        int at(float x,float y){
            if(x<752 || x>1811)return -1;
            for(int i=0;i<count;i++)if(y>=tops[i] && y<bottoms[i])return rows[i];
            return -1;
        }
    }
}
