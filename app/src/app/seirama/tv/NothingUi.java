package app.seirama.tv;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import static app.seirama.tv.MaterialPalette.*;

/** Small, reusable drawing primitives. Called only on the UI thread. */
final class NothingUi {
    private NothingUi(){}
    static final String DOTS="nothingDots", MATRIX="nothingClock", LED="nothingLed";
    private static final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint dot=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint suffix=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final float[] points=new float[4*7*5*2];
    private static BitmapShader lightGrid,darkGrid;
    static int red(boolean dark){return dark?SIGNAL:SIGNAL_DARK;}
    static boolean on(String key){return MaterialStyle.nothing() && NeoPrefs.on(key);}
    private static BitmapShader tile(boolean dark){
        Bitmap b=Bitmap.createBitmap(18,18,Bitmap.Config.ARGB_8888);
        ink.setColor(dark?0x35FFFFFF:0x29000000);
        new Canvas(b).drawCircle(9,9,1.7f,ink);
        return new BitmapShader(b,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
    }
    static void grid(Canvas c,float l,float t,float r,float b,float radius,boolean dark){
        if(!NeoPrefs.on(DOTS))return;
        if(dark && darkGrid==null)darkGrid=tile(true);
        if(!dark && lightGrid==null)lightGrid=tile(false);
        ink.setShader(dark?darkGrid:lightGrid);
        ink.setAlpha(255);
        c.drawRoundRect(l,t,r,b,radius,radius,ink);
        ink.setShader(null);
    }
    static void panel(Canvas c,float l,float t,float r,float b,boolean dark){
        ink.setColor(dark?0xFF161616:0xFFFAFAFA);
        c.drawRoundRect(l,t,r,b,34,34,ink);
        grid(c,l,t,r,b,34,dark);
    }
    static void marker(Canvas c,float x,float y,float radius,boolean dark){
        ink.setColor(red(dark));c.drawCircle(x,y,radius,ink);
    }
    static void clock(Canvas c,String time,float x,float baseline,float max,float height,int fg,int signal,Paint fallback){
        int end=NothingFace.end(time);
        if(end==0 || !NeoPrefs.on(MATRIX)){
            int old=fallback.getColor();float size=fallback.getTextSize();
            fallback.setColor(fg);fallback.setTextSize(height*1.23f);
            Frames.line(c,time,x,baseline,max,fallback);
            fallback.setTextSize(size);fallback.setColor(old);return;
        }
        int cells=(end-1)*6+2;
        suffix.setTypeface(Typeface.MONOSPACE);
        suffix.setTextSize(height*.31f);suffix.setColor(fg);
        float tail=time.length()>end?suffix.measureText(time,end,time.length())+height*.1f:0;
        float step=Math.min(height/7f,max/(cells+tail*7/height));
        float start=x+step*.5f,top=baseline-6.5f*step;
        int n=0;
        for(int i=0;i<end;i++){
            int digit=Character.digit(time.charAt(i),10);
            if(digit<0){
                ink.setColor(signal);
                c.drawCircle(start+step*.5f,top+step*2,step*.56f,ink);
                c.drawCircle(start+step*.5f,top+step*4,step*.56f,ink);
                start+=step*3;continue;
            }
            int[] rows=NothingFace.GLYPH[digit];
            for(int row=0;row<7;row++)for(int col=0;col<5;col++){
                if((rows[row]&(16>>col))==0)continue;
                points[n++]=start+col*step;points[n++]=top+row*step;
            }
            start+=step*6;
        }
        dot.setColor(fg);dot.setStrokeWidth(.81f*step);dot.setStrokeCap(Paint.Cap.ROUND);
        c.drawPoints(points,0,n,dot);
        if(time.length()>end){
            suffix.setTextSize(step*2.17f);
            c.drawText(time,end,time.length(),x+cells*step+step*.7f,baseline,suffix);
        }
    }
    static void leds(Canvas c,float x,float bottom,float width,long position,boolean still){
        int cols=24;
        float step=width/cols;
        int n=0;
        for(int i=0;i<cols;i++){
            int h=NothingFace.level(i,position,still);
            for(int j=0;j<h;j++){
                points[n++]=x+(i+.5f)*step;points[n++]=bottom-j*step;
            }
        }
        dot.setStrokeWidth(step*.66f);dot.setStrokeCap(Paint.Cap.ROUND);dot.setColor(SIGNAL);
        c.drawPoints(points,0,n,dot);
    }
    private static final int[] NAV={R.drawable.nothing_home,R.drawable.nothing_explore,
            R.drawable.nothing_apps,R.drawable.nothing_settings,R.drawable.nothing_music,R.drawable.nothing_camera};
    private static final Drawable[] icons=new Drawable[NAV.length];
    static void icon(Canvas c,int id,float x,float y,int size,int fg){
        Drawable d=icons[id];
        if(d==null)icons[id]=d=Prefs.context().getDrawable(NAV[id]).mutate();
        d.setBounds(0,0,size,size);d.setTint(fg);
        c.save();c.translate(x-size*.5f,y-size*.5f);d.draw(c);c.restore();
    }
}
