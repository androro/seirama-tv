package app.seirama.tv;

/** Geometry and small, mirrored backdrop for one artist photo. No Android dependencies. */
final class ArtistBlend {
    static final int BLENDED=0,CLASSIC=1,FILL=2;
    static final int SAMPLE=96,W=160,H=90;
    final float left,top,scale,feather,photoHeight;
    final int radius;
    final float shade;

    static boolean needsFrame(int style,int w,int h){
        if(style==CLASSIC)return AmbientSource.framed(w,h);
        return style==BLENDED && w<1.58f*h;
    }
    private static int light(int color){
        return ((color>>16&255)*54+(color>>8&255)*183+(color&255)*19)>>8;
    }
    private static float clamp(float v){return Math.max(0,Math.min(1,v));}
    private static float smooth(float v){v=clamp(v);return v*v*(3-2*v);}

    ArtistBlend(int width,int w,int h,int[] sample){
        int height=width*9/16;
        float ratio=(float)w/h;
        long luminosity=0,detail=0;
        int edge=0;
        for(int y=0;y<SAMPLE;y++){
            int rowDetail=0;
            for(int x=0;x<SAMPLE;x++){
                int pos=y*SAMPLE+x,c=light(sample[pos]);
                luminosity+=c;
                int delta=(x==0?0:Math.abs(c-light(sample[pos-1])))+
                    (y==0?0:Math.abs(c-light(sample[pos-SAMPLE])));
                detail+=delta;
                if(delta>52)rowDetail++;
            }
            if(y<7 || y>=SAMPLE-7)edge=Math.max(edge,rowDetail);
        }
        float brightness=luminosity/(255f*sample.length);
        float texture=clamp(detail/(30f*sample.length));
        // A busy top or bottom margin can contain a head or instrument. Keep it all.
        float zoom=ratio<1.14f || edge>=8?1f:1.05f+.05f*clamp((ratio-1.14f)/.36f);
        scale=height*zoom/h;
        left=(width-w*scale)*.5f;
        photoHeight=h*scale;
        top=(height-photoHeight)*.40f;
        feather=Math.min(w*scale*.18f,width*(.052f+.023f*texture));
        radius=Math.round(4+4*texture+2*brightness+(ratio<1?2:0));
        shade=(.84f-.32f*brightness)*(ratio<1?.72f:1f);
    }
    static float reflect(float unit){
        float cycle=unit%2f;
        if(cycle<0)cycle+=2;
        return cycle>1?2-cycle:cycle;
    }
    // Convolve on a 160x90 copy, never a full TV frame. Reflection is anchored to
    // each edge of the fitted photo, not the center of a stretched square.
    int[] background(int width,int[] sample){
        int[] px=new int[W*H],tmp=new int[W*H];
        float step=width/(float)W;
        int[] columns=new int[W];
        for(int x=0;x<W;x++){
            float u=reflect(((x+.5f)*step-left)/(width-2*left));
            columns[x]=Math.min(SAMPLE-1,(int)(u*SAMPLE));
        }
        for(int y=0;y<H;y++){
            float v=((y+.5f)*step-top)/photoHeight;
            int row=Math.min(SAMPLE-1,(int)(clamp(v)*SAMPLE))*SAMPLE;
            for(int x=0;x<W;x++)px[y*W+x]=sample[row+columns[x]];
        }
        for(int pass=0;pass<3;pass++){
            blur(px,tmp,W,H,radius);
            blur(tmp,px,H,W,radius);
        }
        for(int x=0;x<W;x++){
            float outside=left-Math.min(x+.5f,W-x-.5f)*step;
            float f=shade*(1-.28f*smooth(outside/Math.max(1,left)));
            for(int i=x;i<px.length;i+=W){
                int c=px[i];
                px[i]=0xff000000 | (int)((c>>16&255)*f)<<16 | (int)((c>>8&255)*f)<<8 | (int)((c&255)*f);
            }
        }
        return px;
    }
    // Transposed sliding window. Two passes restore orientation.
    private static void blur(int[] src,int[] dst,int w,int h,int r){
        int n=2*r+1;
        for(int y=0;y<h;y++){
            int base=y*w,red=0,green=0,blue=0;
            for(int j=-r;j<=r;j++){
                int c=src[base+Math.max(0,j)];
                red+=c>>16&255;green+=c>>8&255;blue+=c&255;
            }
            for(int x=0;x<w;x++){
                dst[x*h+y]=0xff000000 | red/n<<16 | green/n<<8 | blue/n;
                int a=src[base+Math.max(0,x-r)],b=src[base+Math.min(w-1,x+r+1)];
                red+=(b>>16&255)-(a>>16&255);
                green+=(b>>8&255)-(a>>8&255);
                blue+=(b&255)-(a&255);
            }
        }
    }
    // Alpha stops approximate smoothstep with zero slope at the seam and in the center.
    float[] stops(int width){
        float t=feather/(width-2*left);
        return new float[]{0,t*.2f,t*.5f,t*.8f,t,1-t,1-t*.8f,1-t*.5f,1-t*.2f,1};
    }
    static final int[] MASK={0,0x1b000000,0x80000000,0xe4000000,0xff000000,
        0xff000000,0xe4000000,0x80000000,0x1b000000,0};
}
