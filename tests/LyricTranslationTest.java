package app.seirama.tv;

import java.io.*;
import java.util.*;
import java.nio.file.Files;
import org.json.*;

public class LyricTranslationTest {
    static int cases;
    static void check(boolean value,String name){
        if(!value)throw new AssertionError(name);
        cases++;
    }
    static String response(String source,String... values){
        JSONArray arr=new JSONArray();
        for(String value:values)arr.put(new JSONObject().put("trans",value));
        return new JSONObject().put("src",source).put("sentences",arr).toString();
    }
    public static void main(String[] args)throws Exception{
        LyricLanguage lang=new LyricLanguage(new FileInputStream("app/assets/lyric-lang/latin.tsv"));
        for(String s:Arrays.asList("Saya sedang pergi ke pasar bersama mereka","Kowe wis mangan apa durung",
                "Abdi bade angkat ka sakola ayeuna","Urang indak pai ka pasa hari ko","Tiang sampun dados guru",
                "Horas ma di hita saluhutna","ꦗꦮ","Seng mau pulang katong di sini","Ulun handak bajalan lawan pian",
                "Geutanyoe jak u keude","Kita akan belajar bersama hari ini"))
            check(lang.local(Collections.singletonList(s)),s);
        for(String s:Arrays.asList("I am going to the library.","There are two books on the table.",
                "This afternoon we are going to sing at the school","I hate going outside when the rain starts",
                "こんにちは","我正在读书","안녕하세요","Сегодня хорошая погода","Je vais au marché avec mon amie.",
                "Mañana iremos a la biblioteca.","Please take the red box and put it over there."))
            check(!lang.local(Collections.singletonList(s)),s);
        for(String code:Arrays.asList("id","jv","su","jw","ban","id-ID","min","bts"))
            check(LyricLanguage.localCode(code),code);
        File dir=Files.createTempDirectory("translation-test").toFile();
        try{
            int[] count={0};
            List<String> lines=Arrays.asList("Good morning","♪","The library is open","Good morning","[Chorus]","","https://example.org");
            LyricTranslation engine=new LyricTranslation(lang,dir,(source,body)->{
                check(body.equals("Good morning\nThe library is open\n"),"payload");
                count[0]++;
                return response("en","Selamat pagi\n","Perpustakaan buka");
            });
            for(String m:Arrays.asList("skip","auto")){
                List<String> local=m.equals("skip")?lines:Arrays.asList("Aku mau pulang","Kamu ikut");
                check(engine.run(local,m,()->true).lines==null && count[0]==0,"local before network");
            }
            check(engine.run(lines,"auto",()->false).lines==null && count[0]==0,"cancel");
            for(int i=0;i<2;i++){
                String[] result=engine.run(lines,"auto",()->true).lines;
                check(Arrays.equals(result,new String[]{"Selamat pagi",null,"Perpustakaan buka","Selamat pagi",null,null,null}),"aligned");
                check(count[0]==1,"cache reuse");
            }
            for(File f:dir.listFiles())check(f.setLastModified(1),"expiry");
            engine.run(lines,"auto",()->true);
            check(count[0]==2,"expired");
            List<String> other=Arrays.asList("Please open the window","Turn off the light");
            check(new LyricTranslation(lang,dir,(s,t)->response("jw","satu\ndua")).run(other,"auto",()->true).lines==null,"server local");
            check(new LyricTranslation(lang,dir,(s,t)->response("en","merged")).run(other,"auto",()->true).lines==null,"line merge");
            check(new LyricTranslation(lang,dir,(s,t)->{throw new IOException();}).run(other,"auto",()->true).lines==null,"offline");
            check(new LyricTranslation(lang,dir,(s,t)->response("en","satu\ndua")).run(other,"force",()->true).lines[1].equals("dua"),"force");
            boolean[] active={true};
            check(new LyricTranslation(lang,dir,(s,t)->{active[0]=false;return response("en","satu\ndua");})
                    .run(other,"auto",()->active[0]).lines==null,"song switched");
            WidgetText.Song sample=new WidgetText.Song(Karaoke.xml("<tt><p begin='1s'>A"
                    +"<span ttm:role='x-bg'><span begin='1.1s'>Red </span><span begin='1.4s'>box</span></span></p>"
                    +"<p begin='3s'>B</p><p begin='5s'>C<span ttm:role='x-bg'>Blue box</span></p>"
                    +"<p begin='8s'>D<span ttm:role='x-bg'>Red box</span></p></tt>"));
            String[] original={"a","b","c","d"};
            LyricTranslation.Result lead=new LyricTranslation.Result(original,"lead");
            int[] posts={0};
            LyricTranslation backup=new LyricTranslation(lang,dir,(source,body)->{
                check(body.equals("Red box\nBlue box\n"),"only distinct background voices");
                posts[0]++;
                return response("en","Kotak merah\nKotak biru");
            });
            check(backup.withBacking(sample,"skip",lead,()->true)==lead,"skip all");
            check(backup.withBacking(sample,"auto",lead,()->false)==lead,"cancel backing");
            LyricTranslation.Result local=backup.run(Collections.singletonList("Kowe wis mangan apa durung"),"auto",()->true);
            check(backup.withBacking(sample,"auto",local,()->true)==local && posts[0]==0,"respect local song");
            for(int i=0;i<2;i++){
                LyricTranslation.Result both=backup.withBacking(sample,"auto",lead,()->true);
                check(both.lines==original && both.original(1).equals("b"),"separate lead");
                check(Arrays.equals(both.backing,new String[]{"Kotak merah",null,"Kotak biru","Kotak merah"}),"sparse rows");
                check(posts[0]==1,"reuse backing cache");
                Karaoke.Row row=sample.rows.get(0);
                String inline=LyricTranslation.inline(row.backing,both.harmony(0));
                check(inline.equals("Red box  •  Kotak merah"),"one line");
                Karaoke.Part part=row.voices.get(0).parts.get(1);
                check(inline.substring(part.from,part.to).equals("box"),"keep karaoke offsets");
            }
            check(LyricTranslation.inline("So","so").equals("So") &&
                    LyricTranslation.inline("So",null).equals("So") && LyricTranslation.inline("","Isi").isEmpty(),"no dangling dot");
            LyricTranslation failed=new LyricTranslation(lang,dir,(s,t)->{throw new IOException();});
            check(failed.withBacking(sample,"force",lead,()->true)==lead,"lead survives backing failure");
        }finally{for(File f:dir.listFiles())f.delete();dir.delete();}
        System.out.println("LyricTranslationTest: "+cases+" passed");
    }
}
