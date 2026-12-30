package app.seirama.tv;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import static app.seirama.tv.WidgetText.Song;

/** Private, replaceable cache shared by the home and dream processes. No network credentials. */
final class LyricCache {
    private static final int OLD=0x4c594302, MAGIC=0x4c594303, MAX=1024*1024;
    private static final long DAY=86400000L;
    final List<Song> songs=new ArrayList<>();
    final Map<Integer,String> labels=new HashMap<>();
    private static int count(DataInputStream in,int max)throws IOException{
        int n=in.readInt();
        if(n<0 || n>max)throw new IOException();
        return n;
    }
    private static void readParts(DataInputStream in,Karaoke.Row row,int length)throws IOException{
        int parts=count(in,513);
        for(int j=0;j<parts;j++){
            int start=count(in,length),end=count(in,length);
            long from=in.readLong(),to=in.readLong();
            if(start>=end || from<0 || j>0 && from<row.parts.get(j-1).start)throw new IOException();
            row.parts.add(new Karaoke.Part(start,end,from,to));
        }
    }
    private static Song readSong(DataInputStream in,boolean old)throws IOException{
        int id=count(in,LyricProvider.NAMES.length-1);
        if(id==0)throw new IOException();
        String key=in.readUTF(),credit=in.readUTF();
        int n=count(in,1501);
        TreeMap<Long,Karaoke.Row> rows=new TreeMap<>();
        for(int i=0;i<n;i++){
            Karaoke.Row row=new Karaoke.Row(in.readLong(),in.readLong());
            String text=in.readUTF();
            row.text.append(text);
            row.second=in.readBoolean();row.backing=in.readUTF();row.parallel=in.readUTF();
            readParts(in,row,text.length());
            // Refresh only legacy entries that lost background timing during parsing.
            if(old && !row.backing.isEmpty())throw new IOException();
            int voices=old?0:count(in,Karaoke.Row.MAX_VOICES);
            for(int j=0;j<voices;j++){
                int offset=count(in,row.backing.length()),len=count(in,row.backing.length()-offset);
                Karaoke.Row voice=new Karaoke.Row(in.readLong(),in.readLong());
                voice.text.append(row.backing,offset,offset+len);
                readParts(in,voice,len);
                row.attach(voice,offset);
            }
            rows.put(row.start,row);
        }
        Song s=new Song(rows);
        if(n==0){
            int plain=count(in,1501);
            for(int i=0;i<plain;i++)s.lines.add(in.readUTF());
        }
        if(!LyricProvider.hasText(s))throw new IOException();
        s.provider=id;s.id=key;s.source=LyricProvider.NAMES[id];s.credit=credit;
        int links=count(in,20);
        for(int j=0;j<links;j++)s.links.put(in.readUTF(),in.readUTF());
        return s;
    }
    private static void writeParts(DataOutputStream out,Karaoke.Row row)throws IOException{
        out.writeInt(row.parts.size());
        for(Karaoke.Part part:row.parts){
            out.writeInt(part.from);out.writeInt(part.to);out.writeLong(part.start);out.writeLong(part.end);
        }
    }
    private static void writeSong(DataOutputStream out,Song s)throws IOException{
        out.writeInt(s.provider);out.writeUTF(s.id);out.writeUTF(s.credit);
        out.writeInt(s.rows.size());
        for(Karaoke.Row row:s.rows){
            out.writeLong(row.start);out.writeLong(row.end);out.writeUTF(row.text.toString());
            out.writeBoolean(row.second);out.writeUTF(row.backing);out.writeUTF(row.parallel);
            writeParts(out,row);
            out.writeInt(row.voices.size());
            for(Karaoke.Row voice:row.voices){
                out.writeInt(voice.voiceOffset);out.writeInt(voice.text.toString().trim().length());
                out.writeLong(voice.start);out.writeLong(voice.end);
                writeParts(out,voice);
            }
        }
        if(s.rows.isEmpty()){
            out.writeInt(s.lines.size());
            for(String line:s.lines)out.writeUTF(line);
        }
        out.writeInt(s.links.size());
        for(Map.Entry<String,String> e:s.links.entrySet()){out.writeUTF(e.getKey());out.writeUTF(e.getValue());}
    }
    static LyricCache load(File file,long now){
        if(!file.isFile() || file.length()>MAX)return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            int version=in.readInt();
            if(version!=MAGIC && version!=OLD)return null;
            long age=now-in.readLong();
            if(age<0 || age>=in.readLong())return null;
            LyricCache cache=new LyricCache();
            int songs=count(in,32);
            if(songs==0)return null;
            for(int i=0;i<songs;i++)cache.songs.add(readSong(in,version==OLD));
            int labels=count(in,LyricProvider.NAMES.length);
            for(int i=0;i<labels;i++)cache.labels.put(in.readInt(),in.readUTF());
            if(in.read()!=-1)return null;
            SmartCache.hit(file);
            return cache;
        }catch(IOException | RuntimeException ignored){return null;}
    }
    static void save(File file,long now,List<Song> songs,Map<Integer,String> labels){
        if(songs.isEmpty() || songs.size()>32)return;
        File dir=file.getParentFile(),temp=null;
        try{
            if(!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory())return;
            temp=File.createTempFile("lyr",".tmp",dir);
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
                out.writeInt(MAGIC);out.writeLong(now);
                out.writeLong(SaverCue.timed(songs)==null?DAY/24:7*DAY);
                out.writeInt(songs.size());
                for(Song s:songs)writeSong(out,s);
                out.writeInt(labels.size());
                for(Map.Entry<Integer,String> e:labels.entrySet()){out.writeInt(e.getKey());out.writeUTF(e.getValue());}
            }
            if(temp.length()>MAX)return;
            Files.move(temp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            temp=null;
            File[] entries=dir.listFiles((d,name)->name.endsWith(".lyr"));
            SmartCache.trim(entries,now,8L*MAX,64,7*DAY,1,MAX,SmartCache.enabled);
        }catch(IOException | RuntimeException ignored){
            // A full or cleared cache must never block playback.
        }finally{if(temp!=null)temp.delete();}
    }
}
