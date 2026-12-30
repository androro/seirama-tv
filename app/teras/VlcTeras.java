package app.seirama.tv;

import android.content.Context;
import android.net.Uri;
import android.view.Surface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IVLCVout;

/** Optional video-only RTSP backend for the ARMv7 stick. */
final class VlcTeras implements TerasView.Engine {
    private static final ExecutorService REAPER = Executors.newSingleThreadExecutor();
    private LibVLC vlc;
    private MediaPlayer player;
    private Surface surface;

    @Override public void prepare(Context c) {
        // Check the ABI before LibVLC's own loader, which terminates the process on mismatch.
        System.loadLibrary("c++_shared");
        System.loadLibrary("vlc");
        System.loadLibrary("vlcjni");
        vlc = new LibVLC(c, new ArrayList<>(Arrays.asList("--quiet", "--no-audio", "--no-spu",
                "--no-video-title-show", "--rtsp-tcp", "--network-caching=550")));
        player = new MediaPlayer(vlc);
    }

    @Override public void start(Surface target, int w, int h, TerasCamera account, String url, Runnable error) {
        surface = target;
        IVLCVout out = player.getVLCVout();
        out.setVideoSurface(target, null);
        out.setWindowSize(w, h);
        out.attachViews();
        player.setEventListener(event -> {
            if (event.type == MediaPlayer.Event.EncounteredError || event.type == MediaPlayer.Event.EndReached) error.run();
        });
        Media media = new Media(vlc, Uri.parse(url));
        try {
            media.setHWDecoderEnabled(true, false);
            media.addOption(":no-audio");
            media.addOption(":rtsp-tcp");
            media.addOption(":rtsp-user=" + account.user);
            media.addOption(":rtsp-pwd=" + account.password);
            player.setMedia(media);
        } finally { media.release(); }
        player.play();
    }

    @Override public void resize(int w, int h) {
        if (player != null && surface != null) player.getVLCVout().setWindowSize(w, h);
    }

    @Override public void close() {
        MediaPlayer old = player;
        LibVLC lib = vlc;
        Surface video = surface;
        player = null;
        vlc = null;
        surface = null;
        if (old != null) {
            old.setEventListener(null);
            old.getVLCVout().detachViews();
        }
        REAPER.execute(() -> {
            try {
                if (old != null) { old.stop(); old.release(); }
                if (lib != null) lib.release();
            } catch (RuntimeException | LinkageError ignored) {
            } finally { if (video != null) video.release(); }
        });
    }
}
