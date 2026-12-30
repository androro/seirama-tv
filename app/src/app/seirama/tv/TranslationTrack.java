package app.seirama.tv;

import java.io.File;
import java.util.concurrent.*;

/** UI-owned selection. Serialize Google lookups and coalesce rapid provider or track changes. */
final class TranslationTrack {
    private static final ScheduledExecutorService WORKER=Executors.newSingleThreadScheduledExecutor();
    private static LyricTranslation engine;
    private final boolean saver;
    private volatile int generation;
    private volatile LyricTranslation.Result result;
    private WidgetText.Song selected;
    private Future<?> task;
    TranslationTrack(boolean saver){this.saver=saver;}
    LyricTranslation.Result current(){return result;}
    void cancel(){
        if(selected==null)return;
        generation++;
        selected=null;result=null;
        if(task!=null)task.cancel(false);
        task=null;
    }
    void select(WidgetText.Song song,String title,String artist){
        if(selected==song)return;
        cancel();
        if(song==null || song.lines.isEmpty() || title==null || artist==null)return;
        selected=song;
        String key=LyricSources.key(title,artist);
        String mode=NeoPrefs.translationMode(key);
        if(!NeoPrefs.translations(saver)){
            LyricReport.translation(key,saver,Ui.tr("Off"));
            return;
        }
        int token=++generation;
        java.util.function.BooleanSupplier live=()->generation==token && NeoPrefs.translations(saver)
                && mode.equals(NeoPrefs.translationMode(key));
        task=WORKER.schedule(()->{
            if(generation!=token)return;
            LyricTranslation.Result ready;
            try{
                if(engine==null)engine=new LyricTranslation(
                        new LyricLanguage(Prefs.context().getAssets().open("lyric-lang/latin.tsv")),
                        new File(Prefs.context().getCacheDir(),"translations-id"),LyricTranslation::google);
                ready=engine.run(song.lines,mode,live);
            }catch(Exception ignored){ready=new LyricTranslation.Result(null,Ui.tr("Translation unavailable"));}
            publish(ready,key,live);
            if(!live.getAsBoolean() || !NeoPrefs.on(NeoPrefs.BACKING))return;
            try{
                LyricTranslation.Result both=engine.withBacking(song,mode,ready,
                        ()->live.getAsBoolean() && NeoPrefs.on(NeoPrefs.BACKING));
                if(both!=ready)publish(both,key,()->live.getAsBoolean() && NeoPrefs.on(NeoPrefs.BACKING));
            }catch(RuntimeException ignored){} // An unavailable backing translation leaves the lead intact.
        },750,TimeUnit.MILLISECONDS);
    }
    private void publish(LyricTranslation.Result done,String key,java.util.function.BooleanSupplier live){
        new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
            if(!live.getAsBoolean())return;
            result=done;
            LyricReport.translation(key,saver,done.status);
        });
    }
}
