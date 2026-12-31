package app.seirama.tv;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.ViewOutlineProvider;
import static app.seirama.tv.MaterialPalette.*;

/** Shared, local theme preferences. No album art or wallpaper bitmaps retained here. */
final class MaterialStyle {
    private static volatile int version=-1;
    private static boolean homeTheme;
    private static final int[] choices=DEFAULTS.clone();
    private static volatile int systemColor;
    private static volatile long checked;
    private static int lastApp,lastMusic;
    private static boolean preferMusic;
    static int choice(int index){
        if(version!=Prefs.version){
            int read=Prefs.version;
            android.content.SharedPreferences sp=Prefs.store();
            homeTheme=Prefs.TOP_CONTINUE.equals(Prefs.topContent());
            for(int i=0;i<choices.length;i++)choices[i]=valid(i,sp.getInt(KEYS[i],DEFAULTS[i]));
            version=read;
        }
        return choices[index];
    }
    static ThemeDesign design(){
        if(Prefs.context()==null)return ThemeDesign.NEO;
        int id=choice(0);
        return homeTheme?ThemeDesign.from(id):ThemeDesign.NEO;
    }
    static boolean enabled(){return design().material;}
    static boolean expressive(){return design()==ThemeDesign.EXPRESSIVE;}
    static boolean anime(){return design()==ThemeDesign.ANIME;}
    static boolean gallery(){return design()==ThemeDesign.GALLERY || anime();}
    static boolean nothing(){return design()==ThemeDesign.NOTHING;}
    static Spring focusSpring(float value){return design().spring(enabled()?motion():0,value);}
    static Typeface heading(){return enabled()?(expressive()?Ui.displaySemibold:Ui.semibold):Ui.bold;}
    static void set(int i,int value){
        android.content.SharedPreferences.Editor edit=Prefs.store().edit().putInt(KEYS[i],valid(i,value));
        if(i==2)edit.putInt(KEYS[1],MANUAL);
        edit.apply();
        Prefs.version++;
    }
    static int motion(){return !android.animation.ValueAnimator.areAnimatorsEnabled()?1:choice(5);}
    static float radius(){return design().radius(choice(4));}
    static int wall(){
        if(systemColor!=0)return systemColor;
        int hour=java.time.LocalTime.now().getHour();
        return PALETTE[choice(6)!=0?0:hour<6?0:hour<11?3:hour<16?1:hour<19?4:0];
    }
    // API 27+ exposes the palette without reading the wallpaper image. Called on the app loader.
    static void readWallpaper(Context context){
        long now=android.os.SystemClock.elapsedRealtime();
        if(android.os.Build.VERSION.SDK_INT<27 || checked!=0 && now-checked<60000)return;
        checked=now;
        try{
            android.app.WallpaperColors colors=WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            systemColor=colors==null?0:colors.getPrimaryColor().toArgb();
        }catch(RuntimeException unavailable){systemColor=0;}
    }
    static int resolve(int app,int music,boolean playing){
        if(anime())return AnimeMode.accent(GalleryOptions.index(AnimeMode.PALETTE,6),GalleryWall.accent);
        if(gallery())return playing && music!=0?tone(music,1):GalleryWall.accent;
        if(nothing())return MONO;
        return tone(seed(choice(1),wall(),app,music,playing,choice(2)),choice(3));
    }
    static int select(int app,int music,boolean playing){
        lastApp=app;lastMusic=music;preferMusic=playing;
        return resolve(app,music,playing);
    }
    static int accent(){return resolve(lastApp,lastMusic,preferMusic);}
    static int media(int seed){return resolve(lastApp,seed,true);}
    static boolean dark(){
        // Use the same cached sunrise, sunset and local schedule as HomeView.
        String mode=Prefs.theme();
        if("light".equals(mode))return false;
        if("dark".equals(mode))return true;
        HomeData.Weather weather=HomeData.get(Prefs.context()).weather;
        return HomeData.isNight(mode,System.currentTimeMillis(),weather.sunrise,weather.sunset,
                Prefs.darkFrom(),Prefs.darkUntil());
    }
    static boolean neoLight(){
        return neoLight(false);
    }
    static boolean neoLight(boolean playback){
        ThemeDesign style=design();
        if(!homeTheme || playback || !NeoPalette.followsMode(style,playback) && style!=ThemeDesign.NOTHING)return false;
        return !dark();
    }
    static NeoPalette neoPalette(){
        return neoLight()?NeoPalette.LIGHT:NeoPalette.DARK;
    }
    static void clip(View v,float portion){
        if(!enabled())return;
        final float fraction=portion*radius()/38;
        v.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline out){
                int w=view.getWidth(),h=view.getHeight();
                out.setRoundRect(0,0,w,h,Math.min(w,h)*fraction);
            }
        });
        v.setClipToOutline(true);
    }
    static void panel(Canvas c,Paint p,float l,float t,float r,float b,float rad,int face){
        rad=Math.min(rad,Math.min(b-t,r-l)*.5f);
        p.setStyle(Paint.Style.FILL);
        if(b-t>100){
            p.setColor(0x0B000000);c.drawRoundRect(l-3,t+2,r+3,b+8,rad+3,rad+3,p);
            p.setColor(0x12000000);c.drawRoundRect(l,t+3,r,b+4,rad,rad,p);
        }
        p.setColor(face);c.drawRoundRect(l,t,r,b,rad,rad,p);
    }
    static void track(Canvas c,Paint p,float l,float y,float r,float height,float fraction,int active,boolean thumb){
        float h=height/2;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.alpha(active,.20f));
        c.drawRoundRect(l,y-h,r,y+h,h,h,p);
        if(fraction<0 || !Float.isFinite(fraction))return;
        float x=l+(r-l)*Ui.clamp(fraction);
        p.setColor(active);
        if(x>l)c.drawRoundRect(l,y-h,x,y+h,h,h,p);
        if(!thumb)return;
        if(expressive())c.drawRoundRect(x-5,y-height*1.35f,x+5,y+height*1.35f,5,5,p);
        else c.drawCircle(x,y,height*.94f,p);
    }
    static void toggle(Canvas c,Paint p,float x,float y,boolean on,boolean focus,int a,boolean dark){
        int bg=MaterialPalette.surface(a,dark);
        int ink=MaterialPalette.text(a,dark);
        int track=on?(focus?NeoHome.INK:MaterialPalette.primary(a,dark)):
                (focus?MaterialPalette.mix(a,NeoHome.INK,.35f):MaterialPalette.mix(bg,ink,.39f));
        p.setStyle(Paint.Style.FILL);p.setColor(track);
        c.drawRoundRect(x-43,y-22,x+43,y+22,22,22,p);
        p.setColor(focus?a:bg);
        if(!on)c.drawRoundRect(x-40,y-19,x+40,y+19,19,19,p);
        if(!on)p.setColor(track);
        c.drawCircle(x+(on?21:-21),y,on?16:11,p);
    }
    static android.graphics.drawable.GradientDrawable rounded(int fill,float radius){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(fill);shape.setCornerRadius(radius);
        return shape;
    }
    static void focus(Canvas c,Paint p,RectF r,float radius,float k,float f,int color,boolean thick){
        p.setStyle(Paint.Style.FILL);
        if(gallery()){
            if(f<=.01f)return;
            float d=(thick?8:5)*k*f;
            if(anime()){
                int glow=accent();
                for(int i=3;i>=1;i--){
                    float edge=d+i*4*k*f;
                    p.setColor(Ui.alpha(glow,(i==1?.42f:i==2?.20f:.09f)*f));
                    c.drawRoundRect(r.left-edge,r.top-edge,r.right+edge,r.bottom+edge,radius+edge,radius+edge,p);
                }
            }
            p.setColor(Ui.alpha(0xFFFFFFFF,f));
            c.drawRoundRect(r.left-d,r.top-d,r.right+d,r.bottom+d,radius+d,radius+d,p);
            return;
        }
        if(nothing()){
            if(f<=.01f)return;
            float d=(thick?10:6)*k*f;
            p.setColor(Ui.alpha(SIGNAL,f));
            c.drawRoundRect(r.left-d,r.top-d,r.right+d,r.bottom+d,radius+d,radius+d,p);
            return;
        }
        p.setColor(0x18000000);
        c.drawRoundRect(r.left-2*k,r.top+2*k,r.right+2*k,r.bottom+6*k,radius,radius,p);
        if(f<=.01f)return;
        for(int i=3;i>=1;i--){
            float d=(i==1?(thick?9:6):i*6)*k*f;
            p.setColor(Ui.alpha(color,f*(i==1?1:i==2?.19f:.09f)));
            c.drawRoundRect(r.left-d,r.top-d,r.right+d,r.bottom+d,radius+d,radius+d,p);
        }
    }
    static final class Backdrop {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path flower=new Path();
        private Shader shader;
        private int cached,base;
        private boolean wasDark;
        Backdrop(){
            for(int i=0;i<144;i++){
                double a=i*Math.PI/72;
                double size=1+.095*Math.cos(9*a);
                float x=(float)(size*Math.cos(a)),y=(float)(size*Math.sin(a));
                if(i==0)flower.moveTo(x,y);else flower.lineTo(x,y);
            }
            flower.close();
        }
        void draw(Canvas c,int accent,boolean dark){
            if(nothing()){
                c.drawColor(MaterialPalette.base(MONO,dark));
                NothingUi.grid(c,0,0,1920,1080,0,dark);
                return;
            }
            if(cached!=accent || wasDark!=dark || shader==null){
                cached=accent;wasDark=dark;
                base=base(accent,dark);
                shader=new LinearGradient(210,1020,1720,0,base,mix(base,accent,dark?.24f:.48f),Shader.TileMode.CLAMP);
            }
            if(choice(6)==2){c.drawColor(base);return;}
            paint.setShader(shader);paint.setColor(Color.WHITE);
            c.drawRect(0,0,1920,1080,paint);paint.setShader(null);
            if(!expressive() || choice(6)!=0)return;
            paint.setColor(Ui.alpha(accent,dark?.14f:.32f));
            c.save();c.translate(1600,394);c.scale(590,520);c.rotate(17);c.drawPath(flower,paint);c.restore();
            paint.setColor(Ui.alpha(accent,dark?.09f:.28f));
            c.drawOval(618,713,2075,1473,paint);
            paint.setColor(Ui.alpha(accent,dark?.24f:.6f));
            c.save();c.translate(809,204);c.rotate(-18);c.scale(56,56);c.drawPath(flower,paint);c.restore();
            paint.setColor(base);c.drawCircle(809,204,16,paint);
        }
    }
}
