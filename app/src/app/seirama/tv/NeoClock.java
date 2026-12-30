package app.seirama.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Calendar;

/** The idle clock. Static text and the three forecasts are recorded once per minute by DreamView. */
final class NeoClock {
    private static final int BLACK = 0xFF09090D, GOLD = 0xFFFFD469;
    static final int CARD=0xFF272733;
    private float colonX,colonY,colonRadius;
    private final Paint countdown=Ui.text(Ui.semibold,33,NeoHome.PAPER);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint digits = Ui.numbers(Ui.bold, 322, NeoHome.PAPER);
    private final Paint date = Ui.text(Ui.bold, 42, BLACK);
    private final Paint current = Ui.text(Ui.bold, 46, NeoHome.PAPER);
    private final Paint label = Ui.text(Ui.bold, 26, NeoHome.PAPER);
    private final Paint hour = Ui.numbers(Ui.bold, 44, NeoHome.PAPER);
    private final Paint temp = Ui.numbers(Ui.bold, 64, NeoHome.PAPER);
    private final Paint detail = Ui.text(Ui.medium, 28, NeoHome.PAPER);
    private final Paint solar = Ui.numbers(Ui.bold, 36, NeoHome.PAPER);
    private final Path cloud = new Path(), moon = new Path(), star = new Path(), bolt = new Path();
    private int base, accent, paper, code;
    private boolean day;
    private static final int[] BASES={0xFF0C1229,0xFF231C3D,0xFF28211B,0xFF10263B,0xFF321C26,0xFF0C1229};
    private static final int[] TONES={0xFFAEBFFF,0xFFC6A2FF,0xFFFFDD80,0xFF81D9FF,0xFFFF9868,0xFFAEBFFF};
    private final boolean dynamic=NeoPrefs.on(NeoPrefs.SKY), lunar=NeoPrefs.on(NeoPrefs.MOON);
    private final NeoPerformance profile=NeoPrefs.performance();
    boolean calm;
    private final boolean alert=NeoPrefs.on(NeoPrefs.RAIN);
    private final Path lit=new Path();
    private final Paint glow=new Paint();
    private final Paint rainLabel=Ui.text(Ui.bold,31,0xFF88DDFF);
    private int layout;
    private float weatherOffset, night;
    private boolean waning;

    NeoClock() {
        digits.setLetterSpacing(-0.045f);
        label.setLetterSpacing(0.09f);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        cloud.moveTo(-123, 78);
        cloud.cubicTo(-218, 78, -218, -60, -125, -60);
        cloud.cubicTo(-104, -173, 62, -176, 89, -61);
        cloud.cubicTo(188, -77, 213, 78, 111, 78);
        cloud.close();
        moon.moveTo(7, -124);
        moon.cubicTo(-160, -112, -159, 117, -1, 125);
        moon.cubicTo(50, 127, 102, 100, 120, 43);
        moon.cubicTo(13, 86, -65, -33, 7, -124);
        moon.close();
        star.moveTo(0, -1);
        star.quadTo(0.13f, -0.14f, 1, 0);
        star.quadTo(0.13f, 0.14f, 0, 1);
        star.quadTo(-0.13f, 0.14f, -1, 0);
        star.quadTo(-0.13f, -0.14f, 0, -1);
        star.close();
        bolt.moveTo(5, 39);
        bolt.lineTo(-53, 119);
        bolt.lineTo(-7, 119);
        bolt.lineTo(-25, 190);
        bolt.lineTo(60, 91);
        bolt.lineTo(16, 91);
        bolt.lineTo(44, 39);
        bolt.close();
    }

    private static int mix(int[] colors,float stop){
        int i=Math.min(colors.length-2,(int)stop);
        return (int)new android.animation.ArgbEvaluator().evaluate(stop-i,colors[i],colors[i+1]);
    }

    private void palette(int h,float stop) {
        if(dynamic){
            base=mix(BASES,stop);
            accent=mix(TONES,stop);
            night=Math.max(0,1-Math.min(stop,5-stop));
            if(profile==NeoPerformance.MAX)glow.setShader(new RadialGradient(0,0,1040,(accent & 0xFFFFFF)|0x32000000,
                    accent & 0xFFFFFF,Shader.TileMode.CLAMP));
        } else if (h >= 5 && h < 10) {
            base = 0xFF211D19;
            accent = 0xFFFFDB6D;
        } else if (h >= 10 && h < 15) {
            base = 0xFF121E2B;
            accent = 0xFF82D8FF;
        } else if (h >= 15 && h < 18) {
            base = 0xFF291B21;
            accent = 0xFFFF9F66;
        } else if (h >= 18 && h < 22) {
            base = 0xFF21192F;
            accent = 0xFFC2A1FF;
        } else {
            base = 0xFF101017;
            accent = 0xFFA59CDE;
        }
        paper = (dynamic ? night>.95f : h >= 22 || h < 5) ? 0xFFE7E7F3 : NeoHome.PAPER;
        if(MaterialStyle.nothing()){
            accent=paper=MaterialPalette.MONO;
            base=MaterialPalette.base(accent,true);
        }else if(MaterialStyle.enabled()){
            int seed=MaterialStyle.choice(1)==MaterialPalette.AUTO?MaterialPalette.mix(accent,MaterialStyle.accent(),.44f):MaterialStyle.accent();
            accent=MaterialPalette.tone(seed,MaterialStyle.choice(3));
            base=MaterialPalette.base(accent,true);
            digits.setTypeface(MaterialStyle.expressive()?Ui.displaySemibold:Ui.displayMedium);
        }
        digits.setColor(MaterialStyle.enabled()?accent:paper);
        current.setColor(paper);
        label.setColor(accent);
        solar.setColor(paper);
        hour.setColor(paper);
        temp.setColor(accent);
        detail.setColor(0xFFC5C2CE);
    }

    int background() { return base; }
    int accent() { return accent; }

    void sky(Canvas c,float k,float t,float alpha){
        if(MaterialStyle.nothing())return;
        if(!dynamic || calm || profile==NeoPerformance.SAVE || !LocalWeather.enabled(LocalWeather.MOTION))return;
        c.save();
        c.scale(k,k);
        if(profile==NeoPerformance.MAX){
            c.save();
            c.translate(960+540*(float)Math.cos(.031*t),300+150*(float)Math.sin(.047*t));
            glow.setAlpha(Math.round(255*alpha));
            c.drawCircle(0,0,1040,glow);
            c.restore();
        }
        if(night>0){
            fill(paper);
            int stars=profile==NeoPerformance.MAX?48:16;
            for(int i=0;i<stars;i++){
                float x=(i*739+5*t)%1920, y=(i*313+49)%1080+10*(float)Math.sin(.15*t+i);
                float pulse=(float)Math.sin(i*2.31+t*(.53+.09*(i%5)));
                p.setAlpha(Math.round(alpha*night*(92+61*pulse)));
                c.drawCircle(x,y,1.6f+i%3+.7f*pulse,p);
            }
        }
        c.restore();
    }

    private void moonShape(long now){
        double phase=SaverClock.phase(now);
        waning=phase>.5;
        float x=120*(float)Math.cos(2*Math.PI*phase);
        // From north to south along the limb, then back along the projected terminator.
        lit.rewind();
        lit.moveTo(0,-120);
        lit.cubicTo(66.27f,-120,120,-66.27f,120,0);
        lit.cubicTo(120,66.27f,66.27f,120,0,120);
        lit.cubicTo(.552285f*x,120,x,66.27f,x,0);
        lit.cubicTo(x,-66.27f,.552285f*x,-120,0,-120);
        lit.close();
    }

    private void fill(int color) {
        if(MaterialStyle.nothing() && color==GOLD)color=MaterialPalette.MONO;
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
    }

    private void stroke(int color, float width) {
        if(MaterialStyle.nothing() && (color==GOLD || color==0xFF80D6FF))color=MaterialPalette.MONO;
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(MaterialStyle.enabled()?Paint.Cap.ROUND:Paint.Cap.BUTT);
        p.setStrokeJoin(MaterialStyle.enabled()?Paint.Join.ROUND:Paint.Join.MITER);
        p.setStrokeWidth(width);
    }

    private void solid(Canvas c, Path shape, int color, float width) {
        fill(color);
        c.drawPath(shape, p);
        if(MaterialStyle.enabled())return;
        stroke(BLACK, width);
        c.drawPath(shape, p);
    }

    private void sparkle(Canvas c, float x, float y, float size, int color) {
        if(MaterialStyle.enabled()){
            if(MaterialStyle.expressive()){fill(Ui.alpha(color,.69f));c.drawCircle(x,y,size*.24f,p);}
            return;
        }
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        solid(c, star, color, 5 / size);
        c.restore();
    }

    private void panel(Canvas c, float x, float y, float w, float h, int face, int shadow) {
        if(MaterialStyle.enabled()){
            MaterialStyle.panel(c,p,x,y,x+w,y+h,h<100?h/2:MaterialStyle.radius(),
                    face==CARD?MaterialPalette.surface(accent,true):face);
            return;
        }
        fill(shadow);
        c.drawRoundRect(x + 10, y + 10, x + w + 10, y + h + 10, 13, 13, p);
        fill(face);
        c.drawRoundRect(x, y, x + w, y + h, 13, 13, p);
        stroke(BLACK, 7);
        c.drawRoundRect(x, y, x + w, y + h, 13, 13, p);
    }

    void record(Canvas c, Context context, float k, String time, String today, HomeData.Weather wx, long now,
                boolean showForecast,int position) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        int hourNow=cal.get(Calendar.HOUR_OF_DAY);
        layout=position;
        weatherOffset=layout==1?-1032:0;
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long midnight = cal.getTimeInMillis();
        cal.add(Calendar.DAY_OF_YEAR, 1);
        long end = cal.getTimeInMillis();
        long rise = wx.sunrise < midnight ? wx.nextSunrise : wx.sunrise;
        long set = wx.sunset < midnight ? wx.nextSunset : wx.sunset;
        boolean todayKnown = rise >= midnight && set > rise && set < end;
        palette(hourNow,SaverClock.sky(now,todayKnown?rise:midnight+6*3600000L,
                todayKnown?set:midnight+18*3600000L));
        if(lunar)moonShape(now);
        code = wx.code;
        day = todayKnown ? now >= rise && now < set : wx.isDay;

        c.save();
        c.scale(k, k);
        boolean center=layout==2;
        if(MaterialStyle.nothing())NothingUi.grid(c,90,86,1830,1006,60,true);
        float left=layout==1?675:0;
        long rainAt=alert?SaverClock.rainAt(now,code,wx.hours,wx.hourCode):0;
        String remaining=todayKnown && NeoPrefs.on(NeoPrefs.SOLAR_COUNTDOWN)
                ? SaverClock.countdown(now,rise,set,wx.nextSunrise):"";
        boolean hasCountdown=!remaining.isEmpty();
        float lift=rainAt>0 && hasCountdown?41:0;
        c.save();
        c.translate(left,-lift);
        float dw = Math.min(760, date.measureText(today));
        float dateX=center?960-(dw+202)/2:145;
        c.save();
        if(!MaterialStyle.enabled())c.rotate(-2, dateX, 198);
        panel(c, dateX, 152, dw + 70, 88, accent, BLACK);
        Frames.line(c, today, dateX+35, 212, dw, date);
        c.restore();
        if(center){
            c.save();
            c.translate(dateX+156+dw,184);
            c.scale(.29f,.29f);
            icon(c,code,day,0,true);
            c.restore();
        }
        boolean extra=hasCountdown || rainAt>0;
        recordTime(c,time,extra?506:535);
        colonX+=left;
        colonY-=lift;
        c.save();
        if(extra)c.translate(0,-43);
        String city = Prefs.city();
        float cw = Math.min(current.measureText(city), 370);
        String value = HomeData.degrees(wx.temp);
        String condition=(wx.description==null?HomeData.condition(code,day):wx.description)
                +(wx.air==null?"":"   ·   AQI "+wx.air.index);
        float lineWidth=(city.isEmpty()?0:cw+72)+current.measureText(value)+24+current.measureText(condition);
        if(center)c.translate(810-Math.min(940,lineWidth)/2,0);
        float x = 150;
        if (!city.isEmpty()) {
            Frames.line(c, city, x, 628, cw, current);
            x += cw + 36;
            fill(accent);
            c.drawCircle(x, 611, 7, p);
            x += 36;
        }
        current.setColor(accent);
        c.drawText(value, x, 628, current);
        x += current.measureText(value) + 24;
        current.setColor(paper);
        Frames.line(c, condition, x, 628, 1090 - x, current);
        c.restore();
        if(rainAt>0){
            String rain=Ui.tr("Rain possible around ")+SaverClock.time(Ui.time(rainAt));
            Frames.line(c,rain,center?960-rainLabel.measureText(rain)/2:150,635,940,rainLabel);
        }
        if(hasCountdown){
            countdown.setColor(accent);
            Frames.line(c,remaining,center?960-countdown.measureText(remaining)/2:150,643+lift,950,countdown);
        }
        c.restore();

        if(!center)weatherPanel(c,context,todayKnown,rise,set);
        if(showForecast)forecast(c, wx, now);
        c.restore();
    }

    private void weatherPanel(Canvas c,Context context,boolean todayKnown,long rise,long set){
        c.save();
        c.translate(weatherOffset,0);
        // Halftone disc behind the moving weather illustration.
        fill((accent & 0xFFFFFF) | 0x52000000);
        if(MaterialStyle.enabled()){
            fill(Ui.alpha(accent,.095f));
            if(MaterialStyle.expressive()){
                c.save();c.translate(1478,315);
                for(int j=0;j<5;j++){c.drawRoundRect(-294,-145,294,145,145,145,p);c.rotate(36);}
                c.restore();
            }else c.drawCircle(1478,315,270,p);
        }else for (int j = -8; j <= 8; j++) {
            for (int i = -11; i <= 11; i++) {
                float r = (i * i / 121f + j * j / 64f);
                if (r < 1) c.drawCircle(1478 + i * 28, 325 + j * 27, 6.2f - 4.4f * r, p);
            }
        }
        if (todayKnown) {
            sunTime(c, context, 1176, true, rise);
            sunTime(c, context, 1496, false, set);
        }
        c.restore();
    }

    /** Record the digits once per minute. Only the two dots pulse in the animation pass. */
    private void recordTime(Canvas c,String time,float baseline){
        int sep=time.indexOf(':');
        colonRadius=0;
        if(NothingUi.on(NothingUi.MATRIX)){
            NothingUi.clock(c,time,layout==2?482:145,baseline,956,255,paper,MaterialPalette.SIGNAL,digits);
            return;
        }
        if(sep<=0 || sep==time.length()-1){
            Frames.line(c,time,layout==2?960-Math.min(975,digits.measureText(time))/2:128,baseline,975,digits);
            return;
        }
        String left=time.substring(0,sep), right=time.substring(sep+1);
        float width=digits.measureText(left);
        float gap=88, total=width+gap+digits.measureText(right), scale=Math.min(1,975/total);
        float origin=layout==2?960-total*scale/2:128;
        c.save();
        c.translate(origin,baseline);
        c.scale(scale,scale);
        c.drawText(left,0,0,digits);
        c.drawText(right,width+gap,0,digits);
        c.restore();
        colonX=origin+scale*(width+gap/2);
        colonY=baseline-Ui.halfCap(digits)*scale;
        colonRadius=(MaterialStyle.enabled()?19:23)*scale;
    }

    private void sunTime(Canvas c, Context context, float x, boolean rise, long at) {
        Symbols.draw(context, c, rise ? "sunrise" : "sunset", x + 35, 596, 65, MaterialStyle.nothing()?paper:rise ? GOLD : 0xFFFF9771);
        Frames.line(c, rise ? Ui.tr("Sunrise") : Ui.tr("Sunset"), x + 91, 582, 180, detail);
        Frames.line(c, SaverClock.time(Ui.time(at)), x + 91, 628, 180, solar);
    }

    private void forecast(Canvas c, HomeData.Weather wx, long now) {
        int start = 0;
        while (start < wx.hours.size() && wx.hours.get(start) <= now) start++;
        int count = Math.min(3, wx.hours.size() - start);
        if (count == 0) return;
        String heading = (count == 3 ? Ui.tr("Next 3 hours") : Ui.tr("Next hours")).toUpperCase(Ui.locale());
        float hw = Math.min(800, label.measureText(heading));
        c.save();
        c.translate(0,-14);
        Frames.line(c, heading, 148, 726, hw, label);
        fill(0x37FFFFFF);
        if(MaterialStyle.enabled())fill(Ui.alpha(accent,.19f));
        c.drawRoundRect(180+hw,714,1772,717,1.5f,1.5f,p);
        for (int i = 0; i < count; i++) {
            int index = start + i;
            int condition = wx.hourCode.get(index);
            boolean daytime = wx.hourDay.get(index);
            float x = 144 + 555 * i;
            panel(c, x, 762, 516, 164, CARD, accent);
            c.save();
            c.translate(x + 84, 846);
            c.scale(0.265f, 0.265f);
            icon(c, condition, daytime, 0, true);
            c.restore();
            Frames.line(c, SaverClock.time(Ui.time(wx.hours.get(index))), x + 161, 838, 185, hour);
            Frames.line(c, HomeData.condition(condition, daytime), x + 161, 885, 217, detail);
            String degrees = HomeData.degrees(wx.hourTemp.get(index));
            float width = Math.min(temp.measureText(degrees), 121);
            Frames.line(c, degrees, x + 484 - width, 866, width, temp);
        }
        c.restore();
    }

    void animate(Canvas c, float k, float dx, float dy, float t, float alpha) {
        if (alpha <= 0) return;
        if(!LocalWeather.enabled(LocalWeather.MOTION))t=0;
        c.save();
        c.translate(dx, dy);
        c.scale(k, k);
        if(colonRadius>0){
            fill(paper);
            p.setAlpha(Math.round(alpha*(174+81*(float)Math.cos(t*2*Math.PI/3))));
            c.drawCircle(colonX,colonY-2.15f*colonRadius,colonRadius,p);
            c.drawCircle(colonX,colonY+2.15f*colonRadius,colonRadius,p);
        }
        if(layout==2){c.restore();return;}
        c.translate(weatherOffset,0);
        if (alpha < 1) c.saveLayerAlpha(1090, 20, 1870, 560, Math.round(alpha * 255));
        c.translate(1475, 313);
        float pulse = calm || profile==NeoPerformance.SAVE?0:(float) Math.sin(t * 0.92);
        if(!calm && profile!=NeoPerformance.SAVE)sparkle(c, -265, -88, 44 + 4 * pulse, accent);
        if(!calm && profile==NeoPerformance.MAX){
            sparkle(c, 217, -137, 34 - 4 * pulse, GOLD);
            sparkle(c, 266, 46, 22 + 3 * pulse, paper);
        }
        c.translate(0, 8 * pulse);
        icon(c, code, day, t, false);
        if (alpha < 1) c.restore();
        c.restore();
    }

    private void icon(Canvas c, int condition, boolean daylight, float t, boolean small) {
        boolean cloudy = condition >= 2;
        boolean wet = condition >= 51;
        boolean snow = condition >= 71 && condition <= 77 || condition == 85 || condition == 86;
        float edge = small ? 18 : 10;
        if (!wet || (!daylight && lunar && !small)) {
            c.save();
            if (cloudy) {
                c.translate(wet?112:69, wet?-137:-67);
                float scale=wet?.62f:.86f;
                c.scale(scale, scale);
            } else {
                c.scale(1.24f, 1.24f);
            }
            if (daylight) {
                c.rotate(t * 2.7f);
                stroke(GOLD, MaterialStyle.enabled()?(small?17:10):(small?22:14));
                for (int i = 0; i < 12; i++) {
                    c.drawLine(0, -118, 0, -145, p);
                    c.rotate(30);
                }
                fill(GOLD);
                c.drawCircle(0, 0, 94, p);
                if(!MaterialStyle.enabled()){
                    stroke(BLACK, edge);
                    c.drawCircle(0, 0, 94, p);
                }
            } else {
                c.rotate(-12 + 4 * (float) Math.sin(t * 0.46));
                if(lunar){
                    if(waning)c.scale(-1,1);
                    fill(0xFF343858);
                    c.drawCircle(0,0,120,p);
                    fill(GOLD);
                    c.drawPath(lit,p);
                    if(!MaterialStyle.enabled()){
                        stroke(BLACK,edge);
                        c.drawCircle(0,0,120,p);
                        stroke(paper,small?7:3);
                        c.drawCircle(0,0,119-edge/2,p);
                    }
                }else{
                    solid(c, moon, GOLD, edge);
                    sparkle(c, 58, -47, 31, paper);
                }
            }
            c.restore();
        }
        if (!cloudy) return;
        c.save();
        c.translate(13 * (float) Math.sin(t * 0.55), wet ? -30 : 61);
        if(MaterialStyle.enabled()){
            solid(c,cloud,MaterialPalette.mix(paper,accent,.26f),0);
        }else{
            c.save();
            c.translate(12, 14);
            solid(c, cloud, accent, edge);
            c.restore();
            solid(c, cloud, paper, edge);
        }
        if (wet) {
            for (int i = -2; i <= 2; i++) {
                if (condition >= 95 && Math.abs(i) < 2) continue;
                float x = i * 55;
                float y = 119 + 53 * ((t * 0.63f + (i + 2) * 0.37f) % 1);
                if (snow) {
                    fill(paper);
                    c.drawCircle(x, y, 11, p);
                } else {
                    stroke(0xFF80D6FF, small ? 19 : 12);
                    c.drawLine(x, y, x - 12, y + 23, p);
                }
            }
            if (condition >= 95) solid(c, bolt, GOLD, edge);
        } else if (condition == 45 || condition == 48) {
            stroke(accent, 13);
            c.drawLine(-134, 121, 102, 121, p);
            c.drawLine(-55, 148, 164, 148, p);
        }
        c.restore();
    }
}
