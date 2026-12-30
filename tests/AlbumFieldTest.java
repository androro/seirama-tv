package app.seirama.tv;

import java.util.*;
import static app.seirama.tv.AlbumField.*;

public class AlbumFieldTest {
    static void check(boolean result){if(!result)throw new AssertionError();}
    static void geometry(float[] v){
        for(int y=0;y<=Y;y++)for(int x=0;x<=X;x++){
            int i=2*(y*(X+1)+x);
            check(x==0?v[i]<=0:v[i]>v[i-2]);
            check(y==0?v[i+1]<=0:v[i+1]>v[i+1-2*(X+1)]);
            if(x==X)check(v[i]>=1920);
            if(y==Y)check(v[i+1]>=1080);
        }
    }
    public static void main(String[] args){
        check(INTENSITY[1]==75 && LIGHT[1]==35 && FADE[1]==1500 && FRAME_MS>=67);
        check(fraction(0,1500)==0 && fraction(750,1500)==.5f && fraction(2000,1500)==1);
        int[] pixels=new int[SIDE*SIDE];
        for(int n:INTENSITY){
            for(int i=0;i<pixels.length;i++)pixels[i]=(i%SIDE+i/SIDE)%2==0?0xFFFFFFFF:0xFF000000;
            prepare(pixels,n,35);
            int mid=SIDE*(SIDE/2)+SIDE/2;
            check(Math.abs((pixels[mid]&255)-(pixels[mid+1]&255))<4);
            for(int c:pixels)check(c>>>24==255 && (c&255)<85);
        }
        Arrays.fill(pixels,0xFFFF0000);prepare(pixels,75,35);
        check((pixels[0]>>16&255)>(pixels[0]&255));
        AlbumField field=new AlbumField();
        check(field.update(0,true,true,1));geometry(field.vertices);
        float[] initial=field.vertices.clone();
        field.update(66,true,true,1);check(Arrays.equals(initial,field.vertices));
        for(int i=1;i<=1600;i++){
            check(field.update(i*67L,true,true,i%3));geometry(field.vertices);
        }
        check(!Arrays.equals(initial,field.vertices));
        check(field.update(1601*67L,false,true,1));
        for(int i=1602;i<1620;i++)field.update(i*67L,false,true,1);
        float[] paused=field.vertices.clone();
        check(!field.update(1620*67L,false,true,1) && Arrays.equals(paused,field.vertices));
        check(field.update(1621*67L,true,true,1) && !Arrays.equals(paused,field.vertices));
        check(!field.update(1622*67L,true,false,1));
        System.out.println("AlbumField OK");
    }
}
