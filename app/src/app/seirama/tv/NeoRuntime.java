package app.seirama.tv;

import android.app.ActivityManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.Window;
import android.os.Debug;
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
    // Sample only our own UID. A TV can hide background processes or throttle
    // ActivityManager. In that case explicitly label the local process reading.
    private static final class Footprint {
        final NeoLoad.Usage usage=new NeoLoad.Usage();
        boolean local;
        boolean add(Debug.MemoryInfo info){
            return info!=null && usage.add(info.getTotalPss(),info.getMemoryStat("summary.graphics"));
        }
    }
    private static Footprint footprint(){
        int uid=android.os.Process.myUid(),pid=android.os.Process.myPid();
        try{
            ActivityManager am=Prefs.context().getSystemService(ActivityManager.class);
            java.util.Set<Integer> mine=new java.util.HashSet<>();
            for(ActivityManager.RunningAppProcessInfo p:am.getRunningAppProcesses()){
                if(p.uid==uid && p.pid>0)mine.add(p.pid);
            }
            if(mine.contains(pid)){
                int[] ids=new int[mine.size()];
                int i=0;
                for(int id:mine)ids[i++]=id;
                Debug.MemoryInfo[] mem=am.getProcessMemoryInfo(ids);
                Footprint total=new Footprint();
                for(Debug.MemoryInfo entry:mem)if(!total.add(entry))break;
                if(total.usage.processes==ids.length)return total;
            }
        }catch(RuntimeException ignored){}
        Footprint one=new Footprint();
        one.local=true;
        try{
            Debug.MemoryInfo info=new Debug.MemoryInfo();
            Debug.getMemoryInfo(info);
            one.add(info);
        }catch(RuntimeException ignored){}
        return one;
    }
    static void monitor(android.content.Context context){
        SettingsPage dialog=SettingsPage.builder(context).setTitle(Ui.tr("Performance monitor"))
                .setPositiveButton(Ui.tr("Close"),null);
        PerformancePanel content=new PerformancePanel(dialog);
        dialog.dashboard(content).show();
        dialog.getButton(-1).requestFocus();
        Runnable refresh=new Runnable(){
            long cpu=android.os.Process.getElapsedCpuTime(),time=SystemClock.elapsedRealtime();
            boolean first=true;
            int reads;
            @Override public void run(){
                if(!dialog.isShowing())return;
                if(!dialog.isShown() || !dialog.hasWindowFocus()){
                    first=true;
                    UI.postDelayed(this,3000);
                    return;
                }
                boolean readFiles=reads++%6==0;
                long now=SystemClock.elapsedRealtime(),used=android.os.Process.getElapsedCpuTime();
                String use=first?Ui.tr("Measuring…"):String.format(Locale.US,Ui.tr("%.1f%% of one core"),100.0*(used-cpu)/Math.max(1,now-time));
                first=false;cpu=used;time=now;
                IO.execute(()->{
                    ActivityManager.MemoryInfo m=memory();
                    Footprint result=footprint();
                    NeoLoad.MusicUsage files=readFiles?cacheInfo():null;
                    UI.post(()->{
                        if(!dialog.isShowing())return;
                        if(NeoPrefs.on(NeoPrefs.ADAPT))sample(m);
                        boolean low=NeoPrefs.on(NeoPrefs.ADAPT) && saving;
                        String fps=frames.sampled==0?Ui.tr("No samples yet"):frames.fps+" FPS · "+
                                Math.max(0,SystemClock.uptimeMillis()-frames.sampled)/1000+Ui.tr(" sec ago");
                        content.update(result.usage,result.local,m==null?-1:m.availMem/1024,
                                m==null?-1:m.totalMem/1024,fps,use,low);
                        if(readFiles)content.updateCache(files);
                        UI.postDelayed(this,5000);
                    });
                });
            }
        };
        dialog.setOnDismissListener(d->UI.removeCallbacks(refresh));
        UI.post(refresh);
    }
    private static NeoLoad.MusicUsage cacheInfo(){
        try{
            File root=Prefs.context().getCacheDir();
            return new NeoLoad.MusicUsage(bytes(root,"lyricResults",".lyr"),bytes(root,"translations-id",".idn"),
                    bytes(root,"motion-art",".mp4"));
        }catch(RuntimeException ignored){return null;}
    }
    private static long bytes(File root,String folder,String suffix){
        File[] files=new File(root,folder).listFiles((d,n)->n.endsWith(suffix));
        long n=0;if(files!=null)for(File f:files)n+=f.length();
        return n;
    }
}
