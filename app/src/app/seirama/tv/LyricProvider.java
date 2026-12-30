package app.seirama.tv;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/** Stable IDs, including those already stored by previous releases. */
final class LyricProvider {
    static final int LOCAL=1, BETTER=2, PORTATO=3, LRCLIB=4, UNISON=5, BINI=6, RED=7, SPICY=8, LEGATO=9;
    static final int YOUTUBE=10;
    static boolean hasText(WidgetText.Song item){
        for(String line:item.lines)if(!line.trim().isEmpty() && !"♪".equals(line.trim()))return true;
        return false;
    }
    static final String[] NAMES=Labels.options(new String[]{Labels.key("Automatic"),Labels.key("Local file"),"Better Lyrics","Better Lyrics Portato","LRCLIB",
            "Unison","BiniLyrics","LRC.red","Spicy Lyrics","Better Lyrics Legato","YouTube Music"});
    static boolean fallback(int chosen,boolean allowed,int pending,java.util.List<WidgetText.Song> songs,int finished){
        if(chosen!=0 || !allowed || pending!=0 || finished==YOUTUBE)return false;
        for(WidgetText.Song song:songs)if(!song.times.isEmpty() && hasText(song))return false;
        return true;
    }
    static final String DEFAULT="25637894";
    static boolean valid(String s){
        if(s==null || s.length()!=DEFAULT.length())return false;
        for(int i=0;i<DEFAULT.length();i++)if(s.indexOf(DEFAULT.charAt(i))<0)return false;
        return true;
    }
    static String move(String order,int from,int to){
        if(!valid(order))return DEFAULT;
        if(from<0 || to<0 || from>=order.length() || to>=order.length())return order;
        StringBuilder next=new StringBuilder(order);
        next.deleteCharAt(from);next.insert(to,order.charAt(from));
        return next.toString();
    }
    static int rank(WidgetText.Song s,String preferred,String order){
        // Manual preferences break ties only within the same automatic tier.
        int tier=s.times.isEmpty()?0:s.provider==YOUTUBE?1:s.quality==Karaoke.SYLLABLE?3:2;
        int priority=s.provider==LOCAL?9:s.provider==YOUTUBE?0:8-order.indexOf('0'+s.provider);
        return tier*20+(!preferred.isEmpty() && s.id.equals(preferred)?10:priority);
    }
    static String server(String url){
        try{
            URI u=new URI(url);
            if(url.length()>240 || !"https".equalsIgnoreCase(u.getScheme()) || u.getHost()==null ||
                u.getRawUserInfo()!=null || u.getRawQuery()!=null || u.getRawFragment()!=null ||
                u.getPort()>65535 || url.contains("\\") || !u.normalize().equals(u))return "";
            return url.replaceFirst("/+$","");
        }catch(Exception bad){return "";}
    }
    static boolean contact(String s){
        return s.length()<=160 && s.matches("[A-Za-z0-9._+%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    }
    static boolean storage(String url){
        try{
            URI u=new URI(url);
            return "https".equals(u.getScheme()) && u.getRawUserInfo()==null && u.getPort()==-1 &&
                    "lyrics-storage.binimum.org".equalsIgnoreCase(u.getHost()) && !url.contains("\\");
        }catch(Exception bad){return false;}
    }
    private static final Pattern SPACE=Pattern.compile("[^\\p{L}\\p{N}]+");
    static String normal(String s){return SPACE.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();}
    private static final Pattern VERSION=Pattern.compile(
            "(?:^| )(?:live|karaoke|instrumental|inst|remix|acoustic|cover|version|ver|edit|demo|remastered|remaster|sped up|slowed)(?: |$)|カラオケ|ライブ|伴奏|纯音乐|純音樂|现场|現場|翻唱|라이브|커버");
    static boolean version(String name){return VERSION.matcher(normal(name)).find();}
    private static int script(String part){
        boolean latin=false,other=false;
        for(int i=0;i<part.length();){
            int cp=part.codePointAt(i);
            i+=Character.charCount(cp);
            if(!Character.isLetter(cp))continue;
            if(Character.UnicodeScript.of(cp)==Character.UnicodeScript.LATIN)latin=true;
            else other=true;
        }
        return other?(latin?3:2):latin?1:0;
    }
    // Only build a second query from a verified bilingual title. Search Latin first,
    // as some LRCLIB releases use that order without the separator.
    static String bilingualTitle(String title,String candidate){
        String alias=LyricNames.bilingual(title,candidate);
        return alias.isEmpty()?LyricNames.bilingual(candidate,title):alias;
    }
    static boolean sameArtistWithTranslation(String artist,String returned){
        String a=normal(artist),b=normal(returned);
        if(a.isEmpty() || b.isEmpty())return false;
        if(a.equals(b))return true;
        if(!b.startsWith(a+" ") && !b.endsWith(" "+a))return false;
        String extra=b.startsWith(a+" ")?b.substring(a.length()+1):b.substring(0,b.length()-a.length()-1);
        return script(a)*script(extra)==2 && !VERSION.matcher(extra).find();
    }
    static boolean match(String title,String artist,String t,String a,boolean durationKnown){
        String x=normal(artist), y=normal(a);
        if(x.isEmpty() || y.isEmpty())return false;
        String source=normal(title),candidate=normal(t);
        if(source.equals(candidate))return (" "+x+" ").contains(" "+y+" ") || (" "+y+" ").contains(" "+x+" ");
        return durationKnown && x.equals(y) && !bilingualTitle(title,t).isEmpty();
    }
}
