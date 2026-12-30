package app.seirama.tv;

import android.net.Uri;
import android.view.Surface;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IVLCVout;

/** Private, local video only. No shared state or transport controls with the camera or music app. */
final class VlcCover implements AnimatedCover.Engine {
    private static final ExecutorService REAPER=Executors.newSingleThreadExecutor();
    private LibVLC library;
    private MediaPlayer player;
    private Surface surface;
    private boolean started;
    @Override public void open(File file,Surface target,int edge,boolean software,Runnable error){
        surface=target;
        System.loadLibrary("c++_shared");
        System.loadLibrary("vlc");
        System.loadLibrary("vlcjni");
        library=new LibVLC(Prefs.context().getApplicationContext(),new ArrayList<>(Arrays.asList(
                "--quiet","--no-audio","--no-spu","--no-video-title-show","--no-sub-autodetect-file")));
        MediaPlayer p=player=new MediaPlayer(library);
        IVLCVout out=p.getVLCVout();
        out.setVideoSurface(target,null);
        out.setWindowSize(edge,edge);
        out.attachViews();
        p.setEventListener(event->{
            if(player!=p)return;
            if(event.type==MediaPlayer.Event.EncounteredError)error.run();
            else if(event.type==MediaPlayer.Event.EndReached && started){
                try{p.stop();p.play();}catch(RuntimeException bad){error.run();}
            }
        });
        Media media=new Media(library,Uri.fromFile(file));
        try{
            media.setHWDecoderEnabled(!software,false);
            media.addOption(":demux=mp4");
            media.addOption(":no-audio");
            media.addOption(":no-spu");
            media.addOption(":input-repeat=65535");
            p.setMedia(media);
        }finally{media.release();}
    }
    @Override public void playing(boolean enabled){
        if(started==enabled || player==null)return;
        started=enabled;
        if(enabled)player.play();else player.pause();
    }
    @Override public void close(){
        MediaPlayer old=player;
        LibVLC engine=library;
        Surface output=surface;
        player=null;library=null;surface=null;started=false;
        if(old!=null){
            old.setEventListener(null);
            old.getVLCVout().detachViews();
        }
        REAPER.execute(()->{
            try{
                if(old!=null){old.stop();old.release();}
                if(engine!=null)engine.release();
            }catch(RuntimeException | LinkageError ignored){}
            finally{if(output!=null)output.release();}
        });
    }
}
