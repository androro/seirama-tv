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
    private final boolean anime=MaterialStyle.anime();
    final boolean cinema=anime && Prefs.store().getBoolean(AnimeMode.CINEMA,false);
    private final boolean smart=anime && Prefs.store().getBoolean(AnimeMode.SMART,true);
    private final boolean petals=anime && Prefs.store().getBoolean(AnimeMode.PETALS,false);
    private final int theme=anime?GalleryOptions.index(AnimeMode.PALETTE,6):0;
    private final AnimePictures<Frame> illustrations;
    private volatile boolean fetching;
    private volatile int artJob;
    private long wallRetry;
    private final Paint petalInk=new Paint(Paint.ANTI_ALIAS_FLAG);
    // Settings runs in the Home process. Never retain a bitmap or a song history here.
    static AmbientSource.Photo displayedArtist;
    private final int rotation=anime?FOLLOW:GalleryOptions.index(ROTATION,3);
    private final int source=anime?LOCAL:GalleryOptions.index(SOURCE,SOURCES);
    private final boolean followMusic=GalleryOptions.followMusic(anime,source,rotation);
    private final Handler pauseTimer=new Handler(Looper.getMainLooper());
    private final int pauseMode=GalleryOptions.pauseMode(anime);
    private final boolean keepPaused=pauseMode!=1;
    private final boolean shuffleIdle=!anime && source==ARTISTS && GalleryOptions.index(STOP,2)==1;
    private final boolean colors=anime || GalleryOptions.on(COLOR),albumColors=GalleryOptions.on(GalleryOptions.key(MUSIC_COLOR));
    private final boolean online=GalleryOptions.search(anime),perSong=GalleryOptions.on(GalleryOptions.key(CHANGE));
    private final int artistFade=FADE_MS[GalleryOptions.index(GalleryOptions.key(TRANSITION),FADE_MS.length)];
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
    private final int fit=anime?AmbientPrefs.index(AmbientPrefs.STYLE,3):GalleryOptions.index(FIT,3);
    private final int width=NeoPrefs.performance()==NeoPerformance.MAX?1920:1280;
    private final int interval=MINUTES[GalleryOptions.index(GalleryOptions.key(INTERVAL),MINUTES.length)]*60000;
    private final int captionMode=GalleryOptions.index(GalleryOptions.key(CAPTION),3);
    private final boolean showFilename=Prefs.store().getBoolean(GalleryOptions.key(FILENAME),false);
    private long captionStart;
    // A media refresh can cancel an image request while the same photo stays on screen.
    private final Handler creditTimer=new Handler(Looper.getMainLooper());
    private final boolean shuffle=GalleryOptions.on(SHUFFLE),credit=GalleryOptions.on(CREDIT);
    private final int dim=DIM[GalleryOptions.index(GalleryOptions.key(BRIGHT),DIM.length)];
    private final Paint image=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Paint shade=new Paint(),caption=Ui.text(Ui.medium,21,Color.WHITE);
    private final RectF dest=new RectF();
    private volatile int generation;
    private Frame current,next;
    private long fadeStart,due;
    private boolean running;
    static final class Pick {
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
            if(uri==null)return c.getAssets().open(key.startsWith("a:")?"anime/"+key.substring(2)+".jpg":"ambient-selfoss.jpg");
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
        illustrations=anime?new AnimePictures<>(ctx,false,preview,this::decode):null;
        caption.setShadowLayer(5,0,1,0xCC000000);
        int strength=GalleryOptions.index(GalleryOptions.key(SHADE),3);
        int top=strength==1?0xE6000000:strength==2?0x77000000:0xBD000000;
        shade.setShader(new LinearGradient(0,0,0,1080,new int[]{top,anime?0x24160D34:0x08000000,0x08000000,top},
            new float[]{0,.32f,.61f,1},Shader.TileMode.CLAMP));
    }
    private Pick localCaption(Pick pick){
        if(!showFilename || captionMode==HIDDEN)return pick;
        String name=null;
        if(pick.key.startsWith("f:"))name=pick.file.getName();
        else if(pick.uri!=null){
            String column=android.provider.OpenableColumns.DISPLAY_NAME;
            try(android.database.Cursor cursor=ctx.getContentResolver().query(pick.uri,new String[]{column},null,null,null)){
                if(cursor!=null && cursor.moveToFirst())name=cursor.getString(cursor.getColumnIndexOrThrow(column));
            }catch(RuntimeException ignored){}
        }
        return name==null?pick:new Pick(pick.key,GalleryMode.displayName(name),pick.file,pick.uri);
    }
    static Bitmap decodeBitmap(Context ctx,Pick pick,int width)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=pick.open(ctx)){BitmapFactory.decodeStream(in,null,opts);}
        if(opts.outWidth<1 || opts.outHeight<1 || opts.outWidth>20000 || opts.outHeight>20000)throw new IOException();
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;
        while(opts.outWidth/opts.inSampleSize>width*1.6f || opts.outHeight/opts.inSampleSize>width*1.25f)opts.inSampleSize*=2;
        AmbientPhotos.limitPixels(opts,width);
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
        return b;
    }
    private Frame decode(Pick pick)throws IOException{
        Bitmap b=decodeBitmap(ctx,pick,width);
        if((!anime || pick.artist!=null) && ArtistBlend.needsFrame(fit,b.getWidth(),b.getHeight()))b=AmbientPhotos.fitFrame(b,width,fit);
        return new Frame(localCaption(pick),b);
    }
    private Frame load(int token,Pick previousPick,boolean refresh,boolean preserve,String by,String song,String release,
                       boolean rotate,boolean idleCollection,boolean allowSearch){
        String last=previousPick==null?"":previousPick.key;
        File dir=AmbientPhotos.folder(ctx);
        List<Pick> list=new ArrayList<>();
        AmbientCache policy=AmbientPrefs.cache();
        boolean follow=followMusic && !idleCollection;
        if(follow && by!=null){
            String name=AmbientSource.artist(by);
            if(!name.isEmpty()){
                ArtistMatch match=ArtistChoices.read(name,song,release);
                ArtistSources sources=AmbientPrefs.sources();
                AmbientCommons worker=new AmbientCommons(dir,sources,policy,match,AmbientPrefs.queue(ctx));
                AmbientSource.Photo outgoing=previousPick==null?null:previousPick.artist;
                ArtistTransition.Handoff state=worker.restoreForTransition(outgoing,true);
                if(outgoing!=null && state==ArtistTransition.Handoff.DROP)
                    handler.post(()->dropRejected(token,worker));
                boolean same=state==ArtistTransition.Handoff.KEEP;
                if(same && refresh && !rotate)return null;
                long skip=same?outgoing.id:-1;
                AmbientCommons.Lookup lookup=new AmbientCommons.Lookup();
                AmbientCommons.Result result=worker.cached(name,0,skip,lookup);
                if(token!=generation)return null;
                if(result!=null){
                    try{return decode(new Pick(result.photo,result.file));}catch(IOException | RuntimeException ignored){}
                }
                if(same)return null; // No usable alternate: leave the verified frame alone.
                if(allowSearch && !match.stopped() && (sources.resolve() || sources.use(ArtistSources.WIKI))){
                    boolean waiting=state==ArtistTransition.Handoff.WAIT;
                    handler.postDelayed(()->search(token,worker,by,sources.aliases,waiting),650);
                    if(waiting)return null; // Keep the outgoing frame, not a landscape, until the result.
                }
            }
        }
        // A track change without a matching artist leaves the landscape and its timer intact.
        if(follow && preserve && previousPick!=null && previousPick.artist==null)return null;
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
        if(anime)return illustrations.load(()->token==generation,previousPick!=null && previousPick.artist!=null?"":last);
        List<AmbientSource.Photo> photos=cache(source)?AmbientCommons.credits(dir):Collections.emptyList();
        if(artists(source) && !follow && (!follows(source,rotation) || idleCollection)){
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
    private static String wallId(String key){return AnimePictures.wallId(key);}
    private static volatile String visibleWall="";
    static Wallhaven.Art displayedWall(){return Wallhaven.find(visibleWall);}
    private void downloadArt(){
        if(preview || !running || !focused || illustrations==null || illustrations.downloads==0 || fetching || SystemClock.uptimeMillis()<wallRetry)return;
        fetching=true;
        int job=++artJob;
        String previous=current==null?"":wallId(current.pick.key);
        AnimePictures.NETWORK.execute(()->{
            boolean hit=false;
            try{
                hit=illustrations.download(previous,()->job==artJob);
            }finally{
                boolean loaded=hit;
                handler.post(()->{
                    if(job!=artJob)return;
                    fetching=false;
                    if(!running || !focused)return;
                    wallRetry=SystemClock.uptimeMillis()+(loaded?15000L:60000L);
                    // Only a Wallhaven-only placeholder may cut the current wallpaper's interval short.
                    if(loaded && !illustrations.pepper && searchingUntil==0 && (current==null || current.pick.key.startsWith("a:"))){
                        cancel();due=0;request(false);
                    }
                });
            }
        });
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
        int tint=current==null?DEFAULT:current.tint;
        int color=anime?(musicTint!=0?musicTint:AnimeMode.accent(theme,tint)):GalleryArtists.accent(colors,DEFAULT,tint,musicTint);
        if(accent!=color){accent=color;changed.run();}
    }
    private boolean canSearch(){
        return running && GalleryArtists.maySearch(followMusic,online,preview,focused,paused);
    }
    private void dropRejected(int token,AmbientCommons worker){
        if(token!=generation || current==null || current.pick.artist==null ||
                worker.handoff(current.pick.artist,true)!=ArtistTransition.Handoff.DROP)return;
        current=null;
        if(!preview)displayedArtist=null;
        updateTint();changed.run();
    }
    private void finishSearch(int token,AmbientCommons worker,boolean waiting,Frame hit){
        if(token!=generation || !canSearch())return;
        if(SystemClock.uptimeMillis()>=searchingUntil)hit=null;
        if(hit==null && !waiting){searchingUntil=0;return;}
        dropRejected(token,worker);
        AmbientSource.Photo shown=current==null?null:current.pick.artist;
        cancel(); // Also invalidates a late decoder or an older timeout.
        if(hit!=null){
            next=hit;
            if(current==null)commit();else fade();
        }else if(worker.handoff(shown,false)==ArtistTransition.Handoff.KEEP){
            schedule();
        }else{
            request(true,true); // One local fallback. Do not restart the failed lookup.
        }
    }
    private void search(int token,AmbientCommons worker,String by,boolean aliases,boolean waiting){
        if(token!=generation || !canSearch())return;
        long deadline=SystemClock.uptimeMillis()+12000;
        searchingUntil=deadline;
        if(waiting)handler.postAtTime(()->finishSearch(token,worker,true,null),deadline);
        java.util.function.BooleanSupplier live=()->token==generation && SystemClock.uptimeMillis()<deadline;
        SEARCHES.execute(()->{
            AmbientCommons.Result hit=null;
            try{hit=GalleryArtists.find(worker,by,width,aliases,live);}
            catch(Exception | OutOfMemoryError ignored){ /* Resolve through the same fallback as an empty result. */ }
            AmbientCommons.Result result=hit;
            handler.post(()->{
                if(token!=generation)return;
                if(result==null || !live.getAsBoolean()){
                    finishSearch(token,worker,waiting,null);return;
                }
                IO.execute(()->{
                    if(!live.getAsBoolean())return;
                    Frame decoded=null;
                    try{decoded=decode(new Pick(result.photo,result.file));}
                    catch(IOException | RuntimeException | OutOfMemoryError ignored){}
                    Frame frame=decoded;
                    handler.post(()->finishSearch(token,worker,waiting,frame));
                });
            });
        });
    }
    void focus(boolean visible){
        if(focused==visible)return;
        focused=visible;
        if(anime){
            if(!visible){artJob++;fetching=false;}else{downloadArt();changed.run();}
        }
        if(!running || preview || !followMusic)return;
        cancel();
        if(focused)request(true);
    }
    void music(NowPlaying.Watch player){
        if(preview || !followMusic)return;
        boolean present=player.visible();
        boolean pause=present && player.paused;
        pauseTimer.removeCallbacksAndMessages(null);
        long remaining=GalleryMode.remainingPause(SystemClock.elapsedRealtime(),player.pausedSince,30000);
        boolean hold=pauseMode==0 || pauseMode==2 && remaining>0;
        if(pause && pauseMode==2 && remaining>0)
            pauseTimer.postDelayed(()->{if(running)music(player);},remaining);
        boolean active=present && (!pause || hold) && player.trackArtist!=null && player.mediaTitle!=null;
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
        // A rapid skip must not snap back to the losing side of an in-progress fade.
        if(next!=null && fadeStart!=0 && ArtistTransition.incoming(SystemClock.uptimeMillis()-fadeStart,fadeDuration())){
            if(current==null || !current.pick.key.equals(next.pick.key))captionStart=SystemClock.uptimeMillis();
            current=next;
            scheduleCaption();
            displayedArtist=current.pick.artist;
            due=SystemClock.uptimeMillis()+interval;
            updateTint();
        }
        advance=GalleryArtists.rotate(perSong,active && !pause,track && title!=null,current!=null && current.pick.artist!=null);
        artist=by;title=song;album=release;paused=pause;session=present;
        if(!running)return;
        cancel();
        if(focused)handler.postDelayed(retrySong,active && !by.trim().isEmpty() && !song.trim().isEmpty()?250:1200);
    }
    void start(){
        if(running)return;
        running=true;
        scheduleCaption();
        downloadArt();
        if(!preview){
            displayedArtist=current==null?null:current.pick.artist;
            visibleWall=current==null?"":wallId(current.pick.key);
        }
        updateTint();
        if(followMusic && !session && current!=null && current.pick.artist!=null)
            handler.postDelayed(retrySong,1200);
        else if(followMusic || artists(source))request(true);
        else if(current==null || SystemClock.uptimeMillis()>=due)request(false);
        else schedule();
    }
    void trim(){if(!running)current=null;}
    void stop(){
        pauseTimer.removeCallbacksAndMessages(null);
        running=false;artJob++;fetching=false;cancel();creditTimer.removeCallbacksAndMessages(null);
        sampled=null;artist=title=album=null;musicTint=0;
        focused=paused=advance=session=false;
        if(preview || NeoPrefs.performance()==NeoPerformance.SAVE)current=null;
    }
    private void cancel(){
        generation++;searchingUntil=0;handler.removeCallbacksAndMessages(null);
        next=null;fadeStart=0;
    }
    private void request(boolean refresh){
        request(refresh,false);
    }
    private void request(boolean refresh,boolean fallback){
        if(!running)return;
        if(!refresh && searchingUntil>SystemClock.uptimeMillis()){
            handler.postAtTime(()->request(false),searchingUntil);return;
        }
        int token=++generation;
        boolean rotate=advance,allowSearch=canSearch(),idleCollection=!session && shuffleIdle;
        advance=false;
        Pick last=current==null?null:current.pick;
        String by=fallback?null:artist,song=title,release=album;
        boolean preserve=refresh && !fallback && SystemClock.uptimeMillis()<due;
        if(preserve && !followMusic && last!=null && last.artist==null && !last.key.equals("fallback")){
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
                source==FIXED && current.pick.artist==null && !current.pick.key.equals("fallback")))return;
        long now=SystemClock.uptimeMillis();
        if(due<=now)due=now+interval;
        if(illustrations!=null && illustrations.downloads!=0 && (current==null || current.pick.artist==null))handler.postAtTime(this::downloadArt,Math.max(now+1000,due-30000));
        handler.postAtTime(()->request(false),Math.max(now+1000,due-4000));
    }
    private int fadeDuration(){
        return followMusic && (current!=null && current.pick.artist!=null ||
            next!=null && next.pick.artist!=null)?artistFade:900;
    }
    private void fade(){
        if(!running || next==null)return;
        if(MaterialStyle.motion()==1 || fadeDuration()==0){commit();return;}
        if(fadeStart==0)fadeStart=SystemClock.uptimeMillis();
        if(SystemClock.uptimeMillis()-fadeStart>=fadeDuration()){commit();return;}
        changed.run();handler.postDelayed(this::fade,NeoPrefs.performance().detailMs);
    }
    private void scheduleCaption(){
        creditTimer.removeCallbacksAndMessages(null);
        if(current==null || captionMode!=BRIEF || current.pick.credit.isEmpty())return;
        long end=captionStart+CREDIT_MS;
        if(end>SystemClock.uptimeMillis())creditTimer.postAtTime(changed,end);
    }
    private void commit(){
        if(current==null || !current.pick.key.equals(next.pick.key))captionStart=SystemClock.uptimeMillis();
        current=next;next=null;fadeStart=0;
        scheduleCaption();
        if(!preview){
            displayedArtist=current.pick.artist;
            visibleWall=wallId(current.pick.key);
        }
        updateTint();
        due=SystemClock.uptimeMillis()+interval;
        changed.run();schedule();
    }
    private void drawFrame(Canvas c,Frame frame,int alpha){
        Bitmap b=frame.bitmap;
        float scale=Math.max(1920f/b.getWidth(),1080f/b.getHeight());
        float x=(1920-b.getWidth()*scale)*.5f;
        float y=(1080-b.getHeight()*scale)*AnimeMode.crop(b.getWidth()/(float)b.getHeight(),smart);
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
        if(!details && shown!=null && !shown.pick.credit.isEmpty() &&
                GalleryMode.showCredit(captionMode,shown==next?0:SystemClock.uptimeMillis()-captionStart)){
            caption.setAlpha(Math.round(207*Math.abs(1-2*t)));
            Frames.line(c,shown.pick.credit,100,1027,800,caption);
        }
        c.restore();
    }
    boolean petals(Canvas c,float k,boolean visible){
        if(!petals || !visible || !focused || preview || NeoPrefs.performance()==NeoPerformance.SAVE ||
                MaterialStyle.motion()==1)return false;
        float seconds=(SystemClock.uptimeMillis()%120000)/1000f;
        c.save();c.scale(k,k);
        int count=App.compact?9:16;
        for(int i=0;i<count;i++){
            float phase=seconds*(.6f+.07f*(i%5))+i*1.7f;
            float y=(seconds*(38+9*(i%4))+197*i)%1130-25;
            float x=(i*733+seconds*21+45*(float)Math.sin(phase))%2020-50;
            c.save();c.translate(x,y);c.rotate(phase*50);
            petalInk.setColor(i%2==0?0xCAFFD0DF:0xB4FFF0F3);
            float w=(4+i%4)*(.78f+.22f*(float)Math.cos(phase));
            c.drawOval(-w,-3,w,3,petalInk);
            c.restore();
        }
        c.restore();return true;
    }
}
