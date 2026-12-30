package app.seirama.tv;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.StaticLayout;
import android.text.TextPaint;

/** The grey line and its moving highlight share shaping, wrapping and baseline. */
final class KaraokeInk {
    static final int UNSUNG=0xFFBCB9C8;
    private final Paint dotPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    void countdown(Canvas c,float x,float y,int color,SaverCue.Frame cue){
        dotPaint.setColor(color);
        for(int i=0;i<3;i++){
            float level=cue.dot(i), radius=7+5*level;
            if(level<1){
                dotPaint.setStyle(Paint.Style.STROKE);
                dotPaint.setStrokeWidth(2.5f);
                dotPaint.setAlpha(Math.round(120*cue.dots*(1-level)*cue.dot(0)));
                c.drawCircle(x+38*i,y,radius,dotPaint);
            }
            if(level>0){
                dotPaint.setStyle(Paint.Style.FILL);
                dotPaint.setAlpha(Math.round(255*cue.dots*level));
                c.drawCircle(x+38*i,y,radius,dotPaint);
            }
        }
    }
    private final boolean words=NeoPrefs.wordSync();
    private final int offset=NeoPrefs.lyricOffset();
    long position(long position){return Karaoke.position(position,offset);}
    boolean timed(WidgetText.Song song,int i){
        return words && i>=0 && i<song.rows.size() && !song.rows.get(i).parts.isEmpty();
    }
    String label(WidgetText.Song song){
        return song.source+"  •  "+Karaoke.LABEL[words?song.quality:Math.min(song.quality,Karaoke.LINE)];
    }
    private final boolean backingSync=NeoPrefs.on(NeoPrefs.BACKING) && NeoPrefs.on(NeoPrefs.BACKING_SYNC);
    private final Brush lead=new Brush();
    private final Brush[] backing=new Brush[Karaoke.Row.MAX_VOICES];
    void clear(){
        lead.clear();
        for(Brush brush:backing)if(brush!=null)brush.clear();
    }
    boolean timedBacking(WidgetText.Song song,int i){
        return backingSync && i>=0 && i<song.rows.size() && !song.rows.get(i).voices.isEmpty();
    }
    void draw(Canvas c,StaticLayout layout,WidgetText.Song song,int i,long pos,int accent,int alpha){
        Karaoke.Row row=song.rows.get(i);
        long limit=song.end(i);
        // Draw the finished line once. A second grey layer would show through the fade.
        boolean done=row.finished(pos,limit);
        paint(c,layout,done?accent:UNSUNG,alpha);
        if(!done)lead.highlight(c,layout,row,pos,limit,accent,alpha);
    }
    private static void paint(Canvas c,StaticLayout layout,int color,int alpha){
        TextPaint p=layout.getPaint();
        p.setColor(color);p.setAlpha(alpha);
        layout.draw(c);
    }
    private final Path voiceSpan=new Path();
    void harmonies(Canvas c,StaticLayout layout,Karaoke.Row row,long pos,int accent,int alpha,int neutral,int baseAlpha){
        // Each voice owns a disjoint span. Separators, static voices and the appended
        // translation keep their normal colour, even after all voices have finished.
        c.save();
        for(int i=0;i<row.voices.size();i++){
            Karaoke.Row voice=row.voices.get(i);
            int from=voice.voiceOffset,to=voice.voiceEnd();
            if(to>layout.getText().length() || to<=from)continue;
            boolean done=voice.finished(pos,Long.MAX_VALUE);
            if(done && from==0 && to==layout.getText().length()){
                paint(c,layout,accent,alpha);
                c.restore();
                return;
            }
            layout.getSelectionPath(from,to,voiceSpan);
            c.save();c.clipPath(voiceSpan);
            paint(c,layout,done?accent:UNSUNG,done?alpha:baseAlpha);
            if(!done){
                if(backing[i]==null)backing[i]=new Brush();
                backing[i].highlight(c,layout,voice,pos,Long.MAX_VALUE,accent,alpha);
            }
            c.restore();
            c.clipOutPath(voiceSpan);
        }
        paint(c,layout,neutral,baseAlpha);
        c.restore();
    }

    // Separate path caches keep overlapping voices from invalidating one another.
    private static final class Brush {
        private final Path selection=new Path(),prefix=new Path();
        private StaticLayout cachedLayout;
        private Karaoke.Part cachedPart;
        void clear(){cachedLayout=null;cachedPart=null;selection.rewind();prefix.rewind();}
        private final RectF bounds=new RectF();
        private final Matrix edge=new Matrix();
        private LinearGradient feather;
        private int tone;
        void highlight(Canvas c,StaticLayout layout,Karaoke.Row row,long pos,long limit,int accent,int alpha){
            int n=row.active(pos);
            if(n<0)return;
            Karaoke.Part part=row.parts.get(n);
            long end=row.until(n,limit);
            float t=Karaoke.sweep(pos,part.start,end);
            TextPaint p=layout.getPaint();
            int from=row.voiceOffset+part.from,to=row.voiceOffset+part.to;
            if(to>layout.getText().length())return;
            p.setColor(accent);p.setAlpha(alpha);
            // Only the feather moves between frames of the same word.
            if(layout!=cachedLayout || part!=cachedPart){
                cachedLayout=layout;cachedPart=part;
                if(part.from>0)layout.getSelectionPath(row.voiceOffset,from,prefix);
                layout.getSelectionPath(from,to,selection);
                selection.computeBounds(bounds,true);
            }
            if(part.from>0){
                c.save();c.clipPath(prefix);layout.draw(c);c.restore();
            }
            if(t<=0)return;
            // Soften the moving edge without blurring the glyphs. Mirror only the shader for RTL.
            if(t<1 && bounds.width()>0){
                if(feather==null || tone!=accent){
                    tone=accent;
                    feather=new LinearGradient(0,0,1,0,accent,accent&0xFFFFFF,Shader.TileMode.CLAMP);
                }
                boolean rtl=layout.isRtlCharAt(from);
                float width=Math.min(bounds.width()*.24f,p.getTextSize()*.24f);
                float x=t*(bounds.width()+width)-width;
                edge.setScale(rtl?-width:width,1);
                edge.postTranslate(rtl?bounds.right-x:bounds.left+x,0);
                feather.setLocalMatrix(edge);
                p.setShader(feather);
            }
            c.save();c.clipPath(selection);layout.draw(c);c.restore();
            p.setShader(null);
        }
    }
}
