package app.seirama.tv;

import java.util.Arrays;
import static app.seirama.tv.ArtistBlend.*;

public class ArtistBlendTest {
    private static int[] solid(int color){
        int[] data=new int[SAMPLE*SAMPLE];Arrays.fill(data,color);return data;
    }
    private static void verify(int width,int w,int h,int[] sample){
        ArtistBlend a=new ArtistBlend(width,w,h,sample);
        assert a.left>0 && a.left<width/2f;
        assert a.top<=.001 && a.top+a.photoHeight>=width*9/16f-.001;
        assert a.feather>0 && a.feather<=width*.076f;
        float[] stops=a.stops(width);
        for(int i=0;i<stops.length;i++){
            int other=stops.length-1-i;
            assert Math.abs(stops[i]+stops[other]-1)<.0001;
            if(i!=0)assert stops[i]>stops[i-1];
            assert MASK[i]==MASK[other];
        }
        assert MASK[0]==0 && MASK[4]>>>24==255;
        int[] back=a.background(width,sample);
        assert back.length==W*H;
        for(int c:back)assert c>>>24==255;
    }
    public static void main(String[] args){
        assert !needsFrame(BLENDED,1920,1080) && !needsFrame(BLENDED,2048,1024);
        assert needsFrame(BLENDED,1600,1066) && needsFrame(BLENDED,1600,1200);
        assert !needsFrame(CLASSIC,1600,1200) && needsFrame(CLASSIC,1080,1080);
        assert !needsFrame(FILL,720,1280);
        assert reflect(-.25f)==.25f && reflect(1.25f)==.75f && reflect(-2.5f)==.5f;
        int[] black=solid(0xff000000),white=solid(0xffffffff),colors=solid(0xffdd1122);
        for(int i=0;i<colors.length;i++)if(i%SAMPLE>=SAMPLE/2)colors[i]=0xff1133ee;
        for(int width:new int[]{1280,1920}){
            for(int[] size:new int[][]{{884,720},{1600,1066},{1600,1200},{3840,3840},{720,1280},{840,2000}})
                verify(width,size[0],size[1],colors);
            ArtistBlend sq=new ArtistBlend(width,3840,3840,colors);
            int[] bg=sq.background(width,colors);
            int l=bg[W*H/2+16],r=bg[W*H/2+W-17];
            assert (l>>16&255)>(l&255)*2 && (r&255)>(r>>16&255)*2;
            assert sq.photoHeight==width*9/16 && sq.top==0;
            ArtistBlend portrait=new ArtistBlend(width,720,1280,colors);
            assert portrait.top==0 && portrait.shade<sq.shade;
            ArtistBlend concert=new ArtistBlend(width,884,720,colors);
            float z=concert.photoHeight/(width*9/16f);
            assert z>=1.05f && z<=1.101f;
            int[] busy=colors.clone();
            for(int x=0;x<SAMPLE;x++)busy[x]=(x%2==0)?0xff000000:0xffffffff;
            assert new ArtistBlend(width,884,720,busy).top==0;
            ArtistBlend day=new ArtistBlend(width,960,960,white),night=new ArtistBlend(width,960,960,black);
            assert day.shade<night.shade && day.radius>night.radius;
        }
        System.out.println("Adaptive photos: sizing, margin protection, feather, mirror, brightness, portrait and styles OK");
    }
}
