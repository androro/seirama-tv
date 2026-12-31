package app.seirama.tv;

import java.io.*;
import java.util.*;

public final class LatinReadingsTest {
    private static int checks;
    private static void check(boolean ok,String msg){
        if(!ok)throw new AssertionError(msg);
        checks++;
    }
    private static final LatinReadings engine=new LatinReadings(
            name->new FileInputStream("app/assets/readings/"+name));
    private static String latin(String value,String hint){
        String result=engine.lines(Collections.singletonList(value),hint,()->true)[0];
        check(result!=null && !LatinReadings.needed(result),"unconverted "+value+" > "+result);
        return result;
    }
    public static void main(String[] args){
        String[] skip=engine.lines(Arrays.asList("","♪","2026?!","Hello, dunia!","Déjà vu","Björk 😊"),"test",()->true);
        for(String s:skip)check(s==null,"Latin rows should not repeat");
        check(latin("私は今日図書館へ行きます","").equals("watashi wa kyō toshokan e ikimasu"),"kanji and particles");
        check(latin("花火","はなび").equals("hanabi"),"kanji in Japanese song");
        engine.trim();
        check(latin("花火","はなび").equals("hanabi"),"reload after compact mode releases the dictionary");
        check(latin("ヒロイン","").equals("hiroin"),"katakana");
        check(latin("夜空に花火が見える","").equals("yozora ni hanabi ga mieru"),"Japanese spacing");
        check(latin("愛とMusic！","").contains("Music"),"English retained");
        check(latin("사랑해","").equals("saranghae"),"Korean");
        check(latin("봄날","").equals("bomnal"),"Hangul");
        check(latin("你好世界","").equals("nǐ hǎo shì jiè"),"Pinyin");
        check(latin("臺北","").contains("běi"),"traditional Chinese");
        check(latin("안녕하세요 TV","").endsWith(" TV"),"mixed Hangul");
        check(latin("hello猫です","").startsWith("hello "),"Latin boundary");
        for(String sample:new String[]{"Привет мир","سلام","مرحبا","שלום","สวัสดี","Ελληνικά","दिल्ली",
                "বাংলা","ខ្មែរ","မြန်မာ","Հայաստան","ქართული","தமிழ்","ภาษาไทย","සිංහල","తెలుగు"}){
            check(!latin(sample,"").trim().isEmpty(),"empty for "+sample);
        }
        String[] paired=engine.lines(Arrays.asList("はなび","hanabi","テスト","テスト"),"",()->true);
        check(paired[0]==null && paired[1]==null,"duplicate reading already provided");
        check("tesuto".equals(paired[2]) && paired[2].equals(paired[3]),"repeat lines");
        check(engine.lines(Arrays.asList("テスト"),"",()->false)==null,"cancelled");
        String[] song=engine.lines(Arrays.asList("猫がいる","花火","English only","花火"),"",()->true);
        check(song[1].equals("hanabi") && song[2]==null && song[3].equals("hanabi"),"whole-song language");
        int[] heights={130,56,148,192,68,222,190,312,130,130};
        for(int active=0;active<heights.length;active++){
            LyricFlow flow=new LyricFlow(heights.length,active,i->heights[i]);
            float top=flow.center(active)-heights[active]/2f-LyricFlow.PAD;
            float bottom=flow.center(active)+heights[active]/2f+LyricFlow.PAD;
            check(top>=LyricFlow.TOP && bottom<=LyricFlow.BOTTOM,"active reading clipped");
            for(int i=flow.first+1;i<=flow.last;i++)
                check(flow.center(i)-heights[i]*flow.scale(i)/2>flow.center(i-1)+heights[i-1]*flow.scale(i-1)/2,"overlap");
        }
        System.out.println("Latin readings and layout: "+checks+" checks passed");
    }
}
