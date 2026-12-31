package app.seirama.tv;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import android.text.TextPaint;
import android.text.TextUtils;
import static app.seirama.tv.AmbientPrefs.*;

/** Shared four-corner composition on a 1920 x 1080 stage. No player controls or duration rail. */
final class AmbientSaver {
    private final Context context;
    private final AmbientPhotos photos;
    private final AmbientLyrics lyrics=new AmbientLyrics();
    private final boolean temperature=flag(TEMP);
    private final int duration=AmbientBanner.DURATIONS[deviceMode()];
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Drawable cast;
    private Drawable networkIcon;
    private int networkId,session;
    private String networkName="";
    private long startedAt;
    private ExecutorService worker;
    private final int shade=new int[]{112,64,0}[index(BRIGHT,3)];
    private final Paint photo=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final Paint wash=new Paint(),pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint title=style(Ui.bold,41),artist=style(Ui.medium,28),author=style(Ui.semibold,26),
            location=style(Ui.regular,26),name=style(Ui.medium,27),hour=style(Ui.light,96),temp=style(Ui.medium,40);
    private final Rect crop=new Rect();
    private final RectF artBox=new RectF(86,68,174,156);
    private final Path clip=new Path();
    private int accent=0xffffd558;
    private String oldTitle,oldArtist,source,main,by,credit="",left="",right="",deviceName;
    private Bitmap cover;
    private boolean hadMusic;
    private String previousCredit="";
    private long changed=-1000;
    private static TextPaint style(Typeface face,int size){
        TextPaint paint=new TextPaint(Ui.text(face,size,Color.WHITE));
        paint.setShadowLayer(5,0,2,0xaa000000);return paint;
    }
    AmbientSaver(Context context){
        this.context=context;photos=new AmbientPhotos(context);
        clip.addRoundRect(artBox,12,12,Path.Direction.CW);
        hour.setLetterSpacing(-.04f);
        wash.setShader(new LinearGradient(0,0,0,1080,new int[]{0xd0000000,0x00000000,0x00000000,0xe8000000,0xf2000000},
            new float[]{0,.31f,.44f,.85f,1},Shader.TileMode.CLAMP));
        cast=duration==0?null:icon(R.drawable.ambient_cast,AmbientBanner.DEVICE_Y);
    }
    private Drawable icon(int id,int baseline){
        Drawable vector=context.getDrawable(id).mutate();
        int x=AmbientBanner.ICON_RIGHT;
        vector.setBounds(x-34,baseline-27,x,baseline+7);
        return vector;
    }
    void start(ExecutorService executor,long started){
        if(duration==0)return;
        session++;
        worker=executor;
        startedAt=started;
        refresh.run();
    }
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            if(worker==null || worker.isShutdown())return;
            int token=session;
            worker.execute(()->{
                AmbientNetwork snapshot=AmbientNetwork.read(context,ssid());
                ui.post(()->{
                    if(token!=session || worker==null)return;
                    long elapsed=SystemClock.uptimeMillis()-startedAt;
                    if(duration>0 && elapsed>=duration)return;
                    deviceName=fit(snapshot.device,name,600);
                    networkName=fit(snapshot.network,name,600);
                    if(networkId!=snapshot.icon){
                        networkId=snapshot.icon;
                        networkIcon=icon(networkId,AmbientBanner.NETWORK_Y);
                    }
                    if(duration<0 || elapsed+15000<duration)ui.postDelayed(refresh,15000);
                });
            });
        }
    };
    private void bannerRow(Canvas c,String label,Drawable icon,int y,int alpha){
        name.setAlpha(alpha);
        c.drawText(label,AmbientBanner.TEXT_RIGHT-name.measureText(label),y,name);
        icon.setAlpha(alpha);icon.draw(c);
    }
    private static String fit(String text,TextPaint p,int width){
        return TextUtils.ellipsize(text==null?"":text,p,width,TextUtils.TruncateAt.END).toString();
    }
    private void track(Canvas c,NowPlaying.Watch session){
        Bitmap art=session.artwork;
        if(cover!=art){
            cover=art;accent=MusicSaver.coverColor(art,0xffffd558);
        }
        if(!TextUtils.equals(oldTitle,session.mediaTitle) || !TextUtils.equals(oldArtist,session.trackArtist)
                || !TextUtils.equals(source,session.appName())){
            oldTitle=session.mediaTitle;oldArtist=session.trackArtist;source=session.appName();
            main=fit(oldTitle,title,845);
            String who=TextUtils.isEmpty(oldArtist)?session.source:oldArtist;
            by=fit(TextUtils.isEmpty(who) || TextUtils.equals(who,source)?source:
                    TextUtils.isEmpty(source)?who:who+" • "+source,artist,845);
        }
        c.save();c.clipPath(clip);
        if(art!=null && !art.isRecycled()){
            int side=Math.min(art.getWidth(),art.getHeight()),x=(art.getWidth()-side)/2,y=(art.getHeight()-side)/2;
            crop.set(x,y,x+side,y+side);c.drawBitmap(art,crop,artBox,photo);
        }else{
            pen.setColor(0x44ffffff);c.drawRect(artBox,pen);
            pen.setColor(accent);c.drawCircle(130,112,26,pen);
            pen.setColor(0xff262632);c.drawCircle(130,112,7,pen);
        }
        if(session.paused){
            c.drawColor(0x90000000);pen.setColor(Color.WHITE);
            c.drawRect(118,97,126,127,pen);c.drawRect(134,97,142,127,pen);
        }
        c.restore();
        c.drawText(main,199,106,title);
        artist.setAlpha(218);c.drawText(by,200,148,artist);
    }
    private void credits(Canvas c,String value,boolean music,long age,float visible){
        if(!value.equals(credit)){
            credit=value;
            int mark=value.indexOf(" • ");
            left=fit(mark<0?value:value.substring(0,mark),author,mark<0?716:394);
            right=mark<0?"":fit(value.substring(mark+3),location,290);
        }
        float show=AmbientBanner.opacity(duration,age);
        if(show>0 && deviceName!=null){
            int alpha=Math.round(255*show);
            bannerRow(c,deviceName,cast,AmbientBanner.DEVICE_Y,alpha);
            bannerRow(c,networkName,networkIcon,AmbientBanner.NETWORK_Y,alpha);
        }else if(show==0 && deviceName!=null){
            deviceName=null;networkName="";
        }
        if(credit.isEmpty())return;
        float w=author.measureText(left);
        float x=music?1834-w-(right.isEmpty()?0:location.measureText(" • ")+location.measureText(right)):86;
        float y=music?AmbientBanner.creditY(duration,age):AmbientAlignment.BASELINE;
        author.setAlpha(Math.round(250*visible));c.drawText(left,x,y,author);
        if(!right.isEmpty()){
            location.setAlpha(Math.round(150*visible));c.drawText(" • ",x+w,y,location);
            location.setAlpha(Math.round(211*visible));c.drawText(right,x+w+location.measureText(" • "),y,location);
        }
    }
    private void clock(Canvas c,String time,HomeData.Weather wx){
        float x=1834-hour.measureText(time);
        c.drawText(time,x,AmbientAlignment.BASELINE,hour);
        if(temperature && Prefs.weather() && !Double.isNaN(wx.temp)){
            String value=HomeData.degrees(wx.temp);
            x-=temp.measureText(value)+28;
            c.drawText(value,x,990,temp);
            Symbols.draw(context,c,Symbols.weather(wx.code,wx.isDay),x-37,975,42,WeatherVisual.color(wx));
        }
    }
    void draw(Canvas c,float scale,long up,long age,String time,HomeData.Weather wx,NowPlaying.Watch player,
              boolean music,WidgetText.Song song,boolean findingLyrics,boolean calm){
        c.save();c.scale(scale,scale);
        photos.draw(c,up,player,music,calm,wx.code);
        c.drawColor(shade<<24);
        wash.setAlpha(Math.min(255,179+photos.light(up)/3));
        c.drawRect(0,0,1920,1080,wash);
        c.translate((float)Math.sin(age/41000.)*11,(float)Math.cos(age/57000.)*9);
        if(hadMusic!=music){
            hadMusic=music;changed=up;
            if(!music){lyrics.stop();cover=null;accent=0xffffd558;}
        }
        if(music){
            c.save();
            c.translate(0,AmbientAlignment.trackOffset(song!=null,findingLyrics));
            track(c,player);
            c.restore();
            lyrics.draw(c,player,song,up,accent);
        }
        String next=photos.credit(up);
        if(!previousCredit.equals(next)){previousCredit=next;changed=up;}
        credits(c,next,music,age,Math.min(1,(up-changed)/550f));
        clock(c,time,wx);
        c.restore();
    }
    boolean moving(){return photos.transitioning();}
    boolean still(long now,long age,boolean calm){
        return !hadMusic && age>12000 && now-changed>700 && photos.still(now,calm);
    }
    void stop(){
        session++;worker=null;ui.removeCallbacks(refresh);
        deviceName=null;networkName="";
        photos.stop();lyrics.stop();cover=null;hadMusic=false;
    }
}
