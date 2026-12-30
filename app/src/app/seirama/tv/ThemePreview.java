package app.seirama.tv;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Collections;

/** Preview uses the real home renderer and sample content, without starting media or camera. */
final class ThemePreview extends View {
    static String hint(){return Ui.tr("OK or Back to close");}
    private final NeoHome home;
    private final GalleryWall gallery;
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(gallery!=null)gallery.start();}
    @Override protected void onDetachedFromWindow(){if(gallery!=null)gallery.stop();super.onDetachedFromWindow();}
    private final Paint paint=Ui.text(Ui.semibold,36,NeoHome.INK);
    private final RectF[] tabs={new RectF(),new RectF(),new RectF(),new RectF()};
    private final RectF tile=new RectF();
    private final String[] names={Ui.tr("Music"),"Video",Ui.tr("Movies"),"TV",Ui.tr("Photos"),Ui.tr("Game")};
    static void show(Context context){
        Dialog dialog=new Dialog(context,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        ThemePreview preview=new ThemePreview(context);
        dialog.setContentView(preview);
        preview.setFocusable(true);
        preview.setOnClickListener(v->dialog.dismiss());
        dialog.show();
        preview.requestFocus();
    }
    ThemePreview(Context c){
        super(c);
        home=new NeoHome(c);
        gallery=home.gallery==null?null:new GalleryWall(c,this::invalidate,true);
        home.select("spotify");
        home.tint=MaterialStyle.accent();
        home.layout(tabs,Collections.emptyList(),1);
        setContentDescription(Ui.tr("Theme preview. Press OK or Back to close."));
    }
    @Override protected void onDraw(Canvas c){
        float k=Math.min(getWidth()/1920f,getHeight()/1080f);
        c.save();c.translate((getWidth()-1920*k)/2,(getHeight()-1080*k)/2);c.scale(k,k);
        boolean mat=MaterialStyle.enabled(),dark=MaterialStyle.dark();
        home.dark=dark;
        if(gallery!=null){
            gallery.draw(c,1,false);
            home.gallery.header(c,1,Ui.time(System.currentTimeMillis()),Ui.date(System.currentTimeMillis()),null,1);
        }else{
        home.background(c,1,0,dark?0xFF1A191E:0xFFF5EEDB);
        home.left(c,1,Ui.time(System.currentTimeMillis()),Ui.date(System.currentTimeMillis()),Ui.tr("Music"),dark?NeoHome.PAPER:NeoHome.INK,null);
        }
        for(int i=0;i<3;i++)home.button(c,1,tabs[i],i,null,i==0,false);
        c.save();
        if(gallery!=null){c.translate(GalleryMode.DX,GalleryMode.DY);c.scale(GalleryMode.SCALE,GalleryMode.SCALE);}
        home.media(c,1,Ui.tr("Theme preview"),MaterialPalette.OPTIONS[0][MaterialStyle.choice(0)],
                hint(),null,.45f,false,false,true,0,1);
        c.restore();
        if(gallery!=null)paint.setTextSize(26);
        paint.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<6;i++){
            float x=128+i*282,rad=mat?MaterialStyle.radius():14;
            if(gallery!=null){x=258+i*242;tile.set(x,831,x+194,940);}
            else tile.set(x,817,x+247,957);
            if(i==0 && mat)MaterialStyle.focus(c,paint,tile,rad,1,1,home.primary(),false);
            paint.setColor(i==0?(mat?home.tint:NeoHome.SUN):MaterialPalette.PALETTE[i]);
            if(MaterialStyle.nothing())paint.setColor(i==0?0xFFFFFFFF:0xFFCCCCCC);
            c.drawRoundRect(tile,rad,rad,paint);
            paint.setColor(NeoHome.INK);c.drawText(names[i],tile.centerX(),900,paint);
        }
        c.restore();
    }
}
