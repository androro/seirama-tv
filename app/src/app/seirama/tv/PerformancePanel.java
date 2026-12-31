// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.Locale;

/** Read-only performance dashboard. Only the Close button takes remote focus. */
final class PerformancePanel extends FrameLayout {
    // Design coordinates match the 1054 x 614 slot in SettingsPage.
    private static final int WIDTH=1054, STEP=356, TILE=342, PAD=30;
    private final SettingsPage page;
    private final ThemeDesign theme=MaterialStyle.design();
    private final boolean neo=theme==ThemeDesign.NEO;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fg,sub,face,rule,accent,radius;
    private final TextView app,gpu,free,mode,processes,total,fps,cpu,cache,lyrics,translations,covers;
    private NeoLoad.MusicUsage usage;

    PerformancePanel(SettingsPage page){
        super(page.getContext());
        this.page=page;
        int seed=MaterialStyle.accent();
        boolean dark=neo?!MaterialStyle.neoLight():MaterialStyle.dark();
        face=theme.monitorTile(seed,dark);
        fg=page.foreground();
        sub=MaterialPalette.mix(fg,face,.18f);
        rule=MaterialPalette.mix(face,fg,neo?.32f:.15f);
        accent=neo?NeoHome.INK:MaterialPalette.primary(seed,dark);
        radius=neo?0:px((int)MaterialStyle.radius());
        setWillNotDraw(false);
        app=tile(0,Ui.tr("Seirama RAM (PSS)"));
        gpu=tile(1,Ui.tr("Graphics (included)"));
        free=tile(2,Ui.tr("Available TV RAM"));

        text(Ui.tr("Performance mode"),28,sub,Ui.medium,Gravity.LEFT,PAD,170,420,50);
        mode=text("",26,NeoHome.INK,Ui.bold,Gravity.CENTER,0,173,WIDTH-2*PAD,44);
        GradientDrawable badge=MaterialStyle.rounded(theme.monitorBadge(seed,NeoSettings.performanceTint()),
                neo?0:px(theme==ThemeDesign.NOTHING?12:22));
        if(neo)badge.setStroke(px(3),NeoHome.INK);
        mode.setBackground(badge);
        mode.setPadding(px(22),0,px(22),0);
        LayoutParams badgeSize=(LayoutParams)mode.getLayoutParams();
        badgeSize.width=LayoutParams.WRAP_CONTENT;
        badgeSize.gravity=Gravity.RIGHT|Gravity.TOP;
        badgeSize.rightMargin=px(PAD);
        mode.setMaxWidth(px(560));
        setMode(false);

        processes=stat(0,Ui.tr("Seirama processes"));
        total=stat(1,Ui.tr("Total TV RAM"));
        fps=stat(2,Ui.tr("Last Home animation"));
        cpu=stat(3,Ui.tr("Home CPU"));
        text(Ui.tr("Music cache"),28,fg,Ui.semibold,Gravity.LEFT,PAD,450,360,42);
        cache=text("—",27,fg,Ui.semibold,Gravity.RIGHT,410,450,WIDTH-PAD-410,42);
        lyrics=part(0,Ui.tr("Lyrics"));
        translations=part(1,Ui.tr("Translation"));
        covers=part(2,Ui.tr("Animated covers"));
    }
    private int px(int n){return page.pixels(n);}
    private TextView text(String value,int size,int color,Typeface font,int gravity,int x,int y,int w,int h){
        TextView v=new TextView(getContext());
        v.setTypeface(font);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
        v.setIncludeFontPadding(false);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL|gravity);
        v.setText(value);
        LayoutParams p=new LayoutParams(px(x+w)-px(x),px(y+h)-px(y),Gravity.LEFT|Gravity.TOP);
        p.leftMargin=px(x);p.topMargin=px(y);
        addView(v,p);
        return v;
    }
    private TextView tile(int i,String title){
        int x=i*STEP+12,w=TILE-24;
        text(title,26,sub,Ui.medium,Gravity.CENTER,x,18,w,42);
        return text("—",46,fg,MaterialStyle.heading(),Gravity.CENTER,x,60,w,64);
    }
    private TextView stat(int i,String label){
        int y=226+46*i;
        text(label,27,sub,Ui.medium,Gravity.LEFT,PAD,y,472,46);
        return text("—",27,fg,Ui.semibold,Gravity.RIGHT,516,y,WIDTH-516-PAD,46);
    }
    private TextView part(int i,String label){
        int x=i*STEP;
        text(label,24,sub,Ui.medium,Gravity.CENTER,x,522,TILE,36);
        return text("—",27,fg,Ui.semibold,Gravity.CENTER,x,557,TILE,41);
    }
    private void box(Canvas c,int x,int y,int w,int h){
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(face);
        c.drawRoundRect(px(x),px(y),px(x+w),px(y+h),radius,radius,paint);
        if(neo){
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(px(3));paint.setColor(fg);
            c.drawRect(px(x+2),px(y+2),px(x+w-2),px(y+h-2),paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        for(int i=0;i<3;i++)box(c,i*STEP,0,TILE,142);
        box(c,0,158,WIDTH,264);
        box(c,0,438,WIDTH,176);
        paint.setColor(rule);
        paint.setStrokeWidth(Math.max(1,px(neo?2:1)));
        for(int i=0;i<4;i++){
            int y=px(226+46*i);
            c.drawLine(px(PAD),y,px(WIDTH-PAD),y,paint);
        }
        for(int i=1;i<3;i++){
            int x=px(i*STEP-7);
            c.drawLine(x,px(530),x,px(590),paint);
        }
        int left=px(PAD),right=px(WIDTH-PAD),r=neo?0:px(6);
        paint.setColor(MaterialPalette.mix(face,fg,.20f));
        c.drawRoundRect(left,px(501),right,px(511),r,r,paint);
        if(usage!=null && usage.total>0){
            paint.setColor(accent);
            c.drawRoundRect(left,px(501),left+usage.filled(right-left),px(511),r,r,paint);
        }
    }
    private void setMode(boolean low){
        String label=Labels.value(NeoPrefs.performance().label);
        if(low)label+="  ·  "+Ui.tr("Temporary power saver");
        if(!label.contentEquals(mode.getText()))mode.setText(label);
    }
    private static String mb(long kb){return String.format(Locale.US,"%.1f MB",kb/1024d);}
    private static String cacheMB(long bytes){return String.format(Locale.US,"%.2f MB",bytes/(double)NeoLoad.MB);}
    void update(NeoLoad.Usage mem,boolean local,long availableKb,long totalKb,String animation,String use,boolean low){
        app.setText(mem.pss==0?"—":mb(mem.pss));
        gpu.setText(mem.pss==0 || !mem.graphicKnown?"—":mb(mem.graphics));
        free.setText(availableKb<0?"—":mb(availableKb));
        setMode(low);
        processes.setText(mem.processes==0?"—":local?Ui.tr("Home process only"):Integer.toString(mem.processes));
        total.setText(totalKb<=0?"—":mb(totalKb));
        fps.setText(animation);
        cpu.setText(use);
    }
    void updateCache(NeoLoad.MusicUsage data){
        usage=data;
        cache.setText(data==null?Ui.tr("Cache size unavailable"):
                String.format(Locale.US,"%.2f / %d MB",data.total/(double)NeoLoad.MB,NeoLoad.MusicUsage.LIMIT_MB));
        lyrics.setText(data==null?"—":cacheMB(data.lyrics));
        translations.setText(data==null?"—":cacheMB(data.translations));
        covers.setText(data==null?"—":cacheMB(data.covers));
        invalidate();
    }
}
