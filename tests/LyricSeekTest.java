package app.seirama.tv;

public final class LyricSeekTest {
    private static int checks;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    public static void main(String[] args)throws Exception{
        WidgetText.Song plain=new WidgetText.Song("","A\nB");
        check(LyricSeek.target(plain,0,0,8000)==-1,"plain lyrics");
        check(LyricSeek.move(plain,0,1,0,8000)==-1,"no timestamps");
        check(LyricSeek.target(null,0,0,0)==-1,"cleared session");
        WidgetText.Song s=new WidgetText.Song("[00:00.20]A\n[00:02.00]\n[00:03.00]\n[00:08.50]B\n[00:12.00]C","");
        check(LyricSeek.target(s,-1,0,0)==-1 && LyricSeek.target(s,5,0,0)==-1,"bounds");
        check(LyricSeek.target(s,1,0,0)==-1 && LyricSeek.target(s,2,0,0)==-1,"instrumental");
        check(LyricSeek.target(s,0,500,0)==0,"start clipped");
        check(LyricSeek.target(s,3,0,0)==8500,"unknown duration");
        check(LyricSeek.target(s,4,0,12000)==-1,"end of playback");
        check(LyricSeek.target(s,3,-1000,9000)==-1,"offset past end");
        for(int offset=-5000;offset<=5000;offset+=250){
            long pos=LyricSeek.target(s,3,offset,20000);
            check(pos==8500-offset && s.index(Karaoke.position(pos,offset))==3,"inverse display correction");
        }
        check(LyricSeek.move(s,-1,1,0,0)==0 && LyricSeek.move(s,-1,-1,0,0)==0,"intro");
        check(LyricSeek.move(s,0,1,0,0)==3 && LyricSeek.move(s,3,-1,0,0)==0,"skip markers");
        check(LyricSeek.move(s,0,-1,0,0)==0 && LyricSeek.move(s,4,1,0,0)==4,"first and last");
        check(LyricSeek.move(s,3,1,0,9000)==3,"ignore past duration");
        WidgetText.Song parts=new WidgetText.Song(Karaoke.xml("<tt><p begin='1.250s' end='3s'>"
                +"<span begin='1.250s'>Te</span><span begin='2s'>st</span></p><p begin='9s'>B</p></tt>"));
        check(parts.quality==Karaoke.SYLLABLE && LyricSeek.target(parts,0,0,12000)==1250,"seek to row, not syllable");
        SaverCue.Frame cue=new SaverCue.Frame();
        cue.update(parts,4500,12000,false);
        check(cue.dotRow==1 && LyricSeek.target(parts,cue.sourceIndex(1),0,12000)==-1,"no dot target");
        check(LyricSeek.target(parts,cue.sourceIndex(2),0,12000)==9000,"following row");
        LyricSeek.Hits hits=new LyricSeek.Hits();
        hits.add(0,190,270);hits.add(-1,300,350);hits.add(3,450,630);hits.add(4,840,949);
        check(hits.at(850,190)<0 && hits.at(850,930)<0,"clip header and footer");
        check(hits.at(900,230)==0 && hits.at(1400,325)==-1,"intro and countdown");
        check(hits.at(900,599)==3 && hits.at(1700,860)==4,"multi-line and next row");
        check(hits.at(610,500)==-1 && hits.at(1840,500)==-1,"exclude transport and margins");
        hits.clear();
        check(hits.at(900,599)==-1,"clear stale bounds");
        for(int i=0;i<=10;i++){
            float top=LyricFlow.mix(290,620,i/10f);
            hits.clear();hits.add(3,top,top+96);
            check(hits.at(1100,top+20)==3 && hits.at(1100,top-1)<0,"animated bounds");
        }
        System.out.println("LyricSeekTest: "+checks+" checks passed");
    }
}
