package app.seirama.tv;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static app.seirama.tv.WidgetText.Song;

/** Shared text lookup for the two playback views. No artwork, audio, account or device identifiers. */
final class LyricSources {
    private static final ExecutorService POOL=Executors.newFixedThreadPool(3);
    private static final Handler UI=new Handler(Looper.getMainLooper());
    static String key(String title,String artist){
        return UUID.nameUUIDFromBytes((title.trim()+"\n"+artist.trim()).toLowerCase(Locale.ROOT)
                .getBytes(StandardCharsets.UTF_8)).toString();
    }
    static void prefer(String key,Song song){
        Prefs.store().edit().putString("lyricChoice."+key,song.id).apply();
    }
    private static File file(String key){
        return new File(Prefs.context().getFilesDir(),"lyrics/"+key+".txt");
    }
    private static Song local(String text)throws Exception{
        text=text.replace("\uFEFF","").trim();
        Song s=text.startsWith("<")?new Song(Karaoke.xml(text)):new Song(text,"");
        if(s.times.isEmpty())throw new IOException();
        s.source=LyricProvider.NAMES[1];s.id="local";s.provider=1;
        return s;
    }
    static void store(Context context,Uri uri,String key,java.util.function.Consumer<Boolean> done){
        POOL.execute(()->{
            boolean ok=false;
            try(InputStream in=context.getContentResolver().openInputStream(uri);
                    ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];
                for(int n;(n=in.read(buf))!=-1;){
                    if(out.size()+n>Karaoke.MAX)throw new IOException();
                    out.write(buf,0,n);
                }
                byte[] bytes=out.toByteArray();
                Song song=local(new String(bytes,StandardCharsets.UTF_8));
                AtomicFile target=new AtomicFile(file(key));
                FileOutputStream stream=target.startWrite();
                try{stream.write(bytes);target.finishWrite(stream);}
                catch(Exception e){target.failWrite(stream);throw e;}
                prefer(key,song);
                ok=true;
            }catch(Exception ignored){}
            boolean success=ok;
            UI.post(()->done.accept(success));
        });
    }
    private static boolean enabled(int id){
        int chosen=NeoPrefs.source();
        return NeoPrefs.on(NeoPrefs.LYRICS) && (chosen==0 || chosen==id) && NeoPrefs.allowed(id);
    }
    private final List<Song> versions=new ArrayList<>();
    private int pending;
    private boolean failed;
    private final Recovery.LyricRetries retries=new Recovery.LyricRetries();
    private boolean waitResume;
    private final Runnable retry=this::retry;
    private BooleanSupplier paused;
    void cancel(){
        UI.removeCallbacks(retry);
        waitResume=false;
    }
    void resumed(){
        if(waitResume && !paused.getAsBoolean())retry();
    }
    // Retry only transient failures, only on the same visible song. Never replay a successful request.
    private void retry(){
        if(!live.getAsBoolean())return;
        waitResume=paused.getAsBoolean();
        if(waitResume)return;
        int mask=retries.begin();
        if(mask==0)return;
        for(int id=LyricProvider.BETTER;id<LyricProvider.YOUTUBE;id++){
            if((mask & (1<<id))==0 || !enabled(id))continue;
            int target=id;
            pending++;
            report(target,Ui.tr("Searching again…"));
            POOL.execute(()->read(target));
        }
        if((mask & (1<<LyricProvider.YOUTUBE))!=0){
            if(pending>0){retryYoutube=true;return;}
            if(startFallback(0))return;
        }
        if(pending==0)publish();
    }
    private boolean retryYoutube;
    private boolean lrclibAnswered;
    private final Map<Integer,String> labels=new HashMap<>();
    private File cached;
    private boolean fromCache;
    private void report(int id,String label){
        labels.put(id,label);
        LyricReport.result(id,label);
    }
    private File cacheFile(){
        StringBuilder scope=new StringBuilder().append(seconds).append('/').append(NeoPrefs.source());
        for(int i=1;i<LyricProvider.NAMES.length;i++)if(enabled(i))scope.append('/').append(i);
        // A local import or a different provider configuration invalidates the lookup.
        File local=file(key);
        scope.append('/').append(local.lastModified()).append('/').append(local.length());
        if(enabled(LyricProvider.SPICY))scope.append('/').append(NeoPrefs.server());
        File dir=new File(Prefs.context().getCacheDir(),"lyricResults");
        return new File(dir,key(key,scope.toString())+".lyr");
    }
    private final String title,artist,key,order=NeoPrefs.lyricOrder();
    private final long seconds;
    private final BooleanSupplier live;
    interface Receiver { void show(List<Song> songs,String message,boolean complete); }
    private final Receiver sink;
    private final boolean saver;
    private LyricSources(String title,String artist,long seconds,boolean saver,BooleanSupplier live,Receiver sink){
        this.saver=saver;
        this.title=title;this.artist=artist;this.seconds=seconds;this.live=live;this.sink=sink;
        key=key(title,artist);
    }
    static LyricSources search(String title,String artist,long seconds,boolean saver,BooleanSupplier live,BooleanSupplier paused,Receiver sink){
        LyricReport.start(title,artist,saver);
        LyricSources query=new LyricSources(title,artist,seconds,saver,live,sink);
        query.paused=paused;
        POOL.execute(query::restore);
        return query;
    }
    private void restore(){
        if(!live.getAsBoolean())return;
        cached=cacheFile();
        LyricCache saved=LyricCache.load(cached,System.currentTimeMillis());
        if(saved!=null)saved.labels.replaceAll((id,value)->Ui.savedStatus(value));
        UI.post(()->{
            if(!live.getAsBoolean())return;
            if(saved!=null && (SaverCue.timed(saved.songs)!=null || saved.labels.values().stream().noneMatch(LyricSources::temporaryLabel)) && saved.songs.stream().allMatch(song->enabled(song.provider))){
                fromCache=true;
                versions.addAll(saved.songs);
                saved.labels.forEach(this::report);
                LyricReport.cached();
                publish();
            }else start();
        });
    }
    private void start(){
        String order="1"+this.order;
        for(int i=0;i<order.length();i++){
            int id=order.charAt(i)-'0';
            if(!enabled(id))continue;
            pending++;
            POOL.execute(()->read(id));
        }
        if(pending==0 && !startFallback(0))
            sink.show(Collections.emptyList(),Ui.tr("Check lyrics source permissions"),true);
    }
    private boolean startFallback(int finished){
        int id=LyricProvider.YOUTUBE;
        if(!LyricProvider.fallback(NeoPrefs.source(),enabled(id),pending,versions,finished))return false;
        pending++;
        LyricReport.result(id,Ui.tr("Searching…"));
        POOL.execute(()->read(id));
        return true;
    }
    private static boolean temporaryLabel(String value){
        return value.equals(Ui.tr("DNS failed")) || value.equals(Ui.tr("Timed out")) || value.equals(Ui.tr("Connection failed"))
            || value.matches("(?:Galat|Error) (408|500|502|503|504)");
    }
    private void read(int id){
        List<Song> list=new ArrayList<>();
        Song retry=null;
        boolean transientFailure=false;
        String status=Ui.tr("Not found");
        if(!live.getAsBoolean())return;
        try{
            if(enabled(id)){
                if(id==1){
                    AtomicFile localFile=new AtomicFile(file(key));
                    if(localFile.getBaseFile().isFile())list.add(local(new String(localFile.readFully(),StandardCharsets.UTF_8)));
                }else if(id==LyricProvider.YOUTUBE){
                    YouTubeLyrics.Result result=YouTubeLyrics.lookup(title,artist,seconds,(method,body)->{
                        if(!live.getAsBoolean() || !enabled(id))throw new IOException();
                        return WidgetData.musicText(method,body);
                    });
                    status=result.status;
                    if(result.song!=null)list.add(result.song);
                    if(lrclibAnswered && !result.alias.isEmpty() && enabled(LyricProvider.LRCLIB)){
                        try{
                            retry=LyricApi.syncedAlias(result,artist,seconds,url->{
                                if(!live.getAsBoolean() || !enabled(id) || !enabled(LyricProvider.LRCLIB))
                                    throw new IOException();
                                return new String(WidgetData.fetch(url,1500000),StandardCharsets.UTF_8);
                            });
                        }catch(Exception ignored){
                            // Preserve the original text and each provider's actual response.
                        }
                    }
                }else{
                    String gateway=NeoPrefs.server();
                    LyricApi.Request fetch=url->{
                        if(!live.getAsBoolean() || !enabled(id))throw new IOException();
                        String agent="SeiramaTV/1.0";
                        if(id==LyricProvider.RED){
                            String contact=NeoPrefs.contact();
                            if(!LyricProvider.contact(contact) || !url.startsWith("https://lrc.red/"))throw new IOException();
                            agent="SeiramaTV/1.0 ("+contact+")";
                        }
                        if(id==LyricProvider.SPICY && !gateway.equals(NeoPrefs.server()))throw new IOException();
                        return new String(WidgetData.fetch(url,1500000,agent),StandardCharsets.UTF_8);
                    };
                    list.addAll(LyricApi.query(id,title,artist,seconds,gateway,fetch));
                    if(id==LyricProvider.LRCLIB && SaverCue.timed(list)==null){
                        try{
                            Song extra=LyricApi.alternatives(title,artist,seconds,false,fetch);
                            if(extra!=null && (list.isEmpty() || !extra.times.isEmpty()))list.add(extra);
                        }catch(Exception ignored){ /* Keep the original result if an alternate lookup fails. */ }
                    }
                }
                list.removeIf(item->!LyricProvider.hasText(item));
                if(!list.isEmpty()){
                    int best=0;
                    for(Song item:list)best=Math.max(best,item.quality);
                    status=Karaoke.LABEL[best];
                }
            }
        }catch(LyricApi.Status response){transientFailure=Recovery.temporary(response.code);status=id==LyricProvider.BINI && response.toRed?Ui.tr("Switch to LRC.red"):response.label();}
        catch(java.net.SocketTimeoutException slow){transientFailure=true;status=Ui.tr("Timed out");}
        catch(java.net.UnknownHostException dns){transientFailure=true;status=Ui.tr("DNS failed");}
        catch(IOException unavailable){
            transientFailure=unavailable instanceof java.net.SocketException || unavailable instanceof EOFException
                || unavailable instanceof java.net.NoRouteToHostException;
            status=Ui.tr("Connection failed");
        }
        catch(Exception unexpected){status=Ui.tr("Different format");}
        final String label=status;
        final boolean canRetry=transientFailure && id!=LyricProvider.LOCAL;
        final Song aliasMatch=retry;
        UI.post(()->{
            if(!live.getAsBoolean())return;
            if(enabled(id)){
                if(canRetry)retries.failed(id);
                if(id==LyricProvider.LRCLIB)
                    lrclibAnswered=Ui.tr("Not found").equals(label) || !list.isEmpty();
                if(aliasMatch!=null && enabled(LyricProvider.LRCLIB)){
                    versions.add(aliasMatch);
                    report(LyricProvider.LRCLIB,Karaoke.LABEL[aliasMatch.quality]);
                }
                // Keep existing plain text when the fallback cannot improve its timing.
                for(Song song:list)if(id!=LyricProvider.YOUTUBE || versions.isEmpty() || !song.times.isEmpty())
                    versions.add(song);
                if(id!=1)report(id,label);
                failed|=list.isEmpty() && !Ui.tr("Not found").equals(label);
            }
            pending--;
            if(pending==0 && id!=LyricProvider.YOUTUBE){
                if(retries.initial() || retryYoutube){
                    retryYoutube=false;
                    if(startFallback(id))return;
                    if(!versions.isEmpty() && enabled(LyricProvider.YOUTUBE))
                        report(LyricProvider.YOUTUBE,Ui.tr("Skipped"));
                }
            }
            // Avoid flashing plain text before the timed search finishes.
            if(pending>0 && SaverCue.timed(versions)==null)return;
            publish();
        });
    }
    private void publish(){
        String choice=Prefs.store().getString("lyricChoice."+key,"");
        versions.sort((a,b)->Integer.compare(LyricProvider.rank(b,choice,order),LyricProvider.rank(a,choice,order)));
        String message=failed?Ui.tr("No lyrics from active sources"):Ui.tr("Lyrics not found");
        if(versions.isEmpty() && !NeoPrefs.onlineLyrics())message=Ui.tr("Local files only · Choose providers in Music & lyrics");
        boolean timed=SaverCue.timed(versions)!=null;
        boolean retryable=pending==0 && retries.incomplete(timed);
        int delay=retryable?retries.delay(timed):0;
        if(delay>0){
            message=Ui.tr("Connection interrupted · Retry in ")+delay/1000+Ui.tr(" sec");
            LyricReport.stage(message);
            UI.postDelayed(retry,delay);
        }else if(!saver)LyricReport.stage(versions.isEmpty()?message:versions.get(0).source+" · "+Karaoke.LABEL[versions.get(0).quality]);
        if(!fromCache && !retryable && pending==0 && !versions.isEmpty()){
            List<Song> copy=new ArrayList<>(versions);
            POOL.execute(()->LyricCache.save(cached,System.currentTimeMillis(),copy,labels));
        }
        sink.show(new ArrayList<>(versions),message,pending==0 && delay==0);
    }
}
