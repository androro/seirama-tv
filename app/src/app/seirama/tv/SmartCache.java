package app.seirama.tv;

import java.io.File;
import java.util.*;

/** Keep popular entries longer without changing file dates or extending provider expiry. */
final class SmartCache {
    static volatile boolean enabled=true;
    private static final long HOUR=3600000L;
    private static final Map<File,Integer> plays=new LinkedHashMap<File,Integer>(192,.75f,true){
        protected boolean removeEldestEntry(Map.Entry<File,Integer> e){return size()>192;}
    };
    static synchronized void hit(File f){
        if(!enabled)return;
        plays.put(f,Math.min(8,plays.getOrDefault(f,0)+1));
    }
    static synchronized int weight(File f){return plays.getOrDefault(f,0);}
    static void trim(File[] files,long now,long budget,int limit,long maxAge,long minSize,long maxSize,boolean smart){
        if(files==null)return;
        // Freeze the scores before sorting. Another display can report a hit concurrently.
        Map<File,Long> scores=new HashMap<>();
        for(File f:files)scores.put(f,f.lastModified()+(smart?weight(f)*6*HOUR:0));
        Arrays.sort(files,(a,b)->Long.compare(scores.get(b),scores.get(a)));
        long used=0;
        int count=0;
        for(File f:files){
            long age=now-f.lastModified(),size=f.length();
            // A write may complete just after the timestamp captured by the caller.
            if(age< -60000 || age>maxAge || size<minSize || size>maxSize || count>=limit || size>budget-used){
                if(f.delete())synchronized(SmartCache.class){plays.remove(f);}
            }else{used+=size;count++;}
        }
    }
}
