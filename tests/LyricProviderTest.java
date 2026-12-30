package app.seirama.tv;

import java.util.*;
import static app.seirama.tv.LyricProvider.*;
import static app.seirama.tv.WidgetText.Song;
import org.json.JSONObject;

public final class LyricProviderTest {
    static int checks;
    static void check(boolean ok,String note){if(!ok)throw new AssertionError(note);checks++;}
    static List<Song> query(int provider,String... responses)throws Exception{
        Iterator<String> feed=Arrays.asList(responses).iterator();
        List<Song> list=LyricApi.query(provider,"Uji 1","Tim & Co",200,"https://demo.invalid",url->{
            String expected=feed.next();
            check(url.equals(expected),url);
            return feed.next();
        });
        check(!feed.hasNext(),"unread response");
        return list;
    }
    public static void main(String[] args)throws Exception{
        String xml="<tt><p begin='1s' end='3s'><span begin='1s'>Uji </span><span begin='2s'>biru</span></p></tt>";
        String a="Uji+1&artist=Tim+%26+Co&duration=200";
        String u="https://unison.betterlyrics.org/lyrics?song="+a;
        String unison="{\"success\":true,\"data\":{\"videoId\":\"abcd12345\",\"submitter\":{\"displayName\":\"Tester\",\"keyId\":\"test_1\"},\"format\":\"ttml\",\"lyrics\":"+JSONObject.quote(xml)+"}}";
        Song s=query(UNISON,u,unison).get(0);
        check(s.quality==Karaoke.WORD && s.links.size()==2 && s.credit.contains("Tester"),"unison credit");
        check(query(UNISON,u,"{\"success\":false}").isEmpty(),"missing");
        String b="https://lyrics-api.binimum.org/?track="+a, file="https://lyrics-storage.binimum.org/test.ttml";
        String bini="{\"results\":[{\"duration\":180,\"lyricsUrl\":\""+file+"\"},{\"timing_type\":\"word\",\"lyricsUrl\":\""+file+"\"}]}";
        check(query(BINI,b,bini,file,xml).get(0).quality==Karaoke.WORD,"Bini");
        check(query(BINI,b,bini.replace("lyrics-storage.binimum.org","wrong.invalid")).isEmpty(),"foreign URL");
        String r="https://lrc.red/search.json?q=Uji+1+Tim+%26+Co";
        String hits="{\"hits\":[{\"isrc\":\"GB1234567890\",\"title\":\"Uji 1\",\"artist\":\"Tim & Co\",\"duration\":202}]}";
        Song red=query(RED,r,hits,"https://lrc.red/s/GB1234567890.ttml",xml).get(0);
        check(red.links.containsKey("lrc.red"),"red attribution");
        check(query(RED,r,hits.replace("202","209")).isEmpty(),"wrong cut");
        check(query(RED,r,hits.replace("Tim","Team")).isEmpty(),"wrong artist");
        String search="https://demo.invalid/v1/tracks/search?title="+a;
        String id="0123456789012345678901";
        String data="{\"Body\":{\"results\":[{\"id\":\""+id+"\",\"tier\":\"exact\"}]}}";
        String body="{\"Body\":{\"source\":\"spicy_lyrics\",\"UploadAttribution\":{\"Uploader\":{\"username\":\"Demo\",\"url\":\"https://demo.invalid/profile\"}},"
                +"\"Content\":[{\"Lead\":{\"StartTime\":1.5,\"EndTime\":3,\"Syllables\":[{\"Text\":\"Uji\",\"StartTime\":1.5,\"EndTime\":2},{\"Text\":\"coba\",\"StartTime\":2,\"EndTime\":3}]}}]}}";
        Song spicy=query(SPICY,search,data,"https://demo.invalid/v1/lyrics/"+id,body).get(0);
        check(spicy.times.get(0)==1500 && spicy.lines.get(0).equals("Uji coba") && spicy.links.size()==1,"spicy word");
        String voices="\"Background\":[{\"Text\":\"X\"},{\"Syllables\":["
                +"{\"Text\":\"co\",\"StartTime\":1.7,\"EndTime\":2.1,\"IsPartOfWord\":true},"
                +"{\"Text\":\"ba\",\"StartTime\":2.1,\"EndTime\":3.2}]}],";
        Song bg=query(SPICY,search,data,"https://demo.invalid/v1/lyrics/"+id,
                body.replace("\"Lead\":",voices+"\"Lead\":")).get(0);
        Karaoke.Row main=bg.rows.get(0),v=main.voices.get(0);
        check(main.backing.equals("X  ·  coba") && v.voiceOffset==6,"spicy voice placement");
        check(v.parts.size()==2 && v.quality()==Karaoke.SYLLABLE && v.active(2100)==1,"spicy syllables");
        check(v.parts.get(0).start==1700 && bg.end(0)==3200,"spicy backing duration");
        check(query(SPICY,search,data.replace("exact","partial")).isEmpty(),"spicy wrong recording");
        String suffix="getLyrics?s=Uji+1&a=Tim+%26+Co&d=200";
        Song legato=query(LEGATO,"https://api.betterlyrics.org/kugou/"+suffix,"{\"lyrics\":\"[00:03.15]Contoh\"}").get(0);
        check(legato.quality==Karaoke.LINE && legato.times.get(0)==3150,"Legato");
        check(query(BETTER,"https://api.betterlyrics.org/"+suffix,"{\"ttml\":"+JSONObject.quote(xml)+"}").get(0).id.equals("better"),"Better");
        check(query(PORTATO,"https://api.betterlyrics.org/qq/"+suffix,"{\"lyrics\":\"[1000,800]Biru(1000,800)\"}").get(0).quality==Karaoke.WORD,"Portato");
        check(query(LRCLIB,"https://lrclib.net/api/search?track_name=Uji+1&artist_name=Tim+%26+Co",
                "[{\"trackName\":\"Uji 1\",\"artistName\":\"Tim & Co\",\"plainLyrics\":\"contoh\"}]").get(0).quality==0,"lrclib");
        check(valid(DEFAULT) && !valid("25637899"),"unique");
        String moved=move(DEFAULT,1,4);
        check(valid(moved) && moved.charAt(4)=='5' && move(moved,4,1).equals(DEFAULT),"move");
        check(rank(s,"",DEFAULT)>rank(red,"",DEFAULT) && rank(s,"",moved)<rank(red,"",moved),"order");
        check(rank(s,"",DEFAULT)>rank(legato,"",DEFAULT) && rank(s,"",DEFAULT)<rank(legato,legato.id,DEFAULT),"preference");
        check(server("https://demo.invalid/").equals("https://demo.invalid") && server("http://test").isEmpty()
                && server("https://host/?secret=x").isEmpty() && server("https://" + "user:pass@host").isEmpty(),"server");
        check(contact("test+1@example.org") && !contact("a@b") && !contact("test@example.org\nx"),"contact");
        check(new LyricApi.Status(401).label().equals("Akses ditolak") && new LyricApi.Status(429).label().equals("Dibatasi"),"status");
        System.out.println("Providers: "+checks+" checks passed");
    }
}
