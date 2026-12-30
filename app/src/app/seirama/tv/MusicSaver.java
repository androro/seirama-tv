package app.seirama.tv;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Locale;

/** Independent display lists let the cover move and the lyrics reflow without scaling the text. */
final class MusicSaver {
    private static final int INK = NeoHome.INK, PAPER = NeoHome.PAPER;
    private static final int RIGHT=1780;
    private int leftEdge=968, room=812;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint photo = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint clock = Ui.numbers(Ui.bold, 110, PAPER);
    private final Paint day = Ui.text(Ui.bold, 34, PAPER);
    private final Paint weather = Ui.text(Ui.medium, 28, PAPER);
    private final Paint tag = Ui.text(Ui.bold, 25, INK);
    private final TextPaint title = new TextPaint(Ui.text(Ui.bold, 88, PAPER));
    private final TextPaint artist = new TextPaint(Ui.text(Ui.medium, 45, PAPER));
    private final Paint player = Ui.text(Ui.bold, 32, PAPER);
    private final Paint timer = Ui.numbers(Ui.bold, 32, PAPER);
    private final Path field = new Path(), star = new Path(), wave = new Path();
    private final Rect crop = new Rect();
    private final RectF cover = new RectF(162, 222, 798, 858);
    private final Path corners=new Path();
    private void clipCover(Canvas c,RectF area){
        float radius=area.width()*.085f*MaterialStyle.radius()/38;
        corners.reset();corners.addRoundRect(area,radius,radius,Path.Direction.CW);
        c.save();c.clipPath(corners);
    }
    private Recording poster=Recording.create("music"), oldPoster=Recording.create("old music");
    private Recording sleeveArt=Recording.create("sleeve"), oldSleeve=Recording.create("old sleeve");
    private Recording backdrop=Recording.create("album background"),oldBackdrop=Recording.create("previous background");
    private final NeoPerformance profile=NeoPrefs.performance();
    private final boolean full=profile==NeoPerformance.MAX,save=profile==NeoPerformance.SAVE;
    boolean calm;
    private final AlbumBlur albumBlur=new AlbumBlur(true);
    private final boolean gradient=!save && NeoPrefs.on(NeoPrefs.GRADIENT),vinyl=NeoPrefs.on(NeoPrefs.VINYL);
    private final boolean bigArt=NeoPrefs.on(NeoPrefs.BIG_ART);
    private final SleeveFrame sleeveFrame=new SleeveFrame();
    private final Paint wash=new Paint(),previousWash=new Paint(),previousHalo=new Paint();
    private int oldAccent=NeoHome.SUN;
    private float rotation;
    private long movingMs;
    private boolean rotating;
    private final boolean immersive=NeoPrefs.on(NeoPrefs.IMMERSIVE), motion=full && NeoPrefs.on(NeoPrefs.MOTION),
            transition=!save && NeoPrefs.on(NeoPrefs.CROSSFADE), boldRail=NeoPrefs.on(NeoPrefs.RAIL),
            remaining=NeoPrefs.on(NeoPrefs.REMAINING), hints=NeoPrefs.on(NeoPrefs.INDICATORS);
    private final long swapInterval=SaverClock.interval(NeoPrefs.musicSwap(),false);
    private long fadeStart=-1, lastFrame;
    private String songTitle,songArtist;
    private float focus;
    String reason="";
    private final boolean ambient=full && NeoPrefs.on(NeoPrefs.AMBIENT);
    private final Paint halo=new Paint();
    private Bitmap lastCover;
    private int accent = NeoHome.SUN;
    private long elapsed = -1, total = -1;
    private String elapsedText, totalText;

    private final SaverCue.Frame cue=new SaverCue.Frame();
    private final KaraokeInk ink=new KaraokeInk();
    private final Paint sourcePaint=Ui.text(Ui.medium,25,0xFFD8D4E0);
    private WidgetText.Song lastSong;
    private String sourceLabel;
    private final android.util.LruCache<Integer,LyricPair> lyricLayouts=new android.util.LruCache<>(2);
    private final ReadingTrack readings=new ReadingTrack(true);
    final TranslationTrack translations=new TranslationTrack(true);
    private String[] latin;
    private LyricTranslation.Result translated;
    private float lyricTop;
    private static final int BADGE_OFFSET=-84, PROGRESS_OFFSET=60;
    private final TextPaint miniTitle=new TextPaint(Ui.text(Ui.bold,42,PAPER));
    private final TextPaint miniArtist=new TextPaint(Ui.text(Ui.medium,30,0xFFCBC8D5));
    private final Paint miniState=Ui.text(Ui.bold,26,PAPER);
    private final Paint miniTime=Ui.numbers(Ui.bold,26,PAPER);
    private final RectF miniCover=new RectF(292,790,412,910);
    private boolean lyricsLayout;
    private final boolean nothing=MaterialStyle.nothing();
    private final boolean led=nothing && NeoPrefs.on(NothingUi.LED);

    private void pausedBadge(Canvas c,float x,float y){
        fill(INK);
        float r=MaterialStyle.enabled()?5:0;
        c.drawRoundRect(x,y,x+10,y+31,r,r,p);
        c.drawRoundRect(x+18,y,x+28,y+31,r,r,p);
    }

    /** Recorded together with the clock so the mini player follows the same slow drift. */
    void drawMini(Canvas c,NowPlaying.Watch session,int clockAccent){
        Bitmap art=session.artwork;
        int tone=palette(art);
        // Align to the outside edges of the scaled forecast cards.
        if(MaterialStyle.enabled()){
            MaterialStyle.panel(c,p,267,766,1652,935,MaterialStyle.radius()+12,MaterialPalette.surface(tone,true));
            clipCover(c,miniCover);
        }else{
            fill(clockAccent);
            c.drawRoundRect(276,775,1661,944,12,12,p);
            fill(NeoClock.CARD);
            c.drawRoundRect(267,766,1652,935,12,12,p);
            stroke(INK,7);
            c.drawRoundRect(267,766,1652,935,12,12,p);
        }
        if(art!=null && !art.isRecycled()){
            int size=Math.min(art.getWidth(),art.getHeight());
            int x=(art.getWidth()-size)/2,y=(art.getHeight()-size)/2;
            crop.set(x,y,x+size,y+size);
            c.drawBitmap(art,crop,miniCover,photo);
        }else{
            fill(clockAccent);c.drawRect(miniCover,p);
            fill(INK);c.drawCircle(352,850,44,p);
            fill(PAPER);c.drawCircle(352,850,12,p);
        }
        if(MaterialStyle.enabled())c.restore();
        else {stroke(INK,5);c.drawRect(miniCover,p);}

        String app=session.appName();
        String desc=TextUtils.isEmpty(session.trackArtist)?session.source:session.trackArtist;
        boolean artistShown=!TextUtils.isEmpty(desc) && !TextUtils.equals(app,desc);
        float progress=session.progress();
        float top=progress<0?17:0;
        c.drawText(TextUtils.ellipsize(session.mediaTitle,miniTitle,873,TextUtils.TruncateAt.END).toString(),
                448,(artistShown?830:851)+top,miniTitle);
        if(artistShown)c.drawText(TextUtils.ellipsize(desc,miniArtist,873,TextUtils.TruncateAt.END).toString(),
                448,872+top,miniArtist);

        // Status text, not a focusable button. Keep the album colour on the elapsed part only.
        miniState.setColor(clockAccent);
        float statusX=1615-miniState.measureText(Ui.tr("PAUSED"));
        fill(clockAccent);
        float r=MaterialStyle.enabled()?4:0;
        c.drawRoundRect(statusX-34,807+top,statusX-27,829+top,r,r,p);
        c.drawRoundRect(statusX-21,807+top,statusX-14,829+top,r,r,p);
        c.drawText(Ui.tr("PAUSED"),statusX,828+top,miniState);
        if(!TextUtils.isEmpty(app)){
            float width=Math.min(265,miniArtist.measureText(app));
            Frames.line(c,app,1615-width,872+top,width,miniArtist);
        }
        if(progress<0)return;
        String at=timestamp(Math.max(0,session.positionMs())/1000);
        float tx=1615-miniTime.measureText(at), right=tx-26;
        float x=448+(right-448)*progress;
        if(MaterialStyle.enabled()){
            MaterialStyle.track(c,p,448,901,right,8,progress,tone,true);
            c.drawText(at,tx,911,miniTime);
            return;
        }
        fill(0xFF525260);
        c.drawRect(448,897,right,905,p);
        fill(tone);
        c.drawRect(448,897,x,905,p);
        c.drawCircle(x,901,8,p);
        c.drawText(at,tx,911,miniTime);
    }

    private float drawLine(Canvas c,WidgetText.Song song,int index,long pos,float a,boolean outgoing){
        if(index<0 || a<=0)return 0;
        float available=850-lyricTop;
        LyricPair pair=lyricLayouts.get(index);
        if(pair==null){
            int size=NeoPrefs.SIZES[NeoPrefs.saverSize()]+(immersive?16:0);
            pair=LyricPair.fit(song,index,latin==null?null:latin[index],
                    translated,room,size,true,available);
            lyricLayouts.put(index,pair);
        }
        StaticLayout lyricLayout=pair.main;
        TextPaint paint=lyricLayout.getPaint();
        paint.setColor(accent);
        paint.setAlpha(Math.round(a*255));
        c.save();
        float top=lyricTop+(available-pair.height)/2+(outgoing?-9:9)*(1-a);
        c.translate(leftEdge,top);
        if(!outgoing && ink.timed(song,index))ink.draw(c,lyricLayout,song,index,pos,accent,Math.round(a*255));
        else lyricLayout.draw(c);
        pair.drawBelow(c,PAPER,Math.round(225*a),
                !outgoing && ink.timedBacking(song,index)?ink:null,pos,accent);
        c.restore();
        return top+pair.height;
    }

    MusicSaver() {
        clock.setLetterSpacing(-0.035f);
        title.setLetterSpacing(-0.025f);
        tag.setLetterSpacing(0.065f);
        field.moveTo(-70, -70);
        field.lineTo(895, -70);
        field.lineTo(738, 354);
        field.lineTo(910, 354);
        field.lineTo(651, 762);
        field.lineTo(801, 762);
        field.lineTo(650, 1150);
        field.lineTo(-70, 1150);
        field.close();
        star.moveTo(0, -100);
        star.quadTo(10, -12, 100, 0);
        star.quadTo(10, 12, 0, 100);
        star.quadTo(-10, 12, -100, 0);
        star.quadTo(-10, -12, 0, -100);
        star.close();
        for (int i = 0; i < 8; i++) wave.quadTo(i * 32 + 16, (i % 2 == 0 ? -18 : 18), i * 32 + 32, 0);
    }

    // Vote by hue instead of averaging all the pixels to grey. Desaturated covers get warm yellow.
    private static int palette(Bitmap art) {
        if(MaterialStyle.nothing())return MaterialPalette.MONO;
        int color=coverColor(art,NeoHome.SUN);
        return MaterialStyle.enabled()?MaterialStyle.media(color):color;
    }

    static int coverColor(Bitmap art, int neutral) {
        if (art == null || art.isRecycled()) return neutral;
        float[] weights = new float[24], hsv = new float[3];
        try {
            for (int y = 1; y < 32; y += 2) {
                for (int x = 1; x < 32; x += 2) {
                    int color = art.getPixel(art.getWidth() * x / 32, art.getHeight() * y / 32);
                    Color.colorToHSV(color, hsv);
                    if (Color.alpha(color) < 180 || hsv[1] < 0.2f || hsv[2] < 0.18f) continue;
                    weights[Math.round(hsv[0] / 15) % 24] += hsv[1] * hsv[2];
                }
            }
        } catch (IllegalStateException hardwareOnly) {
            return neutral;
        }
        int best = 0;
        for (int i = 1; i < weights.length; i++) if (weights[i] > weights[best]) best = i;
        if (weights[best] < 2) return neutral;
        hsv[0] = best * 15;
        hsv[1] = best >= 14 && best <= 19 ? 0.41f : 0.62f;
        hsv[2] = 1;
        return Color.HSVToColor(hsv);
    }

    private void fill(int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    private void stroke(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
    }

    private void spark(Canvas c, float x, float y, float scale, int color,float angle) {
        if(MaterialStyle.enabled())return;
        c.save();
        c.translate(x, y);
        c.rotate(angle);
        c.scale(scale, scale);
        fill(color);
        c.drawPath(star, p);
        stroke(INK, 8 / scale);
        c.drawPath(star, p);
        c.restore();
    }

    private static int tint(int a,int b,float f){
        return Color.rgb(Math.round(Color.red(a)*(1-f)+Color.red(b)*f),
                Math.round(Color.green(a)*(1-f)+Color.green(b)*f),
                Math.round(Color.blue(a)*(1-f)+Color.blue(b)*f));
    }
    private void makeGradient(Bitmap art){
        int other=accent;
        float[] hsv=new float[3];Color.colorToHSV(accent,hsv);
        float hue=hsv[0],best=0;
        if(art!=null && !art.isRecycled())try{
            for(int y=1;y<16;y+=2)for(int x=1;x<16;x+=2){
                int pixel=art.getPixel(art.getWidth()*x/16,art.getHeight()*y/16);
                Color.colorToHSV(pixel,hsv);
                float dist=Math.abs(hue-hsv[0]);
                float weight=Math.min(dist,360-dist)*hsv[1]*hsv[2];
                if(Color.alpha(pixel)>180 && weight>best){other=pixel;best=weight;}
            }
        }catch(IllegalStateException ignored){}
        wash.setShader(new android.graphics.LinearGradient(-1090,0,1090,0,
                new int[]{tint(INK,other,.32f),INK,tint(INK,accent,.21f)},null,Shader.TileMode.CLAMP));
    }
    private void disc(Canvas c,int color,boolean swap){
        c.save();
        c.translate(480+(swap?-1:1)*(bigArt?114:149),540);
        c.rotate(rotation);
        fill(0xFF09090D);c.drawCircle(0,0,310,p);
        stroke(0xFF393940,3);
        for(int r=117;r<305;r+=calm||save?44:full?11:22)c.drawCircle(0,0,r,p);
        stroke(0xFF606069,4);
        for(int r=152;r<296;r+=full&&!calm?37:74){
            c.drawArc(-r,-r,r,r,18,48,false,p);
            c.drawArc(-r,-r,r,r,198,48,false,p);
        }
        fill(color);c.drawCircle(0,0,109,p);
        if(!MaterialStyle.enabled()){stroke(INK,7);c.drawCircle(0,0,93,p);}
        fill(INK);c.drawCircle(0,0,19,p);c.drawCircle(66,0,12,p);
        fill(PAPER);c.drawCircle(0,0,8,p);
        c.restore();
    }
    private void background(Canvas c) {
        if(nothing){
            NothingUi.grid(c,10,60,950,1020,70,true);
            return;
        }
        if(MaterialStyle.enabled()){
            fill(Ui.alpha(accent,.12f));
            if(MaterialStyle.expressive()){
                c.save();c.translate(480,540);
                for(int i=0;i<5;i++){c.drawRoundRect(-490,-310,490,310,285,285,p);c.rotate(36);}
                c.restore();
            }else c.drawCircle(480,540,452,p);
            return;
        }
        fill(accent);
        c.drawPath(field, p);
        stroke(INK, 12);
        c.drawPath(field, p);
        fill(0x63000000);
        int spacing=calm||save?54:full?27:39;
        for (int row = -2; row * spacing < 1188; row++) {
            for (int col = -2; col * spacing < 432; col++) {
                float radius = 6 - (col + 2) * 0.31f;
                c.drawCircle(col * spacing + (row & 1) * (spacing/2), row * spacing, radius, p);
            }
        }
        c.save();
        c.translate(273,965);
        stroke(INK,11);c.drawPath(wave,p);
        c.restore();
    }
    private void sleeve(Canvas c, Bitmap art) {
        if(MaterialStyle.enabled()){
            MaterialStyle.panel(c,p,149,209,811,871,MaterialStyle.radius()*1.42f+13,MaterialPalette.surface(accent,true));
            clipCover(c,cover);
        }else{
        fill(INK);
        c.drawRect(153, 213, 856, 916, p);
        fill(PAPER);
        c.drawRect(130, 190, 830, 890, p);
        stroke(INK, 12);
        c.drawRect(130, 190, 830, 890, p);
        }
        if (art != null && !art.isRecycled()) {
            int side = Math.min(art.getWidth(), art.getHeight());
            int x = (art.getWidth() - side) / 2, y = (art.getHeight() - side) / 2;
            crop.set(x, y, x + side, y + side);
            c.drawBitmap(art, crop, cover, photo);
        } else {
            fill(accent);
            c.drawRect(cover, p);
            fill(INK);
            c.drawCircle(480, 540, 268, p);
            stroke(0xFF353339, 4);
            for (int r = 118; r < 255; r += 14) c.drawCircle(480, 540, r, p);
            fill(PAPER);
            c.drawCircle(480, 540, 95, p);
            fill(INK);
            c.drawCircle(480, 540, 17, p);
        }
        if(MaterialStyle.enabled())c.restore();
        else {stroke(INK,5);c.drawRect(cover,p);}
    }

    private void lettering(Canvas c, NowPlaying.Watch session, String time, String date, HomeData.Weather wx) {
        int LEFT=leftEdge;
        if(MaterialStyle.enabled()){
            clock.setTypeface(Ui.displayMedium);
            title.setTypeface(MaterialStyle.heading());
            clock.setColor(accent);
        }
        if(lyricsLayout)c.translate(0,-30);
        if(nothing)NothingUi.clock(c,time,LEFT-4,238,348,91,accent,MaterialPalette.SIGNAL,clock);
        else Frames.line(c, time, LEFT - 4, 238, 348, clock);
        float x = LEFT + (nothing?348:Math.min(348, clock.measureText(time))) + 42;
        boolean forecast = Prefs.weather() && !Double.isNaN(wx.temp);
        Frames.line(c, date, x, forecast ? 190 : 211, RIGHT - x, day);
        if (forecast) {
            String city = Prefs.city();
            String line = (city.isEmpty() ? "" : city + "   /   ") + HomeData.degrees(wx.temp)
                    + "  " + wx.summary();
            Frames.line(c, line, x, 236, RIGHT - x, weather);
        }

        if(lyricsLayout)c.translate(0,BADGE_OFFSET+30);
        String label = session.paused?Ui.tr("PAUSED"):Ui.tr("Now Playing").toUpperCase(Locale.ROOT);
        int offset=led?233:94;
        float badgeRight = LEFT + offset + 23 + Math.min(360, tag.measureText(label));
        fill(led?0xFF202020:accent);
        tag.setColor(led?MaterialPalette.MONO:INK);
        float radius=MaterialStyle.enabled()?34:0;
        c.drawRoundRect(LEFT,355,badgeRight,423,radius,radius,p);
        Frames.line(c, label, LEFT + offset, 399, badgeRight - LEFT - offset - 23, tag);
        String app = session.appName();
        if (!TextUtils.isEmpty(app)) Frames.line(c, app, badgeRight + 28, 401, RIGHT - badgeRight - 28, player);

        String name = session.mediaTitle;
        StaticLayout lines;
        int size=lyricsLayout && immersive?68:92;
        for(;;){
            title.setTextSize(size);
            lines=StaticLayout.Builder.obtain(name,0,name.length(),title,room)
                    .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false)
                    .setLineSpacing(0,.96f).build();
            if(size<=48 || lines.getEllipsisCount(lines.getLineCount()-1)==0
                    && (lines.getLineCount()==1 || title.measureText(name)>room*1.22f)
                    && lines.getHeight()<=(lyricsLayout?184:224))break;
            size-=4;
        }
        float y = (lyricsLayout?538:586) - lines.getHeight() / 2f;
        c.save();
        c.translate(LEFT - 3, y);
        lines.draw(c);
        c.restore();
        String by=TextUtils.isEmpty(session.trackArtist)?session.source:session.trackArtist;
        boolean hasArtist=!TextUtils.isEmpty(by) && !by.equals(app);
        if(lyricsLayout){
            float top=y+lines.getHeight()+(hasArtist?49:0)+BADGE_OFFSET+32;
            if(top!=lyricTop){lyricTop=top;lyricLayouts.evictAll();}
        }
        if (hasArtist) {
            artist.setColor(lyricsLayout?0xFFD8D4D0:accent);
            c.drawText(TextUtils.ellipsize(by, artist, room, TextUtils.TruncateAt.END).toString(),
                    LEFT, y + lines.getHeight() + 49, artist);
        }
    }

    private static String timestamp(long sec) {
        long min = sec / 60;
        return (min >= 60 ? min / 60 + ":" + (min % 60 < 10 ? "0" : "") : "")
                + min % 60 + (sec % 60 < 10 ? ":0" : ":") + sec % 60;
    }

    private void meters(Canvas c,NowPlaying.Watch session,long up){
        fill(INK);
        if(lyricsLayout)c.translate(0,BADGE_OFFSET);
        if(led)NothingUi.leds(c,leftEdge+24,405,192,Math.max(0,session.positionMs()),session.paused || calm || save);
        else if(session.paused)pausedBadge(c,leftEdge+33,373);
        else for(int i=0;i<6;i++){
            float x=leftEdge+22+10*i;
            float h=9+26*Math.abs((float)Math.sin(up/(142.0+17*i)+1.7*i));
            float rad=MaterialStyle.enabled()?3:0;
            c.drawRoundRect(x,407-h,x+6,407,rad,rad,p);
        }
        if(lyricsLayout)c.translate(0,PROGRESS_OFFSET-BADGE_OFFSET);
        float progress=session.progress();
        if(progress<0){
            if(MaterialStyle.enabled())MaterialStyle.track(c,p,leftEdge,838,RIGHT,10,-1,accent,false);
            else {c.translate(leftEdge,838);stroke(accent,10);c.drawPath(wave,p);}
            return;
        }
        long duration=session.durationMs(),pos=Math.max(0,Math.min(duration,session.positionMs()));
        long end=remaining?SaverCue.remaining(duration,pos):duration/1000;
        if(elapsed!=pos/1000)elapsedText=timestamp(elapsed=pos/1000);
        if(total!=end)totalText=(remaining?"−":"")+timestamp(total=end);
        float x=leftEdge+room*progress;
        boolean mat=MaterialStyle.enabled();
        if(boldRail && !mat){
            fill(INK);
            c.drawRect(leftEdge+7,828,RIGHT+8,861,p);
            c.drawRect(leftEdge-3,822,RIGHT+3,854,p);
        }
        if(!mat){
            fill(0xFF575460);c.drawRect(leftEdge,828,RIGHT,848,p);
            fill(accent);c.drawRect(leftEdge,828,x,848,p);
        }
        if(mat){
            MaterialStyle.track(c,p,leftEdge,838,RIGHT,14,progress,nothing?MaterialPalette.SIGNAL:accent,true);
        }else if(boldRail){
            fill(INK);c.drawRect(x-14,815,x+26,865,p);
            fill(PAPER);c.drawRect(x-19,819,x+19,857,p);
            stroke(INK,6);c.drawRect(x-19,819,x+19,857,p);
        }else{
            fill(PAPER);c.drawRect(x-9,817,x+9,859,p);
        }
        timer.setColor(PAPER);
        c.drawText(elapsedText,leftEdge,911,timer);
        timer.setColor(0xFFCCC8C1);
        c.drawText(totalText,RIGHT-timer.measureText(totalText),911,timer);
    }

    private static final float DOT_Y=850;
    private void indicator(Canvas c,long up,boolean loading){
        float y=(lyricTop+850)/2;
        if(!loading){
            ink.countdown(c,leftEdge+12,DOT_Y,accent,cue);
            return;
        }
        fill(accent);
        for(int i=0;i<3;i++){
            float x=leftEdge+12+38*i;
            float pulse=(float)Math.cos(up/180.0-i*1.25);
            c.drawCircle(x,y-6*pulse,8+2*pulse,p);
        }
    }
    private void record(NowPlaying.Watch session,String time,String date,HomeData.Weather wx){
        Canvas c;
        backdrop.setPosition(0,0,1060,1220);
        c=backdrop.beginRecording(1060,1220);
        try{c.translate(70,70);background(c);}finally{backdrop.endRecording();}
        sleeveArt.setPosition(0,0,960,1080);
        c=sleeveArt.beginRecording(960,1080);
        try{sleeve(c,session.artwork);}finally{sleeveArt.endRecording();}
        poster.setPosition(0,0,1920,1080);
        c=poster.beginRecording(1920,1080);
        try{lettering(c,session,time,date,wx);}finally{poster.endRecording();}
    }

    void release(){
        albumBlur.clear();
        translations.cancel();readings.select(null,"");ink.clear();lyricLayouts.evictAll();
        lastSong=null;latin=null;translated=null;lastCover=null;songTitle=songArtist=null;
        rotating=false;lastFrame=0;fadeStart=-1;focus=0;
        sleeveArt=Recording.create("sleeve");oldSleeve=Recording.create("old sleeve");
        poster=Recording.create("music");oldPoster=Recording.create("old music");
    }
    private void blend(Canvas c,Recording old,Recording current,float f){
        if(f<1){old.setAlpha(1-f);old.draw(c);}
        current.setAlpha(f);current.draw(c);
    }
    void draw(Canvas c,float k,float dx,float dy,NowPlaying.Watch session,long up,long age,
              String time,String date,HomeData.Weather wx,boolean dirty,WidgetText.Song song,boolean loading,AnimatedCover movingArt){
        long pos=ink.position(session.positionMs());
        cue.update(song,pos,session.durationMs(),session.paused);
        reason=pos<0?Ui.tr("Position unavailable"):cue.current>=0?Ui.tr("Active lyrics"):
                song!=null && song.index(pos)<0?Ui.tr("Waiting for first line"):Ui.tr("Between lines");
        boolean changed=!TextUtils.equals(songTitle,session.mediaTitle) || !TextUtils.equals(songArtist,session.trackArtist);
        if(changed){
            if(songTitle!=null && transition && !calm && up-lastFrame<1500){
                Recording temp=oldPoster;oldPoster=poster;poster=temp;
                temp=oldSleeve;oldSleeve=sleeveArt;sleeveArt=temp;
                temp=oldBackdrop;oldBackdrop=backdrop;backdrop=temp;
                previousWash.setShader(wash.getShader());previousHalo.setShader(halo.getShader());
                oldAccent=accent;
                fadeStart=up;
            }else fadeStart=-1;
            songTitle=session.mediaTitle;songArtist=session.trackArtist;
            dirty=true;
        }
        if(lastSong!=song){
            lastSong=song;lyricLayouts.evictAll();
            readings.select(song,session.mediaTitle+" "+session.trackArtist);
            latin=null;
            sourceLabel=song==null?null:song.credit.isEmpty()?ink.label(song):song.credit;
        }
        String[] ready=readings.current();
        translations.select(session.paused?null:song,session.mediaTitle,session.trackArtist);
        if(ready!=latin || translated!=translations.current()){
            translated=translations.current();
            latin=ready;lyricLayouts.evictAll();
        }
        // Keep the layout steady in short rests. Only the cover eases back in long instrumental gaps.
        boolean show=!session.paused && (song!=null && pos>=0 || loading && hints);
        if(lyricsLayout!=show){dirty=true;lyricsLayout=show;lyricLayouts.evictAll();}
        float target=immersive && show && (cue.current>=0 || cue.previous>=0)?1:0;
        float step=Math.min(1,Math.max(0,up-lastFrame)/850f);
        focus+=Math.max(-step,Math.min(step,target-focus));
        if(!session.paused && rotating){
            long delta=Math.max(0,Math.min(up-lastFrame,250));
            movingMs+=delta;rotation=(rotation+delta*(calm?.016f:.048f))%360;
        }
        rotating=!session.paused;
        lastFrame=up;
        float amount=focus*focus*(3-2*focus);
        leftEdge=show && immersive?816:968;
        room=RIGHT-leftEdge;
        if(dirty){
            if(changed || lastCover!=session.artwork || ambient && halo.getShader()==null){
                lastCover=session.artwork;
                accent=palette(lastCover);
                if(gradient)makeGradient(lastCover);
                if(ambient)halo.setShader(new RadialGradient(0,0,1000,accent,accent&0xFFFFFF,Shader.TileMode.CLAMP));
            }
            record(session,time,date,wx);
        }
        float fade=fadeStart<0?1:LyricFlow.ease((up-fadeStart)/2);
        if(fade>=1)fadeStart=-1;
        boolean swap=SaverCue.swapped(age,swapInterval);
        float visible=SaverClock.visibility(age,swapInterval);
        double t=age/1000.0;
        int tone=fade>=1?accent:tint(oldAccent,accent,fade);
        c.drawColor(INK);
        c.save();c.scale(k,k);
        boolean blurred=albumBlur.draw(c,session.artwork,session.paused,calm);
        c.restore();
        if(!blurred && gradient && !calm && !nothing){
            double phase=full?movingMs*.000084:0;
            c.save();c.scale(k,k);
            c.translate(960+265*(float)Math.sin(phase),540+125*(float)Math.cos(phase));
            c.rotate(32+38*(float)Math.sin(phase*.71));
            if(fade<1 && previousWash.getShader()!=null)c.drawRect(-1600,-1600,1600,1600,previousWash);
            wash.setAlpha(Math.round(255*fade));c.drawRect(-1600,-1600,1600,1600,wash);
            c.restore();
        }else if(!blurred)c.drawColor((tone & 0xFFFFFF)|0x18000000);
        if(!blurred && ambient && !calm && !session.paused && !nothing){
            float radius=k*(.99f+.17f*(float)Math.sin(.21*t));
            c.save();
            float center=1330+340*(float)Math.sin(.13*t);
            c.translate(k*(swap?1920-center:center),k*(500+300*(float)Math.cos(.16*t)));
            c.scale(radius,radius);
            if(fade<1 && previousHalo.getShader()!=null){
                previousHalo.setAlpha(Math.round(69*(1-fade)));c.drawCircle(0,0,1000,previousHalo);
            }
            halo.setAlpha(Math.round(69*fade));c.drawCircle(0,0,1000,halo);c.restore();
        }
        c.save();c.translate(dx,dy);c.scale(k,k);
        float band=show && immersive?.82f:1;
        c.save();
        if(swap){c.translate(1920,0);c.scale(-1,1);}
        c.scale(band,1);c.translate(-70,-70);
        if(fade<1){oldBackdrop.setAlpha(1);oldBackdrop.draw(c);}
        backdrop.setAlpha(fade);backdrop.draw(c);c.restore();
        c.save();
        float bob=motion && !calm && !session.paused?12*(float)Math.sin(t*.83):0;
        sleeveFrame.update(bigArt,vinyl,swap,show && immersive,amount);
        c.translate(sleeveFrame.center,540+bob);
        c.scale(sleeveFrame.scale,sleeveFrame.scale);c.translate(-480,-540);
        if(vinyl){
            disc(c,tone,swap);
            c.save();c.translate(480+sleeveFrame.offset,540);
            c.scale(sleeveFrame.inner,sleeveFrame.inner);c.translate(-480,-540);
        }
        blend(c,oldSleeve,sleeveArt,fade);
        float edge=sleeveFrame.edge();
        movingArt.place(dx+k*sleeveFrame.left(),dy+k*(540+bob-edge/2),k*edge,visible*fade);
        if(vinyl)c.restore();
        float angle=motion && !session.paused?(float)(t*5%360):0;
        if(!calm && !save)spark(c,vinyl && swap?152:808,188,.94f,PAPER,angle);
        if(!calm && full)spark(c,vinyl && swap?76:884,108,.34f,tone,-angle);
        c.restore();
        if(swap)c.translate(140-leftEdge,0);
        blend(c,oldPoster,poster,fade);
        c.save();meters(c,session,up);c.restore();
        float bottom=drawLine(c,song,cue.previous,pos,cue.outgoing,true);
        drawLine(c,song,cue.current,pos,cue.incoming,false);
        // Reserve a row above the progress rail. A tall outgoing translation must fade clear first.
        if(show && hints && (loading && song==null || cue.dots>0 && bottom<=DOT_Y-20))
            indicator(c,up,loading && song==null);
        if(show && sourceLabel!=null){
            float width=Math.min(room-300,sourcePaint.measureText(sourceLabel));
            Frames.line(c,sourceLabel,leftEdge+(room-width)/2,911+PROGRESS_OFFSET,width,sourcePaint);
        }
        c.restore();
        if(visible<1)c.drawColor(Math.round(255*(1-visible))<<24);
    }
}
