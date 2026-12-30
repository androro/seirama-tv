package app.seirama.tv;

/** One transform for the recorded sleeve and the hardware-decoded square on top. */
final class SleeveFrame {
    float center,scale,offset,inner;
    void update(boolean large,boolean vinyl,boolean swapped,boolean lyrics,float focus){
        float band=lyrics?.82f:1;
        center=large?(lyrics?425:506):480*band;
        if(swapped)center=1920-center;
        scale=large?(lyrics?.88f-.02f*focus:1.01f):band*(1-.12f*focus);
        offset=vinyl?(swapped?1:-1)*(large?76:103):0;
        inner=vinyl && !large?.82f:1;
    }
    float edge(){return 636*scale*inner;}
    float left(){return center+offset*scale-edge()/2;}
}
