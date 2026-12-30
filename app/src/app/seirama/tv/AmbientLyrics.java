package app.seirama.tv;

import android.graphics.*;
import android.text.StaticLayout;
import android.util.LruCache;
import static app.seirama.tv.AmbientAlignment.*;

/** Stack only visible lyrics upward from the clock, including timed backing vocals. */
final class AmbientLyrics {
    private final ReadingTrack readings=new ReadingTrack(true);
    private final TranslationTrack translations=new TranslationTrack(true);
    private final SaverCue.Frame cue=new SaverCue.Frame();
    private final KaraokeInk ink=new KaraokeInk();
    private final LruCache<Integer,Lines> layouts=new LruCache<>(3);
    // Keep motion across re-layout when romanization or translation finishes asynchronously.
    private final LruCache<Integer,AmbientAlignment> positions=new LruCache<>(3);
    private final boolean back=NeoPrefs.on(NeoPrefs.BACKING),hints=NeoPrefs.on(NeoPrefs.INDICATORS);
    private final int size=NeoPrefs.SIZES[NeoPrefs.saverSize()];
    private WidgetText.Song song;
    private String[] latin;
    private LyricTranslation.Result translated;
    private long pausedAt=-1,lastPosition;
    private static final int WIDTH=1210;
    private final class Lines{
        final StaticLayout main,roman,meaning,vocal,reading;
        final Karaoke.Row row;
        final AmbientAlignment stack;
        Lines(int i){
            row=song.rows.get(i);
            String text=song.lines.get(i);
            String spoken=latin==null?null:latin[i];
            String id=translated==null?null:translated.original(i);
            if(id!=null && id.equalsIgnoreCase(spoken))id=null;
            int n=size;
            StaticLayout a,b,d;
            for(;;){
                a=LyricPair.layout(text,n,WIDTH,2,false,false);
                b=LyricPair.layout(spoken,Math.round(n*.70f),WIDTH,2,true,false);
                d=LyricPair.layout(id,Math.round(n*.65f),WIDTH,2,true,false);
                if(n<=38 || (!cut(a) && !cut(b) && !cut(d) && h(a)+h(b)+h(d)<=285))break;
                n=Math.max(38,n-4);
            }
            main=a;roman=b;meaning=d;
            vocal=back && !row.backing.isEmpty()?LyricPair.backing(row.backing,
                    translated==null?null:translated.harmony(i),WIDTH-30,false):null;
            int j=song.lines.size()+i;
            reading=vocal==null || latin==null || j>=latin.length?null:LyricPair.layout(latin[j],22,WIDTH-30,1,true,false);
            AmbientAlignment saved=positions.get(i);
            if(saved==null){saved=new AmbientAlignment();positions.put(i,saved);}
            stack=saved;
            measure(LEAD,main);measure(ROMAN,roman);measure(MEANING,meaning);
            measure(BACK,vocal);measure(BACK_READING,reading);
        }
        private void measure(int slot,StaticLayout row){
            if(row==null)stack.measure(slot,0,0);
            else stack.measure(slot,row.getHeight(),row.getLineBaseline(row.getLineCount()-1));
        }
    }
    private static int h(StaticLayout row){return row==null?0:row.getHeight()+6;}
    private static boolean cut(StaticLayout row){return row!=null && row.getEllipsisCount(row.getLineCount()-1)>0;}
    private static void text(Canvas c,StaticLayout row,float x,float y,float alpha){
        if(row==null || alpha<=0)return;
        row.getPaint().setColor(Color.WHITE);row.getPaint().setAlpha(Math.round(255*alpha));
        c.save();c.translate(x,y);row.draw(c);c.restore();
    }
    private void paint(Canvas c,int i,long pos,long up,float alpha,int accent,boolean old){
        if(i<0 || alpha<=0)return;
        Lines l=layouts.get(i);
        if(l==null){l=new Lines(i);layouts.put(i,l);}
        boolean active=l.vocal!=null && l.row.voices.isEmpty();
        boolean prepare=active;
        for(Karaoke.Row voice:l.row.voices){
            Karaoke.Part tail=voice.parts.get(voice.parts.size()-1);
            long end=tail.end>tail.start?tail.end:voice.end>tail.start?voice.end:tail.start+550;
            // Start opening the gap before a short backing syllable, without changing its highlight time.
            if(pos>=voice.start-AmbientAlignment.ADVANCE_MS && pos<end)prepare=true;
            if(pos>=voice.start && pos<end){active=true;break;}
        }
        float lead=active && l.row.end>l.row.start && pos>=l.row.end?.23f*alpha:alpha;
        AmbientAlignment stack=l.stack;
        stack.update(prepare,up);
        c.save();
        c.translate(86,old?-10*(1-alpha):0);
        if(ink.timed(song,i)){
            c.save();c.translate(0,stack.y(LEAD));
            ink.draw(c,l.main,song,i,pos,accent,Math.round(255*lead));
            c.restore();
        }else text(c,l.main,0,stack.y(LEAD),lead);
        text(c,l.roman,0,stack.y(ROMAN),lead*.85f*stack.opacity(ROMAN));
        text(c,l.meaning,0,stack.y(MEANING),lead*.75f*stack.opacity(MEANING));
        float voiceAlpha=alpha*stack.opacity(BACK);
        if(l.vocal!=null && voiceAlpha>0){
            c.save();c.translate(26,stack.y(BACK));
            if(ink.timedBacking(song,i)){
                ink.harmonies(c,l.vocal,l.row,pos,accent,Math.round(voiceAlpha*255),Color.WHITE,Math.round(voiceAlpha*196));
            }else text(c,l.vocal,0,0,voiceAlpha*196/255);
            c.restore();
            text(c,l.reading,26,stack.y(BACK_READING),alpha*.70f*stack.opacity(BACK_READING));
        }
        c.restore();
    }
    void draw(Canvas c,NowPlaying.Watch player,WidgetText.Song current,long up,int accent){
        if(song!=current){
            song=current;layouts.evictAll();positions.evictAll();ink.clear();latin=null;translated=null;pausedAt=-1;
            readings.select(song,player.mediaTitle+" "+player.trackArtist,back);
        }
        translations.select(player.paused?null:song,player.mediaTitle,player.trackArtist);
        if(song==null)return;
        float opacity=1;
        if(player.paused){
            if(pausedAt<0)pausedAt=up;
            opacity=Math.max(0,1-(up-pausedAt)/400f);
            if(opacity==0)return;
        }else{
            pausedAt=-1;lastPosition=ink.position(player.positionMs());
            if(latin!=readings.current() || translated!=translations.current()){
                latin=readings.current();translated=translations.current();layouts.evictAll();
            }
        }
        cue.update(song,lastPosition,player.durationMs(),false);
        paint(c,cue.previous,lastPosition,up,cue.outgoing*opacity,accent,true);
        paint(c,cue.current,lastPosition,up,cue.incoming*opacity,accent,false);
        if(!player.paused && hints && cue.dots>0 && cue.outgoing<=0)ink.countdown(c,102,DOT_CENTER,accent,cue);
    }
    void stop(){
        readings.select(null,"");translations.cancel();ink.clear();layouts.evictAll();positions.evictAll();
        latin=null;translated=null;song=null;pausedAt=-1;
    }
}
