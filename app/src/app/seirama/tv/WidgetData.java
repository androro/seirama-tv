package app.seirama.tv;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** One active widget. All reads of the network and filesystem happen off the UI thread. */
final class WidgetData {
    static final int NETWORK=0,CALENDAR=1,NEWS=2,DEVICE=3,PRAYER=4;
    static final String[] NAMES=Labels.options(new String[]{Labels.key("Network Monitor"),Labels.key("Calendar"),Labels.key("News"),Labels.key("TV Stick Monitor"),Labels.key("Prayer times")});
    static final String[] SHORT=Labels.options(new String[]{Labels.key("Network"),Labels.key("Calendar"),Labels.key("News"),"TV Stick",Labels.key("Prayer")});
    static final int COUNT=NAMES.length;
    static final int LYRICS=5; // Detail only, opened from Now Playing.
    NeoTimes prayers;
    int minute;
    void updatePrayers(){
        java.time.ZonedDateTime now=java.time.ZonedDateTime.now();
        double lat=Double.parseDouble(Prefs.latitude()),lon=Double.parseDouble(Prefs.longitude());
        if(prayers==null || !prayers.date.equals(now.toLocalDate()) || !prayers.zone.equals(now.getZone())
                || lat!=prayers.latitude || lon!=prayers.longitude)
            prayers=new NeoTimes(now.toLocalDate(),lat,lon,now.getZone());
        minute=now.getHour()*60+now.getMinute();
    }
    private static final ExecutorService IO=Executors.newFixedThreadPool(3);
    private final Handler ui=new Handler(Looper.getMainLooper());
    final NowPlaying.Watch playing;
    private final Context app;
    private final Runnable redraw;
    int active=-1, index;
    WidgetDetail detail;
    final Runnable timer=this::tick;
    private long rx=-1,tx=-1,sampled,probeAt,newsAt,newsRetry;
    double down=-1,up=-1;
    final double[] downloads=new double[50],uploads=new double[50];
    int samples;
    String connection=Ui.tr("Checking…"),wifi="—",link="—",latency="—",thermal="—",cpu="—";
    long totalRam,freeRam,totalDisk,freeDisk;
    String spaceWarning;
    private long storageChecked=-1;
    void storage(boolean force){
        if(!NeoPrefs.on(NeoPrefs.LOW_SPACE)){spaceWarning=null;return;}
        long now=SystemClock.elapsedRealtime();
        if(!force && storageChecked>=0 && now-storageChecked<60000)return;
        storageChecked=now;
        IO.execute(()->{
            long available;
            try{available=new StatFs(app.getFilesDir().getAbsolutePath()).getAvailableBytes();}
            catch(RuntimeException unavailable){return;}
            String warning=NeoTimes.low(available)?Ui.tr("Low storage   ·   ")+available/1048576+Ui.tr(" MB left"):null;
            ui.post(()->{
                if(storageChecked==now && !Objects.equals(warning,spaceWarning)){
                    spaceWarning=warning;redraw.run();
                }
            });
        });
    }
    private boolean sampling,probing,loadingNews;
    private final NeoPerformance profile=NeoPrefs.performance();
    final NeoRuntime runtime;
    void performanceChanged(){
        if(runtime.low() && photos.size()>2)photos.clear();
        if(detail!=null)detail.repaint();
    }
    private int generation;
    private final ArrayList<Future<?>> pending=new ArrayList<>();
    private void submit(Runnable job){
        pending.removeIf(Future::isDone);
        pending.add(IO.submit(job));
    }
    private final Set<String> pendingImages=new HashSet<>();
    final LinkedHashMap<String,Bitmap> photos=new LinkedHashMap<String,Bitmap>(8,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<String,Bitmap> e){return size()>profile.photoCount;}
    };
    List<WidgetText.Article> articles=Collections.emptyList();
    String newsMessage=Ui.tr("Loading news…"),songMessage="";
    private String songKey="";
    private volatile int songVersion;
    private LyricSources lookup;
    private void cancelSong(){
        songVersion++;
        if(lookup!=null){lookup.cancel();lookup=null;}
        songKey="";song=null;versions=Collections.emptyList();
        manual=false;index=0;
    }
    void mediaChanged(){
        if(active!=LYRICS || detail==null)return;
        lyrics();
        changed();
    }
    List<WidgetText.Song> versions=Collections.emptyList();
    String versionKey;
    void nextVersion(){
        if(versions.size()<2 || song==null)return;
        song=versions.get((versions.indexOf(song)+1)%versions.size());
        index=0;manual=false;
        LyricSources.prefer(versionKey,song);
        changed();
    }
    WidgetText.Song song;
    boolean manual;

    WidgetData(Context c,NowPlaying.Watch playing,Runnable redraw,NeoRuntime runtime) {
        this.runtime=runtime;
        this.app=c.getApplicationContext();this.playing=playing;this.redraw=redraw;
    }

    void select(int which) {
        if (which==active) return;
        ui.removeCallbacks(timer);
        generation++;
        for(Future<?> task:pending)task.cancel(true);
        pending.clear();pendingImages.clear();photos.clear();
        sampling=probing=loadingNews=false;
        if(active==LYRICS)cancelSong();
        active=which;
        if(which==NETWORK){rx=tx=-1; samples=0;probeAt=0;down=up=-1;}
        if(which>=0) tick();
    }

    void open(WidgetDetail d,int which){
        detail=d;index=0;manual=false;
        if(which==LYRICS && song==null) songKey="";
        if(active==which)tick();
        else select(which);
    }
    void close(WidgetDetail d){
        if(detail!=d)return;
        detail=null;index=0;manual=false;
        select(-1);
        changed();
    }
    void changed(){
        if(detail!=null)detail.repaint();
        else if(active>=0)redraw.run();
    }
    private void tick(){
        ui.removeCallbacks(timer);
        if(active<0)return;
        if(active==NETWORK || active==DEVICE) sample();
        if(active==NETWORK && detail!=null && SystemClock.elapsedRealtime()>=probeAt && !probing) probe();
        if(active==NEWS) news();
        if(active==PRAYER)updatePrayers();
        // Session callbacks invalidate lyrics immediately. Only progress needs a periodic repaint.
        if(active==LYRICS && detail!=null && songKey.isEmpty() && lookup==null)lyrics();
        // Network and device sampling already repaint when their results arrive.
        if(active!=NETWORK && active!=DEVICE && !(active==LYRICS && playing.paused))changed();
        boolean calm=runtime.calm();
        ui.postDelayed(timer,active==LYRICS && detail!=null?(playing.paused?750:calm?500:profile==NeoPerformance.MAX?250:400):active==NETWORK?(calm?2000:1000):active==DEVICE?(calm?5000:2500):
                active==PRAYER?60020-System.currentTimeMillis()%60000:15000);
    }
    static String rate(double v){return v<0?"—":String.format(Locale.US,v<10?"%.2f":"%.1f",v);}
    static String gb(long bytes){return String.format(Locale.US,"%.2f GB",bytes/1e9);}
    static String uptime(){
        long mins=SystemClock.elapsedRealtime()/60000;
        return (mins>=1440?mins/1440+Ui.tr(" d  "):"")+mins/60%24+Ui.tr(" h  ")+mins%60+Ui.tr("launcher| min");
    }
    private void sample(){
        if(sampling)return;
        sampling=true;
        int kind=active,token=generation;
        submit(()->{
            Snapshot s=new Snapshot();
            try {if(kind==NETWORK)s.network(app);else s.device(app);}catch(RuntimeException ignored){}
            ui.post(()->{
                if(token!=generation)return;
                sampling=false;
                if(active!=kind)return;
                if(kind==NETWORK){
                    down=WidgetText.rate(rx,s.rx,s.time-sampled);
                    up=WidgetText.rate(tx,s.tx,s.time-sampled);
                    rx=s.rx;tx=s.tx;sampled=s.time;
                    if(down>=0 && up>=0){
                        System.arraycopy(downloads,1,downloads,0,49);System.arraycopy(uploads,1,uploads,0,49);
                        downloads[49]=down;uploads[49]=up;samples=Math.min(50,samples+1);
                    }
                    connection=s.connection;wifi=s.wifi;link=s.link;
                } else {
                    totalRam=s.totalRam;freeRam=s.freeRam;totalDisk=s.totalDisk;freeDisk=s.freeDisk;
                    thermal=s.thermal;cpu=s.cpu;
                }
                changed();
            });
        });
    }
    private static final class Snapshot {
        long rx,tx,time,totalRam,freeRam,totalDisk,freeDisk;
        String connection=Ui.tr("Offline"),wifi="—",link="—",thermal=Ui.tr("Unavailable"),cpu=Ui.tr("Unavailable");
        void network(Context app){
            time=SystemClock.elapsedRealtime();rx=TrafficStats.getTotalRxBytes();tx=TrafficStats.getTotalTxBytes();
            ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc=cm.getNetworkCapabilities(cm.getActiveNetwork());
            if(nc==null)return;
            boolean wireless=nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            connection=wireless?"Wi-Fi":nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":Ui.tr("Network");
            connection+=nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?Ui.tr("  ·  Online"):Ui.tr("  ·  Local");
            if(!wireless)return;
            WifiManager manager=app.getSystemService(WifiManager.class);
            WifiInfo info=manager==null?null:manager.getConnectionInfo();
            if(info==null)return;
            int rssi=info.getRssi();
            if(rssi<0 && rssi>-127)wifi=rssi+" dBm";
            if(info.getLinkSpeed()>0)link=info.getLinkSpeed()+" Mbps";
        }
        void device(Context app){
            ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
            app.getSystemService(ActivityManager.class).getMemoryInfo(info);
            totalRam=info.totalMem;freeRam=info.availMem;
            StatFs fs=new StatFs(Environment.getDataDirectory().getPath());
            totalDisk=fs.getTotalBytes();freeDisk=fs.getAvailableBytes();
            if(Build.VERSION.SDK_INT>=29){
                int t=app.getSystemService(PowerManager.class).getCurrentThermalStatus();
                String[] levels={"Normal",Ui.tr("detail|Light"),Ui.tr("Medium"),Ui.tr("High"),Ui.tr("Critical"),Ui.tr("Emergency"),Ui.tr("Auto shutdown")};
                if(t>=0 && t<levels.length)thermal=levels[t];
            }
            try{
                float[] temps=app.getSystemService(HardwarePropertiesManager.class).getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,HardwarePropertiesManager.TEMPERATURE_CURRENT);
                if(temps!=null && temps.length>0 && temps[0]>0 && temps[0]<160) cpu=Math.round(temps[0])+" °C";
            }catch(RuntimeException ignored){}
        }
    }
    // Time a TCP connection to the existing weather host. No speed-test download or shell.
    private void probe(){
        probing=true;probeAt=SystemClock.elapsedRealtime()+15000;
        int token=generation;
        submit(()->{
            long result=-1;
            try(Socket socket=new Socket()){
                InetSocketAddress target=new InetSocketAddress("api.open-meteo.com",443);
                long start=SystemClock.elapsedRealtime();
                socket.connect(target,3000);
                result=SystemClock.elapsedRealtime()-start;
            }catch(Exception ignored){}
            String label=result<0?"—":result+" ms";
            ui.post(()->{if(token!=generation)return;probing=false;latency=label;changed();});
        });
    }
    static byte[] fetch(String address,int cap)throws IOException{
        return fetch(address,cap,"SeiramaTV/1.0");
    }
    static byte[] fetch(String address,int cap,String agent)throws IOException{
        return request(address,cap,agent,null);
    }
    static String musicText(String method,String body)throws IOException{
        if(!"search".equals(method) && !"next".equals(method) && !"browse".equals(method))throw new IOException();
        byte[] data=request("https://music.youtube.com/youtubei/v1/"+method+"?alt=json",
                2500000,"SeiramaTV/1.0",body.getBytes(StandardCharsets.UTF_8));
        return new String(data,StandardCharsets.UTF_8);
    }
    private static byte[] request(String address,int cap,String agent,byte[] body)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setConnectTimeout(5000);c.setReadTimeout(6500);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
        c.setRequestProperty("User-Agent",agent);
        try{
            if(body!=null){
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type","application/json");
                c.setRequestProperty("Origin","https://music.youtube.com");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(body.length);
                try(java.io.OutputStream out=c.getOutputStream()){out.write(body);}
            }
            int status=c.getResponseCode();
            if(status!=200){
                boolean keyRequired=false;
                if(status==401 && address.startsWith("https://api.betterlyrics.org/")){
                    try(InputStream err=c.getErrorStream()){
                        byte[] buffer=new byte[1024];
                        int n=err==null?-1:err.read(buffer);
                        keyRequired=n>0 && new String(buffer,0,n,StandardCharsets.UTF_8)
                                .toLowerCase(java.util.Locale.ROOT).contains("api key required");
                    }catch(IOException ignored){}
                }
                throw new LyricApi.Status(status,c.getHeaderField("Location"),keyRequired);
            }
            if(c.getContentLength()>cap)throw new IOException();
            try(InputStream in=c.getInputStream(); ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                byte[] chunk=new byte[8192];
                for(int n;(n=in.read(chunk))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    if(buf.size()+n>cap)throw new IOException();
                    buf.write(chunk,0,n);
                }
                return buf.toByteArray();
            }
        }finally{c.disconnect();}
    }
    private void news(){
        loadPhoto();
        if(loadingNews || SystemClock.elapsedRealtime()<newsRetry)return;
        loadingNews=true;
        int token=generation;
        submit(()->{
            try{
                String xml=new String(fetch("https://www.antaranews.com/rss/terkini.xml",1000000),StandardCharsets.UTF_8);
                List<WidgetText.Article> list=WidgetText.articles(xml);
                for(WidgetText.Article a:list)try{
                    if(Thread.currentThread().isInterrupted())return;
                    a.qr=Qr.encode(a.link);
                }catch(IllegalArgumentException ignored){}
                ui.post(()->{
                    if(token!=generation)return;
                    loadingNews=false;newsAt=System.currentTimeMillis();newsRetry=SystemClock.elapsedRealtime()+600000;
                    articles=list;index=Math.max(0,Math.min(index,list.size()-1));
                    newsMessage="ANTARA  ·  "+Ui.time(newsAt);
                    if(active==NEWS){loadPhoto();changed();}
                });
            }catch(Exception ignored){
                ui.post(()->{
                    if(token!=generation)return;
                    loadingNews=false;newsRetry=SystemClock.elapsedRealtime()+60000;
                    newsMessage=articles.isEmpty()?Ui.tr("News unavailable"):"Offline  ·  "+Ui.time(newsAt);
                    if(active==NEWS)changed();
                });
            }
        });
    }
    void loadPhoto(){
        if(active!=NEWS || index>=articles.size())return;
        String url=articles.get(index).image;
        if(url.isEmpty() || photos.containsKey(url) || pendingImages.size()>=2 || !pendingImages.add(url))return;
        int token=generation;
        submit(()->{
            Bitmap image=null;
            try{
                byte[] bytes=fetch(url,1800000);
                if(Thread.currentThread().isInterrupted())return;
                BitmapFactory.Options opt=new BitmapFactory.Options();
                opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                if(opt.outWidth>0 && opt.outWidth<=4096 && opt.outHeight>0 && opt.outHeight<=4096){
                    opt.inSampleSize=1;opt.inJustDecodeBounds=false;opt.inPreferredConfig=Bitmap.Config.RGB_565;
                    while(opt.outWidth/opt.inSampleSize>profile.photoWidth || opt.outHeight/opt.inSampleSize>700)opt.inSampleSize*=2;
                    image=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                }
            }catch(Exception ignored){}
            Bitmap ready=image;
            ui.post(()->{
                if(token!=generation)return;
                pendingImages.remove(url);photos.put(url,ready);
                if(active==NEWS){loadPhoto();changed();}
            });
        });
    }
    boolean currentLyrics(WidgetText.Song shown){
        return active==LYRICS && shown!=null && shown==song && playing.visible()
                && songKey.equals(Recovery.trackKey(playing.mediaTitle,playing.trackArtist,playing.durationMs()/1000));
    }
    private void lyrics(){
        if(!NeoPrefs.on(NeoPrefs.LYRICS)){if(lookup!=null)cancelSong();songMessage=Ui.tr("Lyrics disabled");return;}
        String title=playing.mediaTitle,artist=playing.trackArtist;
        long seconds=playing.durationMs()/1000;
        if(!playing.visible() || artist==null || artist.trim().isEmpty() || title==null || title.length()>300 || artist.length()>300){
            if(!songKey.isEmpty())cancelSong();
            songMessage=playing.visible()?Ui.tr("Artist not available yet"):Ui.tr("Play a song to see lyrics");return;
        }
        String key=Recovery.trackKey(title,artist,seconds);
        if(songKey.equals(key)){if(lookup!=null)lookup.resumed();return;}
        if(lookup!=null)cancelSong();
        songKey=key;song=null;index=0;manual=false;songMessage=Ui.tr("Finding lyrics…");
        int token=++songVersion;
        versions=Collections.emptyList();
        versionKey=LyricSources.key(title,artist);
        lookup=LyricSources.search(title,artist,seconds,false,()->songVersion==token,()->playing.paused,(found,label,complete)->{
            if(songVersion==token && active==LYRICS && detail!=null){
                versions=found;
                WidgetText.Song best=found.isEmpty()?null:found.get(0);
                if(best!=song){song=best;index=0;manual=false;}
                songMessage=label;changed();
            }
        });
    }

}
