package app.seirama.tv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;

/** The home card alone repaints for weather motion. The warning also works over music and photos. */
final class WeatherVisual {
    private final Paint shape=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text=Ui.text(Ui.semibold,27,NeoHome.INK);
    private long minute=-1;
    private Bmkg.Warning previous;
    private String label;
    static int color(HomeData.Weather w){
        if(!LocalWeather.enabled(LocalWeather.COLOR))return w.isDay?0xFF80DBFF:0xFFA999FF;
        if(w.code>=95)return 0xFFC5ABFF;
        if(w.code>=51)return 0xFF87CBFD;
        if(!w.isDay)return 0xFFB2B6FA;
        if(w.code>=3)return 0xFFBFD5E4;
        if(w.code>=1)return 0xFF9ADFD9;
        return 0xFFFFDA82;
    }
    static boolean moving(HomeData.Weather w){
        return w.code>=1 && !Double.isNaN(w.temp) && LocalWeather.enabled(LocalWeather.MOTION)
                && (!MaterialStyle.enabled() || MaterialStyle.motion()!=1)
                && android.animation.ValueAnimator.areAnimatorsEnabled();
    }
    void sky(Canvas c,HomeData.Weather w){
        shape.setStrokeCap(MaterialStyle.enabled()?Paint.Cap.ROUND:Paint.Cap.BUTT);
        double t=SystemClock.uptimeMillis()/1000.;
        c.save();c.clipRect(1010,406,1326,522);
        shape.setColor(0x66FFFFFF);
        for(int i=0;i<2;i++){
            float x=1022+226*i+34*(float)Math.sin(.41*t+i),y=427+64*i;
            c.drawRoundRect(x-19,y,x+80,y+23,12,12,shape);
            c.drawCircle(x+12,y,14,shape);c.drawCircle(x+42,y-4,21,shape);
        }
        if(w.code>=51){
            shape.setStrokeWidth(3);
            shape.setColor(0x66325689);
            for(int i=0;i<12;i++){
                float y=(float)((t*66+i*37)%128),x=1030+25*i-y*.12f;
                c.drawLine(x,407+y,x-4,420+y,shape);
            }
        }
        if(w.code>=95){
            shape.setColor(Ui.alpha(0xFFFFEF89,.57f+.37f*(float)Math.cos(t*2.4)));
            shape.setStrokeWidth(6);
            c.drawLine(1298,418,1280,442,shape);
            c.drawLine(1278,442,1296,442,shape);
            c.drawLine(1294,442,1276,468,shape);
        }
        c.restore();
    }
    void banner(Canvas c,float k,LocalWeather local,boolean saver){
        long now=System.currentTimeMillis();
        Bmkg.Warning alert=local.warning(now);
        if(alert==null || saver && !LocalWeather.enabled(LocalWeather.SAVER))return;
        if(previous!=alert || minute!=now/60000){
            previous=alert;minute=now/60000;
            label=local.warningText(now);
        }
        if(label==null)return;
        c.save();c.scale(k,k);
        float width=Math.min(saver?1430:825,text.measureText(label));
        float x=saver?960-width/2+(minute%3-1)*35:1400-width/2;
        float y=saver?53+minute%4*6:282;
        shape.setColor(MaterialStyle.enabled()?0xFFFFDCC4:0xFFFFBB87);
        c.drawRoundRect(x-24,y-31,x+width+24,y+23,27,27,shape);
        Frames.line(c,label,x,y+6,width,text);
        c.restore();
    }
}
