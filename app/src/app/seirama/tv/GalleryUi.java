package app.seirama.tv;

import android.content.Context;
import android.graphics.*;
import java.util.List;
import static app.seirama.tv.GalleryMode.*;

/** Foreground shared by Home and the settings preview. */
final class GalleryUi {
    private final Context ctx;
    private final float type=GalleryOptions.type();
    private final Paint time=Ui.numbers(Ui.light,66*type,Color.WHITE);
    private final Paint tiny=Ui.text(Ui.regular,23*type,Color.WHITE);
    private final Paint label=Ui.text(Ui.medium,22*type,Color.WHITE);
    private final Paint face=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int opacity=OPACITY[GalleryOptions.index(GalleryOptions.key(GLASS),OPACITY.length)];
    private final boolean anime=MaterialStyle.anime();
    private final Path star=new Path();
    GalleryUi(Context ctx){
        this.ctx=ctx;
        if(anime){
            star.moveTo(0,-12);star.quadTo(2,-2,10,0);star.quadTo(2,2,0,12);
            star.quadTo(-2,2,-10,0);star.quadTo(-2,-2,0,-12);star.close();
            time.setTypeface(Ui.displayMedium);
        }
        for(Paint p:new Paint[]{time,tiny,label})p.setShadowLayer(6,0,2,0xAD000000);
    }
    private void sparkle(Canvas c,float x,float y,float size,int color){
        c.save();c.translate(x,y);c.scale(size,size);
        face.setColor(color);c.drawPath(star,face);c.restore();
    }
    void header(Canvas c,float k,String clock,String date,HomeData.Weather wx,float visibility){
        c.save();c.scale(k,k);
        Frames.line(c,clock,98,125,440,time);
        if(anime){
            int tint=MaterialStyle.accent();
            float end=98+Math.min(440,time.measureText(clock));
            sparkle(c,end+25,88,1.05f,tint);
            sparkle(c,end+42,108,.52f,0xEFFFFFFF);
            face.setColor(tint);
            c.drawRoundRect(100,193,163,196,2,2,face);
            face.setColor(0x60FFFFFF);c.drawRoundRect(171,193,265,196,2,2,face);
        }
        float x=100;
        if(visibility>0){
            tiny.setAlpha(Math.round(235*visibility));
            float size=Math.min(430,tiny.measureText(date));
            Frames.line(c,date,x,170,size,tiny);
            x+=(size+25)*visibility;
        }
        if(wx!=null){
            String icon=Symbols.weather(wx.code,wx.isDay);
            float w=Symbols.width(ctx,icon,26);
            Symbols.draw(ctx,c,icon,x+w/2,161,26,Color.WHITE);
            tiny.setAlpha(250);Frames.line(c,HomeData.degrees(wx.temp),x+w+10,170,145,tiny);
        }
        c.restore();
    }
    void layout(RectF[] rects,List<HomeApps.Item> buttons,float k){
        rects[rects.length-1].set(x(980)*k,y(330)*k,x(1810)*k,y(608)*k);
        float right=RIGHT;
        for(int i=buttons.size()+2;i>=0;i--){
            float width=i<3?(i==1?180:155):buttons.get(i-3).kind==HomeApps.SETTINGS && buttons.size()<=4?155:64;
            rects[i].set((right-width)*k,78*k,right*k,142*k);
            right-=width+13;
        }
    }
    void nav(Canvas c,float k,RectF r,int i,HomeApps.Item item,boolean selected,boolean focus){
        String name=item==null?NeoHome.tab(i):item.label;
        String icon=item==null?(i==0?"home":i==1?"sparkles":"apps"):item.symbol;
        c.save();c.scale(k,k);
        float cx=r.centerX()/k,cy=r.centerY()/k,l=r.left/k,b=r.bottom/k;
        boolean wide=r.width()>100*k;
        if(anime){
            int tint=MaterialStyle.accent();
            float t=r.top/k,right=r.right/k;
            face.setColor(focus?tint:selected?0xBE221F39:0x790F1022);
            c.drawRoundRect(l,t,right,b,25,25,face);
            face.setStyle(Paint.Style.STROKE);face.setStrokeWidth(selected?2.5f:1.5f);
            face.setColor(focus?0xCCFFFFFF:selected?tint:0x55FFFFFF);
            c.drawRoundRect(l,t,right,b,25,25,face);
            face.setStyle(Paint.Style.FILL);
            if(selected || focus)sparkle(c,cx,b+10,.64f,tint);
        }else if(focus){
            face.setColor(0xF5FFFFFF);c.drawRoundRect(l,r.top/k,r.right/k,b,32,32,face);
        }else if(selected){
            face.setColor(GalleryWall.accent);c.drawRoundRect(cx-18,b-3,cx+18,b+1,2,2,face);
        }
        float tw=wide?Math.min(r.width()/k-55,label.measureText(name)):0;
        int fg=focus?0xFF15181A:Color.WHITE;
        Symbols.draw(ctx,c,icon,wide?cx-tw/2-6:cx,cy,23,fg);
        if(wide){
            label.setColor(fg);
            if(focus)label.clearShadowLayer();
            Frames.line(c,name,cx-tw/2+16,cy+8,tw,label);
            if(focus)label.setShadowLayer(6,0,2,0xAD000000);
        }
        if(focus && (!wide || item!=null && item.kind==HomeApps.SETTINGS && NeoPrefs.on(NeoPrefs.QUICK))){
            String hint=wide?Ui.tr("Hold OK · Quick settings"):name;
            tiny.setColor(Color.WHITE);
            float tw2=Math.min(320,tiny.measureText(hint));
            ArrowIcons.line(c,hint,Math.min(1810-tw2,cx-tw2/2),187,tw2,tiny);
        }
        c.restore();
    }
    void card(Canvas c,float l,float t,float r,float b,boolean focus,int tint){
        face.setStyle(focus?Paint.Style.STROKE:Paint.Style.FILL);
        face.setStrokeWidth(5);
        face.setColor(focus?(anime?MaterialStyle.accent():Color.WHITE):MaterialPalette.mix(0xFFFAFAFA,tint,anime?.19f:.08f));
        if(!focus)face.setAlpha(opacity);
        c.drawRoundRect(l,t,r,b,focus?38:28,focus?38:28,face);
        if(anime && !focus){
            face.setStyle(Paint.Style.STROKE);face.setStrokeWidth(2.5f);
            face.setColor(0xA0FFFFFF);c.drawRoundRect(l,t,r,b,28,28,face);
        }
        face.setStyle(Paint.Style.FILL);
    }
    void caption(Canvas c,float k,RectF r,String text){
        c.save();c.scale(k,k);
        label.setColor(Color.WHITE);
        float width=Math.min(240,label.measureText(text));
        if(anime){
            float cx=r.centerX()/k,y=r.bottom/k+42;
            face.setColor(0xA6151427);c.drawRoundRect(cx-width/2-39,y-21,cx+width/2+39,y+21,21,21,face);
            sparkle(c,cx-width/2-20,y,.58f,MaterialStyle.accent());
            sparkle(c,cx+width/2+20,y,.58f,MaterialStyle.accent());
        }
        Frames.line(c,text,r.centerX()/k-width/2,r.bottom/k+50,width,label);
        c.restore();
    }
    private final Paint section=Ui.text(Ui.semibold,30,Color.WHITE);
    private final Paint counter=Ui.numbers(Ui.medium,21,Color.WHITE);
    void category(Canvas c,String title,int column,int total,float y,boolean active,int tint){
        float base=y-35;
        section.setColor(active?Color.WHITE:0xDBFFFFFF);
        face.setColor(active?tint:0x7FFFFFFF);
        c.drawCircle(114,base-10,active?6:4,face);
        float width=Math.min(560,section.measureText(title));
        Frames.line(c,title,135,base,width,section);
        float x=135+width+21;
        face.setColor(0x65FFFFFF);c.drawRoundRect(x,base-21,x+2,base+1,1,1,face);
        counter.setColor(active?tint:0xBBFFFFFF);
        c.drawText((column+1)+" / "+total,x+19,base-2,counter);
    }
}
