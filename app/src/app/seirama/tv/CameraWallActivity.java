package app.seirama.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.FrameLayout;

/** Private viewer. Only a visible page owns decoders. Patrol never starts from the home screen by itself. */
public final class CameraWallActivity extends Activity {
    static final int SINGLE=0,GRID=1,PATROL=2;
    static void open(Activity a,String id,int mode){
        a.startActivity(new Intent(a,CameraWallActivity.class).putExtra("selected",id).putExtra("mode",mode));
    }
    private final Handler ui=new Handler(Looper.getMainLooper());
    private CameraBook book;
    private int selected,mode;
    private boolean backToGrid,active,menu,armed;
    private Wall wall;
    private final Runnable advance=()->{
        if(active && mode==PATROL && !menu){selected=book.step(selected,1);display();}
    };
    private final Runnable held=()->{
        if(!active || !armed || menu)return;
        armed=false;showModes();
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Ui.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        book=TerasCamera.book(this);
        if(book.size()==0){finish();return;}
        selected=book.index(getIntent().getStringExtra("selected"));
        if(selected<0)selected=book.start();
        mode=getIntent().getIntExtra("mode",SINGLE);
        if(mode<0 || mode>PATROL || book.size()<2)mode=SINGLE;
        wall=new Wall();setContentView(wall);
    }
    @Override protected void onResume(){
        super.onResume();
        if(wall==null)return;
        active=true;display();
    }
    @Override protected void onPause(){
        active=armed=false;
        ui.removeCallbacks(held);ui.removeCallbacks(advance);
        if(wall!=null)wall.release();
        super.onPause();
    }
    private void schedule(){
        ui.removeCallbacks(advance);
        if(active && !menu && mode==PATROL)ui.postDelayed(advance,CameraBook.INTERVAL[book.period]*1000L);
    }
    private void display(){
        if(!active)return;
        wall.release();
        int first=mode==GRID?selected/4*4:selected;
        int end=mode==GRID?Math.min(first+4,book.size()):first+1;
        for(int i=first;i<end;i++){
            TerasView feed=new TerasView(this,book,i,mode==GRID?TerasView.GRID:TerasView.SINGLE,
                    this::feedChanged,wall::invalidate);
            wall.addView(feed);
            feed.select(true);
        }
        wall.requestLayout();wall.invalidate();schedule();
    }
    private void feedChanged(){
        wall.invalidate();
        // Give a connected camera its full dwell time. Offline cameras still have a deadline.
        if(mode==PATROL && wall.getChildCount()==1 && ((TerasView)wall.getChildAt(0)).live)schedule();
    }
    private void change(int dx,int dy){
        int old=selected;
        selected=mode==GRID?book.gridStep(old,dx,dy):book.step(old,dx+dy);
        if(selected==old)return;
        if(mode==GRID && selected/4==old/4)wall.invalidate();else display();
    }
    private void choose(){
        if(mode==GRID){backToGrid=true;mode=SINGLE;display();return;}
        TerasView feed=(TerasView)wall.getChildAt(0);
        if(feed!=null && feed.failed()){feed.activate();schedule();return;}
        if(mode==PATROL){mode=SINGLE;schedule();wall.invalidate();return;}
        if(backToGrid){mode=GRID;backToGrid=false;display();return;}
        finish();
    }
    private void showModes(){
        menu=true;schedule();
        String[] labels=book.size()>1?new String[]{Ui.tr("Single camera"),"Grid 2 × 2",Ui.tr("Patrol · ")+CameraBook.INTERVAL[book.period]+Ui.tr(" sec")}:
                new String[]{Ui.tr("Single camera")};
        SettingsPage dialog=SettingsPage.builder(this).setTitle(Ui.tr("CCTV view"))
                .setSingleChoiceItems(labels,mode,(d,i)->{mode=i;backToGrid=false;d.dismiss();display();})
                .setNegativeButton(Ui.tr("Cancel"),null);
        dialog.setOnDismissListener(d->{menu=false;schedule();});
        dialog.show();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(!active || menu)return super.dispatchKeyEvent(e);
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        int k=e.getKeyCode();
        if(k==KeyEvent.KEYCODE_DPAD_CENTER || k==KeyEvent.KEYCODE_ENTER || k==KeyEvent.KEYCODE_NUMPAD_ENTER){
            if(down && e.getRepeatCount()==0){armed=true;ui.postDelayed(held,550);}
            else if(!down){ui.removeCallbacks(held);boolean run=armed && !e.isCanceled();armed=false;if(run)choose();}
            return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_LEFT || k==KeyEvent.KEYCODE_DPAD_RIGHT || k==KeyEvent.KEYCODE_DPAD_UP || k==KeyEvent.KEYCODE_DPAD_DOWN){
            armed=false;ui.removeCallbacks(held);
            if(down && e.getRepeatCount()==0)change(k==KeyEvent.KEYCODE_DPAD_LEFT?-1:k==KeyEvent.KEYCODE_DPAD_RIGHT?1:0,
                    k==KeyEvent.KEYCODE_DPAD_UP?-1:k==KeyEvent.KEYCODE_DPAD_DOWN?1:0);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){
        if(backToGrid && mode==SINGLE){backToGrid=false;mode=GRID;display();}
        else finish();
    }

    private final class Wall extends FrameLayout {
        final FramePulse animation=new FramePulse(this);
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint name=Ui.text(MaterialStyle.heading(),32,0xFFFFFFFF);
        final Paint small=Ui.text(Ui.medium,25,0xFFE9E9E9);
        final Paint notice=Ui.text(Ui.semibold,35,0xFFFFFFFF);
        final int accent=MaterialStyle.nothing()?MaterialPalette.SIGNAL:MaterialStyle.enabled()?MaterialStyle.accent():NeoHome.SUN;
        Wall(){super(CameraWallActivity.this);setBackgroundColor(0xFF09090B);}
        void release(){
            animation.cancel();
            for(int i=0;i<getChildCount();i++)((TerasView)getChildAt(i)).select(false);
            removeAllViews();
        }
        @Override protected void onMeasure(int ws,int hs){
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            for(int i=0;i<getChildCount();i++){
                int cw=mode==GRID?Math.round(w*870f/1920):w;
                int ch=mode==GRID?Math.round(h*489f/1080):h;
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(ch,MeasureSpec.EXACTLY));
            }
        }
        @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);
                int x=mode==GRID?Math.round((77+896*(i%2))*getWidth()/1920f):0;
                int y=mode==GRID?Math.round((22+508*(i/2))*getHeight()/1080f):0;
                v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());
            }
        }
        private void block(Canvas c,float x,float y,float r,float b,int color){
            paint.setStyle(Paint.Style.FILL);paint.setColor(color);
            float radius=MaterialStyle.enabled()?MaterialStyle.radius()*.7f:4;
            c.drawRoundRect(x,y,r,b,radius,radius,paint);
        }
        @Override protected void dispatchDraw(Canvas c){
            super.dispatchDraw(c);
            if(!active || getChildCount()==0)return;
            c.save();c.scale(getWidth()/1920f,getHeight()/1080f);
            boolean grid=mode==GRID,pulse=false;
            String stamp="";
            for(int i=0;i<getChildCount();i++){
                TerasView v=(TerasView)getChildAt(i);
                CameraBook.Entry e=v.entry();
                int w=grid?870:1920,h=grid?489:1080;
                c.save();
                if(grid)c.translate(77+896*(i%2),22+508*(i/2));
                if(!v.live || !v.overlay.fresh){
                    block(c,0,0,w,h,0xEB19191B);
                    String txt=v.failed()?v.status:v.live?Ui.tr("Waiting for video…"):v.status;
                    Frames.line(c,txt,(w-Math.min(w-80,notice.measureText(txt)))/2,h/2,w-80,notice);
                }
                if(grid){
                    if(v.index==selected){
                        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(7);paint.setColor(accent);
                        c.drawRect(-4,-4,w+4,h+4,paint);
                    }
                    boolean timed=v.live && v.overlay.fresh && v.overlay.enabled;
                    block(c,13,h-67,timed?w-163:442,h-12,0xE1101012);
                    Symbols.draw(getContext(),c,CameraBook.ICONS[e.icon],44,h-40,30,0xFFFFFFFF);
                    Frames.line(c,e.name,78,h-28,timed?289:348,name);
                    if(v.live && v.overlay.animated())pulse=true;
                    if(timed){
                        v.overlay.tile(c,w-150,h-62);
                        String zoneTime=v.overlay.clock.time;
                        Frames.line(c,zoneTime,690-Math.min(310,small.measureText(zoneTime)),h-30,310,small);
                        if(v.index==selected)stamp=e.name+"   ·   "+v.overlay.clock.date;
                    }
                }else{
                    if(v.live && v.overlay.enabled && v.overlay.fresh){v.overlay.full(c);pulse=v.overlay.animated();}
                    String caption=(mode==PATROL?Ui.tr("Patrol  ·  "):"")+e.name+
                            (book.size()>1?"   "+(selected+1)+" / "+book.size():"");
                    float width=Math.min(810,name.measureText(caption));
                    block(c,60,947,152+width,1021,0xDF101012);
                    Symbols.draw(getContext(),c,CameraBook.ICONS[e.icon],99,984,33,0xFFFFFFFF);
                    Frames.line(c,caption,132,996,810,name);
                    if(mode==PATROL || v.failed()){
                        block(c,1475,949,1856,1019,0xDF101012);
                        ArrowIcons.line(c,v.failed()?Ui.tr("OK  Retry"):Ui.tr("OK  Stop patrol"),1500,994,330,small);
                    }
                }
                c.restore();
            }
            if(grid){
                String pages=book.pages()>1?Ui.tr("Page ")+(selected/4+1)+" / "+book.pages()+"     ":"";
                ArrowIcons.line(c,pages+Ui.tr("← →  Camera     OK  Enlarge     Hold OK  View"),76,1061,1090,small);
                Frames.line(c,stamp,1843-Math.min(635,small.measureText(stamp)),1061,635,small);
            }
            if(pulse)animation.request(120);
            c.restore();
        }
    }
}
