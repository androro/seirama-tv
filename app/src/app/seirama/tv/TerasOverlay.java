package app.seirama.tv;

import android.graphics.Canvas;
import android.graphics.Paint;

/** The same theme-specific LIVE marker is used on the card, single stream and grid. */
final class TerasOverlay {
    final TerasClock clock=new TerasClock();
    final boolean enabled=NeoPrefs.on(TerasClock.KEY);
    boolean fresh;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.text.TextPaint heading=new android.text.TextPaint(Ui.text(Ui.bold,39,0xFFFFFFFF));
    private final Paint date=Ui.text(Ui.medium,26,0xFFFFFFFF);
    private final Paint time=Ui.numbers(Ui.semibold,37,0xFFFFFFFF);
    private final Paint label=Ui.text(MaterialStyle.heading(),26,0xFFFF514D);

    private final ThemeDesign style=MaterialStyle.design();
    private final boolean pulse=style==ThemeDesign.EXPRESSIVE && MaterialStyle.motion()!=1
            && NeoPrefs.performance()!=NeoPerformance.SAVE && android.animation.ValueAnimator.areAnimatorsEnabled();
    private final Paint mono=Ui.text(android.graphics.Typeface.MONOSPACE,26,MaterialPalette.MONO);
    private void badge(Canvas c,float x,float y){
        paint.setStyle(Paint.Style.FILL);
        int fg=0xFFFFFFFF,dot=fg;
        if(style==ThemeDesign.NEO){
            paint.setColor(NeoHome.INK);
            c.drawRect(x+5,y+5,x+139,y+52,paint);
            paint.setColor(0xFFB91626);
            c.drawRect(x,y,x+133,y+46,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(5);paint.setColor(NeoHome.INK);
            c.drawRect(x,y,x+133,y+46,paint);paint.setStyle(Paint.Style.FILL);
        }else if(style==ThemeDesign.NOTHING){
            paint.setColor(0xFF210B0C);
            c.drawRoundRect(x,y,x+133,y+46,23,23,paint);
            fg=dot=MaterialPalette.SIGNAL;
        }else{
            int accent=MaterialStyle.accent();
            paint.setColor(MaterialPalette.mix(0xFF111115,accent,style==ThemeDesign.YOU?.14f:.22f));
            float r=style==ThemeDesign.YOU?14:23;
            c.drawRoundRect(x,y,x+133,y+46,r,r,paint);
            fg=accent;dot=0xFFFF5A5A;
        }
        if(pulse){
            float phase=(float)Math.cos(android.os.SystemClock.uptimeMillis()*.0038);
            paint.setColor(Ui.alpha(dot,.25f-.16f*phase));c.drawCircle(x+23,y+23,14+3*phase,paint);
        }
        paint.setColor(dot);c.drawCircle(x+23,y+23,8,paint);
        Paint type=style==ThemeDesign.NOTHING?mono:label;
        type.setColor(fg);c.drawText("LIVE",x+43,y+32,type);
    }
    boolean animated(){return pulse && enabled && fresh;}
    private void clock(Canvas c,float x,float y,float width,int color){
        time.setColor(color);
        if(style==ThemeDesign.NOTHING && NeoPrefs.on(NothingUi.MATRIX)){
            // Six digits, two red separators and a separate zone label.
            float zoneWidth=Math.min(width*.43f,mono.measureText(clock.label)+8);
            float size=(width-zoneWidth)/40f;
            float left=x;
            paint.setColor(color);
            for(int i=0;i<8;i++){
                int digit=clock.time.charAt(i)-'0';
                if(digit<0 || digit>9){
                    paint.setColor(MaterialPalette.SIGNAL);
                    c.drawCircle(left+size,y-size*2.3f,size*.54f,paint);
                    c.drawCircle(left+size,y-size*4.6f,size*.54f,paint);
                    paint.setColor(color);left+=size*2;continue;
                }
                int[] rows=NothingFace.GLYPH[digit];
                for(int row=0;row<7;row++)for(int col=0;col<5;col++)
                    if((rows[row]&(16>>col))!=0)c.drawCircle(left+(col+.5f)*size,y-(6.5f-row)*size,size*.40f,paint);
                left+=6*size;
            }
            mono.setColor(color);Frames.line(c,clock.label,left+6,y,zoneWidth-6,mono);
        }else Frames.line(c,clock.time,x,y,width,time);
    }
    void card(Canvas c,CameraBook.Entry entry,int foreground,int secondary){
        heading.setColor(foreground);date.setColor(secondary);
        Symbols.draw(Prefs.context(),c,CameraBook.ICONS[entry.icon],1470,384,28,foreground);
        Frames.line(c,android.text.TextUtils.ellipsize(entry.name,heading,145,android.text.TextUtils.TruncateAt.END).toString(),
                1495,400,145,heading);
        if(fresh){
            badge(c,1647,362);
            Frames.line(c,clock.date,1455,458,325,date);
            clock(c,1455,522,319,foreground);
        }else Frames.line(c,Ui.tr("Waiting for video…"),1455,482,325,date);
    }
    void full(Canvas c){
        // Keep the upper-left corner free for the owner's clock overlay.
        paint.setColor(0xE2101012);
        date.setColor(0xFFE4E4E4);
        time.setColor(0xFFFFFFFF);
        if(!fresh){
            c.drawRoundRect(1544,46,1856,118,24,24,paint);
            Frames.line(c,Ui.tr("Waiting for video…"),1572,92,256,date);
            return;
        }
        float radius=style==ThemeDesign.NEO?3:style==ThemeDesign.EXPRESSIVE?38:22;
        c.drawRoundRect(1060,46,1856,122,radius,radius,paint);
        badge(c,1078,61);
        Frames.line(c,clock.date,1233,93,321,date);
        paint.setColor(0x69FFFFFF);
        c.drawRect(1567,66,1569,102,paint);
        clock(c,1590,99,244,0xFFFFFFFF);
    }
    void tile(Canvas c,float x,float y){
        if(!enabled || !fresh)return;
        badge(c,x,y);
    }
}
