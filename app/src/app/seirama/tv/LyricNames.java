package app.seirama.tv;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import static app.seirama.tv.LyricProvider.*;

/** Alternate spellings of the same metadata. Never transliterate the lyric text. */
final class LyricNames {
    private static final Pattern KANA=Pattern.compile("[ぁ-ゖァ-ヺ]");
    private static final Pattern HAN=Pattern.compile("[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]");
    private static final Pattern HANGUL=Pattern.compile("[가-힣ᄀ-ᇿ]");
    private static final Pattern BRACKETS=Pattern.compile("^(.+?)\\s*[\\[(【]([^()\\[\\]【】]+)[\\])】]$");
    private static final Pattern DASH=Pattern.compile("\\s+[-–—]\\s+");
    // Kanji have multiple readings. Limit local readings to whole words only.
    private static final String[][] READINGS={
            {"花火","Hanabi"},{"桜","Sakura"},{"夜空","Yozora"},{"春","Haru"},{"夏","Natsu"},
            {"秋","Aki"},{"冬","Fuyu"},{"光","Hikari"},{"雨","Ame"},{"雪","Yuki"},{"夢","Yume"},
            {"東京","Tokyo"},{"空","Sora"},{"海","Umi"},{"花","Hana"},{"月","Tsuki"}
    };
    private static final String[][] NAMES={
            {"米津玄師","Kenshi Yonezu","Yonezu Kenshi","米津 玄師"},
            {"バックナンバー","back number"},{"宇多田ヒカル","Hikaru Utada","Utada Hikaru"},
            {"藤井風","Fujii Kaze","Kaze Fujii"},{"あいみょん","Aimyon"},
            {"방탄소년단","BTS"},{"아이유","IU"},{"블랙핑크","BLACKPINK"},
            {"트와이스","TWICE"},{"뉴진스","NewJeans"},{"세븐틴","SEVENTEEN"},
            {"周杰倫","Jay Chou","周杰伦","Zhou Jie Lun"},{"林俊傑","JJ Lin","林俊杰","Lin Jun Jie"},
            {"鄧紫棋","G.E.M.","邓紫棋"},{"陳奕迅","Eason Chan","陈奕迅"},
            {"王菲","Faye Wong"},{"五月天","Mayday"}
    };
    static String clean(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ");
    }
    static String fold(String s){
        String decomposed=Normalizer.normalize(clean(s),Normalizer.Form.NFD);
        String latin=decomposed.replaceAll("(?<=[a-zA-Z])\\p{M}+","");
        return normal(Normalizer.normalize(latin,Normalizer.Form.NFC)).replace(" ","");
    }
    private static boolean east(String s){
        return KANA.matcher(s).find() || HAN.matcher(s).find() || HANGUL.matcher(s).find();
    }
    private static boolean pair(String a,String b){
        if(a.isEmpty() || b.isEmpty() || east(a)==east(b))return false;
        String latin=east(a)?b:a;
        return latin.matches(".*[a-zA-Z].*") && !east(latin) && !version(a+" "+b);
    }
    static String[] split(String text){
        String s=clean(text);
        Matcher m=BRACKETS.matcher(s);
        String[] parts=m.matches()?new String[]{m.group(1).trim(),m.group(2).trim()}:DASH.split(s,3);
        if(parts.length==2 && pair(parts[0],parts[1]))return parts;
        if(parts.length>1 || !east(s) || s.matches(".*[()\\[\\]【】].*"))return null;
        // Accept a single script boundary between whole words, in either order.
        int cut=-1;
        for(int i=0;i<s.length();i++)if(s.charAt(i)==' ' &&
                east(s.substring(i-1,i))!=east(s.substring(i+1,i+2))){
            if(cut!=-1)return null;
            cut=i;
        }
        if(cut<0)return null;
        String a=s.substring(0,cut), b=s.substring(cut+1);
        return pair(a,b)?new String[]{a,b}:null;
    }
    static String bilingual(String single,String full){
        String[] parts=split(full);
        if(parts==null || !fold(parts[0]).equals(fold(single)) && !fold(parts[1]).equals(fold(single)))return "";
        return east(parts[0])?parts[1]+" "+parts[0]:parts[0]+" "+parts[1];
    }
    private static void add(Set<String> names,String name){
        name=clean(name);
        if(!name.isEmpty() && name.length()<=300)names.add(name);
    }
    private static void roman(Set<String> names,String rule,String value){
        String raw=ScriptReader.convert(rule,value);
        if(raw.isEmpty() || east(raw))return;
        String reading=Normalizer.normalize(raw,Normalizer.Form.NFD).replaceAll("\\p{M}+","");
        if(rule.equals("Hangul-Latin"))add(names,reading.replaceAll("(?<=[aeiou])l(?=[aeiou])","r"));
        add(names,reading);
        add(names,reading.replace(" ","").replace("-","").replace("'",""));
    }
    static List<String> variants(String input,boolean artist){
        LinkedHashSet<String> names=new LinkedHashSet<>();
        String s=clean(input);
        add(names,s);
        String[] parts=split(s);
        if(parts!=null){
            add(names,parts[0]);add(names,parts[1]);
            s=east(parts[0])?parts[0]:parts[1];
        }
        if(artist){
            String key=fold(s);
            for(String[] group:NAMES)for(String alias:group)if(fold(alias).equals(key)){
                Collections.addAll(names,group);
                return new ArrayList<>(names);
            }
        }else for(String[] reading:READINGS){
            if(s.equals(reading[0]) || s.equalsIgnoreCase(reading[1]))Collections.addAll(names,reading);
        }
        if(KANA.matcher(s).find() && !HAN.matcher(s).find()){
            roman(names,"Hiragana-Katakana; Katakana-Latin",s);
            add(names,ScriptReader.convert("Katakana-Hiragana",s));
            add(names,ScriptReader.convert("Hiragana-Katakana",s));
        }else if(HANGUL.matcher(s).find()){
            roman(names,"Hangul-Latin",s);
        }else if(HAN.matcher(s).find() && !KANA.matcher(s).find()){
            add(names,ScriptReader.convert("Traditional-Simplified",s));
            add(names,ScriptReader.convert("Simplified-Traditional",s));
            roman(names,"Han-Latin",s);
        }
        return new ArrayList<>(names);
    }
    static final class Plan {
        final List<String> titles,artists;
        final Set<String> titleKeys=new HashSet<>(),artistKeys=new HashSet<>();
        final String title,artist;
        Plan(String title,String artist){
            this.title=title;this.artist=artist;
            titles=variants(title,false);artists=variants(artist,true);
            for(String t:titles)titleKeys.add(fold(t));
            for(String a:artists)artistKeys.add(fold(a));
        }
        boolean artistMatches(String other){
            if(fold(other).isEmpty())return false;
            if(artistKeys.contains(fold(other)))return true;
            String[] parts=split(other);
            if(parts==null)return false;
            // Both halves of an artist pair must agree when we know both spellings.
            boolean knownLatin=false,knownEast=false;
            for(String a:artists)if(east(a))knownEast=true;else knownLatin=true;
            boolean left=artistKeys.contains(fold(parts[0])),right=artistKeys.contains(fold(parts[1]));
            return knownLatin && knownEast?left && right:left || right;
        }
        boolean titleMatches(String other){
            if(fold(other).isEmpty())return false;
            if(titleKeys.contains(fold(other)))return true;
            String[] parts=split(other);
            return parts!=null && (titleKeys.contains(fold(parts[0])) || titleKeys.contains(fold(parts[1])));
        }
        String alternate(String other){
            for(String name:titles){
                String combined=bilingual(name,other);
                if(!combined.isEmpty())return combined;
            }
            return bilingual(other,title);
        }
        // Limit network attempts. The returned rows are matched against all spellings,
        // so punctuation and both title orders don't each need their own request.
        List<String[]> searches(boolean metadata){
            List<String[]> list=new ArrayList<>();
            if(titles.isEmpty() || artists.isEmpty() || version(title))return list;
            String t=titles.get(0),a=artists.get(0);
            if(metadata)list.add(new String[]{t,a});
            String altArtist=artists.size()>1?artists.get(1):a;
            if(titles.size()>1){
                String alt=titles.get(1);
                if(east(t))for(String candidate:titles)if(!east(candidate)){alt=candidate;break;}
                list.add(new String[]{alt,east(a)?altArtist:a});
                if(!a.equals(altArtist))list.add(new String[]{alt,east(a)?a:altArtist});
            }
            for(int i=1;i<titles.size();i++){
                String next=titles.get(i);
                if(list.stream().noneMatch(q->q[0].equals(next)))list.add(new String[]{next,a});
            }
            if(!a.equals(altArtist))list.add(new String[]{t,altArtist});
            for(int i=2;i<artists.size();i++)list.add(new String[]{t,artists.get(i)});
            return list;
        }
    }
}
