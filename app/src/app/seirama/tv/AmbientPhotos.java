package app.seirama.tv;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static app.seirama.tv.AmbientPrefs.*;

/** One bounded decoder, one visible picture and at most one incoming picture. */
final class AmbientPhotos {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    // The first local frame must never queue behind a slow connection for the previous artist.
    private static final ExecutorService DISK=Executors.newSingleThreadExecutor();
    static File folder(Context c){return new File(c.getCacheDir(),"ambient-commons");}
    private final Context ctx;
    private final Handler main=new Handler(android.os.Looper.getMainLooper());
    private final AmbientCommons commons;
    private AmbientCommons artistWorker;
    private final BrainzQueue.Pending pending=new BrainzQueue.Pending();
    private String lastAlbum;
    private final ArtistSources sources=AmbientPrefs.sources();
    private final boolean artistOnline=sources.resolve() || sources.use(ArtistSources.WIKI);
    private final boolean coverFallback=index(FALLBACK,2)==1,showCredit=AmbientPrefs.caption()!=GalleryMode.HIDDEN;
    private boolean useCover,hasArtwork;
    private final boolean hold=flag(HOLD);
    private final int style=index(STYLE,3);
    private final int artistFade=ArtistTransition.FADE_SECONDS[index(DURATION,4)]*1000;
    private final ArtistTransition wait=new ArtistTransition(ArtistTransition.WAIT_SECONDS[index(WAIT,4)]);
    private int fadeMs=2000;
    private long upgradeId=-1,gapUntil;
    private final AlbumBlur blur=new AlbumBlur(true);
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final RectF dest=new RectF();
    private final Random random=new Random();
    private final boolean anime=AmbientPrefs.anime();
    private final boolean online=!anime && flag(ONLINE),personal=!anime && flag(PERSONAL),artists=artists(),byTime=flag(TIME),
        byWeather=flag(WEATHER),zoom=flag(ZOOM),fade=flag(FADE);
    private final int collection=index(COLLECTION,AmbientSource.CATEGORIES.length),mode=index(PICTURE,4),
        seconds=AmbientSource.SECONDS[index(ROTATE,4)],minutes=AmbientSource.MINUTES[index(INTERVAL,4)],
        width=NeoPrefs.performance()==NeoPerformance.MAX?1920:1280;
    private final boolean artistMode=artists && artistOnline && (mode==0 || mode==3);
    private volatile int generation;
    private boolean busy,paused,playingMusic,sceneryOnly;
    private final boolean allowBlur=NeoPrefs.on(AlbumBlur.ENABLE) && NeoPrefs.on(AlbumBlur.SAVER);
    private int lastPersonal=-1;
    private long due,began,fadeAt,prepareAt=Long.MAX_VALUE;
    private final boolean prefetch=flag(PREFETCH),nativeNames=flag(NATIVE),perSong=flag(SONG) || seconds==0;
    private String[] names={""};
    private AmbientCommons.Result prepared;
    private AmbientCommons.Lookup preparedInfo,shownInfo;
    private String requested,track,performer="",countedTitle,countedArtist;
    private final AnimePictures<Frame> illustrations;
    private volatile int artSession;
    private boolean downloading;
    private volatile String lastIllustration="";
    private long downloadAfter;
    private final int creditMode=AmbientPrefs.caption();
    private Frame visible,coming;
    private static final class Frame {
        final Bitmap image;
        final boolean musician,fitted;
        final String credit,owner;
        AmbientSource.Photo photo;
        final int darkness;
        final long id;
        // This follows the image through fades. Artist searches never write it.
        long landscapeDue,creditAt;
        String illustration="";
        Frame(Bitmap image,String credit){this(image,"",credit,-1);}
        Frame(Bitmap image,String owner,String credit,long id){this(image,owner,credit,id,false);}
        Frame(Bitmap image,String owner,String credit,long id,boolean fitted){
            this.fitted=fitted;
            this.id=id;
            this.image=image;this.owner=owner;this.musician=!owner.isEmpty();this.credit=credit;
            int light=0;
            for(int i=0;i<12;i++){
                int rgb=image.getPixel((i%6+1)*image.getWidth()/8,(i<6?1:8)*image.getHeight()/10);
                light+=Color.green(rgb)*2+Color.red(rgb)+Color.blue(rgb);
            }
            darkness=light/(12*4);
        }
    }
    AmbientPhotos(Context c){
        ctx=c.getApplicationContext();
        illustrations=anime?new AnimePictures<>(ctx,true,false,pick->{
            Bitmap bitmap=GalleryWall.decodeBitmap(ctx,pick,width);
            Frame picture=new Frame(bitmap,"",pick.credit,-2);
            picture.illustration=pick.key;
            return picture;
        }):null;
        File dir=folder(ctx);
        commons=new AmbientCommons(dir,sources,AmbientPrefs.cache(),null,AmbientPrefs.queue(ctx));
        artistWorker=commons;
        DISK.execute(()->commons.cache.trim(dir,System.currentTimeMillis(),-1));
    }
    void stop(){
        artSession++;downloading=false;lastIllustration="";downloadAfter=0;
        pending.change("",0,false);
        wait.finish();upgradeId=-1;gapUntil=0;useCover=false;shownInfo=null;
        generation++;prepared=null;preparedInfo=null;prepareAt=Long.MAX_VALUE;busy=false;visible=coming=null;requested=track=null;due=0;blur.clear();
    }
    private Frame local(boolean own)throws IOException{
        if(own){
            List<Recs.Pick> picks=Photos.picks(ctx);
            if(!picks.isEmpty()){
                int index=random.nextInt(picks.size());
                if(index==lastPersonal)index=(index+1)%picks.size();
                lastPersonal=index;
                File file=picks.get(index).photo;
                if(file!=null && file.isFile())return new Frame(decode(file),Ui.tr("Personal photos"));
            }
        }
        try(InputStream in=ctx.getAssets().open("ambient-selfoss.jpg")){
            Bitmap b=BitmapFactory.decodeStream(in);
            if(b==null)throw new IOException();
            return new Frame(b,AmbientSource.selfoss());
        }
    }
    static void limitPixels(BitmapFactory.Options options,int width){
        if(!App.compact)return;
        int density=NeoLoad.imageDensity(options.outWidth,options.outHeight,options.inSampleSize,width);
        if(density==0)return;
        options.inScaled=true;
        options.inDensity=10000;
        options.inTargetDensity=density;
    }
    private Bitmap decode(File f)throws IOException{
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),options);
        if(options.outWidth<1 || options.outHeight<1 || options.outWidth>20000 || options.outHeight>20000)throw new IOException();
        options.inJustDecodeBounds=false;
        options.inSampleSize=1;
        while(options.outWidth/options.inSampleSize>width*1.5 || options.outHeight/options.inSampleSize>width*1.2)
            options.inSampleSize*=2;
        limitPixels(options,width);
        Bitmap b=BitmapFactory.decodeFile(f.getPath(),options);
        if(b==null)throw new IOException();
        return b;
    }
    // Flatten the adaptive layout on the decoder worker. Crossfades still draw just
    // one bitmap per layer, with no full-size blur or per-frame filter allocation.
    private Bitmap artistFrame(Bitmap photo){return fitFrame(photo,width,style);}
    static Bitmap fitFrame(Bitmap photo,int width,int style){
        if(style==ArtistBlend.CLASSIC)return classicFrame(photo,width);
        int side=ArtistBlend.SAMPLE,height=width*9/16;
        Bitmap small=Bitmap.createScaledBitmap(photo,side,side,true);
        int[] sample=new int[side*side];
        small.getPixels(sample,0,side,0,0,side,side);
        if(small!=photo)small.recycle();
        ArtistBlend layout=new ArtistBlend(width,photo.getWidth(),photo.getHeight(),sample);
        Bitmap wash=Bitmap.createBitmap(layout.background(width,sample),ArtistBlend.W,ArtistBlend.H,Bitmap.Config.ARGB_8888);
        Bitmap out=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(out);
        Paint filter=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
        canvas.drawBitmap(wash,null,new RectF(0,0,width,height),filter);
        wash.recycle();

        BitmapShader foreground=new BitmapShader(photo,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        Matrix matrix=new Matrix();
        matrix.setScale(layout.scale,layout.scale);
        matrix.postTranslate(layout.left,layout.top);
        foreground.setLocalMatrix(matrix);
        LinearGradient alpha=new LinearGradient(layout.left,0,width-layout.left,0,
            ArtistBlend.MASK,layout.stops(width),Shader.TileMode.CLAMP);
        filter.setShader(new ComposeShader(foreground,alpha,PorterDuff.Mode.DST_IN));
        canvas.drawRect(layout.left,0,width-layout.left,height,filter);
        photo.recycle();
        return out;
    }
    private static Bitmap classicFrame(Bitmap photo,int width){
        int w=photo.getWidth(),h=photo.getHeight();
        int side=AlbumField.SIDE,height=width*9/16;
        Bitmap small=Bitmap.createScaledBitmap(photo,side,side,true);
        int[] pixels=new int[side*side];
        small.getPixels(pixels,0,side,0,0,side,side);
        AlbumField.prepare(pixels,75,h>w?30:45);
        if(small!=photo)small.recycle();
        Bitmap wash=Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888);
        Bitmap out=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(out);
        Paint filter=new Paint(Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(wash,null,new RectF(0,0,width,height),filter);
        wash.recycle();
        float inset=AmbientSource.inset(width,height,w,h);
        canvas.drawBitmap(photo,null,new RectF(inset,0,width-inset,height),filter);
        photo.recycle();
        return out;
    }
    private Frame decode(AmbientCommons.Result choice){
        if(choice==null || !commons.cache.usable(choice.file,System.currentTimeMillis()))return null;
        try{
            Bitmap b=decode(choice.file);
            boolean fitted=!choice.photo.performer.isEmpty() && ArtistBlend.needsFrame(style,b.getWidth(),b.getHeight());
            if(fitted)b=artistFrame(b);
            Frame frame=new Frame(b,choice.photo.performer,showCredit || choice.photo.source==ArtistSources.WIKI?choice.photo.credit():choice.photo.source==ArtistSources.AUDIO?choice.photo.author:"",choice.photo.id,fitted);
            frame.photo=choice.photo;
            return frame;
        }
        catch(IOException corrupt){choice.file.delete();return null;}
    }
    // Prefetch compressed data only. Song changes do not restart the slideshow or its network job.
    private void preloadIllustration(long now){
        if(!anime || illustrations.downloads==0 || downloading || now<downloadAfter)return;
        downloading=true;downloadAfter=now+30000;
        int job=artSession;
        String previous=AnimePictures.wallId(lastIllustration);
        AnimePictures.NETWORK.execute(()->{
            boolean hit=false;
            try{hit=illustrations.download(previous,()->job==artSession);}
            finally{
                boolean loaded=hit;
                main.post(()->{
                    if(job!=artSession)return;
                    downloading=false;
                    if(loaded && !illustrations.pepper && visible!=null && visible.illustration.startsWith("a:"))
                        visible.landscapeDue=SystemClock.uptimeMillis();
                });
            }
        });
    }
    private Frame scenery(long skip){
        try{
            if(anime){
                int job=artSession;
                return illustrations.load(()->job==artSession,skip==-2?lastIllustration:"");
            }
            if(personal)return local(true);
            if(online){
                Frame photo=decode(commons.cached("",collection,skip,new AmbientCommons.Lookup()));
                if(photo!=null)return photo;
            }
            return local(false);
        }catch(Exception | OutOfMemoryError failure){
            try{return local(false);}catch(Exception | OutOfMemoryError missing){return null;}
        }
    }
    private void present(Frame frame,long now){
        if(frame==null)return;
        if(coming!=null){visible=coming;coming=null;began=now;}
        if(visible!=null && frame.musician && frame.id==visible.id){
            // The same image can have fresh, independently verified track metadata.
            frame.creditAt=visible.creditAt;visible=frame;return;
        }
        if(visible!=null && (frame.id>0 && frame.id==visible.id ||
                frame.credit.equals(AmbientSource.selfoss()) && visible.credit.equals(frame.credit))){
            frame.image.recycle();return;
        }
        frame.creditAt=now;
        if(!frame.musician){
            if(anime){
                lastIllustration=frame.illustration;
                preloadIllustration(now);
            }
            boolean placeholder=visible==null && frame.id==-1 && online && !personal;
            frame.landscapeDue=AmbientSource.landscapeDeadline(now,minutes,placeholder);
        }
        if(visible!=null && fade){
            fadeMs=visible.musician || frame.musician?artistFade:2000;
            coming=frame;fadeAt=now;
        }
        else{visible=frame;began=now;}
    }
    private static void discard(Frame frame){if(frame!=null)frame.image.recycle();}
    private boolean sameArtist(Frame frame){
        return frame!=null && artistWorker.handoff(frame.photo,false)==ArtistTransition.Handoff.KEEP;
    }
    private void start(boolean music,boolean hasCover,int code){
        int token=++generation;
        upgradeId=-1;
        useCover=false;
        busy=true;
        prepareAt=Long.MAX_VALUE;
        AmbientCommons.Result ready=prepared;
        AmbientCommons.Lookup prior=preparedInfo;
        prepared=null;preparedInfo=null;
        if(AmbientSource.wantsBlur(mode,music,hasCover)){
            wait.finish();visible=null;busy=false;due=Long.MAX_VALUE;return;
        }
        sceneryOnly=false;
        boolean showing=visible!=null && visible.musician;
        boolean same=showing && sameArtist(visible);
        // A track change can go straight to the new artist even in mixed mode.
        boolean eligible=music && artistMode;
        String wanted=eligible && !paused?performer:"";
        if(eligible && showing && (hold || ArtistTransition.same(visible.owner,performer)) && (performer.isEmpty() || paused)){
            // Some players publish the new title before the artist or briefly report pause.
            if(paused && same){wait.finish();busy=false;due=Long.MAX_VALUE;}
            else wait.begin(performer,SystemClock.uptimeMillis());
            return;
        }
        if(wanted.isEmpty())wait.finish();else wait.begin(wanted,SystemClock.uptimeMillis());
        AmbientSource.Photo outgoing=showing?visible.photo:null;
        boolean keep=showing && !wanted.isEmpty() && artistWorker.handoff(outgoing,hold)!=ArtistTransition.Handoff.DROP;
        boolean needScenery=AmbientSource.needsScenery(visible!=null,showing,keep);

        if(!needScenery && wanted.isEmpty()){
            busy=false;return;
        }
        long skip=visible==null?-1:visible.id;
        AmbientCommons worker=artistWorker;
        AmbientCommons.Lookup info=same && prior!=null?prior:new AmbientCommons.Lookup();
        DISK.execute(()->{
            if(token!=generation)return;
            Frame match=null;
            ArtistTransition.Handoff state=wanted.isEmpty()?ArtistTransition.Handoff.DROP:
                    worker.restoreForTransition(outgoing,hold);
            boolean alternate=state==ArtistTransition.Handoff.KEEP && !wanted.isEmpty();
            boolean retain=alternate && !same && !perSong;
            long exclude=keep && !alternate?-1:skip;
            try{
                if(!wanted.isEmpty() && !retain){
                    if(alternate && ready!=null && ready.photo.id!=skip && wanted.equals(ready.photo.performer) && (worker.song==null || worker.song.accepts(ready.photo))){
                        match=decode(ready);
                        info.fromDisk=true;info.source=ready.photo.source;
                    }
                    if(match==null)match=decode(worker.cached(wanted,0,exclude,info));
                    if(match==null && !alternate && token==generation)worker.skipEmpty(info);
                }
            }catch(RuntimeException | OutOfMemoryError ignored){}
            if(token!=generation){discard(match);return;}
            boolean conflict=keep && state==ArtistTransition.Handoff.DROP;
            Frame first=match!=null?match:(needScenery || conflict)?scenery(skip):null;
            main.post(()->{
                if(token!=generation){discard(first);return;}
                long at=SystemClock.uptimeMillis();
                if(expire(at)){discard(first);return;}
                if(conflict)visible=null;
                present(first,at);
                busy=false;
                if(retain){missed(at,info);return;}
                if(first!=null && first.musician){
                    artistShown(at,info);
                    if(!alternate && sources.resolve() && info.source==ArtistSources.WIKI){
                        // Keep the existing photo on screen until a higher-priority source succeeds.
                        if(coming==null)upgrade(first.id,info);
                        else upgradeId=first.id;
                    }
                }else if(!wanted.isEmpty()){
                    // Cache hits display immediately. Debounce only network work and
                    // begin the normal photo timeout after the song has settled.
                    if(info.emptyHit){
                        missed(at,info);
                    }else if(worker.song!=null && worker.needsLookup() && at<pending.stable &&
                            pending.schedule(worker.song.key,pending.stable)){
                        if(!keep)wait.finish();
                        sceneryOnly=true;
                        AmbientReport.save(wanted,info,Ui.tr("Waiting for the current song"));
                    }else if(alternate && prior!=null && ready==null){
                        missed(at,info);
                    }else{
                        AmbientReport.save(wanted,info,Ui.tr("Looking for photos…"));
                        fetchNext(wanted,code,exclude,info);
                    }
                }else{
                    if(music && artists && (mode==0 || mode==3)){
                        if(performer.isEmpty())AmbientReport.save("",info,Ui.tr("Missing or unrecognized artist"));
                        else if(!artistOnline)AmbientReport.save(performer,info,Ui.tr("Check active sources in Artist photos"));
                    }
                    if(first==null)due=at+2200;
                }
            });
        });
    }
    private void upgrade(long current,AmbientCommons.Lookup shown){
        int token=generation;
        AmbientCommons worker=artistWorker;
        String[] query=names;
        BooleanSupplier live=()->generation==token;
        prepareAt=Long.MAX_VALUE;
        IO.execute(()->{
            if(!live.getAsBoolean())return;
            AmbientCommons.Lookup info=new AmbientCommons.Lookup();
            info.cached=shown.cached;
            Frame match=null;
            try{
                AmbientCommons.Result result=worker.preferred(query,current,live,info);
                if(result!=null && live.getAsBoolean()){
                    match=decode(result);
                    if(match!=null && !info.fromDisk)info.cached++;
                }
            }catch(Exception failure){info.states[ArtistSources.AUDIO]=AmbientCommons.Lookup.message(failure);}
            catch(OutOfMemoryError low){info.reason=Ui.tr("Not enough TV memory");}
            Frame frame=match;
            main.post(()->{
                if(!live.getAsBoolean()){discard(frame);return;}
                long at=SystemClock.uptimeMillis();
                if(frame!=null){
                    present(frame,at);
                }else{
                    info.fromDisk=true;info.source=ArtistSources.WIKI;
                    info.states[ArtistSources.WIKI]=Ui.tr("TV cache");
                }
                artistShown(at,info);
            });
        });
    }
    private void artistShown(long at,AmbientCommons.Lookup info){
        pending.after=0;
        wait.finish();
        sceneryOnly=false;
        due=AmbientSource.next(at,true,true,seconds,minutes);
        shownInfo=info;
        Frame photo=coming!=null?coming:visible;
        if(artistWorker.song!=null && sameArtist(photo))ArtistChoices.current(artistWorker.song,photo.id);
        if(prefetch && mode==0)prepareAt=at+3000;
        AmbientReport.save(performer,info,info.origin());
    }
    // Also checked on the main thread before accepting a result, so a slow or queued
    // network response cannot extend the wait or overwrite the fallback for another song.
    private boolean expire(long now){
        if(!wait.expired(now))return false;
        generation++;
        busy=false;
        AmbientCommons.Lookup info=new AmbientCommons.Lookup();
        info.reason=performer.isEmpty()?Ui.tr("Artist not available yet"):Ui.tr("Search timed out");
        missed(now,info);
        return true;
    }
    private void missed(long at,AmbientCommons.Lookup info){
        wait.finish();
        pending.after=0;
        if(sameArtist(visible)){
            ArtistChoices.current(artistWorker.song,visible.id);
            due=AmbientSource.next(at,true,true,seconds,minutes);
            sceneryOnly=false;
            if(info.reason.isEmpty())info.reason=Ui.tr("No other photo yet");
            AmbientReport.save(performer,info,Ui.tr("Keeping artist photo"));
            return;
        }
        sceneryOnly=true;
        useCover=coverFallback && allowBlur && hasArtwork && (artistWorker.song==null || !artistWorker.song.stopped() && ArtistMatch.validId(artistWorker.song.selected) && !artistWorker.song.doubtful);
        AmbientReport.save(performer,info,useCover?Ui.tr("Blurred cover"):anime?"Anime":personal?Ui.tr("Personal photos"):Ui.tr("Landscapes"));
        if(visible!=null && !visible.musician)return;
        if(useCover){visible=coming=null;return;}
        // Only decode a landscape after an actual miss. Never keep a third bitmap while waiting.
        int token=++generation;
        busy=true;
        DISK.execute(()->{
            if(token!=generation)return;
            Frame fallback=scenery(-1);
            main.post(()->{
                if(token!=generation){discard(fallback);return;}
                busy=false;
                long now=SystemClock.uptimeMillis();
                if(fallback==null){visible=null;due=now+2200;}
                else present(fallback,now);
            });
        });
    }
    // Save at most one alternative on disk. No third decoded bitmap in memory.
    private void prepare(long showing){
        prepareAt=Long.MAX_VALUE;
        int token=generation;
        AmbientCommons worker=artistWorker;
        String[] query=names;
        AmbientCommons.Lookup previous=shownInfo;
        BooleanSupplier live=()->generation==token;
        IO.execute(()->{
            if(!live.getAsBoolean())return;
            AmbientCommons.Lookup info=new AmbientCommons.Lookup();
            AmbientCommons.Result choice=null;
            try{
                choice=worker.cached(query[0],0,showing,info);
                info.copy(previous);
                if(choice==null || info.candidates>info.cached || sources.resolve() && choice.photo.source==ArtistSources.WIKI){
                    AmbientCommons.Result candidate=worker.choose(query,0,width,showing,live,info);
                    if(candidate!=null)choice=candidate;
                    else if(choice!=null){info.fromDisk=true;info.source=choice.photo.source;}
                }
                if(choice!=null && !info.fromDisk)info.cached++;
            }catch(Exception failure){info.error(failure);}
            AmbientCommons.Result next=choice;
            main.post(()->{
                if(!live.getAsBoolean())return;
                prepared=next;preparedInfo=info;
                String origin=previous.origin();
                AmbientReport.save(performer,info,origin+(next==null?Ui.tr(" • no replacement yet"):Ui.tr(" • next photo ready")));
            });
        });
    }
    private void fetchNext(String artist,int code,long showing,AmbientCommons.Lookup info){
        busy=true;
        int token=++generation;
        int topic=AmbientSource.topic(collection,byTime,byWeather,Calendar.getInstance().get(Calendar.HOUR_OF_DAY),code,random.nextInt(1000));
        AmbientCommons worker=artist.isEmpty()?commons:artistWorker;
        String[] query=artist.isEmpty()?new String[]{""}:names;
        BooleanSupplier live=()->generation==token;
        IO.execute(()->{
            if(!live.getAsBoolean())return;
            Frame picture=null;
            try{
                if(!artist.isEmpty()?artistOnline:online && !personal){
                    AmbientCommons.Result result=worker.choose(query,topic,width,showing,live,info);
                    if(live.getAsBoolean() && result!=null){
                        picture=decode(result);
                        if(picture==null)info.reason=Ui.tr("Cannot read photo file");
                        else if(!info.fromDisk)info.cached++;
                    }
                }
            }catch(Exception problem){info.error(problem);}
            catch(OutOfMemoryError low){info.reason=Ui.tr("Not enough TV memory");}
            if(picture==null && artist.isEmpty() && live.getAsBoolean())picture=scenery(showing);
            Frame frame=picture;
            main.post(()->{
                if(!live.getAsBoolean()){discard(frame);return;}
                busy=false;
                long at=SystemClock.uptimeMillis();
                if(expire(at)){discard(frame);return;}
                if(!artist.isEmpty() && visible!=null && visible.musician &&
                        worker.handoff(visible.photo,hold)==ArtistTransition.Handoff.DROP)visible=null;
                present(frame,at);
                if(!artist.isEmpty()){
                    if(frame!=null)artistShown(at,info);
                    else missed(at,info);
                }else if(coming==null && (frame==null || frame!=visible)){
                    // A scheduled refresh can return the same image or no result.
                    // Back off a full interval instead of retrying on every draw.
                    if(visible!=null && !visible.musician){
                        visible.landscapeDue=AmbientSource.landscapeDeadline(at,minutes,false);
                    }else due=AmbientSource.landscapeDeadline(at,minutes,false);
                }
            });
        });
    }
    private void layer(Canvas c,Frame frame,float alpha,float scale){
        Bitmap b=frame.image;
        float s=Math.max(1920f/b.getWidth(),1080f/b.getHeight())*scale;
        float w=s*b.getWidth(),h=s*b.getHeight(),x=(1920-w)*.5f,y=(1080-h)*(frame.musician?.27f:.5f);
        dest.set(x,y,x+w,y+h);paint.setAlpha(Math.round(255*alpha));
        c.drawBitmap(b,null,dest,paint);
    }
    private Frame shown(long up){return useCover && hasArtwork?null:coming!=null && ArtistTransition.incoming(up-fadeAt,fadeMs)?coming:visible;}
    int light(long up){Frame f=shown(up);return f==null?0:f.darkness;}
    String credit(long up){
        Frame f=shown(up);
        if(f==null){
            if(blurCredit.isEmpty()){coverCreditAt=0;return "";}
            if(coverCreditAt==0)coverCreditAt=up;
            return GalleryMode.showCredit(creditMode,up-coverCreditAt)?blurCredit:"";
        }
        coverCreditAt=0;
        boolean required=f.credit.equals(AmbientSource.selfoss()) || f.photo!=null &&
                (f.photo.source==ArtistSources.WIKI || f.photo.source==ArtistSources.AUDIO);
        return required || GalleryMode.showCredit(creditMode,up-f.creditAt)?f.credit:"";
    }
    private String blurCredit="";
    private long coverCreditAt;
    boolean transitioning(){return coming!=null;}
    boolean still(long now,boolean calm){
        if(coming!=null || visible==null || busy || downloading)return false;
        if(creditMode==GalleryMode.BRIEF && now-visible.creditAt<GalleryMode.CREDIT_MS+500)return false;
        return !zoom || calm || visible.fitted || now-began>=60000;
    }
    void draw(Canvas c,long up,NowPlaying.Watch session,boolean music,boolean calm,int code){
        String key=music?session.trackArtist:null;
        if(key==null)key="";
        String title=music?session.mediaTitle:"";
        if(anime && visible!=null && !visible.musician && visible.landscapeDue-up<=20000)preloadIllustration(up);
        // A player may drop its entire media session briefly between tracks. Preserve only
        // the dominant image during this gap, without looking up any artist in the background.
        if(!music && playingMusic && !paused && hold && shown(up)!=null && shown(up).musician){
            if(gapUntil==0){
                generation++;wait.finish();busy=false;
                visible=shown(up);coming=null;gapUntil=up+1200;
                prepared=null;preparedInfo=null;upgradeId=-1;prepareAt=Long.MAX_VALUE;
                requested=null;
            }
            if(up<gapUntil){
                c.drawColor(0xff101720);
                layer(c,visible,1,1);
                return;
            }
        }
        gapUntil=0;
        boolean resumed=artistMode && paused && music && !session.paused;
        paused=music && session.paused;
        String album=music?session.trackAlbum:null;
        boolean metadata=artistMode && music && (!Objects.equals(title,track) || !Objects.equals(album,lastAlbum));
        lastAlbum=album;
        boolean changed=metadata || requested==null || (artistMode || mode==2) && (!requested.equals(key) || music!=playingMusic);
        boolean newSong=music && !Objects.equals(title,track);
        Bitmap art=music?session.artwork:null;
        boolean hasCover=art!=null && !art.isRecycled() && allowBlur;
        hasArtwork=hasCover;
        boolean explicitBlur=AmbientSource.wantsBlur(mode,music,hasCover);
        boolean rotate=artistMode && newSong && perSong && !paused &&
                (visible!=null && visible.musician || coming!=null && coming.musician);
        if(changed || rotate || resumed && coming==null && (visible==null || !sameArtist(visible) || due==Long.MAX_VALUE && seconds!=0)
                || mode==2 && music && !busy && (hasCover && visible!=null || !hasCover && visible==null && due==Long.MAX_VALUE)){
            // A landscape-to-landscape fade belongs to the slideshow, not the song.
            if(coming!=null && (visible.musician || coming.musician || explicitBlur)){
                // On a rapid skip, retain the dominant frame and its matching credit.
                if(ArtistTransition.incoming(up-fadeAt,fadeMs)){visible=coming;began=up;}
                coming=null;
            }
            if(changed){
                shownInfo=null;
                prepared=null;preparedInfo=null;
                names=music?AmbientSource.names(key):new String[]{""};
                performer=names[0];
                if(!nativeNames)names=new String[]{performer};
                artistWorker=commons;
                pending.change("",0,false);
                if(artistMode && music && !performer.isEmpty()){
                    ArtistMatch song=ArtistChoices.read(performer,title,album);
                    artistWorker=new AmbientCommons(folder(ctx),sources,commons.cache,song,commons.queue);
                    pending.change(song.key,up,artistWorker.needsLookup());
                    if(song.selected.equals(ArtistMatch.KR) && nativeNames)names=new String[]{performer,"세븐틴"};
                    ArtistChoices.current(song,sameArtist(visible)?visible.id:-1);
                }
            }
            if(visible!=null && visible.musician && (!music || (performer.isEmpty()?!hold:
                    artistWorker.handoff(visible.photo,hold)==ArtistTransition.Handoff.DROP)))visible=null;
            playingMusic=music;requested=key;
            blur.clear();
            if(metadata && !perSong && !paused && sameArtist(visible)){
                generation++;busy=false;wait.finish();upgradeId=-1;prepareAt=Long.MAX_VALUE;
                if(due==Long.MAX_VALUE && seconds!=0)due=AmbientSource.next(up,true,true,seconds,minutes);
            }else start(music,hasCover,code);
        }
        track=title;
        if(paused && pending.after>0)pending.after=0;
        expire(up);
        if(music && !paused && commons.cache.smart && title!=null &&
                (!title.equals(countedTitle) || !performer.equalsIgnoreCase(countedArtist))){
            Frame onScreen=shown(up);
            if(onScreen!=null && sameArtist(onScreen)){
                countedTitle=title;countedArtist=performer;
                long id=onScreen.id;
                String artist=performer;
                DISK.execute(()->AmbientCache.played(folder(ctx),id,artist));
            }
        }
        if(!busy && coming==null && !paused && !explicitBlur && music && artistMode
                && artistWorker.song!=null && pending.take(artistWorker.song.key,up,true)){
            start(true,hasCover,code);
        }
        if(!busy && coming==null && !paused && !explicitBlur && !(useCover && hasCover)
                && !(pending.after>0 && up<pending.stable)){
            boolean photo=visible!=null && visible.musician;
            if(upgradeId>=0 && photo && visible.id==upgradeId){
                upgradeId=-1;
                upgrade(visible.id,shownInfo);
            }else if(up>=(visible!=null && !photo?visible.landscapeDue:due)){
                if(!sceneryOnly && AmbientSource.wantsArtist(mode,music,artistOnline,artists,performer,photo))
                    start(music,hasCover,code);
                else fetchNext("",code,visible==null?-1:visible.id,new AmbientCommons.Lookup());
            }else if(photo && up>=prepareAt)prepare(visible.id);
        }
        c.drawColor(0xff101720);
        if(useCover && hasCover && blur.draw(c,art,session.paused,true)){
            if(coming!=null){visible=coming;coming=null;}
            blurCredit=Ui.tr("Album art");return;
        }
        if(visible==null){
            blurCredit=explicitBlur && blur.draw(c,art,session.paused,true)?Ui.tr("Album art"):"";
            return;
        }
        blur.clear();
        float z=zoom && !calm && !visible.fitted?1+.035f*Math.min(1,(up-began)/60000f):1;
        layer(c,visible,1,z);
        if(coming!=null){
            layer(c,coming,ArtistTransition.opacity(up-fadeAt,fadeMs),1);
            if(up-fadeAt>=fadeMs){visible=coming;coming=null;began=up-fadeMs/2;}
        }
    }
}
