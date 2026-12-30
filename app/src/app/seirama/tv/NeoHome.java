package app.seirama.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;
import java.util.Locale;
import static app.seirama.tv.WatchCardLayout.*;

/** Continue Watching home. The artwork uses 1920-wide coordinates, hit targets use actual screen pixels. */
final class NeoHome {
    static final int INK = 0xFF101013, PAPER = 0xFFFFF9E9, SUN = 0xFFFFD633;
    private static final int GREEN = 0xFF4DF589, PINK = 0xFFFF83B0, LILAC = 0xFFA999FF;
    private static final int RED = 0xFFFF625D;
    private static final float CARD_X = 980, CARD_Y = 330, CARD_R = 1810, CARD_B = 608;
    private final Context context;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint clock = Ui.numbers(Ui.bold, 132, PAPER);
    private final Paint tabTime = Ui.numbers(Ui.bold, 100, PAPER);
    private final Paint heading = Ui.text(Ui.bold, 66, PAPER);
    private final Paint tabDay = Ui.text(Ui.bold, 32, PAPER);
    private final Path tabField = new Path();
    private int tabAccent = GREEN;
    private final Paint date = Ui.text(Ui.bold, 34, INK);
    private final Paint app = Ui.text(Ui.bold, 152, PAPER);
    private final Paint nav = Ui.text(Ui.bold, 30, PAPER);
    private final Paint small = Ui.text(Ui.bold, 22, INK);
    private final Paint sub = Ui.text(Ui.medium, 28, INK);
    private final Paint temperature = Ui.numbers(Ui.bold, 88, INK);
    private final Paint forecast = Ui.text(Ui.bold, 30, INK);
    private final Paint hour = Ui.text(Ui.medium, 25, INK);
    private final TextPaint title = new TextPaint(Ui.text(Ui.bold, 38, INK));
    private final RectF box = new RectF();
    private final Rect crop = new Rect();
    private final Path burst = new Path(), field = new Path(), wave = new Path(), triangle = new Path();
    private StaticLayout lines;
    private String lastTitle;
    private int accent = GREEN;
    private final MaterialStyle.Backdrop backdrop = new MaterialStyle.Backdrop();
    private final Path rounded = new Path();
    int tint = MaterialPalette.PALETTE[0];
    boolean dark = true;
    NeoPalette palette(){return NeoPalette.forNight(dark);}
    int primary(){return MaterialPalette.primary(tint,dark);}
    int ink(){return MaterialPalette.text(tint,dark);}
    private int cardInk(){return MaterialStyle.nothing()?ink():INK;}
    private int cardSub(){return MaterialStyle.nothing()?(dark?0xFFCCCCCC:0xFF464646):0xFF45414A;}
    private int progressInk(){return MaterialStyle.nothing()?primary():MaterialStyle.design().emphasis(tint);}
    private void chip(Canvas c,float l,float t,float r,float b) {
        float rad=MaterialStyle.enabled()?(b-t)/2:0;
        c.drawRoundRect(l,t,r,b,rad,rad,p);
    }

    final GalleryUi gallery;
    NeoHome(Context context) {
        this.context = context;
        gallery=MaterialStyle.gallery()?new GalleryUi(context):null;
        dark=MaterialStyle.dark();
        if(MaterialStyle.nothing())tint=accent=MaterialPalette.MONO;
        if(MaterialStyle.enabled()){
            clock.setTypeface(MaterialStyle.expressive()?Ui.displaySemibold:Ui.displayMedium);
            clock.setTextSize(MaterialStyle.expressive()?154:134);
            app.setTypeface(Ui.displaySemibold);
            tabTime.setTypeface(Ui.displayMedium);
            heading.setTypeface(Ui.displaySemibold);
            nav.setTypeface(Ui.semibold);
            date.setTypeface(Ui.semibold);
        }
        clock.setLetterSpacing(-0.025f);
        app.setLetterSpacing(-0.02f);
        small.setLetterSpacing(0.075f);
        // Stepped cut, a screen-printed dot pattern and one four-point spark.
        field.moveTo(1120, -8);
        field.lineTo(1000, 258);
        field.lineTo(1080, 258);
        field.lineTo(867, 546);
        field.lineTo(984, 546);
        field.lineTo(874, 755);
        field.lineTo(1930, 755);
        field.lineTo(1930, -8);
        field.close();
        tabField.moveTo(1120, -8);
        tabField.lineTo(1000, 258);
        tabField.lineTo(1080, 258);
        tabField.lineTo(942, 444);
        tabField.lineTo(1320, 444);
        tabField.lineTo(1190, 632);
        tabField.lineTo(1930, 632);
        tabField.lineTo(1930, -8);
        tabField.close();
        burst.moveTo(0, -1);
        burst.quadTo(0.13f, -0.12f, 1, 0);
        burst.quadTo(0.13f, 0.12f, 0, 1);
        burst.quadTo(-0.13f, 0.12f, -1, 0);
        burst.quadTo(-0.13f, -0.12f, 0, -1);
        burst.close();
        wave.moveTo(0, 0);
        for (int i = 0; i < 6; i++) wave.quadTo(14 + i * 28, (i % 2 == 0 ? -15 : 15), 28 + i * 28, 0);
        triangle.moveTo(-10, -17);
        triangle.lineTo(17, 0);
        triangle.lineTo(-10, 17);
        triangle.close();
    }

    boolean select(String key) {
        int previous=accent;
        selectAccent(key);
        return previous!=accent;
    }
    private void selectAccent(String key) {
        if(MaterialStyle.nothing()){accent=MaterialPalette.MONO;return;}
        int fixed=NeoPrefs.accent();
        if(fixed!=0){accent=NeoPrefs.COLORS[fixed];return;}
        if (key == null) key = "";
        switch (key) {
            case "spotify": case "com.spotify.tv.android": accent = GREEN; break;
            case "netflix": case "com.netflix.ninja": accent = RED; break;
            case "youtube": case "com.google.android.youtube.tv": accent = SUN; break;
            default: accent = (key.hashCode() & 1) == 0 ? LILAC : PINK;
        }
    }

    // Sample the TV banner on the app loader thread. Keep the hue and lift dark colors for black type.
    static int tileAccent(Bitmap tile) {
        if (tile == null) return LILAC;
        int[] samples = new int[12];
        float[] hsv = new float[3];
        for (int y = 1; y < 18; y += 2) {
            for (int x = 1; x < 32; x += 2) {
                Color.colorToHSV(tile.getPixel(tile.getWidth() * x / 32, tile.getHeight() * y / 18), hsv);
                if (hsv[1] > 0.32f && hsv[2] > 0.3f) samples[Math.round(hsv[0] / 30) % 12]++;
            }
        }
        int best = 0;
        for (int i = 1; i < samples.length; i++) if (samples[i] > samples[best]) best = i;
        if (samples[best] < 3) return 0xFFB6D4EE;
        hsv[0] = best * 30;
        hsv[1] = best >= 7 && best <= 9 ? 0.42f : 0.62f;
        hsv[2] = 1;
        return Color.HSVToColor(hsv);
    }

    private void brush(int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    private void stroke(int color, float width) {
        p.setStrokeCap(MaterialStyle.enabled()?Paint.Cap.ROUND:Paint.Cap.BUTT);
        p.setStrokeJoin(MaterialStyle.enabled()?Paint.Join.ROUND:Paint.Join.MITER);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
    }

    private void panel(Canvas c, float l, float t, float r, float b, int face, float shadow) {
        if(MaterialStyle.enabled()){
            boolean card=r-l>800 && b-t>200;
            if(card && gallery!=null && (face==PAPER || face==SUN)){
                gallery.card(c,l,t,r,b,face==SUN,tint);return;
            }
            if(card && face==PAPER && MaterialStyle.nothing()){
                NothingUi.panel(c,l,t,r,b,dark);
                return;
            }
            float radius=card?MaterialStyle.radius()+14:b-t<105?(b-t)/2:MaterialStyle.radius();
            int fill=MaterialStyle.design().panel(face,tint);
            if(card && face==SUN){
                MaterialStyle.focus(c,p,boxFor(l+7,t+7,r-7,b-7),radius,1,1,primary(),false);
            }else MaterialStyle.panel(c,p,l,t,r,b,radius,fill);
            return;
        }
        brush(INK);
        if (shadow > 0) c.drawRoundRect(l + shadow, t + shadow, r + shadow, b + shadow, 16, 16, p);
        brush(palette().face(face));
        c.drawRoundRect(l, t, r, b, 16, 16, p);
        stroke(INK, 7);
        c.drawRoundRect(l, t, r, b, 16, 16, p);
    }

    private RectF boxFor(float l,float t,float r,float b){box.set(l,t,r,b);return box;}
    private void spark(Canvas c, float x, float y, float radius, int color) {
        if(MaterialStyle.enabled())return;
        c.save();
        c.translate(x, y);
        c.scale(radius, radius);
        brush(color);
        c.drawPath(burst, p);
        stroke(INK, 5 / radius);
        c.drawPath(burst, p);
        c.restore();
    }

    void background(Canvas c, float k, float drawer, int base) {
        if(MaterialStyle.enabled()){
            c.save();c.scale(k,k);
            backdrop.draw(c,tint,dark);
            brush(Ui.alpha(MaterialPalette.surface(tint,dark),.86f));
            float radius=MaterialStyle.radius()+26;
            c.drawRoundRect(54,754,1866,1036,radius,radius,p);
            if(drawer>0)c.drawColor(Ui.alpha(base,drawer));
            c.restore();return;
        }
        c.drawColor(base);
        if (drawer >= 1) return;
        c.save();
        c.scale(k, k);
        artwork(c, field, accent, 27);
        spark(c, 1740, 670, 50, PAPER);
        brush(INK);
        c.drawRect(0, 732, 1920, 1080, p);
        if(!dark){
            brush(NeoPalette.LIGHT.card);
            c.drawRect(0,762,1920,1080,p);
        }
        brush(accent);
        c.drawRect(0, 742, 1920, 752, p);
        if (drawer > 0) {
            brush(Ui.alpha(base, drawer));
            c.drawRect(0, 0, 1920, 1080, p);
        }
        c.restore();
    }

    private void artwork(Canvas c, Path shape, int color, int rows) {
        brush(color);
        c.drawPath(shape, p);
        stroke(INK, 10);
        c.drawPath(shape, p);
        brush(0x60000000);
        for (int row = 0; row < rows; row++) {
            for (int i = 0; i < 16; i++) {
                float radius = 5.8f - (i + Math.abs(14 - row) * 0.45f) * 0.32f;
                if (radius > 0.8f) c.drawCircle(1914 - 28 * i, 10 + 28 * row, radius, p);
            }
        }
        spark(c, 813, 213, 65, SUN);
        spark(c, 728, 266, 28, PAPER);
        stroke(INK, 9);
        c.save();
        c.translate(1136, 265);
        c.drawPath(wave, p);
        c.restore();
    }

    void apps(Canvas c, float k, int color, int base, String time, String day, String weather, String name) {
        tabAccent = color;
        if(!dark)base=NeoPalette.LIGHT.background;
        c.drawColor(base);
        c.save();
        c.scale(k, k);
        if(MaterialStyle.enabled()){
            backdrop.draw(c,tint,dark);
            tabTime.setColor(primary());
            tabDay.setColor(ink());
        }else{
            artwork(c, tabField, color, 22);
            tabTime.setColor(palette().text);
            tabDay.setColor(palette().text);
        }
        if(MaterialStyle.nothing())NothingUi.clock(c,time,98,174,580,85,ink(),primary(),tabTime);
        else Frames.line(c, time, 98, 174, 580, tabTime);
        Frames.line(c, day, 104, 231, 680, tabDay);
        if (weather != null) {
            sub.setColor(MaterialStyle.enabled()?ink():palette().text);
            Frames.line(c, weather, 105, 282, 740, sub);
        }
        c.restore();
        if (name != null) appsTitle(c, k, name, tabDay.getColor(), MaterialStyle.enabled() ? primary() : color);
    }

    void appsTitle(Canvas c, float k, String name, int textColor, int accentColor) {
        c.save();
        c.scale(k, k);
        heading.setColor(textColor);
        Frames.line(c, name, 100, 407, 810, heading);
        brush(accentColor);
        chip(c,105,431,239,442);
        c.restore();
    }

    void left(Canvas c, float k, String time, String day, String label, int ink, HomeData.Weather weather) {
        c.save();
        c.scale(k, k);
        if(MaterialStyle.enabled()){ink=ink();accent=tint;}
        clock.setColor(MaterialStyle.enabled()?primary():ink);
        if(MaterialStyle.nothing())NothingUi.clock(c,time,98,218,660,143,ink,primary(),clock);
        else Frames.line(c, time, 98, 218, 660, clock);
        float dw = Math.min(620, date.measureText(day));
        panel(c, 100, 255, 148 + dw, 324, accent, 8);
        Frames.line(c, day, 124, 301, dw, date);
        if (weather != null) {
            sub.setColor(ink);
            String icon = Symbols.weather(weather.code, weather.isDay);
            float w = Symbols.width(context, icon, 30);
            Symbols.draw(context, c, icon, 106 + w / 2, 378, 30, ink);
            Frames.line(c, HomeData.degrees(weather.temp), 120 + w, 389, 185, sub);
        }
        app.setColor(ink);
        float width = Math.min(738, app.measureText(label));
        float scale = Math.min(1, 738 / Math.max(app.measureText(label), 1));
        c.save();
        c.translate(99, 614);
        c.scale(scale, Math.max(0.63f, scale));
        c.drawText(label, -Ui.leftBearing(app, label), 0, app);
        c.restore();
        brush(accent);
        if(MaterialStyle.nothing())NothingUi.marker(c,117,663,12,dark);
        else if(!MaterialStyle.enabled())c.drawRect(106, 654, 106 + Math.min(225, width), 667, p);
        c.restore();
    }

    void warning(Canvas c,float k,String text){
        c.save();c.scale(k,k);
        float width=Math.min(538,small.measureText(text));
        panel(c,100,417,144+width,468,0xFFFF9079,6);
        small.setColor(INK);
        Frames.line(c,text,122,450,width,small);
        c.restore();
    }
    void layout(RectF[] rects, List<HomeApps.Item> buttons, float k) {
        if(gallery!=null){gallery.layout(rects,buttons,k);return;}
        rects[rects.length - 1].set(CARD_X * k, CARD_Y * k, CARD_R * k, CARD_B * k);
        float right = 1810;
        for (int i = buttons.size() - 1; i >= 0; i--) {
            float width = buttons.get(i).kind == HomeApps.SETTINGS && buttons.size() <= 4 ? 196 : 84;
            rects[i + 3].set((right - width) * k, 90 * k, right * k, 178 * k);
            right -= width + 20;
        }
        for (int i = 2; i >= 0; i--) {
            float width = i == 1 ? 240 : 202;
            rects[i].set((right - width) * k, 90 * k, right * k, 178 * k);
            right -= width + 20;
        }
    }

    static String tab(int i) { return i == 0 ? Ui.tr("Home") : i == 1 ? Ui.tr("Explore") : Ui.tr("Apps"); }

    void playerLabel(Canvas c, float k, RectF tile, String label) {
        c.save();
        c.scale(k, k);
        float cap = 22, gap = 12, bars = NowPlaying.barsWidth(cap);
        float tw = Math.min(tile.width() / k - bars - gap, nav.measureText(label));
        float x = tile.centerX() / k - (tw + bars + gap) / 2;
        nav.setColor(MaterialStyle.enabled()?ink():palette().text);
        float base = tile.bottom / k + 61;
        NowPlaying.drawBars(c, x, base, cap, nav, false, box);
        Frames.line(c, label, x + bars + gap, base, tw, nav);
        c.restore();
    }

    void button(Canvas c, float k, RectF rect, int i, HomeApps.Item item, boolean selected, boolean focus) {
        if(gallery!=null){gallery.nav(c,k,rect,i,item,selected,focus);return;}
        c.save();
        c.scale(k, k);
        float x = rect.left / k, right = rect.right / k;
        int face = focus ? SUN : selected ? (i == 0 ? accent : tabAccent) : PAPER;
        int dy = focus ? -7 : 0;
        boolean mat=MaterialStyle.enabled();
        if(mat){
            face=focus?tint:selected?MaterialPalette.mix(tint,MaterialPalette.surface(tint,dark),.24f):MaterialPalette.surface(tint,dark);
            if(focus){
                brush(MaterialStyle.nothing()?primary():Ui.alpha(tint,.34f));
                c.drawRoundRect(x-6,84+dy,right+6,184+dy,50,50,p);
            }
            MaterialStyle.panel(c,p,x,90+dy,right,178+dy,44,face);
            if(MaterialStyle.nothing() && selected)NothingUi.marker(c,(x+right)*.5f,196+dy,6,dark);
        }else panel(c, x, 90 + dy, right, 178 + dy, face, focus ? 14 : 8);
        if (focus && !mat) {
            stroke(INK, 4);
            c.drawRoundRect(x + 9, 99 + dy, right - 9, 169 + dy, 9, 9, p);
        }
        String name = item == null ? tab(i) : item.label;
        String icon = item == null ? (i == 0 ? "home" : i == 1 ? "sparkles" : "apps") : item.symbol;
        boolean wide = right - x > 120;
        float textW = wide ? Math.min(right - x - 82, nav.measureText(name)) : 0;
        float cx = (x + right) / 2;
        float iconX = wide ? cx - (textW + 12) / 2 : cx;
        int fg=mat && !focus && !selected?ink():INK;
        if(MaterialStyle.nothing() && (item==null || item.kind==HomeApps.SETTINGS))
            NothingUi.icon(c,item==null?i:3,iconX,134+dy,36,fg);
        else Symbols.draw(context, c, icon, iconX, 134 + dy, 30, fg);
        nav.setColor(fg);
        if (wide) Frames.line(c, name, iconX + 27, 145 + dy, textW, nav);
        boolean quick=focus && item!=null && item.kind==HomeApps.SETTINGS && NeoPrefs.on(NeoPrefs.QUICK);
        if(quick)name=Ui.tr("Hold OK · Quick settings");
        if (focus && (!wide || quick)) {
            small.setColor(INK);
            float tw = Math.min(270, small.measureText(name));
            float l = Math.min(cx - tw / 2, 1830 - tw);
            panel(c, l - 15, 199, l + tw + 15, 243, PAPER, 5);
            if(quick)ArrowIcons.line(c,name,l,229,tw,small);
            else Frames.line(c, name, l, 229, tw, small);
        }
        c.restore();
    }

    void neighbours(Canvas c, float k, String prev, String next, String action) {
        c.save();
        c.scale(k, k);
        float actionWidth = action == null ? 0 : Math.min(350, Math.max(172, small.measureText(action) + 40));
        float gap=37, available=677-actionWidth-2*gap;
        float left=small.measureText(prev),right=small.measureText(next);
        float w=gap+neighbourRoom(left,right,available);
        float x = 1055 + w;
        panel(c, 990, 649, 1034 + w, 706, PAPER, 5);
        small.setColor(INK);
        ArrowIcons.draw(c,Direction.LEFT,1025,677.5f,29,INK);
        Frames.line(c,prev,1012+gap,686,w-gap,small);
        if (action != null) {
            panel(c, x, 649, x + actionWidth, 706, SUN, 5);
            ArrowIcons.line(c,action,x+actionWidth/2,686,actionWidth-24,small,true);
            x += actionWidth + 21;
        }
        float nameWidth=neighbourRoom(right,left,available);
        panel(c,x,649,x+44+nameWidth+gap,706,PAPER,5);
        Frames.line(c,next,x+22,686,nameWidth,small);
        ArrowIcons.draw(c,Direction.RIGHT,x+22+nameWidth+gap-13,677.5f,29,INK);
        c.restore();
    }

    private void pageNumber(Canvas c, int page, int count) {
        if (count <= 1) return;
        String counter = (page + 1) + " / " + count;
        small.setColor(cardInk());
        c.drawText(counter, 1727 - small.measureText(counter) / 2, 578, small);
    }

    private void centered(Canvas c, String text, float x, float y, float width, Paint paint) {
        Frames.line(c, text, x - Math.min(width, paint.measureText(text)) / 2, y, width, paint);
    }

    final WeatherVisual weatherVisual=new WeatherVisual();
    void weather(Canvas c, float k, HomeData.Weather wx, int page, int count, boolean focused,boolean motion,LocalWeather local) {
        c.save();
        c.scale(k, k);
        if (focused) panel(c, CARD_X - 13, CARD_Y - 13, CARD_R + 13, CARD_B + 13, SUN, 15);
        panel(c, CARD_X, CARD_Y, CARD_R, CARD_B, PAPER, focused ? 0 : 14);
        small.setColor(INK);
        sub.setColor(INK);
        int color=MaterialStyle.nothing()?MaterialPalette.MONO:WeatherVisual.color(wx);
        if(MaterialStyle.enabled())MaterialStyle.panel(c,p,1002,352,1334,582,MaterialStyle.radius(),color);
        else panel(c,1002,352,1334,582,color,6);
        if(motion && !MaterialStyle.nothing())weatherVisual.sky(c,wx);
        String city=Prefs.city();
        if(city.isEmpty())city=Ui.tr("Weather");
        forecast.setColor(INK);hour.setColor(cardInk());
        centered(c, city, 1168, 401, 288, forecast);
        if (Double.isNaN(wx.temp)) {
            centered(c, "—", 1168, 510, 286, temperature);
            sub.setColor(cardInk());forecast.setColor(cardInk());
            Bmkg.Slot next=null;
            for(Bmkg.Slot slot:local.forecast())if(slot.at>System.currentTimeMillis()){next=slot;break;}
            if(next==null)Frames.line(c,Ui.tr("No weather data right now."),1362,461,416,sub);
            else{
                Frames.line(c,"BMKG · "+Ui.time(next.at),1362,427,414,forecast);
                Frames.line(c,next.condition+" · "+HomeData.degrees(next.celsius),1362,486,414,sub);
            }
        } else {
            String symbol = Symbols.weather(wx.code, wx.isDay);
            Symbols.draw(context, c, symbol, 1080, 466, 68, INK);
            centered(c, HomeData.degrees(wx.temp), 1224, 500, 181, temperature);
            centered(c,wx.summary(),1168,535,298,sub);
            sub.setColor(cardInk());forecast.setColor(cardInk());
            long now = System.currentTimeMillis();
            int start = 0;
            while (start < wx.hours.size() && wx.hours.get(start) <= now) start++;
            int n = Math.min(3, wx.hours.size() - start);
            for (int col = 0; col < n; col++) {
                int i = start + col;
                float x = 1351 + (col + 0.5f) * 441 / n;
                centered(c,Ui.time(wx.hours.get(i)),x,380,138,hour);
                Symbols.draw(context,c,Symbols.weather(wx.hourCode.get(i),wx.hourDay.get(i)),x,416,34,cardInk());
                centered(c,HomeData.degrees(wx.hourTemp.get(i)),x,473,134,forecast);
                centered(c,wx.rainChance(i),x,508,138,hour);
            }
            if (n == 0) centered(c, HomeData.highLow(wx, "   "), 1570, 451, 408, sub);
            brush(MaterialStyle.enabled()?Ui.alpha(cardInk(),.16f):INK);
            chip(c,1365,525,1777,MaterialStyle.enabled()?527:529);
            if (wx.sunrise != 0) {
                Symbols.draw(context, c, "sunrise", 1384, 566, 24, cardInk());
                Frames.line(c, Ui.time(wx.sunrise), 1409, 575, 109, hour);
            }
            if (wx.sunset != 0) {
                Symbols.draw(context, c, "sunset", 1538, 566, 24, cardInk());
                Frames.line(c, Ui.time(wx.sunset), 1563, 575, 109, hour);
            }
        }
        String source=Double.isNaN(wx.temp)?"":wx.bmkg?"BMKG":"Open-Meteo";
        if(wx.air!=null)source+=(source.isEmpty()?"":"  ·  ")+"AQI "+wx.air.index;
        centered(c,source,1168,569,304,small);
        pageNumber(c, page, count);
        c.restore();
    }

    void widget(Canvas c,float k,WidgetData data,int kind,int page,int count,boolean focus) {
        c.save();
        c.scale(k,k);
        if(focus)panel(c,CARD_X-13,CARD_Y-13,CARD_R+13,CARD_B+13,SUN,15);
        panel(c,CARD_X,CARD_Y,CARD_R,CARD_B,PAPER,focus?0:14);
        int color=MaterialStyle.nothing()?tint:MaterialStyle.enabled()?MaterialPalette.mix(tint,WidgetDetail.COLORS[kind],.24f):WidgetDetail.COLORS[kind];
        forecast.setColor(INK);
        panel(c,1005,354,1265,578,color,7);
        small.setColor(INK);
        sub.setColor(INK);
        String name=WidgetData.NAMES[kind].toUpperCase(Locale.ROOT);
        String first="",second="",note="";
        Bitmap art=null;
        switch(kind){
            case WidgetData.NETWORK:
                for(int i=1;i<=3;i++){
                    float r=i*39;
                    stroke(MaterialStyle.design().emphasis(tint),MaterialStyle.enabled()?12:17);
                    c.drawArc(1135-r,514-r,1135+r,514+r,225,90,false,p);
                }
                brush(INK);c.drawCircle(1135,514,14,p);
                first="↓  "+WidgetData.rate(data.down)+" Mbps";
                second="↑  "+WidgetData.rate(data.up)+" Mbps";
                note=data.connection;
                break;
            case WidgetData.CALENDAR:
                java.time.LocalDate today=java.time.LocalDate.now();
                centered(c,today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE",Ui.locale())),1135,416,222,forecast);
                centered(c,""+today.getDayOfMonth(),1135,530,209,temperature);
                first=WidgetText.MONTH.withLocale(Ui.locale()).format(today);
                java.util.Map.Entry<java.time.LocalDate,String> next=WidgetText.DAYS.ceilingEntry(today);
                second=next==null?Ui.tr("Holidays unavailable"):Labels.value(next.getValue());
                note=next==null?"Indonesia":WidgetText.DATE.withLocale(Ui.locale()).format(next.getKey());
                break;
            case WidgetData.NEWS:
                if(!data.articles.isEmpty()){
                    WidgetText.Article a=data.articles.get(0);
                    art=data.photos.get(a.image);
                    first=a.title;
                }else first=data.newsMessage;
                if(art==null)centered(c,"ANTARA",1135,480,222,forecast);
                note=data.articles.isEmpty()?"ANTARA":data.newsMessage;
                break;
            case WidgetData.PRAYER:
                if(data.prayers==null)data.updatePrayers();
                NeoTimes times=data.prayers;
                centered(c,TerasClock.shortName(java.time.ZonedDateTime.now()),1135,426,212,forecast);
                centered(c,NeoTimes.clock(times.nextMinute(data.minute)%1440),1135,516,215,temperature);
                first=times.nextName(data.minute);
                second=times.remaining(data.minute)+Ui.tr(" left");
                note=Prefs.city();
                break;
            case WidgetData.DEVICE:
                int pct=data.totalRam==0?0:(int)Math.round(100d*(data.totalRam-data.freeRam)/data.totalRam);
                stroke(PAPER,15);c.drawCircle(1135,466,83,p);
                stroke(MaterialStyle.design().emphasis(tint),15);c.drawArc(1052,383,1218,549,-90,3.6f*pct,false,p);
                centered(c,data.totalRam==0?"—":pct+"%",1135,477,124,forecast);
                first=data.totalRam==0?Ui.tr("Checking RAM…"):WidgetData.gb(data.freeRam)+Ui.tr(" available");
                second=data.totalDisk==0?"":Ui.tr("Free space ")+WidgetData.gb(data.freeDisk);
                note="RAM  ·  "+data.thermal;
                break;
        }
        if(art!=null && !art.isRecycled()){
            box.set(1010,359,1260,573);
            float ratio=box.width()/box.height();
            int w=Math.min(art.getWidth(),Math.round(art.getHeight()*ratio));
            int h=Math.min(art.getHeight(),Math.round(art.getWidth()/ratio));
            int x=(art.getWidth()-w)/2,y=(art.getHeight()-h)/2;
            crop.set(x,y,x+w,y+h);
            if(MaterialStyle.enabled()){
                float rad=MaterialStyle.radius()-5;
                c.save();rounded.rewind();rounded.addRoundRect(box,rad,rad,Path.Direction.CW);
                c.clipPath(rounded);
            }
            c.drawBitmap(art,crop,box,image);
            if(MaterialStyle.enabled())c.restore();
        }
        brush(color);
        chip(c,1298,360,1325+small.measureText(name),403);
        c.drawText(name,1311,390,small);
        small.setColor(cardInk());sub.setColor(cardInk());forecast.setColor(cardInk());
        if(kind==WidgetData.NEWS){
            TextPaint news=new TextPaint(forecast);
            StaticLayout layout=StaticLayout.Builder.obtain(first,0,first.length(),news,473).setMaxLines(3)
                    .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
            c.save();c.translate(1298,425);layout.draw(c);c.restore();
        }else if(kind==WidgetData.NETWORK){
            ArrowIcons.line(c,first,1298,466,477,forecast);
            ArrowIcons.line(c,second,1298,515,477,sub);
        }else{
            Frames.line(c,first,1298,466,477,forecast);
            Frames.line(c,second,1298,515,477,sub);
        }
        Frames.line(c,note,1298,577,354,small);
        pageNumber(c,page,count);
        c.restore();
    }

    void teras(Canvas c, float k, TerasView camera, int page, int count, boolean focused) {
        c.save();
        c.scale(k, k);
        if (focused) panel(c, CARD_X - 13, CARD_Y - 13, CARD_R + 13, CARD_B + 13, SUN, 15);
        panel(c, CARD_X, CARD_Y, CARD_R, CARD_B, PAPER, focused ? 0 : 14);
        float corner=MaterialStyle.enabled()?MaterialStyle.radius()*.69f:0;
        brush(MaterialStyle.enabled()?MaterialPalette.base(tint,true):INK);
        c.drawRoundRect(995,345,1427,593,corner,corner,p);
        if (!camera.live && MaterialStyle.enabled()){
            brush(MaterialStyle.design().raised(tint,true));
            c.drawCircle(1211,469,78,p);
            if(MaterialStyle.nothing())NothingUi.icon(c,5,1211,469,78,tint);
            else Symbols.draw(context,c,"tv",1211,469,72,tint);
        }else if (!camera.live) {
            brush(0xFF232329);
            c.drawRoundRect(1001,351,1421,587,corner,corner,p);
            brush(0xFF43434B);
            for (int i = 0; i < 13; i++) for (int j = 0; j < 7; j++)
                c.drawCircle(1031 + i * 30, 378 + j * 30, 3, p);
            panel(c, 1141, 426, 1281, 522, accent, 9);
            brush(INK);
            c.drawRoundRect(1170, 408, 1230, 430, 6, 6, p);
            c.drawCircle(1211, 474, 36, p);
            brush(PAPER);
            c.drawCircle(1211, 474, 25, p);
            brush(INK);
            c.drawCircle(1211, 474, 16, p);
            brush(PAPER);
            c.drawCircle(1218, 467, 6, p);
            spark(c, 1311, 401, 29, SUN);
        }
        boolean live = camera.live;
        if(live && camera.overlay.enabled){
            camera.overlay.card(c,camera.entry(),cardInk(),cardSub());
        }else{
            if(MaterialStyle.nothing()){
                small.setColor(cardSub());
                Frames.line(c,"CCTV",1455,395,240,small);
            }else{
                brush(MaterialStyle.enabled()?tint:SUN);
                chip(c,1455,365,1651,409);
                small.setColor(INK);
                Frames.line(c,Ui.tr("CAMERA"),1472,395,158,small);
            }
            title.setColor(cardInk());
            Frames.line(c,camera.entry().name,1454,468,307,title);
            sub.setColor(cardSub());
            boolean standby=!live && !focused && !NeoPrefs.on(NeoPrefs.AUTO);
            Frames.line(c,live?Ui.tr("Camera active"):standby?Ui.tr("Select to view"):camera.status,1455,513,308,sub);
        }
        small.setColor(cardInk());
        String hint=camera.book.size()>1?"↑ ↓  "+(camera.index+1)+" / "+camera.book.size():
                camera.failed()?Ui.tr("OK · Retry"):Ui.tr("Muted");
        boolean dots=camera.book.size()>1 && camera.book.size()<=6;
        ArrowIcons.line(c,hint,1455,575,dots?136:196,small);
        if(dots){
            for(int i=0;i<camera.book.size();i++){
                brush(i==camera.index?cardInk():Ui.alpha(cardInk(),.28f));
                c.drawCircle(1604+i*11,567,3.6f,p);
            }
        }
        pageNumber(c, page, count);
        c.restore();
    }

    // WatchArt already decodes a widescreen image. Keep the full frame and use a
    // separate text layout so switching between music and video never reuses a title.
    private final TextPaint watchTitle=new TextPaint(Ui.text(MaterialStyle.heading(),TITLE_SIZE,INK));
    private final TextPaint watchSub=new TextPaint(Ui.text(Ui.medium,26,0xFF45414A));
    private final Paint watchTag=Ui.text(Ui.bold,21,INK);
    private final Paint watchTime=Ui.numbers(Ui.semibold,22,INK);
    private StaticLayout watchLines;
    private WatchNext.Item lastWatch;
    private String lastEmpty,watchMeta,watchLeft,watchHeading,watchLanguage;

    private void prepareWatch(WatchNext.Item item,String empty){
        if(watchLines!=null && lastWatch==item && TextUtils.equals(lastEmpty,empty)
                && Ui.language.equals(watchLanguage))return;
        lastWatch=item;
        lastEmpty=empty;
        watchLanguage=Ui.language;
        watchHeading=Ui.tr("Continue Watching").toUpperCase(Locale.ROOT);
        String name=item==null?empty:item.title;
        int width=item==null?RIGHT-LEFT:TEXT_WIDTH;
        watchTitle.setTextSize(item==null?32:TITLE_SIZE);
        watchLines=StaticLayout.Builder.obtain(name,0,name.length(),watchTitle,width)
                .setMaxLines(item==null?3:2).setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false).setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE).build();
        watchMeta="";
        watchLeft=null;
        if(item==null)return;
        String app=item.app==null?"":item.app.trim();
        String episode=item.episode==null?"":item.episode.trim();
        if(app.isEmpty() || episode.isEmpty()){
            watchMeta=TextUtils.ellipsize(app.isEmpty()?episode:app,watchSub,TEXT_WIDTH,TextUtils.TruncateAt.END).toString();
        }else{
            String separator="  ·  ";
            float room=TEXT_WIDTH-watchSub.measureText(separator);
            float appWidth=appRoom(watchSub.measureText(app),watchSub.measureText(episode),room);
            watchMeta=TextUtils.ellipsize(app,watchSub,appWidth,TextUtils.TruncateAt.END)+separator
                    +TextUtils.ellipsize(episode,watchSub,room-appWidth,TextUtils.TruncateAt.END);
        }
        watchLeft=item.timeLeft();
        if(watchLeft!=null && watchTime.measureText(watchLeft)>ART_WIDTH-136)
            watchLeft=Math.min(99,Math.round(item.progress()*100))+"%";
    }

    void watch(Canvas c,float k,WatchNext.Item item,Bitmap art,String empty,boolean focused,int page,int count){
        watchTitle.setColor(cardInk());watchSub.setColor(cardSub());watchTime.setColor(cardInk());watchTag.setColor(INK);
        prepareWatch(item,empty);
        c.save();c.scale(k,k);
        if(focused)panel(c,CARD_X-13,CARD_Y-13,CARD_R+13,CARD_B+13,SUN,15);
        panel(c,CARD_X,CARD_Y,CARD_R,CARD_B,PAPER,focused?0:14);
        boolean mat=MaterialStyle.enabled();
        int color=mat?tint:accent;
        float x=item==null?LEFT:TEXT_X;
        String counter=count>1?(page+1)+" / "+count:"";
        float counterWidth=watchTag.measureText(counter);
        float tagWidth=Math.min(watchTag.measureText(watchHeading),RIGHT-x-counterWidth-44);
        brush(color);
        chip(c,x,355,x+tagWidth+26,396);
        Frames.line(c,watchHeading,x+13,384,tagWidth,watchTag);
        watchTag.setColor(cardInk());
        if(count>1)c.drawText(counter,RIGHT-counterWidth,384,watchTag);

        float titleCenter=item==null?493:watchMeta.isEmpty()?490:466;
        float scale=Math.min(1,(item==null?160f:TITLE_HEIGHT)/(float)watchLines.getHeight());
        c.save();
        c.translate(x,titleCenter-watchLines.getHeight()*scale/2);
        c.scale(scale,scale);
        watchLines.draw(c);
        c.restore();
        if(item==null){c.restore();return;}
        if(!watchMeta.isEmpty())c.drawText(watchMeta,x,566,watchSub);

        int top=artTop(watchLeft!=null);
        box.set(LEFT,top,ART_RIGHT,top+ART_HEIGHT);
        if(mat){
            float radius=MaterialStyle.radius()*.69f;
            c.save();rounded.rewind();rounded.addRoundRect(box,radius,radius,Path.Direction.CW);
            c.clipPath(rounded);
        }
        brush(INK);c.drawRect(box,p);
        if(art!=null && !art.isRecycled())c.drawBitmap(art,null,box,image);
        else Symbols.draw(context,c,"tv",box.centerX(),box.centerY(),70,color);
        if(mat)c.restore();
        else {stroke(INK,6);c.drawRect(box,p);}
        if(watchLeft!=null){
            float labelX=ART_RIGHT-watchTime.measureText(watchLeft);
            float end=labelX-16, progress=item.progress();
            if(mat)MaterialStyle.track(c,p,LEFT,572,end,9,progress,progressInk(),false);
            else{
                brush(0xFFCECABC);c.drawRect(LEFT,566,end,578,p);
                brush(INK);c.drawRect(LEFT,566,LEFT+(end-LEFT)*progress,578,p);
            }
            c.drawText(watchLeft,labelX,572+Ui.halfCap(watchTime),watchTime);
        }
        if(focused && count==1){
            panel(c,990,649,1204,706,SUN,5);
            small.setColor(INK);
            ArrowIcons.line(c,Ui.tr("OK  Resume"),1097,686,186,small,true);
        }
        c.restore();
    }

    static final int MUSIC_ART_LEFT=1019,MUSIC_ART_TOP=368,MUSIC_ART_SIDE=202;
    void media(Canvas c, float k, String heading, String name, String detail, Bitmap art, float progress,
               boolean focus, boolean lyrics, boolean actionable, int page, int count) {
        c.save();
        c.scale(k, k);
        if (focus) panel(c, CARD_X - 13, CARD_Y - 13, CARD_R + 13, CARD_B + 13, SUN, 15);
        panel(c, CARD_X, CARD_Y, CARD_R, CARD_B, PAPER, focus ? 0 : 14);
        if(lyrics)box.set(MUSIC_ART_LEFT-3,MUSIC_ART_TOP-3,MUSIC_ART_LEFT+MUSIC_ART_SIDE+3,MUSIC_ART_TOP+MUSIC_ART_SIDE+3);
        else box.set(1006, 365, 1234, 573);
        boolean mat=MaterialStyle.enabled();
        if(mat){
            c.save();rounded.reset();
            float rad=MaterialStyle.radius()*.48f;
            rounded.addRoundRect(box,rad,rad,Path.Direction.CW);c.clipPath(rounded);
        }
        brush(INK);
        c.drawRect(box, p);
        if (art != null && !art.isRecycled()) {
            float ratio = box.width() / box.height();
            int sw = Math.min(art.getWidth(), Math.round(art.getHeight() * ratio));
            int sh = Math.min(art.getHeight(), Math.round(art.getWidth() / ratio));
            int x = (art.getWidth() - sw) / 2, y = (art.getHeight() - sh) / 2;
            crop.set(x, y, x + sw, y + sh);
            c.drawBitmap(art, crop, box, image);
        } else {
            Symbols.draw(context, c, "tv", 1120, 469, 76, accent);
        }
        if(mat)c.restore();
        else {stroke(INK, 6);c.drawRect(box, p);}
        small.setColor(INK);
        String cap = heading.toUpperCase(Locale.ROOT);
        float cw = Math.min(385, small.measureText(cap));
        brush(accent);
        chip(c,1262,355,1286+cw,396);
        Frames.line(c, cap, 1274, 384, cw, small);
        title.setColor(cardInk());
        if (!name.equals(lastTitle)) {
            lastTitle = name;
            title.setTextSize(38);
            boolean longTitle = title.measureText(name) > 748;
            if (longTitle) title.setTextSize(30);
            lines = StaticLayout.Builder.obtain(name, 0, name.length(), title, 395).setMaxLines(longTitle ? 3 : 2)
                    .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
        }
        boolean hasDetail = !TextUtils.isEmpty(detail);
        float block = lines.getHeight() + (hasDetail ? 40 : 0);
        float top = 480 - block * 0.5f;
        c.save();
        c.translate(1262, top);
        lines.draw(c);
        c.restore();
        if (hasDetail) {
            sub.setColor(cardSub());
            if(ThemePreview.hint().equals(detail))ArrowIcons.line(c,detail,1264,top+block-5,392,sub);
            else Frames.line(c, detail, 1264, top + block - 5, 392, sub);
        }
        if(mat){
            MaterialStyle.track(c,p,1264,569,1655,8,progress,progressInk(),progress>=0);
        }else if (progress >= 0) {
            brush(0xFFCCC8B9);
            chip(c,1264,563,1655,575);
            brush(INK);
            chip(c,1264,563,1264+Ui.clamp(progress)*391,575);
        } else {
            c.save();
            c.translate(1264, 568);
            stroke(INK, 6);
            c.drawPath(wave, p);
            c.restore();
        }
        if (actionable) {
            panel(c, 1680, 425, 1775, 514, focus ? SUN : accent, 7);
            brush(INK);
            if (lyrics) {
                // Text lines and a note distinguish lyrics from a transport control.
                chip(c,1700,449,1730,456);
                chip(c,1700,464,1724,471);
                chip(c,1700,479,1717,486);
                c.drawCircle(1737,483,10,p);
                chip(c,1740,449,1747,484);
                chip(c,1740,449,1759,457);
            } else {
                c.save();
                c.translate(1728, 470);
                c.drawPath(triangle, p);
                c.restore();
            }
        }
        pageNumber(c, page, count);
        c.restore();
    }

}
