package app.seirama.tv;

import java.util.HashSet;
import java.util.Arrays;
import static app.seirama.tv.MaterialPalette.*;

public final class NothingFaceTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(valid(0,3)==NOTHING && OPTIONS[0][NOTHING].equals("Nothing"));
        check(ThemeDesign.from(3)==ThemeDesign.NOTHING && ThemeDesign.from(4)==ThemeDesign.GALLERY && ThemeDesign.from(5)==ThemeDesign.ANIME && ThemeDesign.from(6)==ThemeDesign.EXPRESSIVE);
        for(boolean night:new boolean[]{true,false}){
            int bg=base(MONO,night),fg=text(MONO,night);
            check(Math.abs((bg&255)-(fg&255))>195);
            check((primary(MONO,night)>>16&255)>(primary(MONO,night)&255));
            for(int c:new int[]{fg,bg,surface(MONO,night),ThemeDesign.NOTHING.raised(MONO,night)}){
                check((c&255)==(c>>8&255) && (c>>16&255)==(c&255));
            }
        }
        check(NothingFace.end("8:15 PM")==4 && NothingFace.end("16.13")==5);
        check(NothingFace.end("١٦:٢٠")==5 && NothingFace.end("00:00")==5);
        check(NothingFace.end("")==0 && NothingFace.end("AM 9:30")==0 && NothingFace.end("2:")==0);
        HashSet<String> shapes=new HashSet<>();
        for(int[] glyph:NothingFace.GLYPH){
            check(glyph.length==7);
            for(int mask:glyph)check(mask>0 && mask<=31);
            shapes.add(Arrays.toString(glyph));
        }
        check(shapes.size()==10);
        for(int i=0;i<24;i++){
            boolean changed=false;
            for(int ms=0;ms<20000;ms+=67){
                int h=NothingFace.level(i,ms,false);
                check(h>=1 && h<=5 && NothingFace.level(i,ms,true)==1);
                changed|=h!=NothingFace.level(i,0,false);
            }
            check(changed);
        }
        System.out.println("Nothing clock, LED animation, preferences and palette OK");
    }
}
