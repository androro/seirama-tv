package app.seirama.tv;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What any app is playing (title, artist or channel, the app), from the media session each app publishes for the remote's
 * play/pause and the Assistant: one way for music, videos, radio and live streams alike. Reading the sessions needs this
 * notification listener allowed by the user in setup or Settings; it never reads a
 * notification and asks the system to unbind it at once, so no process stays up for it.
 */
public class NowPlaying extends NotificationListenerService {

    @Override public void onListenerConnected() {
        requestUnbind();
    }

    private static final float[] STILL = {0.55f, 1, 0.75f}, PERIOD_MS = {170, 230, 200};

    /** The bars' width for text of this cap height (drawBars). */
    static float barsWidth(float cap) {
        return cap * 1.12f;
    }

    /** Three level bars before the title, standing on its baseline, `cap` tall: still, or bouncing like a level meter. */
    static void drawBars(Canvas c, float x, float base, float cap, Paint p, boolean moving, RectF r) {
        long t = SystemClock.uptimeMillis();
        for (int i = 0; i < 3; i++) {
            float level = moving ? 0.3f + 0.7f * Math.abs((float) Math.sin(t / PERIOD_MS[i] + i * 1.3f)) : STILL[i];
            float bx = x + i * cap * 0.42f;
            r.set(bx, base - cap * level, bx + cap * 0.28f, base);
            c.drawRoundRect(r, cap * 0.14f, cap * 0.14f, p);
        }
    }

    static ComponentName component(Context c) {
        return new ComponentName(c, NowPlaying.class);
    }

    /** Whether Android lets us read the sessions: our listener is allowed. */
    static boolean allowed(Context c) {
        try {
            c.getSystemService(MediaSessionManager.class).getActiveSessions(component(c));
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }


    /** A screen's watch: start() when it shows, stop() when it's hidden. text is null while nothing plays. */
    static final class Watch implements MediaSessionManager.OnActiveSessionsChangedListener {
        private final Context context;
        private final Runnable changed;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final List<MediaController> controllers = new ArrayList<>();
        private final Map<String, String> labels = new HashMap<>();   // some players report every second
        // Players often publish state and artwork in the same dispatch. Read one consistent snapshot.
        private final Runnable refresh=this::update;
        private boolean pendingRefresh,metadataDirty=true;
        // Keep only the selected session's metadata. Playback ticks otherwise
        // parcel the entire album bitmap through Android on every update.
        private MediaMetadata cachedMetadata;
        private void scheduleUpdate(){
            if(on && !pendingRefresh)pendingRefresh=handler.post(refresh);
        }
        private final MediaController.Callback callback = new MediaController.Callback() {
            @Override public void onPlaybackStateChanged(PlaybackState state) { scheduleUpdate(); }
            @Override public void onMetadataChanged(MediaMetadata metadata) { metadataDirty=true;scheduleUpdate(); }
            @Override public void onSessionDestroyed() { scheduleUpdate(); }
        };
        private boolean on;
        volatile String text;
        /** The title alone (the app's package when it gives none): the line's other parts can change every second. */
        volatile String title;
        // Prefer active playback, then the same paused session or the newest resumable one.
        private MediaController player;
        private PlaybackState playback;
        private long duration;
        boolean paused;
        long pausedSince=-1;
        String mediaTitle, source, trackArtist, trackAlbum;
        Bitmap artwork;

        boolean visible() { return player != null; }
        String appName() { return player == null ? null : labels.get(player.getPackageName()); }
        long durationMs() { return duration; }
        boolean playingIn(String pkg) {
            return player != null && !paused && player.getPackageName().equals(pkg);
        }

        boolean canToggle() {
            return playback != null && (playback.getActions() & (PlaybackState.ACTION_PLAY_PAUSE
                    | (paused ? PlaybackState.ACTION_PLAY : PlaybackState.ACTION_PAUSE))) != 0;
        }

        void toggle() {
            if (!canToggle() || player == null) return;
            try {
                if (paused) player.getTransportControls().play();
                else player.getTransportControls().pause();
            } catch (SecurityException ignored) { update(); }
        }

        boolean canSeek(){
            return player!=null && playback!=null && (playback.getActions() & PlaybackState.ACTION_SEEK_TO)!=0;
        }

        boolean seekTo(long at){
            if(!canSeek() || at<0 || duration>0 && at>=duration)return false;
            try{
                player.getTransportControls().seekTo(at);
                return true;
            }catch(RuntimeException unavailable){return false;}
        }

        boolean canSkip(int direction) {
            long action = direction < 0 ? PlaybackState.ACTION_SKIP_TO_PREVIOUS : PlaybackState.ACTION_SKIP_TO_NEXT;
            return player != null && playback != null && (playback.getActions() & action) != 0;
        }

        void skip(int direction) {
            if (!canSkip(direction)) return;
            try {
                if (direction < 0) player.getTransportControls().skipToPrevious();
                else player.getTransportControls().skipToNext();
            } catch (SecurityException ignored) { update(); }
        }

        long positionMs() {
            if (playback == null || playback.getPosition() < 0) return -1;
            long dt = playback.getLastPositionUpdateTime();
            float pos = playback.getPosition();
            if (dt > 0 && playback.getState() == PlaybackState.STATE_PLAYING)
                pos += Math.max(0L, SystemClock.elapsedRealtime() - dt) * playback.getPlaybackSpeed();
            return (long) pos;
        }

        float progress() {
            long pos = positionMs();
            return duration <= 0 || pos < 0 ? -1 : Ui.clamp((float)pos / duration);
        }

        Watch(Context c, Runnable changed) {
            context = c;
            this.changed = changed;
        }

        void start() {
            if (on || !Prefs.nowPlaying()) return;   // off in Home Settings: nothing watched at all
            MediaSessionManager m = context.getSystemService(MediaSessionManager.class);
            try {
                m.addOnActiveSessionsChangedListener(this, component(context), handler);
                on = true;
                onActiveSessionsChanged(m.getActiveSessions(component(context)));
            } catch (SecurityException e) {
                // Permission changes are confirmed in the UI. Do not undo a system revocation.
                if(on){m.removeOnActiveSessionsChangedListener(this);on=false;}
            }
        }

        void stop() {
            if (!on) return;
            on = false;
            context.getSystemService(MediaSessionManager.class).removeOnActiveSessionsChangedListener(this);
            onActiveSessionsChanged(null);
        }

        @Override public void onActiveSessionsChanged(List<MediaController> sessions) {
            for (MediaController mc : controllers) mc.unregisterCallback(callback);
            controllers.clear();
            metadataDirty=true;
            if (sessions != null && on) {
                for (MediaController mc : sessions) {
                    mc.registerCallback(callback, handler);
                    controllers.add(mc);
                }
            }
            update();
        }

        private void update() {
            if(pendingRefresh){pendingRefresh=false;handler.removeCallbacks(refresh);}
            String now = null, nowTitle = null;
            MediaMetadata metadata=null;
            MediaController next = null;
            PlaybackState stateNow = null;
            int best=0;
            for(MediaController mc:controllers){
                PlaybackState s=mc.getPlaybackState();
                if(s==null)continue;
                int state=s.getState();
                boolean same=player!=null && player.getSessionToken().equals(mc.getSessionToken());
                int priority=Recovery.priority(state==PlaybackState.STATE_PLAYING,
                        state==PlaybackState.STATE_BUFFERING || state==PlaybackState.STATE_CONNECTING,
                        state==PlaybackState.STATE_PAUSED,same,
                        (s.getActions() & (PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PLAY_PAUSE))!=0);
                if(priority<=best)continue;
                MediaMetadata candidate=same && !metadataDirty?cachedMetadata:null;
                if(priority==1 && (candidate=mc.getMetadata())==null)continue;
                next=mc;stateNow=s;metadata=candidate;best=priority;
                if(best==4)break;
            }
            long oldActions=playback==null?0:playback.getActions();
            long oldPosition=positionMs();
            boolean wasPaused = paused, couldToggle = canToggle();
            boolean samePlayer = player!=null && next!=null && player.getSessionToken().equals(next.getSessionToken());
            long oldDuration=duration;
            String oldArtist=trackArtist,oldAlbum=trackAlbum;
            String oldApp = appName();
            Bitmap oldArt = artwork;
            String oldSource = source, oldTitle = mediaTitle;
            if(next!=null && metadata==null)metadata=next.getMetadata();
            cachedMetadata=metadata;
            metadataDirty=false;
            player = next;
            playback = stateNow;
            paused = stateNow != null && stateNow.getState() == PlaybackState.STATE_PAUSED;
            artwork = null;
            trackAlbum = trackArtist = source = mediaTitle = null;
            duration = 0;
            if (next != null) {
                MediaMetadata m=metadata;
                MediaDescription d = m == null ? null : m.getDescription();
                String description = describe(next,d);
                CharSequence t = d == null ? null : d.getTitle();
                mediaTitle = TextUtils.isEmpty(t) ? next.getPackageName() : t.toString().trim();
                if (!paused) {
                    now = description;
                    nowTitle = now == null ? null : mediaTitle;
                }
                duration = m == null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
                if (m != null && !TextUtils.isEmpty(t)) {
                    trackAlbum = m.getString(MediaMetadata.METADATA_KEY_ALBUM);
                    trackArtist = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
                    if (TextUtils.isEmpty(trackArtist) && next.getPackageName().equals("com.spotify.tv.android")
                            && d != null && !TextUtils.isEmpty(d.getSubtitle())) trackArtist = d.getSubtitle().toString();
                }
                artwork = d == null ? null : d.getIconBitmap();
                source = d != null && !TextUtils.isEmpty(d.getSubtitle()) ? d.getSubtitle().toString() : labels.get(next.getPackageName());
            }
            // Keep the original pause time through artwork refreshes and position callbacks.
            // A dream often starts long after Pause was pressed.
            if(!paused) pausedSince=-1;
            else if(!wasPaused || !samePlayer || !Objects.equals(oldTitle,mediaTitle)){
                long at=stateNow.getLastPositionUpdateTime(), elapsed=SystemClock.elapsedRealtime();
                pausedSince=at>0 && at<=elapsed?at:elapsed;
            }
            if ((samePlayer || next==null && oldTitle==null) && oldActions==(stateNow==null?0:stateNow.getActions())
                    && (!paused || oldPosition==positionMs())
                    && Objects.equals(now, text) && Objects.equals(oldTitle, mediaTitle) && wasPaused == paused && Objects.equals(oldApp, appName())
                    && oldDuration==duration && Objects.equals(oldArtist,trackArtist) && Objects.equals(oldAlbum,trackAlbum)
                    && oldArt == artwork && Objects.equals(oldSource, source) && couldToggle == canToggle()) return;
            title = nowTitle;
            text = now;
            changed.run();
        }

        /** "Title · Artist · App": the parts the app gives, then its name; null when there's none of them. */
        private String describe(MediaController mc,MediaDescription d) {
            List<String> parts = new ArrayList<>();
            if (d != null && !TextUtils.isEmpty(d.getTitle())) parts.add(d.getTitle().toString().trim());
            if (d != null && !TextUtils.isEmpty(d.getSubtitle())) parts.add(d.getSubtitle().toString().trim());
            String app = labels.get(mc.getPackageName());
            if (app == null) {
                try {
                    PackageManager pm = context.getPackageManager();
                    app = pm.getApplicationLabel(pm.getApplicationInfo(mc.getPackageName(), 0)).toString();
                } catch (PackageManager.NameNotFoundException e) {
                    app = "";   // an app without a launcher icon is hidden from us (Android 11+): no name to show
                }
                labels.put(mc.getPackageName(), app);
            }
            if (!app.isEmpty() && !parts.contains(app)) parts.add(app);
            return parts.isEmpty() ? null : TextUtils.join(" · ", parts);
        }
    }
}
