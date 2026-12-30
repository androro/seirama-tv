package app.seirama.tv;

import android.app.ActivityManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.Window;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Only visible screens sample memory. All disk queries run off the render thread. */
final class NeoRuntime {
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final NeoLoad.Frames frames=new NeoLoad.Frames();
    private static final Window.OnFrameMetricsAvailableListener listener=(w,m,dropped)->
            frames.frame(m.getMetric(FrameMetrics.VSYNC_TIMESTAMP)/1000000L);
    private static final NeoLoad load=new NeoLoad();
    private static long lastSample;
    private static boolean saving;
    private final Runnable changed;
    private final Runnable next=this::poll;
    private Window watched;
    private boolean active,adaptive;
    private int generation;
    private final boolean nightMode=NeoPrefs.on(NeoPrefs.NIGHT);
    private boolean dark,limited;

    NeoRuntime(Runnable changed){this.changed=changed;}
    boolean low(){return limited;}
    boolean night(){return dark;}
    boolean calm(){return dark || limited;}
    void start(Window home){
        if(active)return;
        active=true;generation++;
        SmartCache.enabled=NeoPrefs.on(NeoPrefs.SMART);
        adaptive=NeoPrefs.on(NeoPrefs.ADAPT);
        limited=adaptive && saving;
        dark=nightMode && NeoTimes.night(System.currentTimeMillis());
        if(home!=null){
            frames.reset();
            try{home.addOnFrameMetricsAvailableListener(listener,UI);watched=home;}
            catch(RuntimeException ignored){}
        }
        if(adaptive || nightMode)UI.postDelayed(next,500);
    }
    void stop(){
        active=false;generation++;
        UI.removeCallbacks(next);
        if(watched!=null){
            try{watched.removeOnFrameMetricsAvailableListener(listener);}catch(RuntimeException ignored){}
            watched=null;
        }
    }
    private static ActivityManager.MemoryInfo memory(){
        try{
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
            Prefs.context().getSystemService(ActivityManager.class).getMemoryInfo(info);
            return info;
        }catch(RuntimeException ignored){return null;}
    }
    private static void sample(ActivityManager.MemoryInfo m){
        long now=SystemClock.elapsedRealtime();
        if(m==null || lastSample>0 && now-lastSample<4000)return;
        lastSample=now;
        saving=load.sample(m.totalMem,m.availMem,m.threshold,m.lowMemory);
    }
    private void poll(){
        if(!active)return;
        int token=generation;
        boolean read=adaptive;
        IO.execute(()->{
            ActivityManager.MemoryInfo info=read?memory():null;
            UI.post(()->{
                if(!active || token!=generation)return;
                sample(info);
                boolean low=adaptive && saving;
                boolean night=nightMode && NeoTimes.night(System.currentTimeMillis());
                if(limited!=low || night!=dark){
                    limited=low;dark=night;changed.run();
                }
                if(adaptive || nightMode)UI.postDelayed(next,adaptive?6000:15000);
            });
        });
    }
    static void monitor(android.content.Context context){
        SettingsPage dialog=SettingsPage.builder(context).setTitle(Ui.tr("Performance monitor"))
                .setMessage(Ui.tr("Reading TV status…")).setPositiveButton(Ui.tr("Close"),null).show();
        Runnable refresh=new Runnable(){
            long cpu=android.os.Process.getElapsedCpuTime(),time=SystemClock.elapsedRealtime();
            boolean first=true;
            @Override public void run(){
                if(!dialog.isShowing())return;
                long now=SystemClock.elapsedRealtime(),used=android.os.Process.getElapsedCpuTime();
                String use=first?Ui.tr("Measuring…"):String.format(Locale.US,Ui.tr("%.1f%% of one core"),100.0*(used-cpu)/Math.max(1,now-time));
                first=false;cpu=used;time=now;
                IO.execute(()->{
                    ActivityManager.MemoryInfo m=memory();
                    String cache=cacheInfo();
                    UI.post(()->{
                        if(!dialog.isShowing())return;
                        if(NeoPrefs.on(NeoPrefs.ADAPT))sample(m);
                        boolean low=NeoPrefs.on(NeoPrefs.ADAPT) && saving;
                        String fps=frames.sampled==0?Ui.tr("No samples yet"):frames.fps+" FPS · "+
                                Math.max(0,SystemClock.uptimeMillis()-frames.sampled)/1000+Ui.tr(" sec ago");
                        String ram=m==null?Ui.tr("Unavailable"):m.availMem/NeoLoad.MB+" / "+m.totalMem/NeoLoad.MB+" MB";
                        dialog.setMessage(Ui.tr("Selected mode   ")+Labels.value(NeoPrefs.performance().label)+
                                (low?Ui.tr("   •   Temporary power saver"):"")+Ui.tr("\nLast Home animation   ")+fps+
                                Ui.tr("\nAvailable RAM   ")+ram+Ui.tr("\nSeirama TV CPU   ")+use+"\n\n"+cache);
                        UI.postDelayed(this,2000);
                    });
                });
            }
        };
        dialog.setOnDismissListener(d->UI.removeCallbacks(refresh));
        refresh.run();
    }
    private static String cacheInfo(){
        try{
            File root=Prefs.context().getCacheDir();
            long lyrics=bytes(root,"lyricResults",".lyr"),translation=bytes(root,"translations-id",".idn"),
                    covers=bytes(root,"motion-art",".mp4");
            return String.format(Locale.US,Ui.tr("Music cache   %.2f / 36 MB\nLyrics   %.2f MB     Translation   %.2f MB\nAnimated covers   %.2f MB"),
                    (lyrics+translation+covers)/1048576d,lyrics/1048576d,translation/1048576d,covers/1048576d);
        }catch(RuntimeException ignored){return Ui.tr("Cache size unavailable");}
    }
    private static long bytes(File root,String folder,String suffix){
        File[] files=new File(root,folder).listFiles((d,n)->n.endsWith(suffix));
        long n=0;if(files!=null)for(File f:files)n+=f.length();
        return n;
    }
}
