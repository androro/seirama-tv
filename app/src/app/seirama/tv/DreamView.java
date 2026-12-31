package app.seirama.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Choreographer;
import android.view.View;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screensaver, in the same style as the home screen:
 *  - the recommendations' photos in full screen, one every 30 s, with a slow zoom and pan (the "Ken Burns" effect of
 *    the Apple TV photos) and a crossfade between them; each photo is loaded 10% larger than the screen, so the zoom
 *    never upscales it;
 *  - top right, the date with the weather, a bold clock and compact prices;
 *  - bottom left, the photo's caption: the time-of-day label ("TONIGHT"), the title, and genre · runtime · service.
 * Dark scrims only where there is text, stronger where the photo is bright. Any key exits (as on Apple TV); with Watch
 * from the screensaver on (Prefs.saverWatch), OK first opens the title in its app, and the caption says so.
 * With your own photos on (Photos), those instead, without a caption.
 * Without photos (no TMDB key, or before the first fetch): the big clock on a dark background.
 */
final class DreamView extends android.widget.FrameLayout implements Choreographer.FrameCallback, HomeData.Listener, Recs.Listener {
    private final AnimatedCover movingArt;
    private int sceneShade,sceneDim;
    private static final long SHOW_MS = 30_000, FADE_MS = 3_000, FIRST_MS = 1_600;
    /** How long each photo shows: yours as My Photos says (Photos.slideSeconds), the picks' SHOW_MS. */
    private long showMs = SHOW_MS;
    private final java.util.Random random = new java.util.Random();
    private static final float ZOOM = 0.1f;
    /** Photos 10% larger than the screen (the zoom goes up to 1.1 without upscaling). */
    private static final int PW = 2112, PH = 1188;
    private static final float MARGIN = 80, RIGHT = 1840, TITLE_W = 900, META_BASE = 1008;
    private static final float DATE_BASE = 92, CLOCK_TOP = 120, CLOCK_SIZE = 200, QUOTES_GAP = 52;
    private static final double DRIFT_PERIOD_S = 600;
    // The high and low and the stale prices line, made again only when they change (drawn on every frame).
    private String range = "", staleLine = "", staleFor = "";
    private HomeData.Weather rangeWeather;
    private int rangeGeneration = -1, rangePrefs = -1, staleGeneration = -1;

    /** One photo on screen: the image, its motion (zooming in or out, toward a corner) and its caption. */
    private static final class Slide {
        final Recs.Pick pick;
        final Bitmap image;
        final boolean zoomIn;
        final boolean whole;          // one of your portraits or panoramas, whole on black: no zoom, which would cut it
        final float panX, panY;
        final Recording caption = Recording.create("caption");
        long startedAt;

        Slide(Recs.Pick pick, Bitmap image, boolean whole, int n) {
            this.pick = pick;
            this.whole = whole;
            this.image = image;
            zoomIn = n % 2 == 0;
            // Toward one of the corners, alternating, without repeating the previous one.
            panX = (n / 2) % 2 == 0 ? 0.8f : -0.8f;
            panY = n % 3 == 0 ? -0.6f : 0.6f;
        }
    }

    private final Rect clockBounds = new Rect();
    private final HomeData data;
    private final Recs recs;
    private final NowPlaying.Watch playing;
    private final MusicSaver music = new MusicSaver();
    private final WeatherVisual weatherVisual=new WeatherVisual();
    private final NeoPerformance profile=NeoPrefs.performance();
    private final boolean idleSaver=NeoPrefs.on(NeoPrefs.IDLE);
    private final NeoRuntime runtime=new NeoRuntime(this::onData);
    private boolean musicVisible;
    private final long pauseDelayMs=NeoPrefs.PAUSE_SECONDS[NeoPrefs.pauseDelay()]*1000L;
    private final boolean automaticLyrics=NeoPrefs.saverLyrics() && NeoPrefs.on(NeoPrefs.LYRICS);
    private boolean mini;
    private volatile int lyricRequest;
    private LyricSources lookup;
    private void cancelLookup(){
        lyricRequest++;
        if(lookup!=null){lookup.cancel();lookup=null;}
        lyricKey=null;syncedSong=null;findingLyrics=false;
    }
    private String lyricKey;
    private WidgetText.Song syncedSong;
    private boolean findingLyrics;
    private String diagnostics;
    private final NeoClock ambient = new NeoClock();
    private final boolean clockPreview;
    private boolean neoClock;
    private final int forecastMode=NeoPrefs.saverForecast();
    private final int dimMode=NeoPrefs.dim();
    private final boolean nightMode=NeoPrefs.on(NeoPrefs.NIGHT);
    private final long rotationMs;
    private int clockLayout;
    private float dialScale=1, dialX, dialY;
    private final TextPaint fit = new TextPaint();
    private String playingCorner, playingBottom;
    private float playingCornerWidth, playingBottomWidth, cornerCap, bottomCap, cornerBase;
    // The bars before what's playing move on every frame (drawn over the recorded text, which stays still).
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Recording content = Recording.create("clock");     // without photos: the clock on a dark background
    private final Recording chrome = Recording.create("corner");     // date, weather, prices and the clock's shadow
    private final Matrix matrix = new Matrix();
    private final float[] placeA = new float[3], placeB = new float[3];
    private final Paint photoPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint black = new Paint();
    private final Set<String> failed = new HashSet<>();     // Recs.key: a movie and a series can have the same ID
    private boolean running, dirty = true, chromeDirty = true;
    private boolean fallback;       // the clock on black (no photos)
    private boolean decoding;
    private int generation, slides;
    private Slide current, incoming, prepared;
    private long startedAt, firstAt, lastFrame;
    private int w, h;
    private float k = 1;
    private long minute = -1;
    private String clock = "", date = "";
    private Paint datePaint, clockPaint, weatherPaint, weatherDim, quotePaint, stalePaint;
    private Paint cornerDate, cornerQuote, cornerStale, cornerClock, labelPaint, metaPaint, hintPaint;
    private TextPaint titlePaint;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (!clockPreview && musicSaver) playing.start();
            data.refreshIfStale();
            if(slideshowEnabled && !clockPreview && !showMusic()){
                recs.refreshIfStale();
                recs.prefetchAll();
            }
            dirty = true;
            chromeDirty = true;
            prepareNext();
            handler.postDelayed(this, 60_000);
        }
    };

    DreamView(Context c) {
        this(c, false);
    }

    private final boolean musicSaver=NeoPrefs.on(NeoPrefs.MUSIC_SAVER);
    private final AmbientSaver landscape;
    private final boolean slideshowEnabled;
    DreamView(Context c, boolean clockPreview) {
        super(c);
        landscape=!clockPreview && AmbientPrefs.enabled()?new AmbientSaver(c):null;
        slideshowEnabled=landscape==null && NeoPrefs.on(NeoPrefs.SLIDES);
        this.clockPreview = clockPreview || (landscape==null && !musicSaver && !slideshowEnabled);
        setWillNotDraw(false);
        movingArt=new AnimatedCover(this,NeoPrefs.ART_SAVER);
        rotationMs=SaverClock.interval(NeoPrefs.rotation(),clockPreview);
        data = HomeData.get(c);
        recs = Recs.get(c);
        playing = new NowPlaying.Watch(c, this::musicChanged);
        content.setUseCompositingLayer(true, null);
        black.setColor(0xFF000000);
    }

    private void musicChanged(){
        fitPlaying();
        onData();
        if(running && !showMusic())prepareNext();
        if(!automaticLyrics || !musicSaver || clockPreview)return;
        String title=playing.mediaTitle, artist=playing.trackArtist;
        long seconds=playing.durationMs()/1000;
        if(!running || !playing.visible() || TextUtils.isEmpty(title) || TextUtils.isEmpty(artist)
                || artist.trim().isEmpty() || title.length()>300 || artist.length()>300){
            cancelLookup();
            return;
        }
        String key=Recovery.trackKey(title,artist,seconds);
        if(key.equals(lyricKey)){if(lookup!=null)lookup.resumed();return;}
        cancelLookup();
        int token=lyricRequest;
        if(playing.paused)return;
        lyricKey=key;
        findingLyrics=true;
        diagnostics=null;
        lookup=LyricSources.search(title,artist,seconds,true,()->token==lyricRequest,()->playing.paused,(versions,status,complete)->{
            if(!running || token!=lyricRequest)return;
            syncedSong=SaverCue.timed(versions);
            findingLyrics=!complete && syncedSong==null;
            if(complete && syncedSong==null)
                LyricReport.stage(versions.isEmpty()?status:Ui.tr("No timed lines"));
            diagnostics=null;
            onData();
        });
    }

    void start() {
        if (running) return;
        running = true;
        runtime.start(null);
        if (worker.isShutdown()) worker = Executors.newSingleThreadExecutor();
        startedAt = clock();
        if(landscape!=null)landscape.start(worker,startedAt);
        lastFrame = 0;
        failed.clear();
        fallback = photos().isEmpty();
        showMs = !slideshowEnabled || clockPreview || Photos.picks(getContext()).isEmpty() ? SHOW_MS : Photos.slideSeconds(getContext()) * 1000L;
        data.addListener(this);
        data.refreshIfStale();
        if (!clockPreview && musicSaver) playing.start();
        if(slideshowEnabled && !clockPreview){
            recs.addListener(this);
            if(!showMusic()){
                recs.refreshIfStale();
                recs.prefetchAll();
            }
            Photos.importInbox(getContext(), () -> { if (running) prepareNext(); });
            prepareNext();
        }
        handler.postDelayed(tick, 60_000);
        Choreographer.getInstance().postFrameCallback(this);
        invalidate();
    }

    void stop() {
        if (!running) return;
        running = false;
        runtime.stop();
        generation++;
        decoding = false;
        Choreographer.getInstance().removeFrameCallback(this);
        handler.removeCallbacks(tick);
        playing.stop();
        if(landscape!=null)landscape.stop();
        music.release();musicVisible=false;
        movingArt.stop();
        cancelLookup();
        mini=false;
        dirty=true;
        data.removeListener(this);
        recs.removeListener(this);
        // The photos stay in GPU memory until the garbage collector runs: release them now (after the last frame).
        final java.util.Set<Bitmap> gone = new java.util.HashSet<>();
        for (Slide s : new Slide[] {current, incoming, prepared}) {
            if (s == null) continue;
            gone.add(s.image);
        }
        if (!gone.isEmpty()) handler.postDelayed(() -> { for (Bitmap b : gone) b.recycle(); }, 1000);
        current = incoming = prepared = null;
        slides = 0;
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        worker.shutdownNow();
    }

    @Override public void onData() {
        dirty = true;
        chromeDirty = true;
        invalidate();
    }

    @Override public void onRecs() {
        if (running) prepareNext();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        w = width;
        h = height;
        k = w / 1920f;
        content.setPosition(0, 0, w, h);
        chrome.setPosition(0, 0, w, h);
        // Without photos (the clock on a dark background).
        datePaint = Ui.text(Ui.semibold, 36 * k, Frames.YELLOW);
        datePaint.setTextAlign(Paint.Align.CENTER);
        clockPaint = Ui.numbers(Ui.bold, 260 * k, Frames.PAPER);
        clockPaint.setTextAlign(Paint.Align.CENTER);
        clockPaint.setLetterSpacing(-0.01f);
        weatherPaint = Ui.numbers(Ui.medium, 30 * k, 0xC7FFFFFF);
        weatherDim = Ui.numbers(Ui.regular, 28 * k, 0x80FFFFFF);
        quotePaint = Ui.numbers(Ui.medium, 24 * k, 0x99FFFFFF);
        stalePaint = Ui.text(Ui.regular, 20 * k, 0x59FFFFFF);
        stalePaint.setTextAlign(Paint.Align.CENTER);
        // With photos: the corner (date, clock, prices) and the caption.
        cornerDate = Ui.numbers(Ui.semibold, 30 * k, 0xEBFFFFFF);
        cornerQuote = Ui.numbers(Ui.regular, 23 * k, 0xC7FFFFFF);
        cornerStale = Ui.text(Ui.medium, 21 * k, 0x99FFFFFF);
        cornerClock = Ui.numbers(Ui.bold, CLOCK_SIZE * k, Frames.PAPER);
        labelPaint = Ui.text(Ui.semibold, 25 * k, Frames.YELLOW);
        labelPaint.setLetterSpacing(0.1f);
        titlePaint = new TextPaint(Ui.text(Ui.bold, 76 * k, 0xFFFFFFFF));
        titlePaint.setLetterSpacing(0.005f);
        metaPaint = Ui.text(Ui.medium, 29 * k, 0xC7FFFFFF);
        hintPaint = Ui.text(Ui.regular, 24 * k, 0x99FFFFFF);
        metaPaint.setLetterSpacing(0.014f);
        Symbols.warmWeather(getContext(), 30 * k);   // the corner's
        Symbols.warmWeather(getContext(), 32 * k);   // under the clock
        fitPlaying();
        dirty = true;
        chromeDirty = true;
        for (Slide s : new Slide[] {current, incoming, prepared}) if (s != null) recordCaption(s);
    }

    // MARK: - Photos

    /** Your photos when they are on, otherwise the picks'. */
    private List<Recs.Pick> photos() {
        if (clockPreview || !slideshowEnabled) return java.util.Collections.emptyList();
        List<Recs.Pick> mine = Photos.picks(getContext());   // empty when off, or when My Photos leaves them all out
        return mine.isEmpty() ? recs.showcase() : mine;
    }

    /** Loads the next photo in the background (one at a time); once ready, it comes in at the right moment. */
    private void prepareNext() {
        if (!running || decoding || prepared != null || clockPreview || !slideshowEnabled || showMusic()) return;
        List<Recs.Pick> list = photos();
        if (list.isEmpty()) return;
        Slide last = incoming != null ? incoming : current;
        int start = 0;
        if (last != null) {
            for (int i = 0; i < list.size(); i++) {
                if (Recs.key(list.get(i)).equals(Recs.key(last.pick))) {
                    start = i + 1;
                    break;
                }
            }
        }
        // Shuffled (My Photos): from anywhere but the one showing, so the same photo never comes twice in a row.
        if (list.size() > 2 && list.get(0).photo != null && Photos.shuffled(getContext())) {
            start = (start + random.nextInt(list.size() - 1)) % list.size();
        }
        Recs.Pick pick = null;
        for (int i = 0; i < list.size() && pick == null; i++) {
            Recs.Pick p = list.get((start + i) % list.size());
            if (!failed.contains(Recs.key(p))) pick = p;
        }
        if (pick == null) {
            if (current == null) fallback = true;
            return;
        }
        if (last != null && Recs.key(pick).equals(Recs.key(last.pick))) {
            // Only one photo: the same one again, with a different motion.
            prepared = newSlide(pick, last.image, last.whole);
            return;
        }
        File file = pick.photo != null ? (pick.photo.exists() ? pick.photo : null) : recs.readyImage(pick);
        if (file == null) {
            failed.add(Recs.key(pick));   // the image is gone from disk: try the next one
            prepareNext();
            return;
        }
        decoding = true;
        final int gen = generation;
        final Recs.Pick chosen = pick;
        worker.execute(() -> {
            Bitmap image = null;
            float[] light = new float[2];
            // Your portraits and panoramas whole, on black; the picks' photos and yours that fill (Photos.fills: they
            // lose little) fill the screen
            boolean whole = false;
            try {
                if (chosen.photo != null) {
                    android.graphics.BitmapFactory.Options size = new android.graphics.BitmapFactory.Options();
                    size.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeFile(file.getPath(), size);
                    whole = !Photos.fills(size.outWidth, size.outHeight);
                }
                Bitmap raw = Backdrop.photo(file, PW, PH, light, whole ? 0xFF000000 : 0);
                image = Backdrop.gpu(withScrims(raw, chosen.photo == null, light[0], light[1]));
            } catch (Exception | OutOfMemoryError e) {
                AppLog.w("screensaver: photo for “" + (chosen.photo != null ? chosen.photo.getName() : chosen.title) + "”: " + e.getMessage());
            }
            final Bitmap ready = image;
            final boolean shownWhole = whole;
            handler.post(() -> {
                if (gen != generation) {
                    // The screensaver closed while the photo was loading: free the memory right away.
                    if (ready != null) ready.recycle();
                    return;
                }
                decoding = false;
                if (ready == null) {
                    failed.add(Recs.key(chosen));
                    prepareNext();
                    return;
                }
                prepared = newSlide(chosen, ready, shownWhole);
                invalidate();
            });
        });
    }

    private Slide newSlide(Recs.Pick pick, Bitmap image, boolean whole) {
        Slide s = new Slide(pick, image, whole, slides++);
        if (w > 0) recordCaption(s);
        return s;
    }

    /** The prepared photo goes on screen when its turn comes (the first one right away; the others every 30 s). */
    private void advance(long up) {
        if (current == null) {
            if (prepared == null) return;
            current = prepared;
            prepared = null;
            current.startedAt = up;
            firstAt = up;
            prepareNext();
            return;
        }
        if (incoming == null && prepared != null && up >= current.startedAt + showMs) {
            incoming = prepared;
            prepared = null;
            incoming.startedAt = up;
            return;
        }
        if (incoming != null && up >= incoming.startedAt + FADE_MS) {
            Slide old = current;
            current = incoming;
            incoming = null;
            if (old.image != current.image) {
                // Wait until the last frame displaying the old slide has finished.
                handler.postDelayed(old.image::recycle, 1000);
            }
            prepareNext();
        }
    }

    /**
     * Photo position and scale now: zoom from 1 to 1.1 (or back) and a pan toward a corner, never showing an edge. Your
     * portraits and panoramas stay still, whole.
     */
    private void place(Slide s, long up, float[] out) {
        float u = Ui.clamp((up - s.startedAt) / (float) (showMs + FADE_MS));
        float f = s.whole ? 0 : s.zoomIn ? u : 1 - u;
        float z = 1 + ZOOM * f;
        float rx = w * (z - 1) / 2, ry = h * (z - 1) / 2;
        out[0] = rx * (s.panX * f - 1);
        out[1] = ry * (s.panY * f - 1);
        out[2] = (float) w / s.image.getWidth() * z;
    }

    private void drawPhoto(Canvas c, Slide s, float[] place, float alpha) {
        if (alpha <= 0.004f) return;
        matrix.setScale(place[2], place[2]);
        matrix.postTranslate(place[0], place[1]);
        photoPaint.setAlpha(Math.round(255 * Math.min(1, alpha)));
        c.drawBitmap(s.image, matrix, photoPaint);
    }

    // MARK: - Frames: 20 per second, locked to every 3rd display frame (60 Hz)
    // Motion is slow (under half a pixel per frame). Measured on the TV: ~4 ms of GPU per frame of ours, but drawing
    // every frame, it only reaches ~50 fps (the system also composites the UI on the GPU); at 20 there's room to spare.

    @Override public void doFrame(long frameTimeNanos) {
        if (!running) return;
        boolean moving=landscape!=null?(landscape.moving() || showMusic() && !playing.paused && syncedSong!=null):
                showMusic()?!playing.paused:current!=null;
        NeoPerformance effective=runtime.calm()?NeoPerformance.SAVE:profile;
        long now=clock();
        long interval=NeoLoad.ambientInterval(moving?effective.musicNs:effective.idleNs,
                moving,idleSaver,landscape!=null && landscape.still(now,now-startedAt,runtime.calm()));
        if (frameTimeNanos - lastFrame >= interval) {
            lastFrame = frameTimeNanos;
            invalidate();
        }
        // Wake a little early so the next eligible vsync retains the selected frame rate.
        long remaining=interval-(frameTimeNanos-lastFrame);
        Choreographer.getInstance().postFrameCallbackDelayed(this,Math.max(0,remaining/1_000_000L-18));
    }

    /** The clock that drives the animations. */
    private long clock() {
        long up = SystemClock.uptimeMillis();
        return up;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (w == 0) return;
        long up = clock();
        sceneShade=0;
        music.calm=ambient.calm=runtime.calm() || MaterialStyle.enabled() && MaterialStyle.motion()==1;
        drawScene(canvas,up);
        int dim=SaverClock.shade(up-startedAt,dimMode);
        if(nightMode && NeoTimes.night(System.currentTimeMillis()))dim=Math.max(dim,82);
        sceneDim=dim;
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        weatherVisual.banner(canvas,k,data.local,true);
        if(sceneShade>0)canvas.drawColor(sceneShade<<24);
        if(sceneDim>0)canvas.drawColor(sceneDim<<24);
    }

    private void drawScene(Canvas canvas,long up){
        long now = System.currentTimeMillis();
        if (now / 60_000 != minute) {
            minute = now / 60_000;
            clock = SaverClock.time(Ui.clock(now));
            date = Ui.date(now);
            dirty = true;
            chromeDirty = true;
        }
        if (clockPreview) {
            drawFallback(canvas, up, now, 1);
            return;
        }
        boolean session=showMusic();
        long elapsed=SystemClock.elapsedRealtime();
        boolean clockWithPlayer=session && SaverCue.mini(elapsed,playing.pausedSince,pauseDelayMs);
        if(landscape!=null && running){
            landscape.draw(canvas,k,up,up-startedAt,clock,data.weather,playing,session && !clockWithPlayer,syncedSong,findingLyrics,music.calm);
            if(session && syncedSong!=null && !playing.paused && diagnostics==null){
                diagnostics="Ambient";LyricReport.stage(syncedSong.source+Ui.tr(" · Synced lyrics in Ambient"));
            }
            return;
        }
        if(clockWithPlayer!=mini){mini=clockWithPlayer;dirty=true;}
        boolean visible=session && !mini && running;
        if(musicVisible && !visible){music.release();movingArt.stop();}
        if(musicVisible!=visible){musicVisible=visible;dirty=true;}
        if (session) {
            double phase = 2 * Math.PI * (up - startedAt) / (1000 * DRIFT_PERIOD_S);
            float dx = (float) (40 * k * Math.sin(phase)), dy = (float) (26 * k * Math.sin(2 * phase + 0.7));
            if(mini){
                drawFallback(canvas,up,now,1);
            }else{
                if(running && !runtime.low())movingArt.select(playing);
                else movingArt.stop();
                music.draw(canvas,k,dx,dy,playing,up,up-startedAt,clock,date,data.weather,dirty,syncedSong,findingLyrics,movingArt);
                if(syncedSong!=null && !playing.paused && !music.reason.equals(diagnostics)){
                    diagnostics=music.reason;
                    LyricReport.stage(syncedSong.source+" · "+diagnostics+" · "+LyricFlow.clock(playing.positionMs()));
                }
                dirty=false;
            }
            sceneShade=SaverCue.shade(elapsed,playing.pausedSince,pauseDelayMs);
            return;
        }
        if (running) advance(up);

        float first = current == null ? 0 : fadeIn(up - firstAt, FIRST_MS);
        if (current == null || first < 1) {
            if (fallback) drawFallback(canvas, up, now, current == null ? 1 : 1 - first);
            else canvas.drawRect(0, 0, w, h, black);
        }
        if (current == null) return;
        if (fallback && first >= 1) fallback = false;

        place(current, up, placeA);
        float e = incoming == null ? 0 : fadeIn(up - incoming.startedAt, FADE_MS);
        drawPhoto(canvas, current, placeA, first);
        if (incoming != null) {
            place(incoming, up, placeB);
            drawPhoto(canvas, incoming, placeB, e);
        }

        if (chromeDirty) recordChrome();
        chrome.setAlpha(first);
        chrome.draw(canvas);
        if (playingCorner != null) {
            float x = RIGHT * k - playingCornerWidth - cornerCap * 0.6f - NowPlaying.barsWidth(cornerCap);
            drawBars(canvas, x, cornerBase, cornerCap, cornerQuote.getColor(), first);
        }
        drawCaptions(canvas, up);
    }

    /** What an app is playing, cut to fit the corner and the bottom line: once per title, not while recording. */
    private void fitPlaying() {
        String now = playing.text;
        if (now == null || quotePaint == null) {
            playingCorner = playingBottom = null;
            return;
        }
        fit.set(cornerQuote);
        playingCorner = TextUtils.ellipsize(now, fit, 860 * k, TextUtils.TruncateAt.END).toString();
        playingCornerWidth = cornerQuote.measureText(playingCorner);
        fit.set(quotePaint);
        playingBottom = TextUtils.ellipsize(now, fit, w - 2 * MARGIN * k - 60 * k, TextUtils.TruncateAt.END).toString();
        playingBottomWidth = quotePaint.measureText(playingBottom);
        cornerCap = Ui.cap(cornerQuote);
        bottomCap = Ui.cap(quotePaint);
        cornerBase = (CLOCK_TOP + Ui.cap(cornerClock) / k + QUOTES_GAP) * k;
    }

    private void drawBars(Canvas c, float x, float base, float cap, int color, float alpha) {
        barPaint.setColor(Ui.alpha(color, alpha));
        NowPlaying.drawBars(c, x, base, cap, barPaint, true, barRect);
    }

    private static float fadeIn(long elapsed, long duration) {
        float t = Ui.clamp(elapsed / (float) duration);
        return t * t * (3 - 2 * t);
    }

    /**
     * Black scrims where there is text, stronger where the photo is bright, painted once onto the photo itself (in the
     * background): each frame draws only the photo (the TV's GPU feels every full-screen layer). With the slow zoom,
     * they move a little along with the photo, which makes no difference to the text.
     */
    private static Bitmap withScrims(Bitmap photo, boolean withCaption, float lightCaption, float lightClock) {
        int w = photo.getWidth(), h = photo.getHeight();
        Canvas c = new Canvas(photo);
        Paint p = new Paint(Paint.DITHER_FLAG);
        float caption = withCaption ? scrimStrength(lightCaption, 0.5f) : 0, corner = scrimStrength(lightClock, 0.42f);
        p.setShader(new LinearGradient(0, h, 0, h * 0.42f,
                new int[] {black(0.55f * caption), black(0.33f * caption), black(0.11f * caption), 0},
                new float[] {0, 0.35f, 0.7f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, h * 0.42f, w, h, p);
        RadialGradient around = new RadialGradient(0, h, w * 0.7f,
                new int[] {black(caption), black(0.55f * caption), black(0.15f * caption), 0},
                new float[] {0, 0.4f, 0.72f, 1}, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(1, 0.62f, 0, h);
        around.setLocalMatrix(m);
        p.setShader(around);
        c.drawRect(0, h - w * 0.7f * 0.62f, w * 0.7f, h, p);
        p.setShader(new LinearGradient(0, 0, 0, h * 0.3f, new int[] {black(0.3f), black(0.075f), 0},
                new float[] {0, 0.45f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h * 0.3f, p);
        float cx = w * 0.86f, cy = h * 0.15f;
        RadialGradient clockSide = new RadialGradient(cx, cy, w * 0.36f,
                new int[] {black(corner), black(0.6f * corner), black(0.15f * corner), 0},
                new float[] {0, 0.42f, 0.75f, 1}, Shader.TileMode.CLAMP);
        Matrix mc = new Matrix();
        mc.setScale(1, 0.72f, cx, cy);
        clockSide.setLocalMatrix(mc);
        p.setShader(clockSide);
        c.drawRect(w * 0.5f, 0, w, cy + w * 0.36f * 0.72f, p);
        return photo;
    }

    private static int black(float a) {
        return Math.round(Math.max(0, Math.min(1, a)) * 255) << 24;
    }

    private static float scrimStrength(float light, float base) {
        return Math.max(base - 0.1f, Math.min(0.78f, base + (light - 0.3f) * 0.9f));
    }

    // MARK: - Corner: date and weather, clock, prices

    private void recordChrome() {
        Canvas c = chrome.beginRecording(w, h);
        try {
            float right = RIGHT * k;
            float x = right;
            HomeData.Weather wx = data.weather;
            if (!Double.isNaN(wx.temp) && Prefs.weather()) {
                String temp = HomeData.degrees(wx.temp);
                float tw = cornerDate.measureText(temp);
                c.drawText(temp, x - tw, DATE_BASE * k, cornerDate);
                x -= tw + 10 * k;
                String symbol = Symbols.weather(wx.code, wx.isDay);
                float size = 30 * k, sw = Symbols.width(getContext(), symbol, size);
                Symbols.draw(getContext(), c, symbol, x - sw / 2, DATE_BASE * k - Ui.halfCap(cornerDate), size, 0xEBFFFFFF);
                x -= sw + 26 * k;
            }
            c.drawText(date, x - cornerDate.measureText(date), DATE_BASE * k, cornerDate);

            cornerClock.getTextBounds(clock, 0, clock.length(), clockBounds);
            float clockX = right - clockBounds.right, baseline = CLOCK_TOP * k - clockBounds.top;
            cornerClock.setColor(Frames.BLACK);
            c.drawText(clock, clockX + 5 * k, baseline + 5 * k, cornerClock);
            cornerClock.setColor(Frames.PAPER);
            c.drawText(clock, clockX, baseline, cornerClock);

            // Compact prices under the clock, right-aligned.
            float base = (CLOCK_TOP + Ui.cap(cornerClock) / k + QUOTES_GAP) * k;
            float cap = Ui.cap(cornerQuote), gap = 7 * k, spacing = 26 * k;
            int[] coins = HomeData.active();
            int n = playingCorner != null ? 0 : HomeData.coinCount();   // what an app is playing takes their place
            if (playingCorner != null) c.drawText(playingCorner, right - playingCornerWidth, base, cornerQuote);
            String[] values = new String[n];
            float[] glyphs = new float[n];
            float total = spacing * (n - 1);
            for (int i = 0; i < n; i++) {
                values[i] = HomeData.compact(data.prices[coins[i]]);
                glyphs[i] = Glyphs.width(getContext(), HomeData.COINS[coins[i]], cap);
                total += glyphs[i] + gap + cornerQuote.measureText(values[i]);
            }
            float qx = right - total;
            for (int i = 0; i < n; i++) {
                Glyphs.coin(getContext(), c, HomeData.COINS[coins[i]], qx + glyphs[i] / 2, base - cap / 2, cap, 0xA6FFFFFF);
                qx += glyphs[i] + gap;
                c.drawText(values[i], qx, base, cornerQuote);
                qx += cornerQuote.measureText(values[i]) + spacing;
            }
            String stale = HomeData.staleness(data.pricesAt, 5 * 60_000L);
            if (!stale.isEmpty() && n > 0) c.drawText(stale, right - total - 24 * k - cornerStale.measureText(stale), base, cornerStale);
        } finally {
            chrome.endRecording();
        }
        chromeDirty = false;
    }

    // MARK: - Photo caption (bottom left)

    private void recordCaption(Slide s) {
        Canvas c = s.caption.beginRecording(w, h);
        try {
            if (s.pick.photo != null) return;   // your photos have no caption
            // With the hint, the caption moves up a line: the hint takes the meta's place, 72 px from the bottom edge.
            boolean hint = Prefs.saverWatch() && s.pick.pkg != null;
            float x = MARGIN * k, metaBase = (META_BASE - (hint ? 44 : 0)) * k, titleBase = metaBase - 58 * k;
            String title = s.pick.title == null ? "" : s.pick.title;
            StaticLayout t = StaticLayout.Builder.obtain(title, 0, title.length(), titlePaint, Math.round(TITLE_W * k))
                    .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false).build();
            float originY = titleBase - t.getLineBaseline(t.getLineCount() - 1);
            float capTop = originY + t.getLineBaseline(0) - Ui.cap(titlePaint);
            c.drawText(Recs.periodLabel(), x, capTop - 30 * k, labelPaint);
            c.save();
            c.translate(x - Ui.leftBearing(titlePaint, title), originY);
            t.draw(c);
            c.restore();
            if (s.pick.meta != null && !s.pick.meta.isEmpty()) c.drawText(s.pick.meta, x, metaBase, metaPaint);
            if (hint) {
                ArrowIcons.line(c,Ui.trf("Press OK to watch on {app} · any other button to close", "app", Recs.serviceName(s.pick)),
                        x, META_BASE * k,w-x-64*k,hintPaint);
            }
        } finally {
            s.caption.endRecording();
        }
        s.caption.setPosition(0, 0, w, h);
    }

    private boolean showMusic() {
        return musicSaver && playing.visible() && !TextUtils.isEmpty(playing.mediaTitle);
    }

    /** The title whose caption shows, if it has an app on the TV; null for your photos and the clock. */
    private Recs.Pick watchable() {
        if (landscape!=null || showMusic()) return null;
        Slide s = incoming != null && SystemClock.uptimeMillis() - incoming.startedAt > 1300 ? incoming : current;
        return s == null || s.pick.photo != null || s.pick.pkg == null ? null : s.pick;
    }

    /** OK with Watch from the screensaver on: the title opens in its app, as its card does on the home screen. */
    boolean watch() {
        Recs.Pick p = watchable();
        if (p == null) return false;
        boolean opened = HomeApps.open(getContext(), HomeApps.app(p.pkg, Recs.serviceName(p), p.link), null);
        if (!opened) AppLog.w("screensaver: couldn't open “" + p.title + "” in " + p.pkg);
        return opened;
    }

    /** The caption fades out fast; the new one rises in once the photo has partly changed (like the home screen). */
    private void drawCaptions(Canvas c, long up) {
        if (incoming == null) {
            float a = current.startedAt == firstAt ? fadeIn(up - firstAt - 700, 900) : 1;
            current.caption.setAlpha(a);
            current.caption.setTranslationY(14 * k * (1 - a));
            current.caption.draw(c);
            return;
        }
        long t = up - incoming.startedAt;
        float out = 1 - Ui.clamp(t / 500f);
        if (out > 0.004f) {
            current.caption.setAlpha(out);
            current.caption.setTranslationY(0);
            current.caption.draw(c);
        }
        float in = fadeIn(t - 1300, 900);
        if (in > 0.004f) {
            incoming.caption.setAlpha(in);
            incoming.caption.setTranslationY(14 * k * (1 - in));
            incoming.caption.draw(c);
        }
    }

    // MARK: - Without photos: the big clock on a dark background

    private void drawFallback(Canvas canvas, long up, long now, float alpha) {
        float t = (up - startedAt) / 1000f;
        int layout=SaverClock.layout(up-startedAt,rotationMs);
        if(layout!=clockLayout){clockLayout=layout;dirty=true;}
        if (dirty) {
            HomeData.Weather wx = data.weather;
            neoClock = Prefs.weather() && !Double.isNaN(wx.temp) && HomeData.coinCount() == 0;
            Canvas rc = content.beginRecording(w, h);
            try {
                boolean forecast=neoClock && SaverClock.showForecast(forecastMode,mini)
                        && !wx.hours.isEmpty() && wx.hours.get(wx.hours.size()-1)>now;
                // Shrink only when both lower rows are visible. Apply the same transform to the
                // recording and the animated weather and colon so all three drift together.
                boolean compact=mini && (forecast || !neoClock);
                dialScale=compact?.85f:1f;
                dialX=compact?144*k:0;
                dialY=compact?-42*k:neoClock && !forecast?(mini?8:136)*k:0;
                rc.save();
                rc.translate(dialX,dialY);
                rc.scale(dialScale,dialScale);
                if (neoClock) ambient.record(rc, getContext(), k, clock, date, wx, now,forecast,clockLayout);
                else drawContent(rc);
                rc.restore();
                if(mini){
                    rc.save();rc.scale(k,k);
                    if(!compact)rc.scale(1.17f,1.17f,960,850);
                    music.drawMini(rc,playing,neoClock?ambient.accent():NeoHome.SUN);
                    rc.restore();
                }
            } finally {
                content.endRecording();
            }
            dirty = false;
        }
        double phase = 2 * Math.PI * t / DRIFT_PERIOD_S;
        float dx = (float) (40 * k * Math.sin(phase)), dy = (float) (26 * k * Math.sin(2 * phase + 0.7));
        canvas.drawColor(neoClock ? ambient.background() : Frames.BLACK);
        if(neoClock){
            ambient.sky(canvas,k,t,alpha);
            alpha*=SaverClock.visibility(up-startedAt,rotationMs);
        }
        content.setTranslationX(dx);
        content.setTranslationY(dy);
        content.setAlpha(alpha);
        content.draw(canvas);
        if (neoClock) {
            ambient.animate(canvas,k*dialScale,dx+dialX,dy+dialY,t,alpha);
            return;
        }
        if (playingBottom != null) {
            float bars = NowPlaying.barsWidth(bottomCap) + bottomCap * 0.6f;
            drawBars(canvas, w / 2f - (bars + playingBottomWidth) / 2 + dx, h - 92 * k + dy, bottomCap, quotePaint.getColor(), alpha);
        }
    }

    private void drawContent(Canvas c) {
        float cx = w / 2f;
        float clockCap = Ui.cap(clockPaint);
        float clockBase = h * 0.5f + clockCap / 2 - 10 * k;
        c.drawText(date, cx, clockBase - clockCap - 34 * k, datePaint);
        Frames.line(c, clock, cx, clockBase, w - 2 * MARGIN * k, clockPaint);

        // Weather: symbol, temperature, high and low, centered under the clock.
        HomeData.Weather wx = data.weather;
        if (!Double.isNaN(wx.temp) && Prefs.weather()) {
            float base = clockBase + 76 * k;
            String symbol = Symbols.weather(wx.code, wx.isDay);
            String now = HomeData.degrees(wx.temp);
            if (wx != rangeWeather || Ui.generation != rangeGeneration || Prefs.version != rangePrefs) {
                range = HomeData.highLow(wx, "  ");
                rangeWeather = wx;
                rangeGeneration = Ui.generation;
                rangePrefs = Prefs.version;
            }
            float sw = Symbols.width(getContext(), symbol, 32 * k);
            float width = sw + 12 * k + weatherPaint.measureText(now) + 18 * k + weatherDim.measureText(range);
            float x = cx - width / 2;
            Symbols.draw(getContext(), c, symbol, x + sw / 2, base - Ui.halfCap(weatherPaint), 32 * k, 0xC7FFFFFF);
            x += sw + 12 * k;
            c.drawText(now, x, base, weatherPaint);
            x += weatherPaint.measureText(now) + 18 * k;
            c.drawText(range, x, base, weatherDim);
        }

        // Prices near the bottom edge: small white logo + value, all four on one line.
        float cap = Ui.cap(quotePaint), spacing = 56 * k, gap = 10 * k;
        int[] coins = HomeData.active();
        String[] values = new String[playingBottom != null ? 0 : HomeData.coinCount()];
        float total = spacing * (values.length - 1);
        if (playingBottom != null) {
            float bars = NowPlaying.barsWidth(bottomCap) + bottomCap * 0.6f;
            c.drawText(playingBottom, cx - (bars + playingBottomWidth) / 2 + bars, h - 92 * k, quotePaint);
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = HomeData.price(data.prices[coins[i]]);
            total += Glyphs.width(getContext(), HomeData.COINS[coins[i]], cap) + gap + quotePaint.measureText(values[i]);
        }
        float x = cx - total / 2, base = h - 92 * k;
        for (int i = 0; i < values.length; i++) {
            float gw = Glyphs.width(getContext(), HomeData.COINS[coins[i]], cap);
            Glyphs.coin(getContext(), c, HomeData.COINS[coins[i]], x + gw / 2, base - cap / 2, cap, 0x80FFFFFF);
            x += gw + gap;
            c.drawText(values[i], x, base, quotePaint);
            x += quotePaint.measureText(values[i]) + spacing;
        }
        String stale = HomeData.staleness(data.pricesAt, 5 * 60_000L);
        if (!stale.isEmpty() && values.length > 0) {
            if (!stale.equals(staleFor) || Ui.generation != staleGeneration) {
                staleLine = Ui.trf("prices from {ago}", "ago", stale);
                staleFor = stale;
                staleGeneration = Ui.generation;
            }
            c.drawText(staleLine, cx, base + 38 * k, stalePaint);
        }
    }
}
