package app.seirama.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.view.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import static app.seirama.tv.NeoHome.*;

/** Full-screen details for the extra home cards and Now Playing. */
final class WidgetDetail extends Dialog {
    // Same order as WidgetData.NAMES. Now Playing keeps its music note.
    private static final int[] HEADER_ICONS={R.drawable.widget_network,R.drawable.widget_calendar,
            R.drawable.widget_news,R.drawable.widget_device,R.drawable.widget_prayer};
    static final int[] COLORS={0xFF70DBFF,0xFFFF8DB5,0xFFFF796A,0xFF64EEA1,0xFFFFD633,0xFFB8A7FF};
    private static final int DIM=0xFF514D5B, BG=0xFF1B1A21;
    private final WidgetData d;
    private final int kind;
    private final String screenTitle;
    private int color;
    private int transport; // -1 previous, 0 play/pause, 1 next, then versions and credits
    private final KaraokeInk ink=new KaraokeInk();
    private final boolean tapSeek=NeoPrefs.on(NeoPrefs.TAP_SEEK);
    private final int correction=NeoPrefs.lyricOffset();
    private WidgetText.Song selection;
    private Bitmap lastArt;
    private final Panel panel;
    private YearMonth month=YearMonth.now();

    WidgetDetail(Activity a,WidgetData data,int which){
        super(a,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        d=data;kind=which;color=COLORS[kind];
        if(MaterialStyle.enabled())color=MaterialStyle.accent();
        screenTitle=kind==WidgetData.LYRICS?Ui.tr("Now Playing"):WidgetData.NAMES[kind];
        panel=new Panel(a);
        panel.setFocusable(true);
        panel.setOnClickListener(v->{ if(kind==WidgetData.LYRICS) activate(); else dismiss(); });
        setContentView(panel);
        getWindow().setLayout(-1,-1);
        getWindow().setTitle("Seirama TV · "+screenTitle);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                |View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
    @Override protected void onStart(){super.onStart();panel.requestFocus();d.open(this,kind);}
    @Override protected void onStop(){
        panel.removeCallbacks(follow);
        panel.stopBackground();
        selection=null;panel.cancelTouch();
        panel.translations.cancel();panel.shownSong=null;
        panel.readings.select(null,"");panel.latin=null;panel.translated=null;
        panel.lyricCache.evictAll();panel.flow=panel.previous=null;
        ink.clear();lastArt=null;
        if(panel.motion!=null)panel.motion.stop();
        d.close(this);super.onStop();
    }
    void repaint(){panel.invalidate();}

    private final Runnable follow = this::followSong;
    private void followSong() {
        panel.removeCallbacks(follow);
        selection=null;
        d.manual=false;
        repaint();
    }
    private boolean selecting(){return selection!=null && selection==d.song && d.manual;}
    @Override public void onBackPressed(){
        if(kind==WidgetData.LYRICS && selecting()){followSong();return;}
        super.onBackPressed();
    }
    private void activate(){
        if(selection!=null){
            if(selecting())seek(selection,d.index);
            else followSong();
        }else useTransport();
    }
    private void seek(WidgetText.Song song,int row){
        if(!tapSeek || !synced() || !d.currentLyrics(song) || song!=panel.shownSong){
            followSong();return;
        }
        long target=LyricSeek.target(song,row,correction,d.playing.durationMs());
        if(target<0)return;
        if(!d.playing.seekTo(target)){
            android.widget.Toast.makeText(getContext(),Ui.tr("Player cannot seek to this line."),
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        followSong();
        panel.postInvalidateDelayed(150);
    }
    private boolean credits(){return d.song!=null && !d.song.links.isEmpty();}
    private int lastButton(){return d.song==null?1:1+(d.versions.size()>1?1:0)+(credits()?1:0);}
    private boolean creditButton(int button){return button>=2 && button==lastButton() && credits();}
    private void showCredits(){
        WidgetText.Song track=d.song;
        if(track==null)return;
        String[] keys=track.links.keySet().toArray(new String[0]);
        ThemeDialogs.playback(getContext()).setTitle(track.credit)
                .setItems(keys,(dialog,i)->{
                    String url=track.links.get(keys[i]);
                    if(url==null || !url.startsWith("https://"))return;
                    try{
                        getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)));
                    }catch(android.content.ActivityNotFoundException | SecurityException unavailable){
                        ThemeDialogs.playback(getContext()).setTitle(keys[i]).setMessage(url)
                                .setPositiveButton("OK",null).show();
                    }
                }).show();
    }
    private boolean enabled(int button) {
        if(creditButton(button))return true;
        if(button==2)return d.versions.size()>1;
        return button==0 ? d.playing.canToggle() : d.playing.canSkip(button);
    }
    private String transportName() {
        if(creditButton(transport))return Ui.tr("Credits");
        if(transport==2)return Ui.tr("Change version");
        if (transport<0) return Ui.tr("Previous");
        if (transport>0) return Ui.tr("launcher|Next");
        return d.playing.paused ? Ui.tr("Play") : Ui.tr("Pause");
    }
    private void useTransport() {
        if (!enabled(transport)) return;
        if(creditButton(transport)){showCredits();return;}
        if(transport==2)d.nextVersion();
        else if (transport==0) d.playing.toggle();
        else d.playing.skip(transport);
        if (synced()) followSong();
        repaint();
    }

    private boolean synced(){
        return d.song!=null && !d.song.times.isEmpty() && d.playing.positionMs()>=0;
    }
    private int lyricIndex(){
        return synced() && !d.manual ? d.song.index(ink.position(d.playing.positionMs())) : d.index;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int k=event.getKeyCode();
        boolean ok=k==KeyEvent.KEYCODE_DPAD_CENTER || k==KeyEvent.KEYCODE_ENTER || k==KeyEvent.KEYCODE_NUMPAD_ENTER;
        int delta=k==KeyEvent.KEYCODE_DPAD_LEFT || k==KeyEvent.KEYCODE_DPAD_UP ? -1 :
                k==KeyEvent.KEYCODE_DPAD_RIGHT || k==KeyEvent.KEYCODE_DPAD_DOWN ? 1:0;
        if(!ok && delta==0)return super.dispatchKeyEvent(event);
        if(event.getAction()!=KeyEvent.ACTION_DOWN || ok && event.getRepeatCount()>0)return true;
        if(kind==WidgetData.LYRICS){
            if(ok) activate();
            else if(k==KeyEvent.KEYCODE_DPAD_LEFT || k==KeyEvent.KEYCODE_DPAD_RIGHT){
                if(selecting())followSong();
                else transport=Math.max(-1,Math.min(lastButton(),transport+delta));
            }else if(d.song!=null && !d.song.lines.isEmpty()){
                int target=lyricIndex()+delta;
                if(!d.manual && d.song==panel.shownSong && panel.cue.dotRow>=0)
                    target=delta<0?panel.cue.dotRow-1:panel.cue.resumeRow;
                if(tapSeek && synced()){
                    target=LyricSeek.move(d.song,target-delta,delta,correction,d.playing.durationMs());
                    if(target<0)return true;
                    selection=d.song;
                }else selection=null;
                d.index=Math.max(0,Math.min(d.song.lines.size()-1,target));
                d.manual=true;
                panel.removeCallbacks(follow);
                if(!selecting() && synced())panel.postDelayed(follow,6000);
            }
            repaint();
            return true;
        }
        if(ok){
            if(kind==WidgetData.CALENDAR)month=YearMonth.now();
            else if(kind==WidgetData.NEWS && !d.articles.isEmpty()){d.index=0;d.loadPhoto();}
            else dismiss();
        }else if(kind==WidgetData.CALENDAR) month=month.plusMonths(delta);
        else if(kind==WidgetData.NEWS && !d.articles.isEmpty()){
            d.index=Math.floorMod(d.index+delta,d.articles.size());
            d.loadPhoto();
        }
        repaint();
        return true;
    }

    private final class Panel extends android.widget.FrameLayout {
        private final Drawable headerIcon;
        private final AnimatedCover motion;
        private final AlbumBlur blur;
        private final FramePulse pulse=new FramePulse(this);
        private void stopBackground(){
            pulse.cancel();
            if(blur!=null)blur.clear();
        }
        private float screenScale;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final TextPaint font=new TextPaint(Ui.text(MaterialStyle.heading(),32,INK));
        private final Path path=new Path();
        private final MaterialStyle.Backdrop backdrop=new MaterialStyle.Backdrop();
        private final StringBuilder spoken=new StringBuilder();
        private String hint;
        Panel(Activity a){
            super(a);setWillNotDraw(false);
            headerIcon=kind==WidgetData.LYRICS?null:a.getDrawable(HEADER_ICONS[kind]).mutate();
            if(headerIcon!=null){
                headerIcon.setTint(INK);
                headerIcon.setBounds(138,88,192,142);
            }
            motion=kind==WidgetData.LYRICS?new AnimatedCover(this,NeoPrefs.ART_DETAIL):null;
            blur=kind==WidgetData.LYRICS?new AlbumBlur(false):null;
        }

        private NeoPalette palette=NeoPalette.DARK;
        private boolean darkPanel(){
            return kind!=WidgetData.LYRICS && MaterialStyle.nothing() && palette==NeoPalette.DARK;
        }
        private int panelText(int value){
            if(!darkPanel())return value;
            if(value==INK)return 0xFFF8F8F8;
            if(value==DIM)return 0xFFCBCBCB;
            if(value==0xFFC52943)return 0xFFFF6868;
            return value;
        }
        private void fill(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
        private void box(Canvas c,float x,float y,float r,float b,int face){
            if(darkPanel() && y>=200){
                if(b-y>160)NothingUi.panel(c,x,y,r,b,true);
                else MaterialStyle.panel(c,p,x,y,r,b,18,face==SUN?MaterialPalette.SIGNAL_DARK:
                        face==PAPER?0xFF242424:0xFF3A3A3A);
                return;
            }
            if(MaterialStyle.enabled()){
                int bg=MaterialStyle.design().panel(face,color);
                MaterialStyle.panel(c,p,x,y,r,b,MaterialStyle.radius()+8,bg);
                return;
            }
            fill(INK);c.drawRoundRect(x+10,y+10,r+10,b+10,20,20,p);
            fill(palette.face(face));c.drawRoundRect(x,y,r,b,20,20,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);p.setColor(INK);
            c.drawRoundRect(x,y,r,b,20,20,p);
        }
        private void label(Canvas c,String s,float x,float y,float size,float width,int ink){
            if(s==null)return;
            font.setTextSize(size);font.setColor(panelText(ink));
            font.setTypeface(size<30?Ui.medium:MaterialStyle.heading());
            Frames.line(c,TextUtils.ellipsize(s,font,width,TextUtils.TruncateAt.END).toString(),x,y,width,font);
        }
        private void center(Canvas c,String s,float x,float y,float size,float width,int ink){
            font.setTypeface(size<30?Ui.medium:MaterialStyle.heading());font.setTextSize(size);
            label(c,s,x-Math.min(width,font.measureText(s))/2,y,size,width,ink);
        }
        private void guide(Canvas c,String s,float x,float y,float size,float width,int ink){
            font.setTypeface(size<30?Ui.medium:MaterialStyle.heading());
            font.setTextSize(size);font.setColor(ink);
            ArrowIcons.line(c,s,x,y,width,font,true);
        }
        private void block(Canvas c,String s,int x,int y,int width,int size,int lines,int ink){
            font.setTextSize(size);font.setTypeface(size<34?Ui.medium:MaterialStyle.heading());font.setColor(panelText(ink));
            StaticLayout layout=StaticLayout.Builder.obtain(s,0,s.length(),font,width).setIncludePad(false)
                    .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build();
            c.save();c.translate(x,y);layout.draw(c);c.restore();
        }
        private void stat(Canvas c,int x,int y,int w,String key,String value,int face){
            box(c,x,y,x+w,y+210,face);
            label(c,key,x+36,y+64,32,w-70,INK);
            label(c,value,x+36,y+156,53,w-70,INK);
            spoken.append(". ").append(key).append(' ').append(value);
        }
        private void network(Canvas c){
            stat(c,100,206,532,Ui.tr("Download"),WidgetData.rate(d.down)+" Mbps",color);
            stat(c,667,206,532,Ui.tr("Upload"),WidgetData.rate(d.up)+" Mbps",SUN);
            stat(c,1234,206,577,Ui.tr("TCP latency"),d.latency,PAPER);
            box(c,100,460,1199,925,PAPER);
            label(c,Ui.tr("TV traffic"),146,533,44,700,INK);
            label(c,Ui.tr("Last 50 samples"),846,533,28,322,DIM);
            double max=1;
            for(int i=50-d.samples;i<50;i++)max=Math.max(max,Math.max(d.downloads[i],d.uploads[i]));
            for(int i=0;i<4;i++){
                fill(darkPanel()?0x36FFFFFF:0x26000000);c.drawRect(270,592+89*i,1150,595+89*i,p);
                label(c,WidgetData.rate(max*(3-i)/3),139,602+89*i,26,123,DIM);
            }
            curve(c,d.downloads,max,MaterialStyle.nothing()?NothingUi.red(darkPanel()):0xFF117FA7);
            curve(c,d.uploads,max,MaterialStyle.nothing()?panelText(INK):0xFFC58100);
            box(c,1234,460,1811,925,PAPER);
            label(c,d.connection,1277,538,46,495,INK);
            label(c,Ui.tr("Wi-Fi signal"),1277,638,30,242,DIM);label(c,d.wifi,1542,638,35,232,INK);
            label(c,Ui.tr("Wi-Fi link"),1277,720,30,242,DIM);label(c,d.link,1542,720,35,232,INK);
            block(c,Ui.tr("Latency to api.open-meteo.com updates every 15 seconds."),1277,796,483,27,3,DIM);
            spoken.append(". ").append(d.connection).append(Ui.tr(". Signal ")).append(d.wifi);
            hint=Ui.tr("Current data rate");
        }
        private void curve(Canvas c,double[] rates,double max,int ink){
            if(d.samples==0)return;
            path.reset();
            for(int i=50-d.samples;i<50;i++){
                float x=270+880*i/49f,y=859-(float)(267*rates[i]/max);
                if(i==50-d.samples)path.moveTo(x,y);else path.lineTo(x,y);
                if(i==49){fill(ink);c.drawCircle(x,y,9,p);}
            }
            p.setColor(ink);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);c.drawPath(path,p);
        }
        private void meter(Canvas c,int x,String name,long total,long free,int face){
            box(c,x,206,x+835,658,face);
            label(c,name,x+48,292,48,734,INK);
            String used=total==0?"—":Math.round((total-free)*100.0/total)+"%";
            label(c,used,x+42,460,142,716,INK);
            if(MaterialStyle.enabled()){
                MaterialStyle.track(c,p,x+52,515,x+783,24,total>0?(total-free)/(float)total:-1,
                        MaterialStyle.nothing()?NothingUi.red(darkPanel()):MaterialStyle.design().emphasis(color),false);
            }else{
                fill(INK);c.drawRoundRect(x+46,491,x+789,539,14,14,p);
                fill(PAPER);c.drawRoundRect(x+52,497,x+783,533,10,10,p);
                if(total>0){fill(INK);c.drawRect(x+51,497,x+52+731f*(total-free)/total,533,p);}
            }
            String line=total==0?Ui.tr("No data yet"):WidgetData.gb(free)+Ui.tr(" free of ")+WidgetData.gb(total);
            label(c,line,x+48,607,32,742,INK);
            spoken.append(". ").append(name).append(' ').append(used).append(". ").append(line);
        }
        private void device(Canvas c){
            meter(c,100,Ui.tr("RAM used"),d.totalRam,d.freeRam,color);
            meter(c,976,Ui.tr("Storage used"),d.totalDisk,d.freeDisk,SUN);
            stat(c,100,712,620,Ui.tr("Uptime"),WidgetData.uptime(),PAPER);
            stat(c,753,712,491,Ui.tr("Thermal status"),d.thermal,PAPER);
            stat(c,1278,712,533,Ui.tr("CPU temperature"),d.cpu,PAPER);
            hint=android.os.Build.MODEL+"   ·   Android "+android.os.Build.VERSION.RELEASE;
        }
        private void calendar(Canvas c){
            LocalDate today=LocalDate.now();
            String heading=WidgetText.MONTH.withLocale(Ui.locale()).format(month);
            spoken.append(". ").append(heading);
            box(c,100,201,1168,925,PAPER);
            ArrowIcons.draw(c,Direction.LEFT,194,268,51,panelText(INK));
            center(c,heading,634,288,55,785,INK);
            ArrowIcons.draw(c,Direction.RIGHT,1074,268,51,panelText(INK));
            String[] days={Ui.tr("Mon"),Ui.tr("Tue"),Ui.tr("Wed"),Ui.tr("Thu"),Ui.tr("Fri"),Ui.tr("Sat"),Ui.tr("Sun")};
            for(int i=0;i<7;i++)center(c,days[i],212+i*141,371,31,121,i==6?0xFFC52943:DIM);
            int first=month.atDay(1).getDayOfWeek().getValue()-1;
            for(int day=1;day<=month.lengthOfMonth();day++){
                int pos=first+day-1, x=212+141*(pos%7), y=459+82*(pos/7);
                LocalDate date=month.atDay(day);
                boolean holiday=WidgetText.DAYS.containsKey(date);
                if(date.equals(today))box(c,x-53,y-54,x+53,y+17,SUN);
                else if(holiday){fill(darkPanel()?0xFF494949:color);c.drawRoundRect(x-51,y-53,x+51,y+15,14,14,p);}
                center(c,""+day,x,y,42,106,pos%7==6 && !holiday && !(darkPanel() && date.equals(today))?0xFFC52943:INK);
            }
            box(c,1207,201,1811,925,color);
            label(c,Ui.tr("National holidays"),1250,284,49,524,INK);
            int n=0;
            for(Map.Entry<LocalDate,String> row:WidgetText.DAYS.subMap(month.atDay(1),true,month.atEndOfMonth(),true).entrySet()){
                int y=379+n++*92;
                String date=String.format(Ui.locale(),"%02d",row.getKey().getDayOfMonth());
                box(c,1247,y-52,1328,y+17,PAPER);
                center(c,date,1288,y-4,33,72,INK);
                block(c,Labels.value(row.getValue()),1352,y-49,421,29,2,INK);
                spoken.append(". ").append(date).append(' ').append(Labels.value(row.getValue()));
            }
            if(n==0)block(c,month.getYear()==2026 || month.getYear()==2027?
                   Ui.tr("No national holidays this month."):Ui.tr("Holiday data is unavailable for this year."),1250,360,510,36,4,INK);
            label(c,Ui.tr("Joint ministerial decree  ·  2026–2027"),1250,879,26,524,INK);
            hint=Ui.tr("‹  ›  Change month      OK  Today");
        }
        private void image(Canvas c,Bitmap b,int l,int t,int r,int bot){
            if(b==null || b.isRecycled())return;
            float scale=Math.max((r-l)/(float)b.getWidth(),(bot-t)/(float)b.getHeight());
            float x=(l+r-b.getWidth()*scale)/2, y=(t+bot-b.getHeight()*scale)/2;
            c.save();
            if(kind==WidgetData.NEWS && MaterialStyle.enabled()){
                float rad=MaterialStyle.radius()+2;
                path.rewind();path.addRoundRect(l,t,r,bot,rad,rad,Path.Direction.CW);
                c.clipPath(path);
            }else c.clipRect(l,t,r,bot);
            fill(INK);
            c.drawBitmap(b,null,new RectF(x,y,x+b.getWidth()*scale,y+b.getHeight()*scale),p);c.restore();
        }
        private void news(Canvas c){
            if(d.articles.isEmpty()){
                center(c,d.newsMessage,960,558,66,1420,palette.text);
                spoken.append(". ").append(d.newsMessage);return;
            }
            WidgetText.Article a=d.articles.get(d.index);
            box(c,100,202,1811,925,PAPER);
            box(c,142,245,902,756,color);
            center(c,"ANTARA",521,530,89,691,INK);
            image(c,d.photos.get(a.image),148,251,896,750);
            label(c,a.date,145,854,30,758,DIM);
            label(c,"ANTARA     /     "+(d.index+1)+Ui.tr(" of ")+d.articles.size(),968,299,35,745,INK);
            block(c,a.title,965,348,789,49,4,INK);
            block(c,a.summary,968,643,521,28,5,DIM);
            if(a.qr!=null){
                int n=a.qr.length;
                float unit=226f/(n+8);
                fill(0xFFFFFFFF);c.drawRect(1530,640,1756,866,p);
                fill(INK);p.setAntiAlias(false);
                for(int y=0;y<n;y++)for(int x=0;x<n;x++)if(a.qr[y][x])
                    c.drawRect(1530+(x+4)*unit,640+(y+4)*unit,1530+(x+5)*unit,640+(y+5)*unit,p);
                p.setAntiAlias(true);
                center(c,Ui.tr("Read on phone"),1643,900,25,232,INK);
            }
            spoken.append(". ANTARA. ").append(a.title).append(". ").append(a.summary);
            hint=Ui.tr("‹  ›  Change story      OK  First story");
        }
        // Cache only the visible neighbourhood. Text shaping stays out of animation frames.
        private final NeoPerformance profile=NeoPrefs.performance();
        private final android.util.LruCache<Integer,LyricPair> lyricCache = new android.util.LruCache<>(profile.layoutCount());
        private final ReadingTrack readings=new ReadingTrack(false);
        private final TranslationTrack translations=new TranslationTrack(false);
        private String[] latin;
        private LyricTranslation.Result translated;
        private WidgetText.Song shownSong;
        private final SaverCue.Frame cue=new SaverCue.Frame();
        private final boolean dotsEnabled=NeoPrefs.on(NeoPrefs.INDICATORS);
        private int dotRow=-1,resumeRow=-1;
        private LyricFlow flow, previous;
        private long scrollStart;
        private String shownTitle;
        private boolean titleCentered;
        private StaticLayout trackTitle;
        private final RectF[] buttons = {new RectF(),new RectF(),new RectF()};
        private int touched=-2;
        private final LyricSeek.Hits hits=new LyricSeek.Hits();
        private WidgetText.Song pressedSong;
        private float pressedX,pressedY;
        private final int slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private boolean focusedLyrics;
        private void cancelTouch(){touched=-2;pressedSong=null;}

        @Override public boolean onTouchEvent(MotionEvent e) {
            if(kind!=WidgetData.LYRICS) return super.onTouchEvent(e);
            float s=Math.min(getWidth()/1920f,getHeight()/1080f);
            if(s<=0)return true;
            float x=(e.getX()-getWidth()/2f)/s+960, y=(e.getY()-getHeight()/2f)/s+540;
            int hit=-2;
            for(int i=0;i<3;i++)if(buttons[i].contains(x,y))hit=i-1;
            if(x<400 && y>954)hit=2;
            if(x>1180 && y>954 && lastButton()>1)hit=credits() && y>=997?4:3;
            int line=tapSeek?hits.at(x,y):-1;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                cancelTouch();
                if(line>=0 && hit==-2){
                    pressedSong=shownSong;pressedX=e.getX();pressedY=e.getY();
                    touched=line;return true;
                }
                touched=hit;
                if(selecting() && hit!=-2 && hit!=2)followSong();
                if(hit>=-1 && hit<=1){transport=hit;invalidate();}
            }else if(e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){
                cancelTouch();
            }else if(pressedSong!=null && (Math.abs(e.getX()-pressedX)>slop || Math.abs(e.getY()-pressedY)>slop)){
                cancelTouch();
            }else if(e.getActionMasked()==MotionEvent.ACTION_UP){
                if(pressedSong!=null){
                    if(touched==line && hit==-2)seek(pressedSong,line);
                }else if(touched==hit && hit==2)onBackPressed();
                else if(touched==hit && hit==4)showCredits();
                else if(touched==hit && hit==3){transport=2;performClick();}
                else if(touched==hit && hit>=-1 && hit<=1)performClick();
                cancelTouch();
            }else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)cancelTouch();
            return true;
        }

        private StaticLayout wrap(String s, int width, int size, int maxLines) {
            TextPaint paint = new TextPaint(Ui.text(MaterialStyle.heading(), size, INK));
            return StaticLayout.Builder.obtain(s, 0, s.length(), paint, width)
                    .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setIncludePad(false)
                    .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build();
        }

        private LyricPair lyricRow(int i) {
            LyricPair row = lyricCache.get(i);
            if (row == null) {
                row=LyricPair.fit(shownSong,i,latin==null?null:latin[i],
                        translated,983,45,false,534);
                lyricCache.put(i, row);
            }
            return row;
        }

        private void transportButtons(Canvas c, int cx, int cy) {
            for (int button=-1; button<=1; button++) {
                boolean selected=!selecting() && button==transport, available=enabled(button);
                int x=cx+button*158, y=cy-(selected?4:0);
                int w=button==0?79:57, h=button==0?43:37;
                RectF bounds=buttons[button+1];
                bounds.set(x-w,y-h,x+w,y+h);
                int face=selected?INK:available?PAPER:0xFFB9B9B9;
                ThemeDesign style=MaterialStyle.design();
                if(style.material){
                    face=selected?style.emphasis(color):available?style.container(color):MaterialPalette.mix(color,INK,.2f);
                    MaterialStyle.panel(c,p,x-w,y-h,x+w,y+h,button==0 && style==ThemeDesign.EXPRESSIVE?27:h,face);
                }else{
                    fill(INK);
                    c.drawRoundRect(x-w+5,y-h+6,x+w+5,y+h+6,14,14,p);
                    fill(face);c.drawRoundRect(bounds,14,14,p);
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);
                    p.setColor(selected?PAPER:INK);c.drawRoundRect(bounds,14,14,p);
                }
                fill(!available ? (selected?0xFF999999:0xFF515158) : selected?(style.material?0xFFFFFFFF:color):INK);
                float rad=style.material?5:0;
                c.save();
                c.translate(x,y);
                if(button==0 && !d.playing.paused && d.playing.visible()){
                    c.drawRoundRect(-17,-20,-6,20,rad,rad,p);
                    c.drawRoundRect(6,-20,17,20,rad,rad,p);
                } else {
                    if(button<0)c.scale(-1,1);
                    if(button!=0)c.translate(-6,0);
                    path.rewind();
                    path.moveTo(-13,-20);path.lineTo(18,0);path.lineTo(-13,20);path.close();
                    c.drawPath(path,p);
                    if(button!=0)c.drawRoundRect(18,-19,25,19,rad,rad,p);
                }
                c.restore();
            }
            if(!selecting())spoken.append(". ").append(transportName());
            if(!enabled(transport))spoken.append(Ui.tr(" unavailable"));
        }

        private void nowPlaying(Canvas c, boolean centered) {
            int cx=centered?960:396, half=centered?385:296;
            int art=centered?390:346, top=centered?216:230, left=cx-art/2;
            int rail=top+art+33, width=half*2-92, x=cx-width/2;
            if(centered){
                // Carry the sleeve colour out into the empty space, away from the controls.
                fill((color&0x00FFFFFF)|0x44000000);
                for(int side=-1;side<=1;side+=2){
                    for(int i=0;i<11;i++){
                        float bar=32+Math.abs((i*67)%165);
                        float bx=960+side*(460+i*35);
                        c.drawRoundRect(bx-8,549-bar,bx+8,549+bar,8,8,p);
                    }
                }
            }
            box(c,cx-half,centered?186:202,cx+half,centered?952:937,color);
            fill(INK);
            if(MaterialStyle.enabled()){
                c.save();path.reset();
                float rad=art*.085f*MaterialStyle.radius()/38;
                path.addRoundRect(left,top,left+art,top+art,rad,rad,Path.Direction.CW);c.clipPath(path);
            }else{
                c.drawRect(left+3,top+3,left+art+14,top+art+14,p);
                c.drawRect(left-6,top-6,left+art+6,top+art+6,p);
            }
            fill(PAPER);c.drawRect(left,top,left+art,top+art,p);
            fill(INK);c.drawCircle(cx,top+art/2f,art*.41f,p);
            fill(color);c.drawCircle(cx,top+art/2f,art*.155f,p);
            fill(INK);c.drawCircle(cx,top+art/2f,10,p);
            image(c,d.playing.artwork,left,top,left+art,top+art);
            if(MaterialStyle.enabled())c.restore();
            if(isShowing()){
                if(d.runtime.low())motion.stop();else motion.select(d.playing);
                float s=screenScale;
                motion.place((getWidth()-1920*s)/2+left*s,(getHeight()-1080*s)/2+top*s,art*s,1);
            }

            long total=d.playing.durationMs(), pos=d.playing.positionMs();
            if(total>0)pos=Math.min(pos,total);
            if(MaterialStyle.enabled()){
                MaterialStyle.track(c,p,x,rail,x+width,12,pos>=0&&total>0?pos/(float)total:-1,
                        MaterialStyle.design().emphasis(color),true);
            }else{
                fill(INK);c.drawRoundRect(x,rail-10,x+width,rail+10,10,10,p);
                if(pos>=0 && total>0){
                    float thumb=x+10+(width-20f)*pos/total;
                    fill(PAPER);c.drawRoundRect(x+6,rail-5,thumb+4,rail+5,5,5,p);
                    fill(INK);c.drawCircle(thumb,rail,15,p);
                    fill(PAPER);c.drawCircle(thumb,rail,9,p);
                }
            }
            String elapsed=LyricFlow.clock(pos), duration=LyricFlow.clock(total>0?total:-1);
            label(c,elapsed,x,rail+46,25,226,INK);
            label(c,duration,x+width-font.measureText(duration),rail+46,25,226,INK);

            String name=d.playing.mediaTitle==null?Ui.tr("No song yet"):d.playing.mediaTitle;
            if(!name.equals(shownTitle) || centered!=titleCentered){
                shownTitle=name;
                titleCentered=centered;
                for(int size=37;size>=32;size-=5){
                    TextPaint titlePaint=new TextPaint(Ui.text(MaterialStyle.heading(),size,INK));
                    trackTitle=StaticLayout.Builder.obtain(name,0,name.length(),titlePaint,width)
                            .setAlignment(centered?Layout.Alignment.ALIGN_CENTER:Layout.Alignment.ALIGN_NORMAL)
                            .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
                    if(trackTitle.getEllipsisCount(trackTitle.getLineCount()-1)==0)break;
                }
            }
            c.save();
            c.translate(x,rail+103-trackTitle.getHeight()/2f);
            trackTitle.draw(c);
            c.restore();
            String artist=d.playing.trackArtist;
            if(!TextUtils.isEmpty(artist)){
                if(centered)center(c,artist,cx,rail+177,27,width,INK);
                else label(c,artist,x,rail+177,27,width,INK);
            }
            spoken.append(". ").append(name);
            if(artist!=null)spoken.append(". ").append(artist);
            transportButtons(c,cx,centered?889:869);
        }

        private void prayers(Canvas c){
            if(d.prayers==null)d.updatePrayers();
            NeoTimes t=d.prayers;
            int minute=d.minute;
            box(c,100,232,874,891,color);
            label(c,Prefs.city()+"   •   "+TerasClock.shortName(java.time.ZonedDateTime.now()),155,325,36,655,INK);
            label(c,WidgetText.DATE.withLocale(Ui.locale()).format(t.date),155,383,32,655,INK);
            label(c,t.nextName(minute),155,547,80,660,INK);
            String nextTime=NeoTimes.clock(t.nextMinute(minute)%1440);
            if(MaterialStyle.nothing())NothingUi.clock(c,nextTime,155,697,660,114,panelText(INK),NothingUi.red(darkPanel()),font);
            else label(c,nextTime,155,697,142,660,INK);
            label(c,t.remaining(minute)+Ui.tr(" left"),155,815,44,655,INK);
            spoken.append(". ").append(t.nextName(minute)).append(Ui.tr(" in ")).append(t.remaining(minute));
            for(int i=0;i<5;i++){
                int y=232+i*137;
                box(c,946,y,1810,y+111,i==t.next(minute)?color:PAPER);
                if(MaterialStyle.nothing() && i==t.next(minute))NothingUi.marker(c,968,y+55,8,darkPanel());
                label(c,NeoTimes.NAMES[i],992,y+74,48,420,INK);
                label(c,NeoTimes.clock(t.times[i]),1575,y+74,48,209,INK);
                spoken.append(". ").append(NeoTimes.NAMES[i]).append(" ").append(NeoTimes.clock(t.times[i]));
            }
            hint=Ui.tr("Local estimate · Follow your local mosque’s timetable");
        }
        private static final int SEEK_HEIGHT=43;
        private void timeBadge(Canvas c,float top,boolean right,long ms){
            float x=right?1590:790;
            String time=LyricFlow.clock(ms);
            fill(color);
            float rad=MaterialStyle.enabled()?18:8;
            c.drawRoundRect(x,top-5,x+182,top+32,rad,rad,p);
            if(d.playing.canSeek()){
                fill(INK);
                path.rewind();path.moveTo(x+15,top+3);path.lineTo(x+31,top+13);
                path.lineTo(x+15,top+24);path.close();c.drawPath(path,p);
            }
            center(c,time,x+99,top+23,26,131,INK);
            spoken.append(". ").append(time);
        }
        private void lyrics(Canvas c) {
            hits.clear();
            if(transport>lastButton())transport=0;
            if (shownSong != d.song) {
                cancelTouch();
                if(selection!=d.song)selection=null;
                shownSong = d.song;
                readings.select(shownSong,d.playing.mediaTitle+" "+d.playing.trackArtist);
                translations.select(shownSong,d.playing.mediaTitle,d.playing.trackArtist);
                latin=null;
                flow = previous = null;
                lyricCache.evictAll();
            }
            String[] ready=readings.current();
            if(ready!=latin || translated!=translations.current()){
                translated=translations.current();
                latin=ready;
                flow = previous = null;
                lyricCache.evictAll();
            }
            boolean empty=shownSong==null || shownSong.lines.isEmpty();
            nowPlaying(c,empty);
            String control=enabled(transport) ? "OK  "+transportName() : transportName()+Ui.tr(" unavailable");
            if (empty) {
                spoken.append(". ").append(d.songMessage);
                hint = d.songMessage+Ui.tr("    ·    ‹ ›  Select     ")+control;
                return;
            }
            long pos=ink.position(d.playing.positionMs());
            boolean follow=!d.manual && pos>=0 && !shownSong.times.isEmpty();
            boolean choosing=selecting();
            if(focusedLyrics!=choosing){
                focusedLyrics=choosing;flow=previous=null;
            }
            int index=follow?shownSong.index(pos):d.index;
            cue.update(shownSong,pos,d.playing.durationMs(),d.playing.paused || !follow || !dotsEnabled);
            boolean countdown=cue.dotRow>=0;
            if(dotRow!=cue.dotRow || resumeRow!=cue.resumeRow){
                dotRow=cue.dotRow;resumeRow=cue.resumeRow;flow=previous=null;
            }
            if(!countdown && cue.current<0 && cue.previous>=0)index=cue.previous;
            int line=countdown?dotRow:Math.min(index,shownSong.lines.size()-1);
            boolean leadTimed=follow && !countdown && ink.timed(shownSong,line);
            boolean backingTimed=follow && !countdown && ink.timedBacking(shownSong,line);
            boolean karaoke=leadTimed || backingTimed;
            if(follow && !d.playing.paused){
                if(countdown || karaoke && pos<shownSong.end(line))pulse.request(
                        d.runtime.low()?NeoPerformance.SAVE.detailMs:profile.detailMs);
                else if(dotsEnabled && index>=0 && shownSong.end(index)>pos)
                    pulse.request(Math.max(16,Math.min(500,shownSong.end(index)-pos)));
            }
            long now = android.os.SystemClock.uptimeMillis();
            if (flow == null || flow.active != line) {
                previous = !choosing && !d.runtime.calm() && profile!=NeoPerformance.SAVE && flow != null && Math.abs(flow.active-line) == 1
                        && android.animation.ValueAnimator.areAnimatorsEnabled() ? flow : null;
                flow = new LyricFlow(cue.displayCount(shownSong.lines.size()),line,profile.radius,
                        i -> i==dotRow?56:lyricRow(cue.sourceIndex(i)).height+(choosing && i==line?SEEK_HEIGHT:0));
                scrollStart = now;
            }
            float t = previous == null ? 1 : LyricFlow.ease(now-scrollStart);
            if (t == 1) previous = null;
            else pulse.request(profile==NeoPerformance.MAX?0:33);

            c.save();
            c.clipRect(730,LyricFlow.TOP-7,1840,LyricFlow.BOTTOM+12);
            for (int i=flow.first; i<=flow.last; i++) {
                float y = flow.center(i), scale = flow.scale(i), alpha = flow.opacity(i);
                if (previous != null && i >= previous.first && i <= previous.last) {
                    y = LyricFlow.mix(previous.center(i),y,t);
                    scale = LyricFlow.mix(previous.scale(i),scale,t);
                    alpha = LyricFlow.mix(previous.opacity(i),alpha,t);
                }
                if(countdown && i==line){
                    box(c,752,y-49,1811,y+49,0xFF302D39);
                    ink.countdown(c,802,y,color,cue);
                    spoken.append(Ui.tr(". Next line in ")).append((cue.untilNext+999)/1000).append(Ui.tr(" sec"));
                    continue;
                }
                int sourceRow=cue.sourceIndex(i);
                LyricPair pair=lyricRow(sourceRow);
                StaticLayout row=pair.main;
                boolean picked=choosing && i==line;
                boolean timedRow=follow && ink.timed(shownSong,sourceRow);
                boolean timedVoice=follow && ink.timedBacking(shownSong,sourceRow);
                boolean past=i<line && (timedRow || timedVoice);
                int opacity=255;
                float half = (pair.height+(picked?SEEK_HEIGHT:0))*scale/2f, top = y-half, bottom = y+half;
                if (bottom <= LyricFlow.TOP || top >= LyricFlow.BOTTOM) continue;
                if (i == line) {
                    box(c,752,top-LyricFlow.PAD,1811,bottom+LyricFlow.PAD,karaoke||picked?0xFF302D39:color);
                    if(picked){
                        float radius=MaterialStyle.enabled()?MaterialStyle.radius()+8:20;
                        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(MaterialStyle.enabled()?3:6);p.setColor(color);
                        c.drawRoundRect(752,top-LyricFlow.PAD,1811,bottom+LyricFlow.PAD,radius,radius,p);
                        timeBadge(c,top,pair.right,LyricSeek.target(shownSong,sourceRow,correction,d.playing.durationMs()));
                    }else if(karaoke && !MaterialStyle.enabled()){
                        fill(color);
                        float rail=pair.right?1800:752;
                        c.drawRoundRect(rail,top-4,rail+11,bottom+4,4,4,p);
                    }
                    row.getPaint().setColor(picked?PAPER:karaoke?color:INK);
                    spoken.append(". ").append(shownSong.lines.get(sourceRow));
                } else {
                    float edge = Math.min(top-LyricFlow.TOP, LyricFlow.BOTTOM-bottom);
                    if (edge < 0) continue;
                    float visible=Math.min(1,edge/26);
                    opacity=Math.round(alpha*visible);
                    if(past){
                        long exit=SaverCue.exit(shownSong,sourceRow,dotsEnabled);
                        long elapsed=pos-exit;
                        opacity=Math.round(visible*LyricFlow.pastAlpha(alpha,elapsed));
                        if(elapsed>=0 && elapsed<LyricFlow.DURATION && !d.playing.paused)pulse.request(profile.detailMs);
                    }
                    row.getPaint().setColor(timedRow?KaraokeInk.UNSUNG:PAPER);
                    row.getPaint().setAlpha(opacity);
                }
                if(tapSeek && pos>=0 && LyricSeek.target(shownSong,sourceRow,correction,d.playing.durationMs())>=0){
                    float padding=i==line?LyricFlow.PAD:10;
                    hits.add(sourceRow,top-padding,bottom+padding);
                }
                c.save();
                c.translate(790+(pair.right?983*(1-scale):0),top+(picked?SEEK_HEIGHT:0));
                c.scale(scale,scale);
                if(timedRow && i<=line)ink.draw(c,row,shownSong,sourceRow,pos,color,opacity);
                else row.draw(c);
                pair.drawBelow(c,i==line && !karaoke && !picked?INK:PAPER,
                        i==line?218:Math.round(opacity*(past?218/255f:.79f)),
                        i<=line && timedVoice?ink:null,pos,color);
                c.restore();
            }
            c.restore();
            hint = (synced() && d.manual ? Ui.tr("Auto-follow") : Ui.tr("↑ ↓  Lyrics")) + Ui.tr("    ‹ ›  Select    ")+control;
            if(choosing)hint=d.playing.canSeek()?Ui.tr("↑ ↓  Choose line    OK  Seek    ‹ ›  Controls"):
                    Ui.tr("Seeking unavailable    ‹ ›  Controls");
            else if(tapSeek && synced() && d.playing.canSeek())hint=Ui.tr("↑ ↓  Choose line    ‹ ›  Controls    ")+control;
            String source=ink.label(shownSong);
            boolean credit=!choosing && creditButton(transport);
            boolean versionFocus=!choosing && transport>=2;
            boolean hasCredit=!shownSong.credit.isEmpty();
            if(d.versions.size()>1)source+="   "+(d.versions.indexOf(shownSong)+1)+"/"+d.versions.size();
            if(lastButton()>1)box(c,1186,961,1812,1035,versionFocus?color:0xFF312F39);
            boolean sourceSelected=versionFocus && transport==2 && !credit;
            float sourceY=hasCredit?991:1008;
            if(sourceSelected)ArrowIcons.draw(c,Direction.RIGHT,1226,sourceY-9,26,INK);
            center(c,source,1499,sourceY,hasCredit?24:27,sourceSelected?504:594,versionFocus?INK:color);
            if(hasCredit){
                if(credit)ArrowIcons.draw(c,Direction.RIGHT,1226,1012,25,versionFocus?INK:PAPER);
                center(c,shownSong.credit,1499,1021,23,credit?504:594,versionFocus?INK:PAPER);
            }
            spoken.append(". ").append(shownSong.credit);
            spoken.append(". ").append(source);
        }
        @Override protected void dispatchDraw(Canvas c){
            super.dispatchDraw(c);
            if(d.runtime.night())c.drawColor(0x2604000A);
        }
        @Override protected void onDraw(Canvas c){
            if(kind==WidgetData.LYRICS && lastArt!=d.playing.artwork){
                lastArt=d.playing.artwork;
                color=lastArt==null || !NeoPrefs.on(NeoPrefs.ART)?COLORS[kind]:MusicSaver.coverColor(lastArt,0xFFD3D5DF);
                if(MaterialStyle.enabled())color=MaterialStyle.media(NeoPrefs.on(NeoPrefs.ART)?color:0);
            }
            palette=MaterialStyle.neoLight(kind==WidgetData.LYRICS)?NeoPalette.LIGHT:NeoPalette.DARK;
            c.drawColor(palette==NeoPalette.LIGHT?palette.background:BG);c.save();
            float s=Math.min(getWidth()/1920f,getHeight()/1080f);
            screenScale=s;
            c.translate((getWidth()-1920*s)/2,(getHeight()-1080*s)/2);c.scale(s,s);
            boolean blurred=blur!=null && blur.draw(c,lastArt,d.playing.paused,
                    d.runtime.calm() || MaterialStyle.enabled() && MaterialStyle.motion()==1);
            if(blurred && blur.moving && isShown())pulse.request(AlbumField.FRAME_MS);
            if(!blurred && MaterialStyle.enabled())backdrop.draw(c,color,palette!=NeoPalette.LIGHT);
            box(c,100,73,230,157,color);
            if(headerIcon!=null)headerIcon.draw(c);
            else if(MaterialStyle.nothing())NothingUi.icon(c,4,165,115,54,INK);
            else center(c,"♫",165,132,47,106,INK);
            label(c,screenTitle,271,144,78,1098,palette.text);
            spoken.setLength(0);spoken.append(screenTitle);
            if(kind==WidgetData.LYRICS && !TextUtils.isEmpty(d.playing.appName())){
                float dot=271+font.measureText(screenTitle)+39;
                fill(MaterialStyle.nothing()?MaterialPalette.SIGNAL:color);c.drawCircle(dot,116,12,p);
                label(c,d.playing.appName(),dot+37,137,58,1450-dot, color);
                spoken.append(". ").append(d.playing.appName());
            }
            if(MaterialStyle.nothing())NothingUi.clock(c,Ui.minuteTime(),1540,141,264,65,
                    palette.text,NothingUi.red(palette!=NeoPalette.LIGHT),font);
            else center(c,Ui.minuteTime(),1670,138,58,288,palette.text);
            hint="";
            switch(kind){
                case WidgetData.NETWORK:network(c);break;
                case WidgetData.DEVICE:device(c);break;
                case WidgetData.CALENDAR:calendar(c);break;
                case WidgetData.PRAYER:prayers(c);break;
                case WidgetData.NEWS:news(c);break;
                case WidgetData.LYRICS:lyrics(c);break;
            }
            ArrowIcons.draw(c,Direction.LEFT,122,997,37,palette.text);
            boolean resumeLyrics=kind==WidgetData.LYRICS && selecting();
            if(resumeLyrics)label(c,Ui.tr("Follow song"),155,1009,32,199,palette.text);
            spoken.append(resumeLyrics?Ui.tr(". Back to follow song"):Ui.tr(". Back to close"));
            if(kind==WidgetData.LYRICS && shownSong!=null)guide(c,hint,751,1009,28,790,PAPER);
            else if(kind==WidgetData.LYRICS)guide(c,hint,1170,1009,29,1260,PAPER);
            else guide(c,hint,1390,1009,29,852,palette.text);
            c.restore();
            String description=spoken.append(". ").append(hint).toString();
            if(!TextUtils.equals(description,getContentDescription()))setContentDescription(description);
        }
    }
}
