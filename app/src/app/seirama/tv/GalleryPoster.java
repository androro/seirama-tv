package app.seirama.tv;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.Objects;
import static app.seirama.tv.GalleryMode.PosterFocus;

/** Optional Explore background. Read only the existing thumbnail cache after focus settles. */
final class GalleryPoster {
    private final PosterFocus focus=new PosterFocus();
    private final FramePulse pulse;
    private final Paint image=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Paint gradient=new Paint();
    private final RectF screen=new RectF(0,0,1920,1080);
    private final int[] pixels=new int[AlbumField.SIDE*AlbumField.SIDE];
    private String shown;
    private Bitmap current,previous;
    private long transition=-1;

    GalleryPoster(View sheet){
        pulse=new FramePulse(sheet);
        gradient.setShader(new LinearGradient(0,0,0,1080,new int[]{0xA5060910,0x15060910,0x75060910},
                new float[]{0,.42f,1},Shader.TileMode.CLAMP));
    }
    void clear(){
        pulse.cancel();focus.clear();
        current=previous=null;shown=null;transition=-1;
    }
    private Bitmap blur(Bitmap source){
        // Downsample once per accepted focus. The small opaque result is stretched back
        // to the original 16:9 aspect, with no wallpaper visible underneath.
        int side=AlbumField.SIDE;
        Bitmap small=Bitmap.createScaledBitmap(source,side,side,true);
        try{small.getPixels(pixels,0,side,0,0,side,side);}
        finally{if(small!=source)small.recycle();}
        AlbumField.prepare(pixels,25,55);
        return Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888);
    }
    private void update(String key,WatchArt art,long now,boolean animate){
        long wait=focus.waitMs(key,now);
        if(wait>0){pulse.request(wait);return;}
        if(Objects.equals(key,shown))return;
        Bitmap source=key==null?null:art.cachedPoster(key);
        Bitmap next=null;
        if(source!=null && !source.isRecycled()){
            try{next=blur(source);}catch(RuntimeException | OutOfMemoryError unavailable){next=null;}
        }
        // A late thumbnail triggers a normal sheet redraw. Never wait for it in a loop.
        if(next==null && current==null)return;
        previous=animate?current:null;
        current=next;shown=next==null?null:key;
        transition=animate?now:-1;
    }
    private void poster(Canvas c,Bitmap frame,int opacity){
        image.setAlpha(opacity);c.drawBitmap(frame,null,screen,image);
    }
    void draw(Canvas c,float k,GalleryWall wall,WatchArt art,WatchNext.Item item,boolean animate){
        long now=SystemClock.uptimeMillis();
        String key=item==null || item.pictureUri==null?null:item.pictureKey;
        update(key,art,now,animate);
        float t=transition<0 || !animate?1:AlbumField.fraction(now-transition,PosterFocus.FADE);
        if(t>=1){previous=null;transition=-1;}
        else pulse.request(Math.min(NeoPrefs.performance().detailMs,PosterFocus.FADE-(now-transition)));
        // Between wallpaper and poster, fade through a dark frame rather than blending
        // unrelated images. Between posters, crossfade the two prefiltered frames.
        boolean swap=t<1 && (current==null || previous==null);
        Bitmap frame=swap && t<.5f?previous:current;
        if(frame==null)wall.draw(c,k,true);
        else{
            c.save();c.scale(k,k);
            if(!swap && previous!=null){
                poster(c,previous,255);poster(c,current,Math.round(255*t));
            }else poster(c,frame,255);
            c.drawRect(0,0,1920,1080,gradient);
            c.restore();
        }
        if(swap)c.drawColor((Math.round(255*(1-Math.abs(2*t-1)))<<24)|0x090C11);
    }
}
