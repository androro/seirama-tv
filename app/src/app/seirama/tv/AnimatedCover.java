package app.seirama.tv;

import android.graphics.SurfaceTexture;
import android.util.Log;
import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import java.io.File;
import java.util.Objects;
import java.util.concurrent.*;

/** A single, muted texture composited over the existing sleeve. Static artwork stays underneath. */
final class AnimatedCover implements TextureView.SurfaceTextureListener {
    interface Engine {
        void open(File file,Surface target,int edge,boolean software,Runnable error);
        void playing(boolean enabled);
        void close();
    }
    private static final String TAG="NeoCover";
    private final NeoPerformance profile=NeoPrefs.performance();
    private final int edge;
    private final FrameLayout container;
    private final int slot;
    private static final ScheduledExecutorService IO=Executors.newSingleThreadScheduledExecutor();
    private static ArtSource source;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final TextureView layer;
    private final int mode;
    private final ArtworkReport report;
    private boolean waiting;
    private File video;
    private Engine player;
    private boolean paused,ready,software;
    private int frames;
    private String title,artist;
    private float opacity;
    private volatile int generation;
    private Future<?> pending;
    private final Runnable timeout=()->{if(player!=null && !paused && frames<3)retry();};

    private Runnable scheduledRetry;
    private final boolean apple=NeoPrefs.artOption(NeoPrefs.APPLE_ART);
    private final boolean autoRetry=NeoPrefs.artOption(NeoPrefs.RETRY_ART);
    // A hidden TextureView can keep its last video buffers. Detach it only when
    // idle and outside the draw/layout pass. A quick track change reuses it.
    private void detachIdle(){
        if(video==null && player==null && layer.getParent()==container)container.removeView(layer);
    }
    private final Runnable detach=this::detachIdle;
    private final Runnable pausedTimeout=()->{
        if(paused && video!=null){
            waiting=true;
            fail();
        }
    };
    AnimatedCover(FrameLayout parent,int surface){
        container=parent;slot=parent.getChildCount();
        edge=Math.min(App.compact && surface==NeoPrefs.ART_HOME?288:640,profile.artCap);
        mode=NeoPrefs.artMode(surface);
        report=new ArtworkReport(surface);
        layer=new TextureView(parent.getContext());
        MaterialStyle.clip(layer,.085f);
        layer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        layer.setFocusable(false);layer.setClickable(false);
        layer.setPivotX(0);layer.setPivotY(0);layer.setOpaque(true);
        layer.setVisibility(View.INVISIBLE);
        layer.setSurfaceTextureListener(this);
        parent.addView(layer,new FrameLayout.LayoutParams(edge,edge,android.view.Gravity.LEFT|android.view.Gravity.TOP));
    }
    void select(NowPlaying.Watch session){
        if(!session.visible() || session.mediaTitle==null || session.mediaTitle.length()>300
                || session.trackArtist!=null && session.trackArtist.length()>300){
            stop();return;
        }
        if(Objects.equals(title,session.mediaTitle) && Objects.equals(artist,session.trackArtist)
                && !(waiting && !session.paused)){
            if(paused!=session.paused){
                paused=session.paused;playState();
                if(ready)report.update(paused?Ui.tr("Paused"):Ui.tr("Playing"),paused?Ui.tr("Animation pauses with the music."):decoder());
            }
            return;
        }
        stop();
        String name=title=session.mediaTitle,by=artist=session.trackArtist;
        report.start(name,by==null?Ui.tr("Unknown artist"):by,mode);
        if(mode==ArtSource.STATIC){report.update(Ui.tr("Static"),Ui.tr("Static mode selected. Online search skipped."));return;}
        if(by==null || by.trim().isEmpty() || name.trim().isEmpty()){
            report.update(Ui.tr("Static"),Ui.tr("Title or artist not available yet."));return;
        }
        if(!container.isHardwareAccelerated()){
            report.update(Ui.tr("Static"),Ui.tr("Graphics acceleration unavailable."));return;
        }
        if(session.paused){waiting=true;report.update(Ui.tr("Paused"),Ui.tr("Search starts when playback resumes."));return;}
        report.update(Ui.tr("Searching"),Ui.tr("Checking the TV cache and artwork availability."));
        long seconds=session.durationMs()/1000;
        int token=++generation;
        request(token,name,by,seconds,0);
    }
    private void request(int token,String name,String by,long seconds,int attempt){
        pending=IO.schedule(()->{
            if(token!=generation)return;
            ArtSource.Trace trace=new ArtSource.Trace();
            try{
                if(source==null)source=new ArtSource(new File(Prefs.context().getCacheDir(),"motion-art"));
                ConnectivityManager cm=Prefs.context().getSystemService(ConnectivityManager.class);
                int[] pixels={0};
                File file=source.load(name,by,seconds,mode,cm==null || cm.isActiveNetworkMetered(),
                        ()->token==generation,f->profile.accepts(pixels[0]=CoverVideo.width(f)),trace,apple,profile.artCap);
                if(file==null && token==generation){
                    ui.post(()->unavailable(token,seconds,attempt,trace,Ui.tr("Static")));
                    return;
                }
                long bytes=file==null?0:file.length();
                if(file!=null && token==generation)ui.post(()->{
                    if(token!=generation || !container.isAttachedToWindow())return;
                    ui.removeCallbacks(detach);
                    if(layer.getParent()==null)container.addView(layer,Math.min(slot,container.getChildCount()));
                    report.video(trace.detail,pixels[0],bytes);
                    video=file;
                    layer.setAlpha(.01f);
                    layer.setVisibility(View.VISIBLE);
                    if(layer.isAvailable())open(layer.getSurfaceTexture());
                });
            }catch(Exception error){
                trace.error(error);
                ui.post(()->unavailable(token,seconds,attempt,trace,Ui.tr("Failed")));
                if(token==generation)Log.i(TAG,"Artwork unavailable: "+error.getClass().getSimpleName());
            }
        },650,TimeUnit.MILLISECONDS);
    }
    private void unavailable(int token,long seconds,int attempt,ArtSource.Trace trace,String state){
        if(token!=generation)return;
        long delay=ArtSource.retryDelay(trace.retryAt,System.currentTimeMillis(),attempt,autoRetry);
        if(delay==0){report.update(state,trace.detail);return;}
        report.update(Ui.tr("Waiting"),trace.detail+Ui.tr(" · Retry at ")+Ui.time(System.currentTimeMillis()+delay));
        scheduledRetry=()->{
            scheduledRetry=null;
            if(token!=generation || !container.isAttachedToWindow())return;
            if(paused){waiting=true;report.update(Ui.tr("Paused"),Ui.tr("Try again when playback resumes."));return;}
            report.update(Ui.tr("Retrying"),Ui.tr("Attempt ")+(attempt+1)+Ui.tr(" of 2."));
            request(token,title,artist,seconds,attempt+1);
        };
        ui.postDelayed(scheduledRetry,delay);
    }
    void place(float left,float top,float size,float alpha){
        opacity=alpha;
        layer.setTranslationX(left);layer.setTranslationY(top);
        layer.setScaleX(size/edge);layer.setScaleY(size/edge);
        if(ready)layer.setAlpha(alpha);
    }
    private void open(SurfaceTexture texture){
        if(video==null || texture==null || player!=null)return;
        try{
            Engine p=player=Config.coverPlayer();
            if(p==null){report.update(Ui.tr("Failed"),Ui.tr("Playback engine unavailable."));fail();return;}
            texture.setDefaultBufferSize(edge,edge);
            p.open(video,new Surface(texture),edge,software,()->ui.post(()->{if(player==p)retry();}));
            playState();
        }catch(RuntimeException | LinkageError error){
            report.update(Ui.tr("Failed"),Ui.tr("VLC could not open the artwork video."));
            Log.w(TAG,"Cover engine unavailable: "+error.getClass().getSimpleName());fail();
        }
    }
    private void retry(){
        if(software || video==null || !layer.isAvailable()){
            report.update(Ui.tr("Failed"),Ui.tr("VLC could not show the animation. Using a static cover."));
            Log.w(TAG,"Using static cover after playback error");fail();return;
        }
        Log.i(TAG,"Retrying cover with software decoding");
        report.update(Ui.tr("Retrying"),Ui.tr("Using software decoding."));
        release();software=true;
        layer.setAlpha(.01f);
        open(layer.getSurfaceTexture());
    }
    private void playState(){
        if(player==null)return;
        try{
            ui.removeCallbacks(timeout);
            ui.removeCallbacks(pausedTimeout);
            player.playing(!paused);
            if(paused && App.compact)ui.postDelayed(pausedTimeout,12000);
            if(!paused && frames<3)ui.postDelayed(timeout,8000);
        }catch(RuntimeException | LinkageError bad){retry();}
    }
    private void release(){
        ui.removeCallbacks(timeout);
        ui.removeCallbacks(pausedTimeout);
        Engine p=player;player=null;
        ready=false;frames=0;
        if(p!=null)p.close();
    }
    private void fail(){
        release();video=null;software=false;layer.setVisibility(View.INVISIBLE);
        if(App.compact && layer.getParent()!=null){
            ui.removeCallbacks(detach);
            ui.postDelayed(detach,1000);
        }
    }
    void stop(){
        if(title==null && video==null && pending==null)return;
        generation++;
        if(scheduledRetry!=null){ui.removeCallbacks(scheduledRetry);scheduledRetry=null;}
        if(pending!=null)pending.cancel(false);
        report.finish();
        pending=null;title=artist=null;waiting=paused=false;
        fail();
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int w,int h){open(surface);}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){release();return true;}
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h){}
    private String decoder(){return software?Ui.tr("VLC · software decoding"):Ui.tr("VLC · automatic decoding");}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface){
        if(player==null || paused || frames>=300)return;
        frames++;
        if(frames==3){
            ui.removeCallbacks(timeout);ready=true;layer.setAlpha(opacity);
            report.update(Ui.tr("Playing"),decoder());
        }
        if(frames==12 || frames==300)Log.i(TAG,"Displayed "+frames+" cover frames via VLC");
    }
}
