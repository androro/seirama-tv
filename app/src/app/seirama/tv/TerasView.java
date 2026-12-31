package app.seirama.tv;

import android.app.Activity;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.WindowManager;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** The muted stream follows the visible home card, independently of remote focus. */
final class TerasView extends TextureView implements TextureView.SurfaceTextureListener {
    interface Engine {
        void prepare(Context context);
        void start(Surface surface, int w, int h, TerasCamera account, String url, Runnable error);
        void resize(int w, int h);
        void close();
    }

    static final ExecutorService IO = Executors.newFixedThreadPool(4);
    static final int PREVIEW=0,SINGLE=1,GRID=2;
    final CameraBook book;
    private final int mode;
    int index;
    CameraBook.Entry entry(){return book.get(index);}
    private final Activity host;
    private final Runnable changed;
    private final Runnable redraw;
    final TerasOverlay overlay=new TerasOverlay();
    private final Runnable tick=this::tick;
    private long receivedAt;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Engine engine;
    private Future<?> task;
    private boolean selected, failed, connecting;
    private int generation;
    boolean live;
    String status = Ui.tr("Connect camera");
    private final Runnable timeout = () -> fail(Ui.tr("No video yet"));
    private final Runnable stalled = () -> fail(Ui.tr("Stream interrupted"));
    private long lastFrame;
    private int failures;
    private boolean queued;
    boolean limited;
    private android.view.ViewGroup previewHost;
    private final Runnable detachIdle=()->{
        if(!selected && previewHost!=null && getParent()==previewHost)previewHost.removeView(this);
    };
    private final Runnable openFeed=()->{queued=false;connect();};
    private final Runnable retry=this::retryNow;
    private void retryNow(){
        if(!selected || !failed || !isAttachedToWindow() || host.isFinishing() || host.isDestroyed())return;
        failed=false;
        begin();
    }
    private final Runnable stable=()->{if(selected && live && overlay.fresh)failures=0;};

    TerasView(Activity host,CameraBook book,int index,int mode,Runnable changed,Runnable redraw) {
        super(host);
        this.book=book;this.index=index;this.mode=mode;
        if(mode==PREVIEW)MaterialStyle.clip(this,.105f);
        this.host = host;
        this.changed = changed;
        this.redraw = redraw;
        setVisibility(INVISIBLE);
        setSurfaceTextureListener(this);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void select(boolean value) {
        if (selected == value) return;
        selected = value;
        failed = false;
        if (!value) {
            stop();
            if(App.compact && mode==PREVIEW && getParent() instanceof android.view.ViewGroup){
                previewHost=(android.view.ViewGroup)getParent();
                ui.removeCallbacks(detachIdle);
                ui.postDelayed(detachIdle,1500);
            }
            failures=0;
            return;
        }
        ui.removeCallbacks(detachIdle);
        if(previewHost!=null && getParent()==null){
            ui.post(()->{
                if(selected && getParent()==null && previewHost.isAttachedToWindow())previewHost.addView(this);
            });
        }
        failures=0;
        begin();
    }
    private void begin(){
        status = failures==0?Ui.tr("Connecting…"):Ui.tr("Reconnecting…");
        CameraMenu.status.put(entry().id,status);
        changed.run();
        host.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setAlpha(0);
        setVisibility(VISIBLE);
        if (isAvailable()) queueConnect();
    }

    void choose(int next) {
        if(index==next && !failed)return;
        boolean resume=selected;
        select(false);index=next;
        if(resume)select(true);
        changed.run();
    }

    void activate() {
        if(failed){select(false);select(true);return;}
        if(mode==PREVIEW)CameraWallActivity.open(host,entry().id,CameraWallActivity.SINGLE);
    }

    private void queueConnect(){
        ui.removeCallbacks(openFeed);
        // A remote press can pass several carousel cards before coming to rest.
        if(mode==PREVIEW)queued=ui.postDelayed(openFeed,NeoLoad.previewDelay(App.compact,limited));
        else connect();
    }
    private void connect() {
        if (!selected || connecting || failed || engine != null || !isAvailable()) return;
        int id = ++generation;
        CameraBook.Entry target=entry();
        boolean low=book.low(mode==GRID,mode==SINGLE);
        connecting = true;
        ui.postDelayed(timeout, 22000);
        task = IO.submit(() -> {
            try {
                TerasCamera account = TerasCamera.load(host,target);
                String url = account.stream(low);
                ui.post(() -> {
                    if (generation != id || !selected || !isAvailable()) return;
                    try {
                        overlay.clock.configure(TerasCamera.zoneMode(host),account.reportedZone,
                                TerasCamera.manualZone(host,target.id));
                        engine = Config.cameraPlayer();
                        engine.prepare(host.getApplicationContext());
                        engine.start(new Surface(getSurfaceTexture()), getWidth(), getHeight(), account, url,
                                () -> ui.post(() -> { if (id == generation) fail(Ui.tr("Video unavailable")); }));
                    } catch (RuntimeException | LinkageError ex) { fail(Ui.tr("Player unavailable"),false); }
                });
            } catch (Exception ex) {
                ui.post(() -> {
                    if (id == generation) {
                        boolean denied=ex instanceof TerasCamera.Denied;
                        fail(denied?Ui.tr("Check the ONVIF account"):Ui.tr("Camera unreachable"),!denied && ex instanceof java.io.IOException);
                    }
                });
            }
        });
    }

    private void fail(String reason){fail(reason,true);}
    private void fail(String reason,boolean recover) {
        if(!selected || failed)return;
        failed=true;
        int delay=recover?Recovery.cameraDelay(failures):0;
        stop();
        status=reason;
        if(delay>0){
            failures++;
            status+=Ui.tr(" · Retry ")+failures+"/3";
            ui.postDelayed(retry,delay);
        }
        CameraMenu.status.put(entry().id,status);
        changed.run();
    }

    private void stop() {
        generation++;
        ui.removeCallbacks(retry);
        ui.removeCallbacks(openFeed);
        ui.removeCallbacks(stable);
        if(live)CameraMenu.status.put(entry().id,Ui.tr("Last video OK"));
        else if(!selected && (connecting || failures>0 || queued))
            CameraMenu.status.put(entry().id,Ui.tr("Untested"));
        queued=false;
        ui.removeCallbacks(tick);
        overlay.fresh=false;
        ui.removeCallbacks(timeout);
        ui.removeCallbacks(stalled);
        if (task != null) task.cancel(true);
        task = null;
        connecting = live = false;
        setKeepScreenOn(false);
        setAlpha(0);
        setVisibility(INVISIBLE);
        if (engine != null) {
            try { engine.close(); } catch (RuntimeException | LinkageError ignored) {}
            engine = null;
        }
        if(mode==PREVIEW)host.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        requestLayout();
        redraw.run();
    }

    boolean failed() { return failed; }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        if(selected && !failed)queueConnect();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        if (engine != null) engine.resize(w, h);
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        if (selected && !failed && (engine != null || connecting)) fail(Ui.tr("Stream interrupted"));
        return true;
    }
    private void tick(){
        if(!live)return;
        overlay.fresh=TerasClock.fresh(android.os.SystemClock.uptimeMillis(),receivedAt);
        if(overlay.fresh){
            long wall=System.currentTimeMillis();
            overlay.clock.update(wall);
            ui.postDelayed(tick,TerasClock.delay(wall));
        }
        redraw.run();
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {
        if (!selected || engine == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        receivedAt=now;
        if (!live || now - lastFrame > 1000) {
            lastFrame = now;
            ui.removeCallbacks(stalled);
            ui.postDelayed(stalled, 9000);
        }
        if (live) {
            if(!overlay.fresh)tick();
            return;
        }
        ui.removeCallbacks(timeout);
        live = true;
        status = entry().name;
        CameraMenu.status.put(entry().id,Ui.tr("Video playing"));
        if(failures>0)ui.postDelayed(stable,30000);
        setAlpha(1);
        tick();
        changed.run();
    }
}
