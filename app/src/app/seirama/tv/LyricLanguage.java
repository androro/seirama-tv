package app.seirama.tv;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Offline whole-track screen. The provider's detected language is a second check. */
final class LyricLanguage {
    private static final Set<String> LOCAL=new HashSet<>(Arrays.asList(
            "id","in","ind","jv","jw","jav","su","sun","min","ban","mad","ace","bug","bjn",
            "mak","btx","bbc","bts","btd","btm","bew","sas","day","mui","nia","abs","gor","iba","mkn","pmy"));
    private static final Pattern SCRIPT=Pattern.compile("[\u1a00-\u1a1f\u1b00-\u1bff\u1cc0-\u1ccf\ua980-\ua9df\ua930-\ua95f]");
    private static final Set<String> WORDS=new HashSet<>(Arrays.asList((
            "aku saya engkau kamu dirimu kita kalian mereka bersama bagiku dengan karena kenapa mengapa ketika " +
            "untuk tak tidak bukan jangan lagi yang dan atau dari sampai terima kasih hati cintaku cinta rindu " +
            "sudah selalu ingin kalau masih disini kini sungguh tanpa dalam bukan semua kamu hanya sesuatu " +
            "banget nggak enggak gak gue lu gua sama jadi aja buat mau datang pergi rumah kembali pulang " +
            "kowe sliramu ra ora wis aku iki kuwi seng tansah tresno tresna ati tenan ning ninggal lara " +
            "naliko atiku mbok pancen piye kangen marang opo nanging ambyar awakmu takdirku kula sampeyan " +
            "urang abdi anjeun maneh simkuring teu moal teh oge nu nya pisan bogoh ka mah kumaha sok ayeuna " +
            "geulis sim kuring salira teu aya nyeri anjeun nyaah " +
            "denai awak ambo indak uda uni nan urang rancak bana basamo alah batamu jo kampuang pai " +
            "tiang ragane sampun sareng asih tresna bli dados suksma becik puniki ajik ngiring " +
            "au ho dohot ahu holong roha ito tuhan horas ma hita sian sai dung haporsea " +
            "lon gata droeneuh hana nyoe keu geutanyoe nyan kamoe uleu " +
            "seng beta katong ale samua tong kamong tra sa ko kam pu kitong torang ngana deng " +
            "ulun pian kada banar handak gasan lawan hati salira kaule sengko ben engghi katresnan " +
            "adek iyye tabe idi nakke mangga ki ajjari").split(" +")));
    private static final Set<String> STRONG=new HashSet<>(Arrays.asList(
            "kowe","denai","indak","tresno","sliramu","sampeyan","bogoh","nyaah","anjeun",
            "suksma","ragane","kaula","dohot","holong","kamong","katong","geutanyoe","kitong","nggak","cintaku","hatiku"));
    static boolean localCode(String code){
        return code!=null && LOCAL.contains(code.toLowerCase(Locale.ROOT).split("[-_]",2)[0]);
    }
    // Packed rank profiles avoid keeping thousands of small strings in the TV heap.
    private final List<int[]> profiles=new ArrayList<>();
    private final List<String> codes=new ArrayList<>();
    private static int gram(String s,int i){
        return (s.charAt(i)*65599+s.charAt(i+1))*65599+s.charAt(i+2);
    }
    LyricLanguage(InputStream input)throws IOException{
        try(BufferedReader in=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;){
                if(line.length()<5 || line.charAt(3)!='\t')continue;
                String[] parts=line.substring(4).split("\\|");
                int[] values=new int[parts.length];
                for(int i=0;i<parts.length;i++)if(parts[i].length()==3)values[i]=gram(parts[i],0);
                profiles.add(values);
                codes.add(line.substring(0,3));
            }
        }
    }
    boolean local(Collection<String> lines){
        StringBuilder text=new StringBuilder();
        int nonLatin=0,latin=0;
        for(String line:lines){
            if(SCRIPT.matcher(line).find())return true;
            for(int i=0;i<line.length();i++){
                char c=line.charAt(i);
                if(!Character.isLetter(c))continue;
                if(Character.UnicodeScript.of(c)==Character.UnicodeScript.LATIN)latin++;else nonLatin++;
            }
            text.append(line).append(' ');
        }
        if(nonLatin>latin/2 || latin==0)return false;
        String s=Normalizer.normalize(text,Normalizer.Form.NFD).toLowerCase(Locale.ROOT)
                .replaceAll("\\p{M}+","").replaceAll("[^a-z]+"," ").trim();
        if(s.isEmpty())return false;
        String[] words=s.split(" ");
        int hits=0;
        Set<String> distinct=new HashSet<>();
        for(String word:words){
            if(STRONG.contains(word))return true;
            if(WORDS.contains(word)){hits++;distinct.add(word);}
        }
        if(distinct.size()>=2 && hits*10>=words.length || words.length<=3 && hits==words.length)return true;
        if(s.length()<24)return false;
        String padded=" "+s+" ";
        Map<Integer,Integer> counts=new HashMap<>();
        for(int i=0;i+2<padded.length();i++)counts.merge(gram(padded,i),1,Integer::sum);
        double local=0,foreign=0;
        for(int i=0;i<profiles.size();i++){
            int[] profile=profiles.get(i);
            double score=0;
            for(int k=0;k<profile.length;k++){
                Integer n=counts.get(profile[k]);
                if(n!=null)score+=Math.sqrt(n)*(1-.55*k/profile.length);
            }
            if(localCode(codes.get(i)))local=Math.max(local,score);else foreign=Math.max(foreign,score);
        }
        return local>=4 && (local>foreign || hits>=2 && local>foreign*.87);
    }
}
