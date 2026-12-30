package app.seirama.tv;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Text-only timing formats. Offsets are UTF-16 indices into exactly the string shaped by StaticLayout. */
final class Karaoke {
    static final int MAX=512*1024;
    static final int PLAIN=0, LINE=1, WORD=2, SYLLABLE=3;
    static final String[] LABEL=Labels.options(new String[]{Labels.key("Text"),Labels.key("By line"),Labels.key("By word"),Labels.key("By syllable")});
    static long position(long pos,int offset){return pos<0?-1:Math.max(0,pos+offset);}
    // A small ease at either end preserves the timing and midpoint of every syllable.
    static float sweep(long pos,long start,long end){
        float t=Math.max(0,Math.min(1,(pos-start)/(float)Math.max(1,end-start)));
        return t+.22f*(t*t*(3-2*t)-t);
    }
    static final class Part {
        final int from,to;
        final long start,end;
        Part(int a,int b,long s,long e){from=a;to=b;start=s;end=e;}
    }
    static final class Row {
        final StringBuilder text=new StringBuilder();
        final ArrayList<Part> parts=new ArrayList<>();
        long start,end;
        boolean second;
        String backing="",parallel="";
        // A voice owns its own clock and local UTF-16 offsets, even when two voices overlap.
        static final int MAX_VOICES=8;
        private static final String SEPARATOR="  ·  ";
        List<Row> voices=Collections.emptyList();
        int voiceOffset;
        int backing(String value){
            value=value.trim();
            int offset=backing.isEmpty()?0:backing.length()+SEPARATOR.length();
            if(value.isEmpty() || offset+value.length()>2048)return -1;
            backing+=backing.isEmpty()?value:SEPARATOR+value;
            return offset;
        }
        void attach(Row voice,int offset){
            if(offset<0 || voice.parts.isEmpty() || voices.size()>=MAX_VOICES)return;
            if(voices.isEmpty())voices=new ArrayList<>();
            voice.voiceOffset=offset;
            voices.add(voice);
        }
        void addVoice(Row voice){
            int offset=backing(voice.text.toString());
            if(voice.start<0 && !voice.parts.isEmpty())voice.start=voice.parts.get(0).start;
            attach(voice,offset);
        }
        void mergeVoices(Row other){
            int base=backing(other.backing);
            if(base>=0)for(Row voice:other.voices)attach(voice,base+voice.voiceOffset);
        }
        long displayEnd(long limit){
            if(end<=start)return limit;
            long last=end;
            for(int i=0;i<voices.size();i++){
                Row v=voices.get(i);
                Part tail=v.parts.get(v.parts.size()-1);
                long stop=tail.end>tail.start?tail.end:v.end>tail.start?v.end:tail.start+550;
                if(stop<86400000)last=Math.max(last,stop);
            }
            return Math.min(limit,last);
        }
        Row(long s,long e){start=s;end=e;}
        void add(String str,long s,long e){
            if(text.length()+str.length()>2048 || parts.size()>512)throw new IllegalArgumentException();
            int a=text.length();
            if(a==0)str=str.replaceFirst("^\\s+","");
            text.append(str);
            int b=text.length();
            while(a<b && Character.isWhitespace(text.charAt(a)))a++;
            while(a<b && Character.isWhitespace(text.charAt(b-1)))b--;
            if(a<b && s>=0 && (parts.isEmpty() || s>=parts.get(parts.size()-1).start))
                parts.add(new Part(a,b,s,e));
        }
        int quality(){
            if(parts.isEmpty())return LINE;
            for(int i=1;i<parts.size();i++){
                int a=parts.get(i).from;
                if(a==parts.get(i-1).to && Character.isLetter(text.charAt(a)) &&
                        Character.isLetter(text.charAt(a-1)))return SYLLABLE;
            }
            return WORD;
        }
        int active(long pos){
            int lo=0,hi=parts.size();
            while(lo<hi){int mid=(lo+hi)>>>1;if(parts.get(mid).start<=pos)lo=mid+1;else hi=mid;}
            return lo-1;
        }
        // A finished cue can remain visible during a rest or while another voice continues.
        boolean finished(long pos,long limit){
            int last=parts.size()-1;
            return last>=0 && pos>=parts.get(last).start && pos>=until(last,limit);
        }
        int voiceEnd(){
            // backing() trims the stored text before adding separators and translations.
            int n=text.length();
            while(n>0 && text.charAt(n-1)<=' ')n--;
            return voiceOffset+n;
        }
        long until(int i,long limit){
            Part p=parts.get(i);
            if(end>start)limit=Math.min(limit,end);
            if(i+1<parts.size())limit=Math.min(limit,parts.get(i+1).start);
            if(p.end>p.start)limit=Math.min(limit,p.end);
            return limit==Long.MAX_VALUE?p.start+550:limit;
        }
    }

    private static final Pattern STAMP=Pattern.compile("\\[(\\d{1,3}:\\d\\d(?:[.:]\\d{1,3})?)\\]");
    private static final Pattern MARK=Pattern.compile("<(\\d{1,3}:\\d\\d(?:\\.\\d{1,3})?)>");
    private static final Pattern QLINE=Pattern.compile("\\[(\\d{1,9}),(\\d{1,9})\\]");
    private static final Pattern QWORD=Pattern.compile("\\((\\d{1,9}),(\\d{1,9})\\)");
    private static long ms(String s){
        if(s==null || s.length()>25)return -1;
        try{
            if(s.endsWith("ms"))return Long.parseLong(s.substring(0,s.length()-2));
            if(s.endsWith("s"))s=s.substring(0,s.length()-1);
            double value=0;
            for(String unit:s.split(":",-1))value=60*value+Double.parseDouble(unit);
            return value>=0 && value<86400?Math.round(value*1000):-1;
        }catch(NumberFormatException e){return -1;}
    }
    private static void put(TreeMap<Long,Row> map,Row r){
        if(r.start<0 && !r.parts.isEmpty())r.start=r.parts.get(0).start;
        if(r.start<0 || r.start>=86400000 || map.size()>=1500)return;
        if(!r.parts.isEmpty())r.start=Math.min(r.start,r.parts.get(0).start);
        Row other=map.get(r.start);
        if(other!=null && other.second!=r.second){
            Row main=r.second?other:r,duet=r.second?r:other;
            main.parallel=duet.text.toString().trim();
            main.mergeVoices(duet);
            map.put(r.start,main);
        }else if(other==null || other.quality()<r.quality())map.put(r.start,r);
    }
    static TreeMap<Long,Row> lrc(String input){
        TreeMap<Long,Row> rows=new TreeMap<>();
        if(input.length()>MAX)return rows;
        int total=0;
        for(String raw:input.split("\\r?\\n",1501)){
            if(raw.length()>4096)continue;
            Matcher stamps=STAMP.matcher(raw);
            String line=stamps.replaceAll("").trim();
            stamps.reset();
            long first=-1;
            while(stamps.find() && rows.size()<1500){
                if((total+=raw.length())>MAX*2)return rows;
                String time=stamps.group(1);
                int colon=time.lastIndexOf(':');
                if(colon!=time.indexOf(':'))time=time.substring(0,colon)+"."+time.substring(colon+1);
                long at=ms(time);
                if(first<0)first=at;
                Row r=new Row(at,-1);
                Matcher m=MARK.matcher(line);
                int cursor=0;long previous=-1;
                while(m.find()){
                    long next=ms(m.group(1))+at-first;
                    r.add(line.substring(cursor,m.start()),previous,next);
                    previous=next;cursor=m.end();
                }
                if(cursor==line.length() && previous>at)r.end=previous;
                r.add(line.substring(cursor),previous,-1);
                put(rows,r);
            }
        }
        return rows;
    }
    private static long number(Matcher m,int group){return Long.parseLong(m.group(group));}
    static TreeMap<Long,Row> qrc(String body){
        TreeMap<Long,Row> rows=new TreeMap<>();
        if(body.length()>MAX)return rows;
        Matcher line=QLINE.matcher(body);
        int cursor=0;
        Row r=null;
        while(line.find() && rows.size()<1500){
            if(r!=null)qwords(rows,r,body.substring(cursor,line.start()));
            long at=number(line,1);
            r=new Row(at,at+number(line,2));
            cursor=line.end();
        }
        if(r!=null)qwords(rows,r,body.substring(cursor));
        return rows;
    }
    private static void qwords(TreeMap<Long,Row> rows,Row r,String input){
        Matcher m=QWORD.matcher(input);
        int cursor=0;
        while(m.find()){
            long at=number(m,1);
            r.add(input.substring(cursor,m.start()),at,at+number(m,2));
            cursor=m.end();
        }
        if(!r.parts.isEmpty())put(rows,r);
    }
    static TreeMap<Long,Row> xml(String input)throws Exception{
        if(input.length()>MAX || input.contains("<!DOCTYPE") || input.contains("<!ENTITY"))throw new IOException();
        TreeMap<Long,Row> rows=new TreeMap<>();
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.newSAXParser().parse(new InputSource(new StringReader(input)),new DefaultHandler(){
            int depth,skip,span,bg,voiceSpan;
            String firstAgent;
            final StringBuilder voiceChunk=new StringBuilder();
            Row voice;
            long voiceStart,voiceEnd;
            final ArrayList<Row> separate=new ArrayList<>();
            Row row;
            long a,b;
            final StringBuilder chunk=new StringBuilder();
            public InputSource resolveEntity(String pub,String sys)throws SAXException{throw new SAXException("entity");}
            private void flush(){
                if(row!=null && chunk.length()>0){
                    String s=chunk.toString().replaceAll("\\s+"," ");
                    if(span!=0 || !s.trim().isEmpty() || chunk.indexOf("\n")<0)row.add(s,span==0?-1:a,b);
                }
                chunk.setLength(0);
            }
            private void flushVoice(){
                if(voiceChunk.length()==0)return;
                String s=voiceChunk.toString().replaceAll("\\s+"," ");
                if(voice.text.length()+s.length()<=2048 && voice.parts.size()<513 &&
                        (voiceSpan!=0 || !s.trim().isEmpty() || voiceChunk.indexOf("\n")<0))
                    voice.add(s,voiceSpan==0?-1:voiceStart,voiceEnd);
                voiceChunk.setLength(0);
            }
            private long end(Attributes attr,long start){
                long end=ms(attr.getValue("end")),dur=ms(attr.getValue("dur"));
                return end<0 && dur>0 && start>=0?start+dur:end;
            }
            public void startElement(String uri,String local,String name,Attributes attr)throws SAXException{
                if(++depth>48)throw new SAXException("depth");
                if(skip!=0)return;
                String tag=name.substring(name.indexOf(':')+1);
                if("Lyric_1".equals(tag) && attr.getValue("LyricContent")!=null){
                    rows.putAll(qrc(attr.getValue("LyricContent")));return;
                }
                String role=attr.getValue("ttm:role");
                if("head".equals(tag) || "x-translation".equals(role)
                        || "x-roman".equals(role)){skip=depth;return;}
                long start=ms(attr.getValue("begin"));
                if(bg!=0){
                    if("span".equals(tag) && start>=0 && voiceSpan==0){
                        flushVoice();voiceSpan=depth;voiceStart=start;voiceEnd=end(attr,start);
                    }else if("br".equals(tag))voiceChunk.append(' ');
                    return;
                }
                if("x-bg".equals(role)){
                    if("p".equals(tag))row=new Row(start,end(attr,start));
                    if(row==null){skip=depth;return;}
                    flush();voice=new Row(start,end(attr,start));voiceChunk.setLength(0);
                    voiceSpan=0;bg=depth;return;
                }
                if("p".equals(tag)){
                    row=new Row(start,end(attr,start));span=0;chunk.setLength(0);
                    String agent=attr.getValue("ttm:agent");
                    if(agent!=null && !agent.isEmpty()){
                        if(firstAgent==null)firstAgent=agent;
                        row.second=!firstAgent.equals(agent);
                    }
                }else if(row!=null && "span".equals(tag) && start>=0 && span==0){
                    flush();span=depth;a=start;b=end(attr,a);
                }else if(row!=null && "br".equals(tag))chunk.append(' ');
            }
            public void characters(char[] ch,int start,int len)throws SAXException{
                if(row==null || skip!=0)return;
                if(bg!=0){
                    if(voiceChunk.length()+len>4096)throw new SAXException("long backing");
                    voiceChunk.append(ch,start,len);return;
                }
                if(chunk.length()+len>4096)throw new SAXException("long line");
                chunk.append(ch,start,len);
            }
            public void endElement(String uri,String local,String name){
                if(skip!=0){if(depth==skip)skip=0;}
                else if(bg!=0){
                    if(depth==voiceSpan){flushVoice();voiceSpan=0;}
                    else if(depth==bg){
                        flushVoice();
                        if("p".equals(name)||name.endsWith(":p")){
                            if(voice.start<0 && !voice.parts.isEmpty())voice.start=voice.parts.get(0).start;
                            separate.add(voice);row=null;
                        }else row.addVoice(voice);
                        voice=null;bg=0;
                    }
                }
                else if(span==depth){flush();span=0;}
                else if(row!=null && ("p".equals(name)||name.endsWith(":p"))){
                    flush();put(rows,row);row=null;
                }
                depth--;
            }
            public void endDocument(){
                for(Row bgRow:separate){
                    java.util.Map.Entry<Long,Row> lead=rows.floorEntry(bgRow.start);
                    if(lead!=null && bgRow.start-lead.getKey()<10000)
                        lead.getValue().addVoice(bgRow);
                }
            }
        });
        return rows;
    }
}
