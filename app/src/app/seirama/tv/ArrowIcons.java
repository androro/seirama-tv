package app.seirama.tv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.util.LruCache;

/** Main-thread drawing for remote hints. No substitution in media titles or user content. */
final class ArrowIcons {
    private ArrowIcons(){}
    // Each size keeps its own native vector cache, even when one screen uses several sizes.
    private static final LruCache<Integer,Drawable> icons=new LruCache<>(16);

    static void draw(Canvas c,Direction dir,float cx,float cy,float size,int color){
        int side=Math.round(size);
        if(side<=0)return;
        boolean ok=dir==Direction.OK;
        int key=ok?-side:side;
        Drawable icon=icons.get(key);
        if(icon==null){
            icon=Prefs.context().getDrawable(ok?R.drawable.dpad_ok:R.drawable.dpad_direction).mutate();
            icon.setBounds(0,0,side,side);
            icons.put(key,icon);
        }
        icon.setTint(color);
        c.save();
        c.translate(cx,cy);
        c.rotate(dir.degrees);
        c.translate(-side*.5f,-side*.5f);
        icon.draw(c);
        c.restore();
    }

    static void line(Canvas c,String s,float x,float baseline,float room,Paint p){
        line(c,s,x,baseline,room,p,false);
    }
    static void line(Canvas c,String s,float x,float baseline,float room,Paint p,boolean center){
        if(s==null || s.isEmpty() || room<=0)return;
        float width=0;
        int count=0,start=0;
        for(int i=0;i<s.length();i++){
            if(Direction.at(s,i)==null)continue;
            width+=p.measureText(s,start,i);
            start=i+Direction.length(s.charAt(i));i=start-1;count++;
        }
        width+=p.measureText(s,start,s.length());
        float slot=Direction.slot(p.getTextSize(),room,count);
        float available=Math.max(0,room-slot*count);
        float fit=width>available?available/width:1;
        if(center)x-=(slot*count+width*fit)*.5f;
        Paint.Align align=p.getTextAlign();
        if(align!=Paint.Align.LEFT)p.setTextAlign(Paint.Align.LEFT);
        if(count==0){
            Frames.line(c,s,x,baseline,room,p);
            if(align!=Paint.Align.LEFT)p.setTextAlign(align);
            return;
        }
        float cy=baseline-Ui.halfCap(p);
        start=0;
        for(int i=0;i<=s.length();i++){
            Direction dir=i<s.length()?Direction.at(s,i):null;
            if(dir==null && i<s.length())continue;
            if(i>start){
                if(fit<1){c.save();c.scale(fit,1,x,baseline);}
                c.drawText(s,start,i,x,baseline,p);
                if(fit<1)c.restore();
                x+=p.measureText(s,start,i)*fit;
            }
            if(dir!=null){
                draw(c,dir,x+slot*.5f,cy,slot*.96f,p.getColor());
                x+=slot;
                start=i+Direction.length(s.charAt(i));i=start-1;
            }
        }
        if(align!=Paint.Align.LEFT)p.setTextAlign(align);
    }

    // StaticLayout and TextView retain their normal line wrapping and accessibility text.
    static CharSequence spans(String text){
        SpannableString result=null;
        for(int i=0;i<text.length();i++){
            Direction d=Direction.at(text,i);
            if(d==null)continue;
            if(result==null)result=new SpannableString(text);
            int end=i+Direction.length(text.charAt(i));
            result.setSpan(new Key(d),i,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            i=end-1;
        }
        return result==null?text:result;
    }
    private static final class Key extends ReplacementSpan {
        final Direction direction;
        Key(Direction direction){this.direction=direction;}
        @Override public int getSize(Paint p,CharSequence s,int start,int end,Paint.FontMetricsInt metrics){
            return Math.round(Direction.slot(p.getTextSize(),Float.MAX_VALUE,1));
        }
        @Override public void draw(Canvas c,CharSequence s,int start,int end,float x,int top,int y,int bottom,Paint p){
            float slot=getSize(p,s,start,end,null);
            ArrowIcons.draw(c,direction,x+slot*.5f,y-Ui.halfCap(p),slot*.96f,p.getColor());
        }
    }
}
