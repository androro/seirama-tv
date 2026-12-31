package app.seirama.tv;

import java.io.*;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Pronunciation only. The original strings and all karaoke offsets stay unchanged. */
final class LatinReadings {
    interface Assets { InputStream open(String name)throws IOException; }
    private static final Pattern KANA=Pattern.compile("[ぁ-ゖァ-ヺ]");
    private static final Pattern JAPANESE=Pattern.compile("[ぁ-ゖァ-ヺー々〆ヶ\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]+");
    private static final Pattern KOREAN=Pattern.compile("[가-힣]+");
    private static final Pattern LETTERS=Pattern.compile("[\\p{L}\\p{M}]+");
    private static final Pattern HAN=Pattern.compile("[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]");
    private final Assets assets;
    private SoftReference<JapaneseReader> dictionary=new SoftReference<>(null);
    private LetterTable letters;

    LatinReadings(Assets assets){this.assets=assets;}
    // Called on the same serial worker as lines(). The rendered readings are independent.
    void trim(){
        dictionary.clear();
        letters=null;
    }
    private JapaneseReader dictionary()throws IOException{
        JapaneseReader reader=dictionary.get();
        if(reader==null){
            try(InputStream in=assets.open("ja.bin")){reader=new JapaneseReader(in);}
            dictionary=new SoftReference<>(reader);
        }
        return reader;
    }
    private static boolean foreign(int cp){
        if(!Character.isLetter(cp))return false;
        Character.UnicodeScript script=Character.UnicodeScript.of(cp);
        return script!=Character.UnicodeScript.LATIN && script!=Character.UnicodeScript.COMMON &&
                script!=Character.UnicodeScript.INHERITED;
    }
    static boolean needed(String s){
        for(int i=0;i<s.length();){
            int cp=s.codePointAt(i);
            if(foreign(cp))return true;
            i+=Character.charCount(cp);
        }
        return false;
    }
    // Use individual letters only for scripts the platform could not transliterate.
    private static final class LetterTable {
        final int[] keys,positions;
        final byte[] data;
        LetterTable(InputStream source)throws IOException{
            DataInputStream in=new DataInputStream(source);
            int count=in.readInt(),size=in.readInt();
            if(count<1 || count>200000 || size<1 || size>2000000)throw new IOException();
            keys=new int[count];positions=new int[count];data=new byte[size];in.readFully(data);
            for(int i=0,p=0;i<count;i++){
                keys[i]=((data[p]&255)<<24)|((data[p+1]&255)<<16)|((data[p+2]&255)<<8)|(data[p+3]&255);
                positions[i]=p+4;
                p+=5+(data[p+4]&255);
            }
        }
        String get(int cp){
            int k=Arrays.binarySearch(keys,cp);
            if(k<0)return "";
            int offset=positions[k];
            return new String(data,offset+1,data[offset]&255,StandardCharsets.US_ASCII);
        }
    }
    private String fallback(String input)throws IOException{
        if(!needed(input))return input;
        if(letters==null)try(InputStream in=assets.open("letters.bin")){letters=new LetterTable(in);}
        StringBuilder out=new StringBuilder();
        for(int i=0;i<input.length();){
            int cp=input.codePointAt(i);
            if(foreign(cp)){
                String text=letters.get(cp);
                if(text.isEmpty())out.appendCodePoint(cp);else out.append(text);
            }else out.appendCodePoint(cp);
            i+=Character.charCount(cp);
        }
        return out.toString();
    }
    private static String convert(String rule,String text){
        try{
            String result=ScriptReader.convert(rule,text);
            return result==null || result.trim().isEmpty()?text:result;
        }catch(RuntimeException unavailable){return text;}
    }
    private static String replace(String input,Pattern pattern,java.util.function.Function<String,String> convert){
        Matcher match=pattern.matcher(input);
        StringBuilder out=new StringBuilder();
        int at=0;
        while(match.find()){
            out.append(input,at,match.start());
            if(match.start()>0 && Character.isLetterOrDigit(input.codePointBefore(match.start())))out.append(' ');
            out.append(convert.apply(match.group()));
            at=match.end();
            if(at<input.length() && Character.isLetterOrDigit(input.codePointAt(at)))out.append(' ');
        }
        return out.append(input,at,input.length()).toString();
    }
    private String read(String input,JapaneseReader reader)throws IOException{
        String s=Normalizer.normalize(input,Normalizer.Form.NFKC);
        s=replace(s,JAPANESE,part->{
            if(reader!=null){
                String kana=reader.kana(part);
                return convert("Hiragana-Katakana; Katakana-Latin",kana);
            }
            if(KANA.matcher(part).find())return convert("Hiragana-Katakana; Katakana-Latin",part);
            return convert("Han-Latin",part);
        });
        s=replace(s,KOREAN,part->convert("Hangul-Latin",part).replaceAll("(?<=[aeiou])l(?=[aeiou])","r"));
        if(needed(s))s=replace(s,LETTERS,part->needed(part)?convert("Any-Latin",part):part);
        s=fallback(s).replaceAll("\\s+"," ").trim();
        return s.equalsIgnoreCase(input.trim()) || s.isEmpty()?null:s;
    }
    private static String simplified(String input){
        String s=Normalizer.normalize(input,Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        return s.replaceAll("[^a-z0-9]","");
    }
    String[] lines(List<String> original,String hint,java.util.function.BooleanSupplier current){
        String[] output=new String[original.size()];
        boolean japanese=KANA.matcher(hint).find();
        boolean hasHan=false;
        for(String row:original){
            if(KANA.matcher(row).find())japanese=true;
            if(HAN.matcher(row).find())hasHan=true;
        }
        // Keep a strong reference while working on one song only.
        JapaneseReader reader=null;
        if(japanese && (hasHan || original.stream().anyMatch(s->KANA.matcher(s).find()))){
            try{reader=dictionary();}catch(IOException ignored){}
        }
        Map<String,String> known=new HashMap<>();
        for(int i=0;i<original.size();i++){
            if(!current.getAsBoolean())return null;
            String row=original.get(i);
            if(!needed(row))continue;
            if(!known.containsKey(row)){
                try{known.put(row,read(row,reader));}
                catch(IOException | RuntimeException failed){known.put(row,null);}
            }
            String result=known.get(row);
            if(result!=null && i+1<original.size() && !needed(original.get(i+1))
                    && simplified(result).equals(simplified(original.get(i+1))))continue;
            output[i]=result;
        }
        return output;
    }
}
