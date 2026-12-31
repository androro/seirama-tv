package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;
import static app.seirama.tv.ArtistSources.*;

/** Disk cache and network are confined to the photo worker. Image bytes, credits and exact performer matches are cached. */
final class AmbientCommons {
    final AmbientCache cache;
    private final File dir;
    private final Map<String,List<AmbientSource.Photo>> catalog=new LinkedHashMap<String,List<AmbientSource.Photo>>(){
        protected boolean removeEldestEntry(Map.Entry<String,List<AmbientSource.Photo>> entry){return size()>5;}
    };
    private final Set<Long> recent=new LinkedHashSet<>();
    private static final java.util.concurrent.atomic.AtomicLongArray quiet=new java.util.concurrent.atomic.AtomicLongArray(5);
    private final ArtistSources sources;
    final ArtistMatch song;
    private boolean checked;
    private String songStatus="";
    final BrainzQueue queue;
    private boolean restored;
    private Match audioMatch;
    private String audioStatus="";
    private volatile boolean catalogConflict;
    private volatile long rejectedPhoto=-1;
    // Disk worker only. Restore the identity before deciding whether the displayed
    // frame is an alternate to skip or a candidate that must be verified again.
    ArtistTransition.Handoff restoreForTransition(AmbientSource.Photo outgoing,boolean holdOther){
        restoreRecording();
        if(outgoing!=null && outgoing.source==AUDIO && song!=null && ArtistMatch.validId(song.selected)
                && song.selected.equals(outgoing.identity) && sources.use(AUDIO)){
            ArtistIdentity facts=queue.profile(song.selected,sources.aliases,System.currentTimeMillis());
            if(facts!=null && !facts.consistent(outgoing.country,outgoing.members))rejectedPhoto=outgoing.id;
        }
        return handoff(outgoing,holdOther);
    }
    ArtistTransition.Handoff handoff(AmbientSource.Photo photo,boolean holdOther){
        if(catalogConflict || photo==null || photo.id==rejectedPhoto || !sources.use(photo.source) || photo.regional && !sources.local)
            return ArtistTransition.Handoff.DROP;
        return ArtistTransition.handoff(photo,song,holdOther);
    }
    private boolean incomplete,hadCandidates,answered;
    private String missScope;
    private String emptyKey(){
        if(song==null || song.manual || song.artist.isEmpty() || !song.hidden.isEmpty() || song.stopped() ||
                !queue.rememberEmpty)return "";
        if(missScope==null)missScope=sources.missScope();
        return ArtistMatch.scope("empty-v2",song.cacheKey(),missScope);
    }
    void retryNow(Lookup info){
        info.force=true;info.emptyHit=false;info.reason="";
        if(song!=null)retry(song.artist);
    }
    boolean skipEmpty(Lookup info){
        String key=emptyKey();
        if(key.isEmpty())return false;
        if(info.force){queue.forgetMiss(key);return false;}
        if(!queue.missed(key,System.currentTimeMillis()))return false;
        info.emptyHit=true;
        song.doubtful=true;
        info.reason=Labels.tr("No photo found recently. Search again to retry now.");
        info.states[AUDIO]=info.states[FAN]=info.states[WIKI]=Labels.tr("Skipped");
        return true;
    }
    private ArtistIdentity artistProfile;
    private static final class PendingResponse extends IOException {
        final BrainzQueue.State state;
        PendingResponse(BrainzQueue.State state){this.state=state;}
    }
    private static final class ResponseError extends IOException {
        final int code;
        final long retryAt;
        ResponseError(int code){this(code,0);}
        ResponseError(int code,long retryAt){this.code=code;this.retryAt=retryAt;}
    }
    private static final Map<String,Long> misses=Collections.synchronizedMap(new LinkedHashMap<String,Long>(){
        protected boolean removeEldestEntry(Map.Entry<String,Long> e){return size()>40;}
    });
    AmbientCommons(File dir){this(dir,new ArtistSources(AUTO,false,false,true,()->""));}
    AmbientCommons(File dir,ArtistSources sources){this(dir,sources,new AmbientCache(true,50,30));}
    AmbientCommons(File dir,ArtistSources sources,AmbientCache cache){this(dir,sources,cache,null);}
    AmbientCommons(File dir,ArtistSources sources,AmbientCache cache,ArtistMatch song){
        this(dir,sources,cache,song,new BrainzQueue(dir,true));
    }
    AmbientCommons(File dir,ArtistSources sources,AmbientCache cache,ArtistMatch song,BrainzQueue queue){
        this.dir=dir;this.sources=sources;this.cache=cache;this.song=song;this.queue=queue;
    }
    // No file I/O in the constructor. It is also used by the drawing thread.
    void restoreRecording(){
        if(restored || song==null || !song.selected.isEmpty())return;
        restored=true;
        String id=queue.recording(song.key,System.currentTimeMillis());
        if(ArtistMatch.validId(id)){song.selected=id;songStatus=Labels.tr("Cached identity");return;}
        if(sources.discography){
            id=queue.match(song,System.currentTimeMillis(),true);
            catalogConflict=ArtistMatch.UNKNOWN.equals(id);
            if(ArtistMatch.validId(id)){
                song.selected=id;songStatus=Labels.tr("Verified discography");
            }
        }
    }
    boolean needsLookup(){return song!=null && song.selected.isEmpty();}
    // Explicit settings action only. No track title, album, profile lookup or automatic retry.
    static List<ArtistMatch.Candidate> candidates(ArtistMatch track,BooleanSupplier live,BrainzQueue queue)throws Exception{
        if(!live.getAsBoolean())throw new IOException();
        String url=brainzUrl(track.artist);
        BrainzQueue.State state=queue.reserve(System.currentTimeMillis());
        if(state.code!=0)throw new PendingResponse(state);
        int limit=1000000;
        try{
            byte[] data=fetch(url,limit,live,BRAINZ,"");
            queue.success(System.currentTimeMillis());
            return track.candidates(new String(data,StandardCharsets.UTF_8));
        }catch(ResponseError error){
            if(error.code!=429 && error.code!=503)throw error;
            throw new PendingResponse(queue.failed(error.code,System.currentTimeMillis(),error.retryAt));
        }
    }
    private boolean albumEvidence(Match match,BooleanSupplier live){
        if(!sources.checkAlbum || song.album.isEmpty() || song.title.isEmpty() ||
                !ArtistMatch.validId(match.mbid) || !ArtistCatalog.providerId(match.provider))return false;
        try{
            String base="https://www.theaudiodb.com/api/v1/json/123/";
            JSONObject albums=new JSONObject(new String(fetch(base+"album.php?i="+match.provider,2000000,live,AUDIO,""),StandardCharsets.UTF_8));
            JSONObject album=ArtistCatalog.album(albums,song,match);
            if(album==null)return false;
            JSONObject tracks=new JSONObject(new String(fetch(base+"track.php?m="+album.getString("idAlbum"),1500000,live,AUDIO,""),StandardCharsets.UTF_8));
            ArtistCatalog catalog=ArtistCatalog.fromAudio(tracks,album,song,match);
            if(catalog==null || !live.getAsBoolean())return false;
            if(sources.discography)queue.remember(catalog,System.currentTimeMillis());
            return true;
        }catch(Exception unavailable){incomplete=true;return false;}
    }
    private Match lookupAudio(String[] names,BooleanSupplier live,Lookup info)throws Exception{
        String expected=song.selected;
        if(ArtistMatch.validId(expected))try{
            String raw=new String(fetch(artistById(expected),1000000,live,AUDIO,""),StandardCharsets.UTF_8);
            Match direct=audio(raw,names,expected,true);
            if(direct.matched || direct.ambiguous)return direct;
        }catch(Exception unavailable){incomplete=true;}
        for(int i=0;i<names.length && live.getAsBoolean();i++){
            if(i>0)info.alias=true;
            String raw=new String(fetch(audioUrl(names[i]),1000000,live,AUDIO,""),StandardCharsets.UTF_8);
            if(!new JSONObject(raw).has("artists"))incomplete=true;
            Match match=audio(raw,names,expected);
            if(match.ambiguous || match.matched)return match;
        }
        return new Match();
    }
    private void checkSong(String[] names,BooleanSupplier live,Lookup info){
        if(song==null || checked || !live.getAsBoolean())return;
        restoreRecording();
        checked=true;
        if(song.stopped())return;
        if(catalogConflict){song.selected=ArtistMatch.UNKNOWN;return;}
        boolean known=ArtistMatch.validId(song.selected);
        if(known)artistProfile=queue.profile(song.selected,sources.aliases,System.currentTimeMillis());
        if(sources.use(AUDIO) || (!known && sources.audio && sources.use(FAN))){
            try{
                Match match=lookupAudio(names,live,info);
                if(!live.getAsBoolean())return;
                answered=true;
                if(match.ambiguous){
                    incomplete=true;
                    audioStatus=Labels.tr("Artist mismatch");
                    if(!known)song.selected=ArtistMatch.UNKNOWN;
                }else if(match.matched){
                    ArtistIdentity facts=known?artistProfile:queue.profile(match.mbid,sources.aliases,System.currentTimeMillis());
                    boolean conflict=facts!=null && !facts.consistent(match.country,match.members);
                    boolean supported=!known && !conflict && albumEvidence(match,live);
                    if(!live.getAsBoolean())return;
                    // No result in a partial catalogue is not a mismatch. Never relax
                    // an explicit selection or a known namesake to a name-only match.
                    if(conflict || !known && !supported && (song.namesake || !match.exact ||
                            !ArtistMatch.validId(match.mbid) && !ArtistCatalog.providerId(match.provider))){
                        audioStatus=Labels.tr("Artist mismatch");
                        if(!known)song.selected=ArtistMatch.UNKNOWN;
                    }else{
                        if(!known && ArtistMatch.validId(match.mbid)){
                            song.selected=match.mbid;
                            if(!song.title.isEmpty())queue.remember(song.key,match.mbid,System.currentTimeMillis());
                        }
                        if(!known)songStatus=supported?Labels.tr("Album and track matched"):Labels.tr("Exact artist name");
                        audioMatch=match;
                        for(AmbientSource.Photo photo:match.photos)photo.identity=song.cacheKey();
                        if(facts!=null)artistProfile=facts;
                        if((artistProfile==null || artistProfile.subject.isEmpty()) && ArtistMatch.validId(song.selected)){
                            ArtistIdentity linked=ArtistIdentity.linkedSubject(song.selected,match.subject);
                            if(linked!=null)artistProfile=linked;
                        }
                        audioStatus=match.photos.size()+Labels.tr(" photos");
                    }
                }else audioStatus=Labels.tr("Not found");
            }catch(Exception unavailable){incomplete=true;audioStatus=Lookup.message(unavailable);}
        }
        if(song.namesake && song.selected.isEmpty())song.selected=ArtistMatch.UNKNOWN;
        if(!audioStatus.isEmpty())info.states[AUDIO]=audioStatus;
        if(!songStatus.isEmpty())info.evidence=songStatus;
    }
    static final class Result {
        final File file;
        final AmbientSource.Photo photo;
        Result(File file,AmbientSource.Photo photo){this.file=file;this.photo=photo;}
    }
    // Commons requires the full name in the filename plus an independent
    // music category. Prefer the explicit subject link when we have one.
    private List<AmbientSource.Photo> candidates(String raw,String[] names,BooleanSupplier live)throws Exception{
        if(!names[0].isEmpty()){
            JSONObject response=new JSONObject(raw);
            if(response.has("error") || !response.has("query") && !response.has("batchcomplete"))incomplete=true;
            else answered=true;
        }
        List<AmbientSource.Photo> photos=AmbientSource.parse(raw,names,sources.local);
        if(names[0].isEmpty() || photos.isEmpty())return photos;
        if(song==null || song.stopped())return Collections.emptyList();
        ArtistIdentity identity=artistProfile;
        if(identity==null || identity.subject.isEmpty()){
            if(song.manual || song.namesake || catalogConflict)return Collections.emptyList();
            List<AmbientSource.Photo> exact=new ArrayList<>();
            for(AmbientSource.Photo p:photos)if(p.namedMusic){
                p.identity=song.cacheKey();
                exact.add(p);
            }
            return exact;
        }
        StringJoiner ids=new StringJoiner("%7C");
        for(AmbientSource.Photo p:photos)ids.add("M"+p.id);
        String url="https://commons.wikimedia.org/w/api.php?action=wbgetentities&format=json&props=claims&ids="+ids;
        JSONObject entities=new JSONObject(new String(fetch(url,2000000,live),StandardCharsets.UTF_8)).optJSONObject("entities");
        if(entities==null)incomplete=true;
        List<AmbientSource.Photo> verifiedPhotos=new ArrayList<>();
        for(AmbientSource.Photo p:photos)if(identity.depicts(entities,p.id)){
            p.identity=identity.id;
            verifiedPhotos.add(p);
        }
        return verifiedPhotos;
    }
    private static byte[] fetch(String url,int limit,BooleanSupplier live)throws IOException{
        return fetch(url,limit,live,WIKI,"");
    }
    private static final ArrayDeque<Long> audioRequests=new ArrayDeque<>();
    private static synchronized boolean audioSlot(){
        long now=System.nanoTime();
        while(!audioRequests.isEmpty() && now-audioRequests.peekFirst()>=60000000000L)audioRequests.removeFirst();
        if(audioRequests.size()>=30)return false;
        audioRequests.addLast(now);return true;
    }
    private static byte[] fetch(String url,int limit,BooleanSupplier live,int source,String key)throws IOException{
        if(!live.getAsBoolean())throw new IOException();
        if(System.currentTimeMillis()<quiet.get(source))throw new ResponseError(429);
        if(source==AUDIO && url.startsWith("https://www.theaudiodb.com/api/") && !audioSlot())throw new ResponseError(429);
        if(!key.isEmpty() && (source!=FAN || !url.startsWith(FAN_API)))throw new IOException();
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(source==BRAINZ?1600:3500);c.setReadTimeout(source==BRAINZ?1800:5500);
        c.setRequestProperty("User-Agent","SeiramaTV/0.3.11 (Android TV; Ambient artist backgrounds)");
        if(!key.isEmpty())c.setRequestProperty("client-key",key);
        try{
            if(!live.getAsBoolean())throw new IOException();
            int status=c.getResponseCode();
            if(source==BRAINZ && (status==429 || status==503)){
                long seconds=c.getHeaderFieldInt("Retry-After",-1);
                long retryAt=seconds>=0?System.currentTimeMillis()+seconds*1000L:c.getHeaderFieldDate("Retry-After",0);
                throw new ResponseError(status,retryAt);
            }
            if(status==429 || status==503){
                long delay=c.getHeaderFieldInt("Retry-After",120);
                quiet.set(source,System.currentTimeMillis()+1000L*Math.max(60,delay));
            }
            if(status!=200)throw new ResponseError(status);
            if(c.getContentLength()>limit)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[16384];
                for(int n;(n=in.read(buf))!=-1;){
                    if(!live.getAsBoolean() || n+out.size()>limit)throw new IOException();
                    out.write(buf,0,n);
                }
                return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    private File image(long id){return new File(dir,id+".img");}
    private File meta(long id){return new File(dir,id+".json");}
    static void save(File target,byte[] data)throws IOException{
        File tmp=File.createTempFile("part-",".tmp",target.getParentFile());
        try{
            Files.write(tmp.toPath(),data);
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();}
    }
    static List<AmbientSource.Photo> credits(File dir){
        List<AmbientSource.Photo> items=new ArrayList<>();
        File[] files=dir.listFiles((d,name)->name.endsWith(".json"));
        if(files==null)return items;
        Map<File,Long> times=new HashMap<>();
        for(File f:files)times.put(f,f.lastModified());
        Arrays.sort(files,(a,b)->Long.compare(times.get(b),times.get(a)));
        for(File f:files)try{
            if(f.length()<16384)items.add(new AmbientSource.Photo(
                new JSONObject(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8))));
        }catch(Exception ignored){}
        return items;
    }
    // No API call is needed to locate a previous match, even in a fresh DreamService.
    // A name in a caption alone is not enough to identify the performer.
    static final class Lookup {
        int cached,candidates=-1;
        boolean fromDisk,alias,force,emptyHit;
        String reason="";
        String evidence="";
        String[] states={"",Labels.tr("Not checked"),Labels.tr("Not checked"),Labels.tr("Not checked")};
        int source;
        void copy(Lookup other){states=other.states.clone();evidence=other.evidence;alias=other.alias;candidates=other.candidates;}
        String origin(){return source==0?"":LABEL[source]+(fromDisk?Labels.tr(" • TV cache"):"");}
        void error(Exception problem){reason=message(problem);}
        static String message(Exception problem){
            if(problem instanceof PendingResponse){
                int status=((PendingResponse)problem).state.code;
                return status==503?Labels.tr("Server busy"):status==429?Labels.tr("Rate limited"):Labels.tr("Waiting for request slot");
            }
            int code=problem instanceof ResponseError?((ResponseError)problem).code:0;
            if(code==404)return Labels.tr("Not found");
            if(code==429 || code==503)return Labels.tr("Rate limited");
            if(code==401 || code==403)return Labels.tr("Access denied");
            return problem instanceof SocketTimeoutException?Labels.tr("Connection timed out"):
                problem instanceof UnknownHostException?Labels.tr("Unreachable"):Labels.tr("Failed to load photo");
        }
    }
    static long size(File dir){
        long n=0;
        File[] files=dir.listFiles();
        if(files!=null)for(File f:files)if(f.getName().matches("[0-9]+[.](img|json)"))n+=f.length();
        return n;
    }
    static int clearArtists(File dir){return AmbientCache.clear(dir,AmbientCache.ARTISTS);}
    Result cached(String artist,int topic){return cached(artist,topic,-1,new Lookup());}
    Result cached(String artist,int topic,long showing,Lookup info){
        return cached(artist,topic,showing,info,-1);
    }
    // A paused or resumed Gallery may retain this photo only if all checks still pass.
    Result cached(String artist,int topic,long showing,Lookup info,long preferredId){
        if(!artist.isEmpty())restoreRecording();
        ArtistIdentity facts=song!=null && ArtistMatch.validId(song.selected) && sources.use(AUDIO)?
            queue.profile(song.selected,sources.aliases,System.currentTimeMillis()):null;
        Result selected=null;
        info.cached=0;
        for(AmbientSource.Photo item:credits(dir)){
            if(artist.isEmpty()){
                if(item.nature<0 || !item.performer.isEmpty() || topic!=0 && topic!=item.nature)continue;
            }else if(item.nature>=0 || !sources.use(item.source) || !artist.equalsIgnoreCase(item.performer))continue;
            if(item.regional && !sources.local)continue;
            if(!artist.isEmpty() && item.rules!=ArtistEvidence.RULES)continue;
            if(!artist.isEmpty() && (song==null || !song.accepts(item)))continue;
            if(item.source==AUDIO && facts!=null && !facts.consistent(item.country,item.members))continue;
            File f=image(item.id);
            if(!cache.usable(f,System.currentTimeMillis()))continue;
            info.cached++;
            if(item.id!=showing && (selected==null || item.id==preferredId ||
                selected.photo.id!=preferredId && sources.priority(item.source)<sources.priority(selected.photo.source)))
                selected=new Result(f,item);
        }
        info.fromDisk=selected!=null;
        if(selected!=null){
            info.states[FAN]=!sources.fan?Labels.tr("Disabled"):!sources.use(FAN)?Labels.tr("Not selected"):Labels.tr("Not checked");
            if(!songStatus.isEmpty())info.evidence=songStatus;
            if(!sources.audio)info.states[AUDIO]=Labels.tr("Disabled");
            if(!sources.wiki)info.states[WIKI]=Labels.tr("Disabled");
            info.source=selected.photo.source;
            info.states[info.source]=Labels.tr("TV cache");
        }
        return selected;
    }
    Result offline(int topic){return cached("",topic);}
    static void retry(String artist){
        String key=artist.toLowerCase(Locale.ROOT);
        synchronized(misses){misses.keySet().removeIf(item->item.equals(key) || item.startsWith(key+"|"));}

    }
    static boolean cooling(String artist,long now){
        Long until=misses.get(artist.toLowerCase(Locale.ROOT));
        return until!=null && now<until;
    }
    private static void defer(String artist,long ms){
        if(!artist.isEmpty())misses.put(artist.toLowerCase(Locale.ROOT),System.currentTimeMillis()+ms);
    }
    private boolean suitable(AmbientSource.Photo photo){
        if(photo.performer.isEmpty())return true;
        if(song==null || !song.cacheKey().equals(photo.identity))return false;
        photo.rules=ArtistEvidence.RULES;
        return song.accepts(photo);
    }
    private String missKey(String name){
        return name.isEmpty() || song==null?name:name+"|"+song.cacheKey();
    }
    private List<AmbientSource.Photo> search(String[] names,int topic,int width,BooleanSupplier live,Lookup info)throws Exception{
        String artist=names[0];
        Map<Long,AmbientSource.Photo> found=new LinkedHashMap<>();
        // Get the first usable photo quickly. Only a miss needs an immediate second query.
        for(int i=0;i<=names.length && live.getAsBoolean();i++){
            if(i>0 && (artist.isEmpty() || !found.isEmpty()))break;
            boolean music=i==names.length;
            if(i>0 && !music)info.alias=true;
            String url=AmbientSource.url(music?artist:names[i],topic,width,music);
            try{
                String raw=new String(fetch(url,1500000,live),StandardCharsets.UTF_8);
                for(AmbientSource.Photo p:candidates(raw,names,live))if(suitable(p))found.put(p.id,p);
            }catch(Exception unavailable){
                if(live.getAsBoolean())defer(missKey(artist),60000);
                throw unavailable;
            }
        }
        if(live.getAsBoolean() && found.isEmpty()){
            info.reason=Labels.tr("No photos matched the filters");
            if(song!=null && !artist.isEmpty())song.doubtful=true;
            // Only transient errors need an in-memory cooldown. Completed misses use the shared 24-hour policy.
        }
        return new ArrayList<>(found.values());
    }
    private final Set<String> expanded=new HashSet<>();
    Result choose(String artist,int topic,int width,BooleanSupplier live)throws Exception{
        return choose(artist,topic,width,-1,live);
    }
    Result choose(String artist,int topic,int width,long showing,BooleanSupplier live)throws Exception{
        return choose(AmbientSource.names(artist),topic,width,showing,live,new Lookup());
    }
    Result choose(String[] names,int topic,int width,long showing,BooleanSupplier live,Lookup info)throws Exception{
        if(song!=null && !names[0].isEmpty()){
            restoreRecording();
            if(!song.stopped() && live.getAsBoolean()){
                Result disk=cached(names[0],topic,showing,info);
                if(disk!=null)return disk;
                if(skipEmpty(info))return null;
            }
        }
        Result result=select(names,topic,width,showing,live,info);
        if(result==null && song!=null && !names[0].isEmpty() && live.getAsBoolean() && answered &&
                !hadCandidates && !incomplete && info.cached==0 && !song.stopped()){
            queue.miss(emptyKey(),System.currentTimeMillis());
        }
        return result;
    }
    private Result select(String[] names,int topic,int width,long showing,BooleanSupplier live,Lookup info)throws Exception{
        if(names[0].isEmpty())return wiki(names,topic,width,showing,live,info);
        info.reason="";
        info.source=0;
        info.states[FAN]=!sources.fan?Labels.tr("Disabled"):!sources.use(FAN)?Labels.tr("Not selected"):Labels.tr("Waiting for artist ID");
        info.states[AUDIO]=!sources.audio?Labels.tr("Disabled"):!sources.use(AUDIO)?Labels.tr("Not selected"):Labels.tr("Not checked");
        info.states[WIKI]=sources.use(WIKI)?Labels.tr("Fallback"):sources.wiki?Labels.tr("Not selected"):Labels.tr("Disabled");
        if(song==null){info.reason=Labels.tr("No verified artist ID");return null;}
        boolean unresolved=song.selected.isEmpty();
        checkSong(names,live,info);
        if(!live.getAsBoolean())return null;
        if(song.stopped()){
            info.reason=song.selected.equals(ArtistMatch.LAND)?Labels.tr("Landscapes selected"):Labels.tr("Artist unclear");
            return null;
        }
        if(unresolved && ArtistMatch.validId(song.selected)){
            Result pinned=cached(names[0],topic,showing,info);
            if(pinned!=null)return pinned;
            if(skipEmpty(info)){incomplete=true;return null;}
        }
        if(sources.aliases && artistProfile!=null)names=ArtistEvidence.extend(names,artistProfile.aliases);
        Result preferred=null;
        if(sources.resolve() && live.getAsBoolean()){
            try{preferred=preferred(names,showing,live,info);}
            catch(Exception error){incomplete=true;info.error(error);info.states[AUDIO]=info.reason;}
        }
        if(preferred!=null || !live.getAsBoolean())return preferred;
        if(!sources.use(WIKI)){
            song.doubtful=true;
            if(info.reason.isEmpty())info.reason=sources.resolve()?Labels.tr("No usable photos"):Labels.tr("No active sources");
            return null;
        }
        info.reason="";
        try{
            if((song.manual || song.namesake) && (artistProfile==null || artistProfile.subject.isEmpty())){
                song.doubtful=true;
                info.reason=info.states[WIKI]=Labels.tr("No verified Wikimedia subject");
                return null;
            }
            Result res=wiki(names,0,width,showing,live,info);
            info.states[WIKI]=res!=null?info.candidates+Labels.tr(" photos"):info.reason;
            return res;
        }catch(Exception e){incomplete=true;song.doubtful=true;info.states[WIKI]=Lookup.message(e);info.error(e);return null;}
    }
    private List<AmbientSource.Photo> fanPhotos;
    Result preferred(String[] names,long showing,BooleanSupplier live,Lookup info)throws Exception{
        if(song==null)return null;
        checkSong(names,live,info);
        if(song.stopped() || !live.getAsBoolean())return null;
        info.states[FAN]=!sources.fan?Labels.tr("Disabled"):!sources.use(FAN)?Labels.tr("Not selected"):Labels.tr("Not needed");
        if(!audioStatus.isEmpty())info.states[AUDIO]=audioStatus;
        if(!songStatus.isEmpty())info.evidence=songStatus;
        String personal=sources.use(FAN)?sources.key.get():"";
        if(sources.use(FAN) && personal.isEmpty())info.states[FAN]=Labels.tr("Key missing");
        info.candidates=0;
        if(sources.use(AUDIO) && audioMatch!=null && !audioMatch.photos.isEmpty()){
            info.candidates=audioMatch.photos.size();
            Result r=download(audioMatch.photos,0,showing,live,info);
            if(r!=null)return r;
        }
        if(personal.isEmpty() || !live.getAsBoolean())return null;
        if(!ArtistMatch.validId(song.selected)){info.states[FAN]=Labels.tr("No verified artist ID");return null;}
        if(fanPhotos==null)try{
            String raw=new String(fetch(FAN_API+song.selected,2000000,live,FAN,personal),StandardCharsets.UTF_8);
            if(!new JSONObject(raw).has("artistbackground"))incomplete=true;
            fanPhotos=fan(raw,song.selected,names[0]);
            answered=true;
        }catch(Exception failed){incomplete=true;info.states[FAN]=Lookup.message(failed);return null;}
        info.states[FAN]=fanPhotos.size()+Labels.tr(" photos");
        info.candidates+=fanPhotos.size();
        return fanPhotos.isEmpty()?null:download(fanPhotos,0,showing,live,info);
    }
    private Result wiki(String[] names,int topic,int width,long showing,BooleanSupplier live,Lookup info)throws Exception{
        String artist=names[0];
        if(!artist.isEmpty())topic=0;
        String url=AmbientSource.url(artist,topic,width);
        List<AmbientSource.Photo> options=catalog.get(url);
        if(options==null){
            if(!live.getAsBoolean())return null;
            if(!info.force && cooling(missKey(artist),System.currentTimeMillis())){
                incomplete=true;
                if(song!=null && !artist.isEmpty())song.doubtful=true;
                info.reason=Labels.tr("Search paused after a previous attempt");
                return null;
            }
            info.alias=false;
            options=search(names,topic,width,live,info);
            if(!live.getAsBoolean())return null;
            if(options.isEmpty()){info.candidates=0;return null;}
            Collections.shuffle(options);
            catalog.put(url,options);
            expanded.retainAll(catalog.keySet());
            if(info.alias)expanded.add(url);
        }
        info.candidates=options.size();
        info.alias=expanded.contains(url);
        if(options.size()==1 && showing==options.get(0).id && names.length>1 && !expanded.contains(url)){
            info.alias=true;
            String raw=new String(fetch(AmbientSource.url(names[1],0,width),1500000,live),StandardCharsets.UTF_8);
            if(!live.getAsBoolean())return null;
            Set<Long> ids=new HashSet<>();
            ids.add(showing);
            for(AmbientSource.Photo p:candidates(raw,names,live))if(ids.add(p.id))options.add(p);
            info.candidates=options.size();
            expanded.add(url);
        }
        return download(options,topic,showing,live,info);
    }
    private Result download(List<AmbientSource.Photo> options,int topic,long showing,BooleanSupplier live,Lookup info)throws Exception{
        if(!options.isEmpty())hadCandidates=true;
        if(!dir.isDirectory() && !dir.mkdirs()){info.reason=Labels.tr("Cannot create cache");return null;}
        for(int pass=0;pass<2;pass++){
            int attempts=0;
            for(AmbientSource.Photo candidate:options){
                if(!live.getAsBoolean())return null;
                if(!suitable(candidate) || candidate.id==showing || pass==0 && recent.contains(candidate.id))continue;
                File f=image(candidate.id);
                info.fromDisk=cache.usable(f,System.currentTimeMillis());
                byte[] bytes=null;
                if(info.fromDisk && !candidate.performer.isEmpty()){
                    // Old bytes are safe to reuse only after this same provider URL has
                    // been independently accepted again. Never relabel an unrelated file.
                    try{
                        File meta=meta(candidate.id);
                        if(meta.length()>16384)info.fromDisk=false;
                        else{
                            JSONObject old=new JSONObject(new String(Files.readAllBytes(meta.toPath()),StandardCharsets.UTF_8));
                            info.fromDisk=old.optInt("rules",0)==ArtistEvidence.RULES && candidate.identity.equals(old.optString("identity")) && candidate.url.equals(old.optString("url"));
                        }
                    }catch(Exception unreadable){info.fromDisk=false;}
                }
                if(!info.fromDisk){
                    try{
                        if(++attempts>2)return null;
                        if(dir.getUsableSpace()<64L*1024*1024){info.reason=Labels.tr("Storage almost full");return null;}
                        bytes=fetch(candidate.url,5*1024*1024,live,candidate.source,"");
                        if(!live.getAsBoolean())return null;
                        if(bytes.length<1024 || candidate.source!=WIKI && !bitmap(bytes)){info.reason=Labels.tr("Incomplete photo file");continue;}
                    }catch(IOException unavailable){info.error(unavailable);continue;}
                }
                if(!live.getAsBoolean())return null;
                AmbientCache.store(dir,candidate,topic,bytes);
                cache.trim(dir,System.currentTimeMillis(),candidate.id);
                recent.remove(candidate.id);recent.add(candidate.id);
                if(recent.size()>24)recent.remove(recent.iterator().next());
                Collections.rotate(options,-(options.indexOf(candidate)+1));
                info.reason="";info.source=candidate.source;
                return new Result(f,candidate);
            }
            if(attempts>0)return null;
        }
        info.reason=Labels.tr("Only one photo matches");
        return null;
    }
    private static boolean bitmap(byte[] bytes){
        return (bytes[0]&255)==255 && (bytes[1]&255)==216 && (bytes[2]&255)==255 ||
            (bytes[0]&255)==137 && bytes[1]==80 && bytes[2]==78 && bytes[3]==71;
    }
}
