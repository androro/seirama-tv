package app.seirama.tv;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;

/** Only numbered image/metadata pairs in the Ambient download directory. Never scans personal photos.
 * Image timestamp = download, metadata timestamp = last use. Prefetch does not count as a play. */
final class AmbientCache {
    static final int[] SIZES={25,50,100,200}, DAYS={7,14,30,0};
    static final int ARTISTS=1, LANDSCAPES=2, ALL=3;
    static final long DAY=86400000L, MB=1024*1024L;
    static final int MAX_FILES=100;
    private static final java.util.regex.Pattern NUMBERED=java.util.regex.Pattern.compile("[0-9]+[.](json|img)");
    final boolean smart;
    final long budget,maxAge;
    AmbientCache(boolean smart,int mb,int days){
        this.smart=smart;budget=mb*MB;maxAge=days==0?Long.MAX_VALUE:days*DAY;
    }
    boolean usable(File image,long now){
        return image.isFile() && image.length()>=1024 && image.length()<=5*MB &&
            now-image.lastModified()<maxAge;
    }
    private static JSONObject read(File file)throws Exception{
        if(file.length()>=16384)throw new IOException();
        return new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
    }
    private static int plays(JSONObject json){return Math.min(28,Math.max(0,json.optInt("plays",0)));}
    static synchronized void store(File dir,AmbientSource.Photo photo,int topic,byte[] bytes)throws Exception{
        File img=new File(dir,photo.id+".img"),meta=new File(dir,photo.id+".json");
        int hits=0;
        if(bytes==null && meta.exists())try{hits=plays(read(meta));}catch(Exception ignored){}
        JSONObject json=photo.json().put("nature",photo.performer.isEmpty()?topic:-1).put("plays",hits);
        if(bytes!=null)AmbientCommons.save(img,bytes);
        AmbientCommons.save(meta,json.toString().getBytes(StandardCharsets.UTF_8));
    }
    static synchronized void played(File dir,long id,String artist){
        File meta=new File(dir,id+".json");
        if(!meta.isFile() || artist.isEmpty())return;
        try{
            JSONObject json=read(meta);
            if(!artist.equalsIgnoreCase(json.optString("performer","")))return;
            json.put("plays",Math.min(28,plays(json)+1));
            AmbientCommons.save(meta,json.toString().getBytes(StandardCharsets.UTF_8));
        }catch(Exception ignored){ /* A cache miss must not interrupt the screensaver. */ }
    }
    private static final class Entry {
        final File meta,image;
        final long bytes,id;
        final String artist;
        final int hits;
        long priority;
        Entry(File dir,File meta)throws Exception{
            this.meta=meta;
            JSONObject o=read(meta);
            id=o.getLong("id");
            if(id<=0 || !meta.getName().equals(id+".json"))throw new IOException();
            image=new File(dir,id+".img");
            artist=o.optString("performer","").trim().toLowerCase(Locale.ROOT);
            bytes=meta.length()+image.length();
            hits=plays(o);priority=meta.lastModified();
        }
        boolean delete(){return (!image.exists() || image.delete()) && meta.delete();}
    }
    private static List<Entry> entries(File dir){
        ArrayList<Entry> list=new ArrayList<>();
        File[] files=dir.listFiles((d,name)->name.endsWith(".json") && NUMBERED.matcher(name).matches());
        if(files!=null)for(File f:files)try{list.add(new Entry(dir,f));}catch(Exception ignored){}
        return list;
    }
    void trim(File dir,long now,long protect){
        synchronized(AmbientCache.class){
            // Most downloads fit. Only parse every credit when we really need to rank entries.
            File[] files=dir.listFiles();
            if(files==null)return;
            int images=0;
            long used=0;
            for(File f:files){
                String name=f.getName();
                if(!NUMBERED.matcher(name).matches())continue;
                if(name.endsWith(".json")){
                    if(!new File(dir,name.replace(".json",".img")).exists() && now-f.lastModified()>60000)f.delete();
                    continue;
                }
                File meta=new File(dir,name.replace(".img",".json"));
                if(!meta.isFile()){
                    if(now-f.lastModified()>60000)f.delete();
                }else if(!usable(f,now)){
                    if(f.delete())meta.delete();
                }else{
                    images++;
                    used+=f.length()+meta.length();
                }
            }
            if(images<=MAX_FILES && used<=budget)return;
            List<Entry> list=entries(dir);
            Map<String,Integer> plays=new HashMap<>();
            for(Iterator<Entry> it=list.iterator();it.hasNext();){
                Entry item=it.next();
                if(!usable(item.image,now)){item.delete();it.remove();continue;}
                if(smart && !item.artist.isEmpty())
                    plays.put(item.artist,Math.min(28,plays.getOrDefault(item.artist,0)+item.hits));
            }
            for(Entry item:list){
                // Each real play adds six hours of priority, capped at seven days. Never extend expiry.
                item.priority+=plays.getOrDefault(item.artist,0)*(DAY/4);
                if(item.id==protect)item.priority=Long.MAX_VALUE;
            }
            list.sort((a,b)->Long.compare(b.priority,a.priority));
            long left=budget;
            int count=0;
            for(Entry item:list){
                if(count>=MAX_FILES || item.bytes>left)item.delete();
                else{left-=item.bytes;count++;}
            }
        }
    }
    static final class Stats {
        int artists,portraits,landscapes;
        long portraitBytes,landscapeBytes;
        int count(){return portraits+landscapes;}
        long bytes(){return portraitBytes+landscapeBytes;}
        static String mb(long bytes){return String.format(Labels.locale,"%.1f MB",bytes/(double)MB);}
        String summary(long limit){
            return count()+Labels.tr(" photos   •   ")+mb(bytes())+" / "+(limit/MB)+" MB"+
                "\n\n"+artists+Labels.tr(" artists   •   ")+portraits+Labels.tr(" photos   •   ")+mb(portraitBytes)+
                "\n"+landscapes+Labels.tr(" landscapes   •   ")+mb(landscapeBytes)+
                Labels.tr("\n\nPersonal and built-in photos excluded.");
        }
    }
    static synchronized Stats stats(File dir){
        Stats stats=new Stats();
        Set<String> artists=new HashSet<>();
        for(Entry e:entries(dir)){
            if(!e.image.isFile())continue;
            if(e.artist.isEmpty()){stats.landscapes++;stats.landscapeBytes+=e.bytes;}
            else{stats.portraits++;stats.portraitBytes+=e.bytes;artists.add(e.artist);}
        }
        stats.artists=artists.size();
        return stats;
    }
    static synchronized int clear(File dir,int type){
        int count=0;
        for(Entry e:entries(dir)){
            int group=e.artist.isEmpty()?LANDSCAPES:ARTISTS;
            if((type&group)!=0 && e.delete())count++;
        }
        if(type==ALL){
            // Full cleanup also covers incomplete records left by interrupted downloads.
            File[] files=dir.listFiles();
            if(files!=null)for(File f:files)
                if(f.isFile() && NUMBERED.matcher(f.getName()).matches() && f.delete() && f.getName().endsWith(".img"))count++;
        }
        return count;
    }
}
