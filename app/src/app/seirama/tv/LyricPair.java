package app.seirama.tv;

import android.graphics.Canvas;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

/** Keep the original and its reading together while preserving UTF-16 karaoke offsets. */
final class LyricPair {
    final StaticLayout main,latin,translation,other,backing;
    private final Karaoke.Row vocal;
    final boolean right;
    final int height;
    private static final int GAP=7;
    private LyricPair(StaticLayout main,StaticLayout latin,StaticLayout translation,
                      StaticLayout other,StaticLayout backing,boolean right,Karaoke.Row vocal){
        this.vocal=vocal;
        this.main=main;this.latin=latin;this.translation=translation;
        this.other=other;this.backing=backing;this.right=right;
        height=main.getHeight()+(latin==null?0:GAP+latin.getHeight())
                +(translation==null?0:GAP+translation.getHeight())+(other==null?0:GAP+other.getHeight())
                +(backing==null?0:GAP+backing.getHeight());
    }
    static StaticLayout layout(String text,int size,int width,int lines,boolean sub,boolean right){
        if(text==null || text.isEmpty())return null;
        boolean rtl=android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(text,0,text.length());
        TextPaint paint=new TextPaint(Ui.text(sub?Ui.medium:Ui.bold,size,NeoHome.PAPER));
        return StaticLayout.Builder.obtain(text,0,text.length(),paint,width).setIncludePad(false)
                .setAlignment(right!=rtl?Layout.Alignment.ALIGN_OPPOSITE:Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0,.99f).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build();
    }
    private static boolean cut(StaticLayout layout){
        return layout!=null && layout.getEllipsisCount(layout.getLineCount()-1)>0;
    }
    static StaticLayout backing(String text,String translation,int width,boolean right){
        // Append only. The original text is the prefix addressed by every karaoke selection.
        String inline=LyricTranslation.inline(text,translation);
        StaticLayout line=layout(inline,23,width,1,true,right);
        if(!inline.equals(text) && cut(line) && line.getEllipsisStart(0)<=text.length()+5)
            return layout(text,23,width,1,true,right);
        return line;
    }
    static LyricPair fit(WidgetText.Song song,int i,String reading,LyricTranslation.Result translated,int width,int size,boolean saver,float available){
        String text=song.lines.get(i);
        String meaning=translated==null?null:translated.original(i);
        Karaoke.Row row=i<song.rows.size()?song.rows.get(i):null;
        boolean duet=row!=null && NeoPrefs.on(NeoPrefs.DUET),right=duet && row.second;
        StaticLayout other=duet?layout(row.parallel,31,width,1,false,true):null;
        StaticLayout bg=row!=null && NeoPrefs.on(NeoPrefs.BACKING)?
                backing(row.backing,translated==null?null:translated.harmony(i),width,right):null;
        if(meaning!=null && meaning.equalsIgnoreCase(reading))meaning=null;
        int floor=saver?32:36;
        int lines=saver?2:4;
        for(;;){
            StaticLayout main=layout(text,size,width,lines,false,right);
            int small=Math.max(24,Math.min(saver?40:31,Math.round(size*.69f)));
            StaticLayout latin=layout(reading,small,width,lines,true,right);
            StaticLayout translation=layout(meaning,Math.max(23,Math.min(saver?34:29,small-2)),width,lines,true,right);
            LyricPair pair=new LyricPair(main,latin,translation,other,bg,right,row);
            if(pair.height<=available && !cut(main) && !cut(latin) && !cut(translation))return pair;
            if(size<=floor){
                if(pair.height<=available)return pair;
                if(lines>1){lines--;continue;}
                if(bg!=null){bg=null;continue;}
                if(other!=null){other=null;continue;}
                return pair;
            }
            size=Math.max(floor,size-4);
        }
    }
    void drawBelow(Canvas c,int color,int alpha,KaraokeInk highlights,long pos,int accent){
        if(latin==null && translation==null && other==null && backing==null)return;
        c.save();
        c.translate(0,main.getHeight()+GAP);
        if(other!=null){
            other.getPaint().setColor(color);other.getPaint().setAlpha(alpha);
            other.draw(c);c.translate(0,other.getHeight()+GAP);
        }
        if(latin!=null){
            latin.getPaint().setColor(color);
            latin.getPaint().setAlpha(alpha);
            latin.draw(c);
            c.translate(0,latin.getHeight()+GAP);
        }
        if(translation!=null){
            translation.getPaint().setColor(color==NeoHome.INK?0xFF24232C:0xFFDAD9E2);
            translation.getPaint().setAlpha(alpha);
            translation.draw(c);
            c.translate(0,translation.getHeight()+GAP);
        }
        if(backing!=null){
            if(highlights!=null){
                highlights.harmonies(c,backing,vocal,pos,accent,Math.round(alpha*.87f),color,Math.round(alpha*.64f));
            }else{
                backing.getPaint().setColor(color);
                backing.getPaint().setAlpha(Math.round(alpha*.76f));
                backing.draw(c);
            }
        }
        c.restore();
    }
}
