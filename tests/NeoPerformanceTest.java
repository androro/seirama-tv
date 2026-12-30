package app.seirama.tv;

public final class NeoPerformanceTest {
    private static int checks;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    public static void main(String[] args){
        NeoPerformance balanced=NeoPerformance.BALANCED;
        check(NeoPerformance.from(-1)==balanced && NeoPerformance.from(3)==balanced,"unknown mode");
        check(NeoPerformance.from(1)==balanced && Labels.value(balanced.label).equals("Seimbang"),"default");
        check(balanced.accepts(486) && !balanced.accepts(487) && !balanced.accepts(768),"balanced cap");
        check(balanced.musicNs>50000000 && balanced.musicNs<=66666666,"four vsyncs at 60 Hz");
        for(NeoPerformance mode:NeoPerformance.values()){
            check(NeoPerformance.from(mode.ordinal())==mode,"stored mode");
            check(mode.accepts(mode.artCap) && !mode.accepts(0) && !mode.accepts(mode.artCap+1),"video budget");
            check(mode.idleNs>=mode.musicNs,"clock rate");
            check(mode.photoCount*mode.photoWidth<=4500,"news budget");
            for(int line:new int[]{0,1,19,39}){
                LyricFlow flow=new LyricFlow(40,line,mode.radius,i->68);
                check(flow.first<=line && flow.last>=line && flow.last-flow.first+2<=mode.layoutCount(),"cache fits");
                check(flow.center(line)>LyricFlow.TOP && flow.center(line)<LyricFlow.BOTTOM,"active row visible");
                check(flow.first==0 || flow.center(flow.first)<LyricFlow.TOP,"upper buffer");
                check(flow.last==39 || flow.center(flow.last)>LyricFlow.BOTTOM,"lower buffer");
            }
        }
        System.out.println("NeoPerformanceTest: "+checks+" checks");
    }
}
