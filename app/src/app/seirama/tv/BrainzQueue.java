package app.seirama.tv;

import java.io.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

/** File-backed state shared by the Home and Dream processes. Only accessed from workers.
 * Never hold the file lock during a network request, delay, or image decode. */
final class BrainzQueue {
    static final long TTL=30L*86400000, SPACING=1100;
    static final int LOCAL=1;
    final File directory;
    final boolean cache,rememberEmpty;
    BrainzQueue(File directory,boolean cache){this(directory,cache,true);}
    BrainzQueue(File directory,boolean cache,boolean rememberEmpty){
        this.directory=directory;this.cache=cache;this.rememberEmpty=rememberEmpty;
    }

    /** A single main-thread slot. New metadata replaces the previous request. */
    static final class Pending {
        String key="";
        long stable,after;
        void change(String track,long uptime,boolean delay){
            key=track;stable=uptime+(delay?1200:0);after=0;
        }
        boolean schedule(String track,long until){
            if(track.isEmpty() || !key.equals(track))return false;
            after=Math.max(stable,until);
            return true;
        }
        boolean take(String track,long now,boolean playing){
            if(!playing || after==0 || now<after || !key.equals(track))return false;
            after=0;return true;
        }
    }
    static final class State {
        final int code,failures;
        final long until;
        State(int code,int failures,long until){this.code=code;this.failures=failures;this.until=until;}
        long remaining(long now){return Math.max(0,until-now);}
        String countdown(long now){
            long seconds=(remaining(now)+999)/1000;
            return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
        }
    }
    private interface Task<T>{T run(JSONObject obj)throws Exception;}
    private <T> T access(String name,boolean write,Task<T> task,T fallback){
        synchronized(BrainzQueue.class){
            if(!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory())return fallback;
            File file=new File(directory,"brainz-"+name+".dat");
            try(RandomAccessFile guard=new RandomAccessFile(new File(directory,"brainz.lock"),"rw");
                FileLock lock=guard.getChannel().lock()){
                JSONObject obj=new JSONObject();
                if(file.isFile() && file.length()<1024*1024)try{
                    obj=new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));
                }catch(JSONException malformed){/* Discard corrupt records. */}
                T result=task.run(obj);
                if(write)AmbientCommons.save(file,obj.toString().getBytes(StandardCharsets.UTF_8));
                return result;
            }catch(Exception ignored){return fallback;}
        }
    }
    // Kept separate from positive recording evidence and HTTP cooldowns.
    static final long EMPTY_TTL=86400000L;
    private static void trimMisses(JSONObject data,long now,int cap){
        List<String> keys=new ArrayList<>();
        for(Iterator<String> it=data.keys();it.hasNext();){
            String key=it.next();
            long at=data.optLong(key,-1);
            if(at<0 || at>now || now-at>=EMPTY_TTL)it.remove();
            else keys.add(key);
        }
        if(keys.size()>cap){
            keys.sort(Comparator.comparingLong(k->data.optLong(k)));
            for(int i=0;i<keys.size()-cap;i++)data.remove(keys.get(i));
        }
    }
    boolean missed(String key,long now){
        if(!rememberEmpty || key.isEmpty())return false;
        return access("empty",false,o->{
            long at=o.optLong(key,-1);
            return at>=0 && at<=now && now-at<EMPTY_TTL;
        },false);
    }
    void miss(String key,long now){
        if(rememberEmpty && !key.isEmpty())access("empty",true,o->{
            o.put(key,now);trimMisses(o,now,256);return true;
        },false);
    }
    void forgetMiss(String key){
        if(!key.isEmpty())access("empty",true,o->{o.remove(key);return true;},false);
    }
    int missCount(long now,boolean clear){
        return access("empty",true,o->{trimMisses(o,now,clear?0:256);return o.length();},-1);
    }
    private static State read(JSONObject o){
        return new State(o.optInt("code"),o.optInt("failures"),o.optLong("until"));
    }
    State state(){return access("gate",false,BrainzQueue::read,new State(0,0,0));}
    State reserve(long now){
        return access("gate",true,o->{
            State s=read(o);
            if(s.until>now)return s;
            long next=o.optLong("next");
            if(next>now && next<=now+SPACING)return new State(LOCAL,s.failures,next);
            o.put("next",now+SPACING);
            return new State(0,s.failures,0);
        },new State(LOCAL,0,now+2000));
    }
    void success(long now){
        access("gate",true,o->{
            if(o.optLong("until")<=now)o.put("code",0).put("failures",0).put("until",0);
            return true;
        },false);
    }
    State failed(int code,long now,long retryAt){
        return access("gate",true,o->{
            State before=read(o);
            if(before.until>now && retryAt<=before.until)return before;
            int step=before.until>now?before.failures:Math.min(3,before.failures+1);
            long delay=step==1?120000:step==2?300000:600000;
            o.put("failures",step).put("code",code).put("until",Math.max(now+delay,retryAt));
            return read(o);
        },new State(code,1,Math.max(now+120000,retryAt)));
    }
    static boolean fresh(JSONObject entry,long now){
        if(entry==null)return false;
        long stamp=entry.optLong("at",-1);
        return stamp>=0 && stamp<=now && now-stamp<TTL;
    }
    private static void prune(JSONObject o,long now){
        List<String> keys=new ArrayList<>();
        for(Iterator<String> it=o.keys();it.hasNext();){
            String key=it.next();
            if(!fresh(o.optJSONObject(key),now))it.remove();
            else keys.add(key);
        }
        // Bound disk and parse cost even for albums with hundreds of editions.
        List<String> albums=new ArrayList<>();
        for(String key:keys)if(key.startsWith("d"))albums.add(key);
        if(albums.size()>64){
            albums.sort(Comparator.comparingLong(k->o.optJSONObject(k).optLong("at")));
            for(int i=0;i<albums.size()-64;i++){o.remove(albums.get(i));keys.remove(albums.get(i));}
        }
        if(keys.size()>384){
            keys.sort(Comparator.comparingLong(k->o.optJSONObject(k).optLong("at")));
            for(int i=0;i<keys.size()-384;i++)o.remove(keys.get(i));
        }
    }
    String recording(String key,long now){
        if(!cache)return "";
        return access("ids",false,o->{
            JSONObject entry=o.optJSONObject("r"+key);
            if(!fresh(entry,now))return "";
            String id=entry.optString("id","");
            return ArtistMatch.validId(id)?id:"";
        },"");
    }
    void remember(String key,String id,long now){
        if(!cache || !ArtistMatch.validId(id) || !key.matches("[a-f0-9]{1,16}"))return;
        access("ids",true,o->{
            o.put("r"+key,new JSONObject().put("id",id).put("at",now));prune(o,now);return true;
        },false);
    }
    void remember(ArtistIdentity profile,boolean aliases,long now){
        if(!cache)return;
        access("ids",true,o->{
            JSONObject p=new JSONObject().put("at",now).put("id",profile.id).put("country",profile.country)
                .put("type",profile.type).put("subject",profile.subject).put("full",aliases);
            JSONArray names=new JSONArray();
            for(String name:profile.aliases)names.put(name);
            o.put("p"+profile.id,p.put("names",names));prune(o,now);return true;
        },false);
    }
    ArtistIdentity profile(String id,boolean aliases,long now){
        if(!cache || !ArtistMatch.validId(id))return null;
        return access("ids",false,o->{
            JSONObject p=o.optJSONObject("p"+id);
            if(!fresh(p,now) || !id.equals(p.optString("id")) || aliases && !p.optBoolean("full"))return null;
            return ArtistIdentity.restore(p,aliases);
        },null);
    }
    void remember(ArtistCatalog catalog,long now){
        if(!cache || catalog==null || !ArtistMatch.validId(catalog.id) || catalog.tracks.isEmpty() || catalog.tracks.size()>100)return;
        access("ids",true,o->{
            String key="d"+catalog.owner+"."+catalog.album+"."+catalog.id+(catalog.audio?"a":"m");
            o.put(key,catalog.entry(now));prune(o,now);return true;
        },false);
    }
    String match(ArtistMatch song,long now){return match(song,now,false);}
    String match(ArtistMatch song,long now,boolean allowAudio){
        if(!cache)return "";
        return access("ids",false,o->ArtistCatalog.find(o,song,now,allowAudio),"");
    }
    int tracks(long now){
        return access("ids",false,o->{
            Set<String> tracks=new HashSet<>();
            for(Iterator<String> it=o.keys();it.hasNext();){
                String key=it.next();
                if(!key.startsWith("d"))continue;
                JSONObject entry=o.optJSONObject(key);
                if(!fresh(entry,now))continue;
                JSONArray rows=entry.optJSONArray("tracks");
                if(rows!=null)for(int j=0;j<rows.length();j++)tracks.add(entry.optString("album")+":"+rows.optString(j));
            }
            return tracks.size();
        },-1);
    }
    int count(long now){
        return access("ids",true,o->{
            prune(o,now);
            Set<String> unique=new HashSet<>();
            for(Iterator<String> it=o.keys();it.hasNext();){
                String id=o.optJSONObject(it.next()).optString("id","");
                if(ArtistMatch.validId(id))unique.add(id);
            }
            return unique.size();
        },-1);
    }
    boolean clear(){
        return access("ids",true,o->{for(Iterator<String> i=o.keys();i.hasNext();){i.next();i.remove();}return true;},false);
    }
}
