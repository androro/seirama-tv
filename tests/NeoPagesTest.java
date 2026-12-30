package app.seirama.tv;

/** Exercise focus and page offsets as sessions appear, pause, and disappear. */
public final class NeoPagesTest {
    public static void main(String[] args){
        int cases=0;
        for(int[] order:new int[][]{{0,1,2,3,4,5,6,7},{7,6,5,4,3,2,1,0},{2,5,0,7,1,6,3,4}}){
            for(int mask=0;mask<256;mask++){
                boolean[] enabled=new boolean[8];
                for(int i=0;i<8;i++)enabled[i]=(mask&(1<<i))!=0;
                NeoPages pages=new NeoPages(order,enabled);
                for(boolean music:new boolean[]{false,true,true,false}){
                    for(int watch:new int[]{0,1,12,3,0}){
                        pages.update(music,watch);
                        int pos=0;
                        for(int id:order){
                            int n=!enabled[id]?0:id==0?(music?1:0):id==2?watch:1;
                            if(pages.start(id)!=(n>0?pos:-1))throw new AssertionError("offset "+id);
                            for(int i=0;i<n;i++)if(pages.card(pos++)!=id)throw new AssertionError("wrong card");
                        }
                        if(pos!=pages.count() || pages.card(-1)!=-1 || pages.card(pos)!=-1)throw new AssertionError("count");
                        cases++;
                    }
                }
            }
        }
        System.out.println("NeoPages: "+cases+" scenarios passed");
    }
}
