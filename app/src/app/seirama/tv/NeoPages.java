package app.seirama.tv;

/** A group can occupy zero pages (no music) or several consecutive pages (watch list). */
final class NeoPages {
    private final int[] order, starts;
    private final boolean[] enabled;
    private int lastWatch=-1, total;
    private boolean lastMusic;
    NeoPages(int[] order,boolean[] enabled) {
        this.order=order;
        this.enabled=enabled;
        starts=new int[order.length];
    }
    void update(boolean music,int watch){
        if(lastWatch==watch && lastMusic==music)return;
        lastWatch=watch;
        lastMusic=music;
        total=0;
        for(int id:order){
            int n=!enabled[id]?0:id==NeoPrefs.MUSIC?(music?1:0):id==NeoPrefs.WATCH?watch:1;
            starts[id]=n==0?-1:total;
            total+=n;
        }
    }
    int count(){return total;}
    int start(int id){return starts[id];}
    int card(int page){
        if(page<0 || page>=total)return -1;
        for(int i=order.length-1;i>=0;i--){
            int id=order[i];
            if(starts[id]>=0 && starts[id]<=page)return id;
        }
        return -1;
    }
}
