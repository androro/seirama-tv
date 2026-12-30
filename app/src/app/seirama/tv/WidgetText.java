package app.seirama.tv;

import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Offline calendar and bounded text parsers, independent of the Android UI. */
final class WidgetText {
    static final Locale ID = new Locale("id","ID");
    static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", ID);
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", ID);
    // National holidays only. SKB 1497/2025, 2/2025, 5/2025 and 1205/2026, 3/2026, 2/2026.
    static final TreeMap<LocalDate,String> DAYS = new TreeMap<>();
    static {
        String[] names = {Labels.key("New Year’s Day"), Labels.key("Isra and Mi’raj"), Labels.key("Lunar New Year"), Labels.key("Day of Silence"), Labels.key("Eid al-Fitr"), Labels.key("Eid al-Fitr"),
                Labels.key("Good Friday"), Labels.key("Easter"), Labels.key("Labor Day"), Labels.key("Ascension Day"), Labels.key("Eid al-Adha"), Labels.key("Vesak"),
                Labels.key("Pancasila Day"), Labels.key("Islamic New Year"), Labels.key("Indonesian Independence Day"), Labels.key("Prophet Muhammad’s Birthday"), Labels.key("Christmas")};
        int[] a = {101,116,217,319,321,322,403,405,501,514,527,531,601,616,817,825,1225};
        int[] b = {101,105,206,308,310,311,326,328,501,506,517,520,601,606,817,815,1225};
        for (int i=0;i<names.length;i++) {
            DAYS.put(LocalDate.of(2026,a[i]/100,a[i]%100),names[i]);
            DAYS.put(LocalDate.of(2027,b[i]/100,b[i]%100),names[i]);
        }
        DAYS.put(LocalDate.of(2027,12,26),Labels.key("Isra and Mi’raj"));
    }

    static final class Article {
        String title="", link="", image="", summary="", date="";
        boolean[][] qr;
    }

    static List<Article> articles(String xml) throws Exception {
        if (xml.length()>1000000 || xml.contains("<!DOCTYPE") || xml.contains("<!ENTITY")) throw new IOException();
        List<Article> items=new ArrayList<>();
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.newSAXParser().parse(new InputSource(new StringReader(xml)),new DefaultHandler(){
            Article a;
            int depth;
            StringBuilder text=new StringBuilder();
            @Override public InputSource resolveEntity(String publicId,String systemId) throws SAXException {
                throw new SAXException("External entity");
            }
            @Override public void startElement(String uri,String local,String tag,Attributes att) {
                if (a==null) {
                    if ("item".equals(tag) && items.size()<12) { a=new Article();depth=1; }
                    return;
                }
                if (++depth!=2) return;
                text.setLength(0);
                if ("media:content".equals(tag)) {
                    String src=att.getValue("url");
                    if (src!=null && src.startsWith("https://img.antaranews.com/") && src.length()<600) a.image=src;
                }
            }
            @Override public void characters(char[] s,int start,int len) {
                if (a!=null && depth==2 && text.length()<4096) text.append(s,start,Math.min(len,4096-text.length()));
            }
            @Override public void endElement(String uri,String local,String tag) {
                if (a==null) return;
                if (--depth==0) {
                    if (!a.title.isEmpty() && a.link.startsWith("https://www.antaranews.com/berita/")) items.add(a);
                    a=null;
                } else if (depth==1) {
                    String val=text.toString().trim();
                    if ("title".equals(tag)) a.title=val;
                    if ("link".equals(tag)) a.link=val;
                    if ("pubDate".equals(tag)) a.date=val;
                    if ("description".equals(tag)) a.summary=val.replaceAll("<[^>]*>","").replaceAll("\\s+"," ").trim();
                }
            }
        });
        if (items.isEmpty()) throw new IOException("Empty RSS");
        return items;
    }

    static final class Song {
        final List<String> lines=new ArrayList<>();
        final List<Long> times=new ArrayList<>();
        final List<Karaoke.Row> rows=new ArrayList<>();
        int quality;
        int provider=4;
        String credit="";
        final java.util.LinkedHashMap<String,String> links=new java.util.LinkedHashMap<>();
        String source="LRCLIB",id="";
        Song(String synced,String plain) {
            this(Karaoke.lrc(synced));
            if (times.isEmpty() && plain.length()<=Karaoke.MAX)for (String line:plain.split("\\r?\\n",1501))
                if (!line.trim().isEmpty() && line.length()<=2048) lines.add(line.trim());
        }
        Song(TreeMap<Long,Karaoke.Row> entries){
            for(Karaoke.Row row:entries.values()){
                String line=row.text.toString().trim();
                lines.add(line.isEmpty()?"♪":line);
                times.add(row.start);
                rows.add(row);
                quality=Math.max(quality,row.quality());
            }
        }
        long end(int i){
            long limit=i+1<times.size()?times.get(i+1):Long.MAX_VALUE;
            return rows.get(i).displayEnd(limit);
        }
        int index(long ms) {
            int i=java.util.Collections.binarySearch(times,ms);
            return i>=0?i:-i-2;
        }
    }
    static double rate(long prev,long current,long ms) {
        return prev<0 || current<prev || ms<=0 ? -1 : (current-prev)*8.0/(1000*ms);
    }
}
