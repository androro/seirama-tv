package app.seirama.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import static app.seirama.tv.NeoHome.INK;
import static app.seirama.tv.NeoHome.PAPER;
import static app.seirama.tv.NeoHome.SUN;

/** Full-screen forecast. The underlying carousel keeps its focus and selected favourite. */
final class WeatherDetail extends Dialog implements HomeData.Listener {
    private final HomeData data;
    private final Forecast forecast;
    private final Runnable refresh = this::refreshWeather;
    private void refreshWeather(){data.refreshIfStale();onData();}
    boolean compare;
    private void flip(){compare=!compare;forecast.invalidate();}
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
        int code=event.getKeyCode();
        if(code==android.view.KeyEvent.KEYCODE_DPAD_LEFT || code==android.view.KeyEvent.KEYCODE_DPAD_RIGHT){
            if(event.getAction()==android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)flip();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    WeatherDetail(Activity host, HomeData data) {
        super(host, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.data = data;
        forecast = new Forecast(host);
        forecast.setFocusable(true);
        forecast.setOnClickListener(v -> flip());
        setContentView(forecast);
        Window window = getWindow();
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        window.setTitle(Ui.tr("Seirama TV · Weather"));
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }

    @Override protected void onStart() {
        super.onStart();
        data.addListener(this);
        data.refreshIfStale();
        forecast.requestFocus();
        onData();
    }

    @Override protected void onStop() {
        data.removeListener(this);
        forecast.removeCallbacks(refresh);
        super.onStop();
    }

    @Override public void onData() {
        forecast.invalidate();
        forecast.removeCallbacks(refresh);
        forecast.postDelayed(refresh, 60_000 - System.currentTimeMillis() % 60_000);
    }

    private final class Forecast extends View {
        private static final int BLACK = 0xFF0B0A10, BG = 0xFF1B1A21, MUTE = 0xFF4C4859;
        private static final int BLUE = 0xFF82D6FF, VIOLET = 0xFFAD9BFF, RED = 0xFFFF675F;
        private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = Ui.text(Ui.bold, 30, INK);
        private final Paint normal = Ui.text(Ui.medium, 28, INK);
        private final Path star = new Path();
        private final StringBuilder spoken = new StringBuilder();

        Forecast(Activity host) {
            super(host);
            star.moveTo(0, -1);
            star.quadTo(.14f, -.12f, 1, 0);
            star.quadTo(.14f, .12f, 0, 1);
            star.quadTo(-.14f, .12f, -1, 0);
            star.quadTo(-.14f, -.12f, 0, -1);
            star.close();
        }

        private void fill(int color) {
            shape.setStyle(Paint.Style.FILL);
            shape.setColor(color);
        }

        private NeoPalette palette=NeoPalette.DARK;
        private boolean blackPanels;
        private int iconInk(){return blackPanels?MaterialPalette.MONO:INK;}
        private void box(Canvas c, float x, float y, float r, float b, int face, int shadow) {
            if(blackPanels){
                if(b-y>200)NothingUi.panel(c,x,y,r,b,true);
                else MaterialStyle.panel(c,shape,x,y,r,b,22,face==SUN || face==0xFFFFAC86?
                        MaterialPalette.SIGNAL_DARK:0xFF323232);
                return;
            }
            if(MaterialStyle.enabled()){
                int a=MaterialStyle.accent();
                MaterialStyle.panel(c,shape,x,y,r,b,MaterialStyle.radius(),MaterialStyle.design().panel(face,a));
                return;
            }
            fill(BLACK);
            c.drawRoundRect(x+shadow, y+shadow, r+shadow, b+shadow, 20, 20, shape);
            fill(palette.face(face));
            c.drawRoundRect(x, y, r, b, 20, 20, shape);
            shape.setStyle(Paint.Style.STROKE);
            shape.setStrokeWidth(7);
            shape.setColor(BLACK);
            c.drawRoundRect(x, y, r, b, 20, 20, shape);
        }

        private void spark(Canvas c, float x, float y, float r, int color) {
            if(MaterialStyle.enabled())return;
            c.save();
            c.translate(x, y);
            c.scale(r, r);
            fill(color);
            c.drawPath(star, shape);
            shape.setColor(BLACK);
            shape.setStyle(Paint.Style.STROKE);
            shape.setStrokeWidth(5 / r);
            c.drawPath(star, shape);
            c.restore();
        }

        private void label(Canvas c, String s, float x, float y, float width, float size, int color, boolean center) {
            Paint p = size < 29 ? normal : text;
            p.setTextSize(size);
            if(blackPanels)color=color==INK?0xFFFFFFFF:color==MUTE?0xFFCCCCCC:color;
            p.setColor(color);
            float w = Math.min(width, p.measureText(s));
            Frames.line(c, s, center ? x - w / 2 : x, y, width, p);
        }

        private String time(long t) { return t == 0 ? "—" : Ui.time(t); }

        private void current(Canvas c, HomeData.Weather w) {
            int face = WeatherVisual.color(w);
            box(c, 100, 200, 710, 927, face, 13);
            fill(0x30000000);
            if(!MaterialStyle.enabled())for (int i = 0; i < 10; i++) for (int j = 0; j < 11-i; j++)
                c.drawCircle(677 - 25*j, 232 + 25*i, 5 - .28f*(i+j), shape);
            box(c, 137, 237, 354, 300, SUN, 6);
            label(c,w.bmkg?"BMKG":"Open-Meteo",245,279,196,29,INK,true);
            if(w.air!=null){
                label(c,w.air.summary(),405,349,536,26,INK,true);
                spoken.append(Ui.tr(". Estimated air quality ")).append(w.air.index).append(". ").append(w.air.category());
            }
            spark(c,568,w.air==null?325:261,40,PAPER);
            spark(c,633,w.air==null?373:288,21,SUN);
            Symbols.draw(getContext(), c, Symbols.weather(w.code, w.isDay), 238, 466, 128, iconInk());
            String temp = HomeData.degrees(w.temp);
            String condition = w.summary();
            label(c, temp, 489, 531, 305, 179, INK, true);
            label(c, condition, 405, 600, 544, 48, INK, true);
            String range = "Min " + HomeData.degrees(w.min) + Ui.tr("     /     High ") + HomeData.degrees(w.max);
            label(c,range+(Double.isNaN(w.feels)?"":Ui.tr("    ·    Feels like ")+HomeData.degrees(w.feels)),405,655,556,29,INK,true);
            String extra=Ui.tr("Humidity ")+(w.humidity<0?"—":w.humidity+"%")+Ui.tr("    ·    Wind ")+(Double.isNaN(w.wind)?"—":Math.round(w.wind)+Ui.tr(" km/h"));
            label(c,extra,405,705,556,29,INK,true);
            spoken.append(". ").append(extra);
            spoken.append(Ui.tr(". Now ")).append(condition).append(' ').append(temp).append(". ").append(range);
            box(c, 134, 745, 676, 890, PAPER, 7);
            fill(blackPanels?0x36FFFFFF:MaterialStyle.enabled()?0x24101013:INK);
            c.drawRoundRect(403,766,407,869,2,2,shape);
            sun(c, "sunrise", Ui.tr("Sunrise"), 269, time(w.sunrise));
            sun(c, "sunset", Ui.tr("Sunset"), 538, time(w.sunset));
        }

        private void sun(Canvas c, String key, String title, int x, String t) {
            Symbols.draw(getContext(), c, key, x - 82, 798, 30, iconInk());
            label(c, title, x - 50, 807, 162, 28, INK, false);
            label(c, t, x, 862, 225, 42, INK, true);
            spoken.append(Ui.tr(". Sun ")).append(title).append(' ').append(t);
        }

        private void hours(Canvas c, HomeData.Weather w, long now) {
            box(c, 750, 200, 1810, 494, PAPER, 13);
            label(c,Ui.tr("Hourly forecast"),790,263,535,40,INK,false);
            int first = 0;
            while (first < w.hours.size() && w.hours.get(first) <= now) first++;
            int count = Math.min(6, w.hours.size() - first);
            int rain = HomeData.rainInHours(w, now);
            if (rain == 0 || rain > 0 && first == 0) {
                String note = rain == 0 ? Ui.tr("Rain now") : Ui.trf("Rain in {hours} h", "hours", rain);
                box(c, 1374, 217, 1777, 277, BLUE, 5);
                label(c, note, 1575, 257, 368, 30, INK, true);
                spoken.append(". ").append(note);
            }
            if (count == 0) label(c, Ui.tr("No weather data right now."), 1280, 406, 935, 30, MUTE, true);
            for (int j = 0; j < count; j++) {
                int i = first + j;
                float x = 781 + (j + .5f) * 998 / count;
                if (j > 0) {
                    float l = 781 + j * 998f / count;
                    fill(blackPanels?0x38FFFFFF:0x33000000);
                    c.drawRect(l-2, 307, l+2, 458, shape);
                }
                String time = time(w.hours.get(i)), t = HomeData.degrees(w.hourTemp.get(i));
                label(c, time, x, 330, 149, 30, MUTE, true);
                Symbols.draw(getContext(), c, Symbols.weather(w.hourCode.get(i), w.hourDay.get(i)), x, 382, 49, iconInk());
                label(c,t,x,442,145,35,INK,true);
                label(c,w.rainChance(i),x,478,145,26,MUTE,true);
                spoken.append(". ").append(time).append(' ').append(t).append(' ')
                        .append(HomeData.condition(w.hourCode.get(i), w.hourDay.get(i)));
            }
        }

        private void days(Canvas c, HomeData.Weather w, long now) {
            box(c, 750, 530, 1810, 927, PAPER, 13);
            label(c, Ui.tr("Daily forecast"), 790, 591, 600, 40, INK, false);
            label(c, "Min", 1472, 588, 100, 26, MUTE, true);
            label(c, Ui.tr("launcher|High"), 1715, 588, 117, 26, MUTE, true);
            fill(blackPanels?0x36FFFFFF:MaterialStyle.enabled()?0x24101013:INK);
            c.drawRoundRect(790,611,1768,615,2,2,shape);
            int row = 0;
            for (int i = 0; i < w.days.size() && row < 5; i++) {
                long at = w.days.get(i);
                if (at <= now || Ui.date(at).equals(Ui.date(now))) continue;
                int y = 659 + row++ * 56;
                String day = HomeData.weekdayName(at), condition = HomeData.condition(w.dayCode.get(i), true);
                String lo = HomeData.degrees(w.dayMin.get(i)), hi = HomeData.degrees(w.dayMax.get(i));
                label(c, day, 790, y, 192, 31, INK, false);
                Symbols.draw(getContext(), c, Symbols.weather(w.dayCode.get(i), true), 1023, y-11, 30, iconInk());
                label(c, condition, 1070, y, 325, 28, MUTE, false);
                label(c, lo, 1472, y, 112, 31, INK, true);
                fill(MaterialStyle.nothing()?0xFF858585:BLUE);
                c.drawRoundRect(1540, y-17, 1596, y-5, 6, 6, shape);
                fill(RED);
                c.drawRoundRect(1596, y-17, 1652, y-5, 6, 6, shape);
                label(c, hi, 1715, y, 116, 31, INK, true);
                spoken.append(". ").append(day).append(' ').append(condition).append(", min ").append(lo).append(Ui.tr(", high ")).append(hi);
            }
            if (row == 0) label(c, Ui.tr("No weather data right now."), 1280, 778, 935, 30, MUTE, true);
        }

        private void comparison(Canvas c,HomeData.Weather w,long now){
            box(c,100,200,1810,661,PAPER,12);
            label(c,Ui.tr("Time"),150,267,335,35,INK,false);
            label(c,"BMKG",555,267,518,37,INK,false);
            label(c,"Open-Meteo",1152,267,550,37,INK,false);
            int row=0;
            for(Bmkg.Slot slot:data.local.forecast()){
                if(slot.at<=now)continue;
                if(row>=4)break;
                float y=349+row++*79;
                fill(blackPanels?0x30FFFFFF:0x22000000);c.drawRect(151,y-53,1756,y-51,shape);
                String when=HomeData.weekdayName(slot.at)+"   "+time(slot.at);
                String bm=HomeData.degrees(slot.celsius)+"   ·   "+(Ui.language.equals("en")?HomeData.condition(slot.wmo,true):slot.condition);
                int i=w.hours.indexOf(slot.at);
                String om=i<0?"—":HomeData.degrees(w.hourTemp.get(i))+"   ·   "+HomeData.condition(w.hourCode.get(i),w.hourDay.get(i))+"   ·   "+w.rainChance(i);
                label(c,when,150,y,370,32,MUTE,false);
                label(c,bm,555,y,553,32,INK,false);
                label(c,om,1152,y,599,32,INK,false);
                spoken.append(". ").append(when).append(". BMKG ").append(bm).append(". Open-Meteo ").append(om);
            }
            if(row==0)label(c,Ui.tr("No BMKG forecast yet"),955,478,1475,40,MUTE,true);
            WeatherModel.Air air=data.local.quality(now);
            String[] sources={"BMKG","Open-Meteo","BMKG Nowcast",Ui.tr("Air quality")};
            String[] status={data.local.status(false),data.weatherStatus(),data.local.status(true),
                    air==null?data.local.airStatus():Ui.tr("Estimated ")+air.index+" · "+time(air.at)};
            String[] notes={Ui.tr("3-hourly forecast"),Ui.tr("Chance of rain"),Ui.tr("Local alerts"),air==null?"CAMS · Open-Meteo":air.particles()};
            for(int i=0;i<sources.length;i++){
                float l=100+i*434;
                box(c,l,702,l+408,919,i==2 && data.local.warning(now)!=null?0xFFFFAC86:BLUE,7);
                label(c,sources[i],l+24,772,360,33,INK,false);
                label(c,status[i],l+24,824,360,26,INK,false);
                label(c,notes[i],l+24,865,360,23,MUTE,false);
                if(i==3 && air!=null)label(c,"CAMS · Open-Meteo",l+24,899,360,21,MUTE,false);
                spoken.append(". ").append(sources[i]).append(". ").append(status[i]);
            }
        }

        @Override protected void onDraw(Canvas c) {
            long now = System.currentTimeMillis();
            HomeData.Weather w = data.weather;
            String city=Prefs.city();
            spoken.setLength(0);
            spoken.append(city).append(". ").append(Ui.date(now));
            palette=MaterialStyle.neoPalette();
            blackPanels=MaterialStyle.nothing() && palette==NeoPalette.DARK;
            c.drawColor(MaterialStyle.enabled()?MaterialPalette.base(MaterialStyle.accent(),palette!=NeoPalette.LIGHT)
                    :palette==NeoPalette.LIGHT?palette.background:BG);
            c.save();
            float scale = Math.min(getWidth()/1920f, getHeight()/1080f);
            c.translate((getWidth()-1920*scale)/2, (getHeight()-1080*scale)/2);
            c.scale(scale, scale);
            if(MaterialStyle.nothing())NothingUi.grid(c,0,0,1920,1080,0,palette!=NeoPalette.LIGHT);
            box(c, 101, 77, 293, 155, SUN, 7);
            label(c, Ui.tr("WEATHER"), 197, 130, 165, 37, INK, true);
            label(c, city, 328, 138, 855, 64, palette.text, false);
            label(c, Ui.date(now) + "   /   " + Ui.time(now), 1510, 131, 625, 35, palette.text, true);
            if(compare)comparison(c,data.openWeather,now);
            else if (Double.isNaN(w.temp)) {
                String empty = Ui.tr("No weather data right now.");
                label(c, empty, 960, 550, 1550, 48, palette.text, true);
                spoken.append(". ").append(empty);
            } else {
                current(c, w);
                hours(c, w, now);
                days(c, w, now);
            }
            String tip=compare?Ui.tr("OK   Summary"):Ui.tr("OK   Compare");
            normal.setTextSize(28);normal.setColor(palette.text);
            ArrowIcons.line(c,tip+Ui.tr("       ‹   Close"),106,1007,680,normal);
            String alert=data.local.warningText(now);
            String rainSource=Ui.tr("Chance of rain from Open-Meteo");
            String info=alert!=null?alert:compare?rainSource+Ui.tr("   /   AQI from CAMS"):data.source();
            if(!compare && alert==null && (w.air!=null || w.bmkg)){
                String note=w.bmkg?rainSource:"";
                if(w.air!=null)note+=(w.bmkg?"   /   ":"")+Ui.tr("CAMS AQI estimate · ")+Ui.time(w.air.at);
                label(c,note,1300,1045,1000,22,palette.text,true);
            }
            label(c,info,1300,1007,1010,27,alert!=null?palette.alert:palette.text,true);
            spoken.append(". ").append(info).append(". ").append(tip);
            c.restore();
            String description = spoken.append(Ui.tr(". Press Back to close.")).toString();
            if (!description.contentEquals(getContentDescription() == null ? "" : getContentDescription()))
                setContentDescription(description);
        }
    }
}
