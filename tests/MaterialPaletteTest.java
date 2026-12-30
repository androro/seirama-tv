package app.seirama.tv;
import static app.seirama.tv.MaterialPalette.*;

public final class MaterialPaletteTest {
    static int count;
    static void check(boolean result,String what){
        if(!result)throw new AssertionError(what);
        count++;
    }
    static double channel(int rgb){
        double c=(rgb&255)/255.;
        return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);
    }
    static double lum(int rgb){
        return channel(rgb>>16)*.2126+channel(rgb>>8)*.7152+channel(rgb)*.0722;
    }
    static void contrast(int a,int b,String role){
        double x=lum(a),y=lum(b);
        check((Math.max(x,y)+.05)/(Math.min(x,y)+.05)>=4.5,role+" "+Integer.toHexString(a)+" "+Integer.toHexString(b));
    }
    public static void main(String[] args){
        check(DEFAULTS[0]==EXPRESSIVE && DEFAULTS[1]==AUTO,"default");
        check(KEYS.length==DEFAULTS.length && OPTIONS.length==KEYS.length,"schema");
        for(int i=0;i<KEYS.length;i++){
            check(valid(i,-1)==DEFAULTS[i] && valid(i,999)==DEFAULTS[i],"bounds");
            for(int j=0;j<OPTIONS[i].length;j++)check(valid(i,j)==j,"choice");
        }
        check(seed(AUTO,1,2,3,true,0)==3 && seed(AUTO,1,2,3,false,0)==2,"priority");
        check(seed(APP,1,2,3,true,0)==2 && seed(APP,1,0,3,true,0)==1,"app");
        check(seed(MUSIC,1,2,3,false,0)==3 && seed(MUSIC,1,2,0,true,0)==1,"music");
        check(seed(WALL,1,2,3,true,0)==1 && seed(MANUAL,1,2,3,true,6)==PALETTE[6],"fixed");
        check(fraction(0,0)==0 && fraction(200,0)==.5f && fraction(400,0)==1 && fraction(0,1)==1,"motion");
        check(mix(0xFF102030,0xFF405060,1)==0xFF405060,"final color");
        for(int seed:new int[]{0,0xFFFFFFFF,0xFFFF0000,0xFF0000FF,0xFF00FF00,0xFFFF00FF,0xFF13EAD3,0xFFFFB124,0xFF56339B}){
            for(int i=0;i<3;i++){
                int accent=tone(seed,i);
                contrast(0xFF101013,accent,"chip");
                contrast(0xFF101013,mix(accent,surface(accent,true),.24f),"nav");
                for(boolean dark:new boolean[]{true,false}){
                    contrast(text(accent,dark),surface(accent,dark),"surface");
                    contrast(primary(accent,dark),base(accent,dark),"clock");
                    contrast(primary(accent,dark),surface(accent,dark),"settings");
                }
            }
        }
        System.out.println("MaterialPalette: "+count+" checks passed");
    }
}
