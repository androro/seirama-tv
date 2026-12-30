package app.seirama.tv;

import android.graphics.*;
import android.os.SystemClock;
import static app.seirama.tv.AlbumField.*;

/** One instance per visible music surface. No network, decoder or independent frame loop. */
final class AlbumBlur {
    static final String ENABLE="neoAlbumBlur", MOVE="neoBlurMove", SAVER="neoBlurSaver",
            STRENGTH="neoBlurStrength", BRIGHTNESS="neoBlurLight", SPEED_KEY="neoBlurSpeed", CROSS="neoBlurFade";
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final AlbumField field=new AlbumField();
    private final boolean enabled,animate;
    private final int intensity,light,speed,fade;
    private Bitmap cover,current,previous;
    private int generation;
    private long since;
    boolean moving;
    AlbumBlur(boolean saver){
        if(MaterialStyle.nothing()){
            ColorMatrix mono=new ColorMatrix();mono.setSaturation(0);
            paint.setColorFilter(new ColorMatrixColorFilter(mono));
        }
        enabled=NeoPrefs.on(ENABLE) && (!saver || NeoPrefs.on(SAVER));
        animate=NeoPrefs.on(MOVE) && NeoPrefs.performance()!=NeoPerformance.SAVE;
        intensity=INTENSITY[choice(STRENGTH)];
        light=LIGHT[choice(BRIGHTNESS)];
        speed=choice(SPEED_KEY);
        fade=FADE[choice(CROSS)];
    }
    static int choice(String key){
        int i=Prefs.store().getInt(key,1);
        return i<0 || i>2?1:i;
    }
    private Bitmap prepare(Bitmap art){
        Bitmap small=Bitmap.createScaledBitmap(art,SIDE,SIDE,true);
        if(small.getConfig()==Bitmap.Config.HARDWARE)small=small.copy(Bitmap.Config.ARGB_8888,false);
        int[] px=new int[SIDE*SIDE];
        small.getPixels(px,0,SIDE,0,0,SIDE,SIDE);
        AlbumField.prepare(px,intensity,light);
        return Bitmap.createBitmap(px,SIDE,SIDE,Bitmap.Config.ARGB_8888);
    }
    void clear(){
        current=previous=cover=null;
        moving=false;
    }
    boolean draw(Canvas c,Bitmap art,boolean paused,boolean calm){
        if(!enabled || art==null || art.isRecycled()){clear();return false;}
        long now=SystemClock.uptimeMillis();
        boolean motion=animate && !calm && android.animation.ValueAnimator.areAnimatorsEnabled();
        if(cover!=art || generation!=art.getGenerationId()){
            cover=art;generation=art.getGenerationId();
            previous=motion?current:null;
            since=now;
            try{current=prepare(art);}
            catch(RuntimeException unavailable){current=previous=null;}
        }
        if(current==null){moving=false;return false;}
        moving=field.update(now,!paused,motion,speed);
        float f=motion && previous!=null?fraction(now-since,fade):1;
        if(f<1){
            moving=true;
            layer(c,previous,255);
        }else previous=null;
        layer(c,current,Math.round(255*f));
        return true;
    }
    private void layer(Canvas c,Bitmap image,int opacity){
        paint.setAlpha(opacity);
        c.drawBitmapMesh(image,X,Y,field.vertices,0,null,0,paint);
    }
}
