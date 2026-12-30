package app.seirama.tv;

import static app.seirama.tv.AmbientAlignment.*;

public class AmbientAlignmentTest {
    private static void close(float x,float y){
        assert Math.abs(x-y)<.01f:x+" and "+y;
    }
    public static void main(String[] args){
        assert trackOffset(false,false)+148==BASELINE;
        assert trackOffset(false,false)+156<1080-60;
        assert trackOffset(false,true)==0 && trackOffset(true,true)==0 && trackOffset(true,false)==0;
        int cases=0;
        for(int size:new int[]{46,62,78}){
            for(int mask=0;mask<8;mask++)for(int vocals=0;vocals<3;vocals++){
                int[] bases={size*((mask&4)==0?1:2),(mask&1)==0?0:40,(mask&2)==0?0:72,
                        vocals==0?0:23,vocals==2?22:0};
                AmbientAlignment a=new AmbientAlignment();
                for(int i=0;i<COUNT;i++)if(bases[i]>0)a.measure(i,bases[i]+8,bases[i]);
                a.update(false,1000);
                float lead=a.y(LEAD);
                int bottom=bases[MEANING]>0?MEANING:bases[ROMAN]>0?ROMAN:LEAD;
                close(a.y(bottom)+bases[bottom],BASELINE);
                close(a.opacity(BACK),0);
                a.update(true,1090);
                if(vocals>0)assert a.y(LEAD)<lead;
                float halfway=a.y(LEAD);
                a.update(true,1180);
                int last=-1;
                for(int i=0;i<COUNT;i++)if(bases[i]>0){
                    if(last>=0)close(a.y(i)-a.y(last)-bases[last]-8,i==BACK?10:6);
                    close(a.opacity(i),1);
                    last=i;
                }
                close(a.y(last)+bases[last],BASELINE);
                close((a.y(LEAD)+lead)/2,halfway);
                a.update(false,1270);close(a.y(LEAD),halfway);
                a.update(false,1360);close(a.y(LEAD),lead);
                cases++;
            }
        }
        AmbientAlignment late=new AmbientAlignment();
        late.measure(LEAD,75,60);late.update(false,0);
        close(late.y(LEAD),BASELINE-60);
        late.measure(MEANING,42,34);late.update(false,60);
        assert late.y(LEAD)<BASELINE-60 && late.y(LEAD)>BASELINE-115;
        close(late.opacity(MEANING),0);
        late.update(false,180);
        close(late.y(MEANING)+34,BASELINE);
        close(late.y(LEAD)+75+6,late.y(MEANING));
        close(DOT_CENTER+12,BASELINE);
        System.out.println("Ambient alignment: "+cases+" layouts, backing transitions, late translation and dots OK");
    }
}
