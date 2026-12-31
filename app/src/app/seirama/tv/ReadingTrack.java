package app.seirama.tv;

import java.util.concurrent.*;

/** Owned by one display. A late result for an old song cannot replace the current one. */
final class ReadingTrack {
    private static final ScheduledExecutorService WORKER=Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> idleTrim;
    private static final LatinReadings ENGINE=new LatinReadings(
            name->Prefs.context().getAssets().open("readings/"+name));
    private final boolean enabled;
    ReadingTrack(boolean saver){enabled=NeoPrefs.latin(saver);}
    private volatile int generation;
    private volatile String[] result;
    void select(WidgetText.Song song,String hint){select(song,hint,false);}
    synchronized void select(WidgetText.Song song,String hint,boolean withVoices){
        int token=++generation;
        result=null;
        if(song==null || !enabled)return;
        WORKER.execute(()->{
            if(generation!=token)return;
            java.util.List<String> lines=song.lines;
            if(withVoices){
                lines=new java.util.ArrayList<>(song.lines);
                for(Karaoke.Row row:song.rows)lines.add(row.backing);
            }
            try{
                String[] ready=ENGINE.lines(lines,hint,()->generation==token);
                synchronized(this){if(generation==token)result=ready;}
            }finally{
                if(App.compact){
                    if(idleTrim!=null)idleTrim.cancel(false);
                    idleTrim=WORKER.schedule(ENGINE::trim,20,TimeUnit.SECONDS);
                }
            }
        });
    }
    String[] current(){return result;}
}
