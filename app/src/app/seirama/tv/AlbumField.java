package app.seirama.tv;

/** Pre-filter a tiny cover once, then displace a small grid instead of filtering video frames. */
final class AlbumField {
    static final int SIDE=48, X=12, Y=8, FRAME_MS=67;
    static final int[] INTENSITY={50,75,100}, LIGHT={25,35,45}, FADE={750,1500,2500};
    static final String[] SPEED=Labels.options(new String[]{Labels.key("Very slow"),Labels.key("Slow"),Labels.key("Medium")});
    private static final double[] RATE={.095,.16,.245};
    private static int clamp(int n,int hi){return Math.max(0,Math.min(hi,n));}

    static void prepare(int[] pixels,int intensity,int brightness){
        int radius=Math.round(intensity*.08f);
        int[] tmp=new int[pixels.length];
        for(int pass=0;pass<2;pass++){
            smooth(pixels,tmp,radius);
            smooth(tmp,pixels,radius);
        }
        // Bright covers get more shading. Keep contrast for white lyrics and pastel accents.
        for(int i=0;i<pixels.length;i++){
            int c=pixels[i],r=c>>16&255,g=c>>8&255,b=c&255;
            int l=(r*54+g*183+b*19)>>8;
            float gain=Math.min(brightness*.01f,65f/Math.max(1,l));
            pixels[i]=0xFF000000 | channel(r,l,gain,6)<<16 | channel(g,l,gain,5)<<8 | channel(b,l,gain,12);
        }
    }
    private static int channel(int v,int l,float gain,int floor){
        return floor+clamp(Math.round((l+1.45f*(v-l))*gain),135);
    }
    // Sliding horizontal average, transposed so the second pass filters the other axis.
    private static void smooth(int[] in,int[] out,int radius){
        int n=2*radius+1;
        for(int y=0;y<SIDE;y++){
            int start=y*SIDE,r=0,g=0,b=0;
            for(int x=-radius;x<=radius;x++){
                int c=in[start+Math.max(x,0)];
                r+=c>>16&255;g+=c>>8&255;b+=c&255;
            }
            for(int x=0;x<SIDE;x++){
                out[x*SIDE+y]=0xFF000000|(r/n)<<16|(g/n)<<8|b/n;
                int old=in[start+Math.max(0,x-radius)],next=in[start+Math.min(SIDE-1,x+radius+1)];
                r+=(next>>16&255)-(old>>16&255);
                g+=(next>>8&255)-(old>>8&255);
                b+=(next&255)-(old&255);
            }
        }
    }
    final float[] vertices=new float[(X+1)*(Y+1)*2];
    private long last=-1;
    private float velocity;
    private double phase;
    boolean update(long now,boolean playing,boolean animate,int speed){
        if(last>=0 && velocity==0 && (!animate || !playing)){last=now;return false;}
        if(last>=0 && now-last<FRAME_MS)return animate && (playing || velocity>0);
        long dt=last<0?0:Math.min(180,now-last);
        last=now;
        velocity=!animate?0:playing?Math.min(1,velocity+dt/750f):Math.max(0,velocity-dt/950f);
        phase+=dt*.001*velocity*RATE[speed];
        int at=0;
        for(int y=0;y<=Y;y++){
            float dx=110*(float)Math.sin(phase+y*.52);
            for(int x=0;x<=X;x++){
                vertices[at++]=-160+x*(2240f/X)+dx+38*(float)Math.sin(phase*.71+x*.44);
                vertices[at++]=-110+y*(1300f/Y)+68*(float)Math.cos(phase*.87+x*.48)+27*(float)Math.sin(phase+y*.65);
            }
        }
        return animate && (playing || velocity>0);
    }
    static float fraction(long elapsed,int duration){
        float t=Math.max(0,Math.min(1,elapsed/(float)duration));
        return t*t*(3-2*t);
    }
}
