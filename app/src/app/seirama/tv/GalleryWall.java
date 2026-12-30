package app.seirama.tv;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static app.seirama.tv.GalleryMode.*;

/** One displayed frame and at most one incoming frame. Shared cache files stay owned by Ambient. */
final class GalleryWall {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    // Only the latest song may wait behind a request that is still leaving the network stack.
    private static final ExecutorService SEARCHES=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1),new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final int DEFAULT=0xFFFFEBC9;
    static int accent=DEFAULT;
    // Settings runs in the Home process. Never retain a bitmap or a song history here.
    static AmbientSource.Photo displayedArtist;
    private final int rotation=GalleryOptions.index(ROTATION,3);
    private final boolean colors=GalleryOptions.on(COLOR),albumColors=GalleryOptions.on(MUSIC_COLOR);
    private final boolean online=GalleryOptions.search(),perSong=GalleryOptions.on(CHANGE);
    private final boolean keepPaused=GalleryOptions.index(PAUSE,2)==0,shuffleIdle=GalleryOptions.index(STOP,2)==1;
    private final int artistFade=FADE_MS[GalleryOptions.index(TRANSITION,FADE_MS.length)];
    private String artist,title,album;
    private boolean focused,paused,advance,session;
    private long searchingUntil;
    private int musicTint;
    private Bitmap sampled;
    private final Runnable retrySong=()->request(true);
    private final Context ctx;
    private final Runnable changed;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final boolean preview;
    private final int source=GalleryOptions.index(SOURCE,SOURCES), fit=GalleryOptions.index(FIT,3);
    private final int width=NeoPrefs.performance()==NeoPerformance.MAX?1920:1280;
    private final int interval=MINUTES[GalleryOptions.index(INTERVAL,MINUTES.length)]*60000;
    private final boolean shuffle=GalleryOptions.on(SHUFFLE),credit=GalleryOptions.on(CREDIT);
    private final int dim=DIM[GalleryOptions.index(BRIGHT,DIM.length)];
    private final Paint image=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Paint shade=new Paint(),caption=Ui.text(Ui.medium,21,Color.WHITE);
    private final RectF dest=new RectF();
    private volatile int generation;
    private Frame current,next;
    private long fadeStart,due;
    private boolean running;
    private static final class Pick {
        final String key,credit;
        final File file;
        final Uri uri;
        final AmbientSource.Photo artist;
        Pick(String key,String credit,File file,Uri uri){this.key=key;this.credit=credit;this.file=file;this.uri=uri;artist=null;}
        Pick(AmbientSource.Photo p,File file){
            artist=p;key="c"+p.id;credit=GalleryArtists.credit(p);this.file=file;uri=null;
        }
        InputStream open(Context c)throws IOException{
            if(file!=null)return new FileInputStream(file);
            if(uri==null)return c.getAssets().open("ambient-selfoss.jpg");
            InputStream stream=c.getContentResolver().openInputStream(uri);
            if(stream==null)throw new IOException();
            return stream;
        }
    }
    private static final class Frame {
        final Pick pick;
        final Bitmap bitmap;
        final int tint;
        Frame(Pick p,Bitmap b){pick=p;bitmap=b;tint=MaterialPalette.tone(MusicSaver.coverColor(b,DEFAULT),1);}
    }
    GalleryWall(Context context,Runnable changed,boolean preview){
        ctx=context.getApplicationContext();this.changed=changed;this.preview=preview;
        caption.setShadowLayer(5,0,1,0xCC000000);
        int strength=GalleryOptions.index(SHADE,3);
        int top=strength==1?0xE6000000:strength==2?0x77000000:0xBD000000;
        shade.setShader(new LinearGradient(0,0,0,1080,new int[]{top,0x08000000,0x08000000,top},
            new float[]{0,.32f,.61f,1},Shader.TileMode.CLAMP));
    }
    private Frame decode(Pick pick)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=pick.open(ctx)){BitmapFactory.decodeStream(in,null,opts);}
        if(opts.outWidth<1 || opts.outHeight<1 || opts.outWidth>20000 || opts.outHeight>20000)throw new IOException();
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;
        while(opts.outWidth/opts.inSampleSize>width*1.6f || opts.outHeight/opts.inSampleSize>width*1.25f)opts.inSampleSize*=2;
        int rotation=0;
        if(pick.uri!=null)try(InputStream in=pick.open(ctx)){
            int o=new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);
            rotation=o==6?90:o==8?270:o==3?180:0;
        }catch(IOException | RuntimeException ignored){}
        Bitmap b;
        try(InputStream in=pick.open(ctx)){b=BitmapFactory.decodeStream(in,null,opts);}
        if(b==null)throw new IOException();
        if(rotation!=0){
            Matrix m=new Matrix();m.postRotate(rotation);
            Bitmap turned=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
            if(turned!=b)b.recycle();
            b=turned;
        }
        if(ArtistBlend.needsFrame(fit,b.getWidth(),b.getHeight()))b=AmbientPhotos.fitFrame(b,width,fit);
        return new Frame(pick,b);
    }
    private Frame load(int token,Pick previousPick,boolean refresh,boolean preserve,String by,String song,String release,
                       boolean rotate,boolean idleCollection,boolean allowSearch){
        String last=previousPick==null?"":previousPick.key;
        File dir=AmbientPhotos.folder(ctx);
        List<Pick> list=new ArrayList<>();
        AmbientCache policy=AmbientPrefs.cache();
        if(source==ONLINE && !preview && token==generation){
            try{
                AmbientCommons worker=new AmbientCommons(dir,new ArtistSources(0,false,false,true,()->""),policy);
                long skip=last.startsWith("c")?Long.parseLong(last.substring(1)):-1;
                AmbientCommons.Result r=worker.choose("",0,width,skip,()->token==generation);
                // The nature tag is attached when writing metadata, after the online response.
                if(r!=null && r.photo.source==ArtistSources.WIKI && r.photo.performer.isEmpty())
                    return decode(new Pick("c"+r.photo.id,credit?r.photo.credit():r.photo.author,r.file,null));
            }catch(Exception ignored){}
        }
        boolean follow=follows(source,rotation) && !idleCollection;
        if(follow && by!=null){
            String name=AmbientSource.artist(by);
            if(!name.isEmpty()){
                ArtistMatch match=ArtistChoices.read(name,song,release);
                ArtistSources sources=AmbientPrefs.sources();
                AmbientCommons worker=new AmbientCommons(dir,sources,policy,match,AmbientPrefs.queue(ctx));
                long skip=(!refresh || rotate) && previousPick!=null && previousPick.artist!=null?previousPick.artist.id:-1;
                AmbientCommons.Lookup lookup=new AmbientCommons.Lookup();
                long preferred=refresh && !rotate && previousPick!=null && previousPick.artist!=null?previousPick.artist.id:-1;
                AmbientCommons.Result result=worker.cached(name,0,skip,lookup,preferred);
                if(token!=generation)return null;
                if(result==null && lookup.cached>0)return null; // only the current photo matches
                if(result==null && allowSearch && !match.stopped() && (sources.resolve() || sources.use(ArtistSources.WIKI))){
                    handler.postDelayed(()->search(token,worker,by,sources.aliases),650);
                }
                if(result!=null){
                    if(previousPick!=null && previousPick.artist!=null && previousPick.artist.id==result.photo.id &&
                        previousPick.artist.identity.equals(result.photo.identity))return null;
                    try{return decode(new Pick(result.photo,result.file));}catch(IOException | RuntimeException ignored){}
                }
            }
        }
        // A track change without a matching artist leaves the landscape and its timer intact.
        if(follow && preserve && previousPick!=null && previousPick.artist==null)return null;
        List<AmbientSource.Photo> photos=cache(source)?AmbientCommons.credits(dir):Collections.emptyList();
        if(artists(source) && !follow){
            Set<String> favorites=source==ARTISTS && rotation==FAVORITE?GalleryOptions.favorites():null;
            for(AmbientSource.Photo p:GalleryArtists.collection(dir,policy,AmbientPrefs.sources(),
                    ArtistChoices.excluded(),favorites,photos,System.currentTimeMillis()))
                list.add(new Pick(p,new File(dir,p.id+".img")));
            if(preserve && contains(list,last))return null;
            if(source==ARTISTS && !list.isEmpty()){
                Frame found=pick(list,last,token);
                if(found!=null || contains(list,last))return found;
                list.clear();
            }
        }
        for(AmbientSource.Photo p:photos){
            if(!landscape(p.nature,p.performer))continue;
            File f=new File(dir,p.id+".img");
            if(policy.usable(f,System.currentTimeMillis()))list.add(new Pick("c"+p.id,credit?p.credit():p.author,f,null));
        }
        if(local(source)){
            String fixed=Prefs.store().getString(SINGLE,"");
            for(String key:GalleryOptions.selected()){
                if(source==FIXED && !fixed.equals(key))continue;
                if(key.startsWith("content://"))list.add(new Pick(key,"",null,Uri.parse(key)));
                else for(File f:Photos.files(ctx))if(key.equals("f:"+f.getName()))list.add(new Pick(key,"",f,null));
            }
        }
        Frame found=pick(list,last,token);
        if(found!=null || token!=generation || contains(list,last) || last.equals("fallback"))return found;
        try{return decode(new Pick("fallback",credit?AmbientSource.selfoss():"Martin Falbisoner",null,null));}catch(IOException ignored){return null;}
    }
    private boolean contains(List<Pick> list,String key){
        for(Pick p:list)if(p.key.equals(key))return true;
        return false;
    }
    private Frame pick(List<Pick> list,String last,int token){
        int previous=-1;
        for(int i=0;i<list.size();i++)if(list.get(i).key.equals(last))previous=i;
        int start=GalleryMode.next(list.size(),previous,shuffle || source==ARTISTS && (rotation==RANDOM || rotation==FOLLOW && shuffleIdle),Math.random());
        for(int n=0;n<list.size() && token==generation;n++){
            Pick candidate=list.get((start+n)%list.size());
            if(candidate.key.equals(last))continue;
            try{return decode(candidate);}catch(IOException | RuntimeException ignored){}
        }
        return null;
    }
    private void updateTint(){
        if(preview)return;
        int color=GalleryArtists.accent(colors,DEFAULT,current==null?DEFAULT:current.tint,musicTint);
        if(accent!=color){accent=color;changed.run();}
    }
    private boolean canSearch(){
        return running && GalleryArtists.maySearch(source,rotation,online,preview,focused,paused);
    }
    private void search(int token,AmbientCommons worker,String by,boolean aliases){
        if(token!=generation || !canSearch())return;
        long deadline=SystemClock.uptimeMillis()+12000;
        searchingUntil=deadline;
        java.util.function.BooleanSupplier live=()->token==generation && SystemClock.uptimeMillis()<deadline;
        SEARCHES.execute(()->{
            AmbientCommons.Result hit=null;
            try{hit=GalleryArtists.find(worker,by,width,aliases,live);}
            catch(Exception | OutOfMemoryError ignored){ /* Keep the current landscape. */ }
            AmbientCommons.Result result=hit;
            handler.post(()->{
                if(token!=generation)return;
                searchingUntil=0;
                if(result==null || !canSearch() || !live.getAsBoolean())return;
                IO.execute(()->{
                    if(!live.getAsBoolean())return;
                    try{
                        Frame frame=decode(new Pick(result.photo,result.file));
                        handler.post(()->{
                            if(!live.getAsBoolean() || !canSearch())return;
                            cancel();
                            next=frame;
                            if(current==null)commit();else fade();
                        });
                    }catch(IOException | RuntimeException | OutOfMemoryError ignored){}
                });
            });
        });
    }
    void focus(boolean visible){
        if(focused==visible)return;
        focused=visible;
        if(!running || preview || !follows(source,rotation))return;
        cancel();
        if(focused)request(true);
    }
    void music(NowPlaying.Watch player){
        if(preview || !follows(source,rotation))return;
        boolean present=player.visible();
        boolean pause=present && player.paused;
        boolean active=present && (!pause || keepPaused) && player.trackArtist!=null && player.mediaTitle!=null;
        String by=active?player.trackArtist:null, song=active?player.mediaTitle:null, release=active?player.trackAlbum:null;
        boolean track=!Objects.equals(artist,by) || !Objects.equals(title,song) || !Objects.equals(album,release);
        boolean change=track || paused!=pause || session!=present;
        Bitmap cover=active && colors && albumColors?player.artwork:null;
        if(cover!=sampled || change){
            sampled=cover;
            int seed=MusicSaver.coverColor(cover,0);
            musicTint=seed==0?0:MaterialPalette.tone(seed,1);
            if(running)updateTint();
        }
        if(!change)return;
        advance=GalleryArtists.rotate(perSong,active && !pause,track && title!=null,current!=null && current.pick.artist!=null);
        artist=by;title=song;album=release;paused=pause;session=present;
        if(!running)return;
        cancel();
        if(focused)handler.postDelayed(retrySong,present?250:1200);
    }
    void start(){
        if(running)return;
        running=true;
        if(!preview)displayedArtist=current==null?null:current.pick.artist;
        updateTint();
        if(follows(source,rotation) && !session && current!=null && current.pick.artist!=null)
            handler.postDelayed(retrySong,1200);
        else if(artists(source))request(true);
        else if(current==null || SystemClock.uptimeMillis()>=due)request(false);
        else schedule();
    }
    void trim(){if(!running)current=null;}
    void stop(){
        running=false;cancel();
        sampled=null;artist=title=album=null;musicTint=0;
        focused=paused=advance=session=false;
        if(preview || NeoPrefs.performance()==NeoPerformance.SAVE)current=null;
    }
    private void cancel(){
        generation++;searchingUntil=0;handler.removeCallbacksAndMessages(null);
        next=null;fadeStart=0;
    }
    private void request(boolean refresh){
        if(!running)return;
        if(!refresh && searchingUntil>SystemClock.uptimeMillis()){
            handler.postAtTime(()->request(false),searchingUntil);return;
        }
        int token=++generation;
        boolean rotate=advance,allowSearch=canSearch(),idleCollection=!session && shuffleIdle;
        advance=false;
        Pick last=current==null?null:current.pick;
        String by=artist,song=title,release=album;
        boolean preserve=refresh && SystemClock.uptimeMillis()<due;
        if(preserve && !follows(source,rotation) && last!=null && last.artist==null && !last.key.equals("fallback")){
            schedule();return;
        }
        IO.execute(()->{
            if(token!=generation)return;
            Frame frame=null;
            try{frame=load(token,last,refresh,preserve,by,song,release,rotate,idleCollection,allowSearch);}catch(RuntimeException | OutOfMemoryError ignored){}
            Frame result=frame;
            handler.post(()->{
                if(!running || token!=generation)return;
                if(result==null){if(!preserve)due=0;schedule();return;}
                next=result;
                if(current==null || preview)commit();
                else if(refresh || SystemClock.uptimeMillis()>=due)fade();
                else handler.postAtTime(this::fade,due);
            });
        });
    }
    private void schedule(){
        if(!running || preview)return;
        if(current!=null && (paused && keepPaused && current.pick.artist!=null ||
                source==FIXED && !current.pick.key.equals("fallback")))return;
        long now=SystemClock.uptimeMillis();
        if(due<=now)due=now+interval;
        handler.postAtTime(()->request(false),Math.max(now+1000,due-4000));
    }
    private int fadeDuration(){
        return follows(source,rotation) && (current!=null && current.pick.artist!=null ||
            next!=null && next.pick.artist!=null)?artistFade:900;
    }
    private void fade(){
        if(!running || next==null)return;
        if(MaterialStyle.motion()==1 || fadeDuration()==0){commit();return;}
        if(fadeStart==0)fadeStart=SystemClock.uptimeMillis();
        if(SystemClock.uptimeMillis()-fadeStart>=fadeDuration()){commit();return;}
        changed.run();handler.postDelayed(this::fade,NeoPrefs.performance().detailMs);
    }
    private void commit(){
        current=next;next=null;fadeStart=0;
        if(!preview)displayedArtist=current.pick.artist;
        updateTint();
        due=SystemClock.uptimeMillis()+interval;
        changed.run();schedule();
    }
    private void drawFrame(Canvas c,Frame frame,int alpha){
        Bitmap b=frame.bitmap;
        float scale=Math.max(1920f/b.getWidth(),1080f/b.getHeight());
        float x=(1920-b.getWidth()*scale)*.5f,y=(1080-b.getHeight()*scale)*.5f;
        dest.set(x,y,1920-x,1080-y);image.setAlpha(alpha);c.drawBitmap(b,null,dest,image);
    }
    void draw(Canvas c,float k,boolean details){
        c.save();c.scale(k,k);c.drawColor(0xFF14212B);
        if(current!=null)drawFrame(c,current,255);
        float t=next==null || fadeStart==0?0:Ui.clamp((SystemClock.uptimeMillis()-fadeStart)/(float)Math.max(1,fadeDuration()));
        if(t>0)drawFrame(c,next,Math.round(255*t*t*(3-2*t)));
        c.drawColor((details?Math.max(146,dim):dim)<<24);
        c.drawRect(0,0,1920,1080,shade);
        Frame shown=t>.5f?next:current;
        if(!details && shown!=null && !shown.pick.credit.isEmpty()){
            caption.setAlpha(207);Frames.line(c,shown.pick.credit,100,1027,800,caption);
        }
        c.restore();
    }
}
