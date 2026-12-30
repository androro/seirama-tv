package app.seirama.tv;

/** Row indices only. Displayed strings and credentials are never persisted. */
final class SettingsNav {
    private SettingsNav(){}
    static int restore(int selected,int[] saved,int size){
        int pos=selected>=0?selected:saved==null?0:saved[0];
        return Math.max(0,Math.min(size-1,pos));
    }
    static int offset(int pos,int[] saved){
        if(saved!=null && saved[0]==pos)return Math.max(0,Math.min(6,pos-saved[1]));
        return Math.min(3,pos);
    }
    static int timing(int current,int delta){
        return Math.max(-5000,Math.min(5000,current+delta*250));
    }
    // Seven focusable items, under three non-focusable headings.
    static int advancedTop(int row){return 301+row*75+(row/3)*38;}
    static int step(int current,int delta,int size){
        return size<2?0:Math.floorMod(current+delta,size);
    }
}
