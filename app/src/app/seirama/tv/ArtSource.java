package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.*;
import org.json.JSONObject;

/** Square silent artwork, resolved via Better Lyrics or a matching Apple Music album. */
final class ArtSource {
    static final int AUTO=0,STATIC=1,ANIMATED=2;
    static final long MB=1048576L, MAX=24*MB, RESERVE=300*MB, WEEK=7*86400000L;
    private static final int LIMIT=10*1024*1024;
    private static final String ORIGIN="mvod.itunes.apple.com";
    private static final Pattern RES=Pattern.compile("(?:^|[:,])RESOLUTION=(\\d{1,4})x(\\d{1,4})(?:,|$)");
    private static final Pattern RATE=Pattern.compile("(?:^|[:,])BANDWIDTH=(\\d{1,9})(?:,|$)");
    private static final Pattern VIDEO=Pattern.compile(".*/[^/]+_Anull_video_[^/]+_(\\d{3,4})x(\\d{3,4})_?-\\.mp4");
    private final File dir;
    // Each origin has its own cooldown. A busy artwork service must not block the Apple catalog.
    private final Map<String,Long> limited=new HashMap<>();
    interface Catalog { String read(String address,BooleanSupplier active)throws Exception; }
    private final Catalog catalog;
    private final Map<String,Miss> missing=new LinkedHashMap<>();
    private static final class Miss {
        final long until;
        final String reason;
        Miss(long now,String reason){this.until=now+1800000;this.reason=reason;}
    }
    static final class Trace {
        String stage=Labels.tr("TV check"),detail="";
        long retryAt;
        boolean apple;
        void note(String message){detail=message;}
        void error(Exception e){
            if(e instanceof HttpFailure){
                int code=((HttpFailure)e).code;
                retryAt=Math.max(retryAt,((HttpFailure)e).until);
                note(stage+" · HTTP "+code+(retryAt>0?Labels.tr(" · service busy"):""));
            }else if(e instanceof UnknownHostException)note(stage+Labels.tr(" · server not found"));
            else if(e instanceof InterruptedIOException)note(stage+Labels.tr(" · timed out"));
            else if(e instanceof org.json.JSONException)note(stage+Labels.tr(" · unreadable response"));
            else note(stage+Labels.tr(" failed. Check connection and free TV storage."));
        }
    }
    static final class HttpFailure extends IOException {
        final int code;
        final long until;
        HttpFailure(int code,long until){super("HTTP "+code);this.code=code;this.until=until;}
    }
    ArtSource(File dir){this(dir,null);}
    ArtSource(File dir,Catalog catalog){this.dir=dir;this.catalog=catalog==null?this::text:catalog;}
    static long cooldown(long now,long retrySeconds,long retryDate){
        long seconds=retrySeconds>0 && retrySeconds<=86400?retrySeconds:90;
        return Math.max(now+Math.max(90,seconds)*1000L,retryDate);
    }
    static long retryDelay(long until,long now,int attempt,boolean enabled){
        return !enabled || until<=0 || attempt>=2?0:Math.max(1000,until-now);
    }
    static String query(String title,String artist,long seconds)throws IOException{
        return "https://artwork.boidu.dev/?s="+URLEncoder.encode(title,"UTF-8")
                +"&a="+URLEncoder.encode(artist,"UTF-8")+"&al=&d="+Math.max(0,seconds);
    }
    static boolean trusted(String value){
        try{
            URI u=new URI(value);
            return "https".equals(u.getScheme()) && ORIGIN.equals(u.getRawAuthority())
                    && u.getRawPath().matches("/itunes-assets/HLS(?:Music|Video)[0-9]+/[A-Za-z0-9._/-]+")
                    && !u.getPath().contains("..") && u.getRawQuery()==null && u.getFragment()==null;
        }catch(Exception ignored){return false;}
    }
    private static int width(String value){
        if(!trusted(value))return 0;
        Matcher m=VIDEO.matcher(value);
        if(!m.matches() || !m.group(1).equals(m.group(2)))return 0;
        return Integer.parseInt(m.group(1));
    }
    static List<String> select(String manifest,String base,String original,int cap){
        if(!trusted(base) || !base.endsWith(".m3u8") || width(original)==0)return Collections.emptyList();
        return variants(manifest,base,original,null,cap);
    }
    static List<String> direct(String manifest,String base,int cap){
        String prefix=AppleArtwork.assetPrefix(base);
        return prefix==null?Collections.emptyList():variants(manifest,base,null,prefix,cap);
    }
    private static List<String> variants(String manifest,String base,String original,String prefix,int cap){
        String[] lines=manifest.split("\n");
        Map<Integer,String> chosen=new TreeMap<>(Collections.reverseOrder());
        Map<Integer,Integer> rates=new HashMap<>();
        boolean matched=prefix!=null;
        URI root=URI.create(base);
        for(int i=0;i+1<lines.length;i++){
            String meta=lines[i].trim();
            if(!meta.startsWith("#EXT-X-STREAM-INF:"))continue;
            String url;
            try{
                String playlist=root.resolve(lines[i+1].trim()).toString();
                if(!trusted(playlist) || !playlist.endsWith(".m3u8"))continue;
                String stem=playlist.substring(0,playlist.length()-5);
                url=stem+(stem.endsWith("-")?".mp4":"-.mp4");
            }
            catch(IllegalArgumentException bad){continue;}
            int size=width(url);
            if(size==0)continue;
            String filename=url.substring(url.lastIndexOf('/')+1);
            if(prefix!=null && !filename.startsWith(prefix))continue;
            if(original!=null && filename.equals(original.substring(original.lastIndexOf('/')+1)))matched=true;
            Matcher m=RES.matcher(meta),rate=RATE.matcher(meta);
            if(!m.find() || Integer.parseInt(m.group(1))!=size || !m.group(1).equals(m.group(2))
                    || size>cap || !meta.contains("CODECS=\"avc1.") || meta.contains("VIDEO-RANGE=") && !meta.contains("VIDEO-RANGE=SDR"))continue;
            int bitrate=rate.find()?Integer.parseInt(rate.group(1)):0;
            if(bitrate>rates.getOrDefault(size,-1)){rates.put(size,bitrate);chosen.put(size,url);}
        }
        return matched?new ArrayList<>(chosen.values()):Collections.emptyList();
    }
    private static String normalized(String text){
        return java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }
    static boolean matches(String expected,String supplied){
        if(supplied.isEmpty())return true;
        String a=normalized(expected),b=normalized(supplied);
        return a.equals(b) || Math.min(a.length(),b.length())>=3 && (a.contains(b) || b.contains(a));
    }
    private static class Large extends IOException {}
    private void transfer(String address,OutputStream out,int limit,BooleanSupplier active)throws IOException{
        if(!active.getAsBoolean())throw new InterruptedIOException();
        URL url=new URL(address);
        long until=limited.getOrDefault(url.getHost(),0L);
        if(until>System.currentTimeMillis())throw new HttpFailure(429,until);
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        try{
            c.setConnectTimeout(6000);c.setReadTimeout(9000);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setRequestProperty("User-Agent","SeiramaTV/1.0");
            int code=c.getResponseCode();
            if(code==301 || code==302 || code==307 || code==308){
                String to=AppleArtwork.redirect(address,c.getHeaderField("Location"));
                if(to!=null){c.disconnect();transfer(to,out,limit,active);return;}
            }
            if(code==429 || code==503){
                until=cooldown(System.currentTimeMillis(),c.getHeaderFieldInt("Retry-After",0),c.getHeaderFieldDate("Retry-After",0));
                limited.put(url.getHost(),until);
                throw new HttpFailure(code,until);
            }
            if(code!=200)throw new HttpFailure(code,0);
            long length=c.getContentLengthLong();
            if(length>limit)throw new Large();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[32768];int total=0;
                long start=System.nanoTime();
                for(int n;(n=in.read(buf))!=-1;){
                    if(!active.getAsBoolean() || System.nanoTime()-start>45000000000L)throw new InterruptedIOException();
                    if((total+=n)>limit)throw new Large();
                    out.write(buf,0,n);
                }
                if(length>0 && length!=total)throw new EOFException();
            }
        }finally{c.disconnect();}
    }
    private String text(String address,BooleanSupplier active)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        transfer(address,out,address.startsWith(AppleArtwork.ALBUM)?2097152:262144,active);
        return out.toString("UTF-8");
    }
    List<String> lookup(String title,String artist,long seconds,int cap,BooleanSupplier active)throws Exception{
        return lookup(title,artist,seconds,cap,active,new Trace());
    }
    List<String> lookup(String title,String artist,long seconds,int cap,BooleanSupplier active,Trace trace)throws Exception{
        trace.stage="Better Lyrics";
        JSONObject json=new JSONObject(catalog.read(query(title,artist,seconds),active));
        String full=json.optString("videoUrl",""),base=json.optString("animated","");
        if(json.isNull("videoUrl") || full.isEmpty()){
            trace.note(json.isNull("videoUrlVertical")?Labels.tr("Better Lyrics found no animation."):Labels.tr("Only portrait covers available."));
        }else if(!matches(title,json.optString("name","")) || !matches(artist,json.optString("artist",""))){
            trace.note(Labels.tr("Title or artist does not match the Better Lyrics result."));
        }else if(width(full)==0 || !trusted(base) || !base.endsWith(".m3u8")){
            trace.note(Labels.tr("Unsupported Apple artwork address or format."));
        }else{
            trace.stage=Labels.tr("Apple resolutions");
            List<String> sizes=select(catalog.read(base,active),base,full,cap);
            if(sizes.isEmpty())trace.note(Labels.tr("No matching square H.264 video up to ")+cap+" px.");
            else trace.note("Better Lyrics · "+sizes.size()+Labels.tr(" resolutions"));
            return sizes;
        }
        return Collections.emptyList();
    }
    List<String> search(String title,String artist,long seconds,int cap,BooleanSupplier active,Trace trace,boolean fallback)throws Exception{
        try{
            List<String> sizes=lookup(title,artist,seconds,cap,active,trace);
            if(!sizes.isEmpty() || !fallback)return sizes;
        }catch(Exception unavailable){
            if(!fallback || !active.getAsBoolean())throw unavailable;
            trace.error(unavailable);
        }
        if(!active.getAsBoolean())return Collections.emptyList();
        String primary=trace.detail;
        trace.stage=Labels.tr("Apple Music catalog");
        List<String> ids=AppleArtwork.albums(catalog.read(AppleArtwork.search(title,artist),active),title,artist,seconds);
        for(String id:ids){
            if(!active.getAsBoolean())return Collections.emptyList();
            trace.stage=Labels.tr("Apple Music album");
            String base=AppleArtwork.playlist(catalog.read(AppleArtwork.ALBUM+id,active));
            if(base==null)continue;
            trace.stage=Labels.tr("Apple Music resolution");
            List<String> sizes=direct(catalog.read(base,active),base,cap);
            if(!sizes.isEmpty()){
                trace.apple=true;
                trace.note("Apple Music · "+sizes.size()+Labels.tr(" resolutions"));
                return sizes;
            }
        }
        trace.note(primary+(ids.isEmpty()?Labels.tr(" · Apple Music found no matching song."):Labels.tr(" · Apple Music has no matching animation.")));
        return Collections.emptyList();
    }
    void trim(long now,long budget){
        File[] partial=dir.listFiles((d,n)->n.endsWith(".partial"));
        if(partial!=null)for(File f:partial)if(now-f.lastModified()>3600000)f.delete();
        SmartCache.trim(dir.listFiles((d,n)->n.endsWith(".mp4")),now,budget,Integer.MAX_VALUE,WEEK,32,LIMIT,SmartCache.enabled);
    }
    interface VideoCheck {boolean valid(File file);}
    File load(String title,String artist,long seconds,int mode,boolean metered,BooleanSupplier active,VideoCheck check)throws Exception{
        return load(title,artist,seconds,mode,metered,active,check,new Trace());
    }
    File load(String title,String artist,long seconds,int mode,boolean metered,BooleanSupplier active,VideoCheck check,Trace trace)throws Exception{
        return load(title,artist,seconds,mode,metered,active,check,trace,false);
    }
    File load(String title,String artist,long seconds,int mode,boolean metered,BooleanSupplier active,VideoCheck check,Trace trace,boolean fallback)throws Exception{
        return load(title,artist,seconds,mode,metered,active,check,trace,fallback,960);
    }
    File load(String title,String artist,long seconds,int mode,boolean metered,BooleanSupplier active,VideoCheck check,Trace trace,boolean fallback,int resolution)throws Exception{
        if(!active.getAsBoolean())return null;
        if(mode==STATIC){trace.note(Labels.tr("Static mode selected."));return null;}
        if(title.trim().isEmpty() || artist.trim().isEmpty()){trace.note(Labels.tr("Title or artist unavailable."));return null;}
        if(!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()){trace.note(Labels.tr("Cannot create TV cache."));return null;}
        String key=UUID.nameUUIDFromBytes((title+"\n"+artist+"\n"+seconds).getBytes(StandardCharsets.UTF_8)).toString();
        long now=System.currentTimeMillis();
        trim(now,MAX);
        File target=new File(dir,key+".mp4");
        if(target.isFile()){
            if(check.valid(target)){SmartCache.hit(target);trace.note(Labels.tr("TV cache"));return target;}
            target.delete();
        }
        long space=dir.getUsableSpace();
        if(mode==AUTO && metered){trace.note(Labels.tr("Automatic mode waits for an unmetered network."));return null;}
        if(space<RESERVE+LIMIT){trace.note(Labels.tr("Less than 310 MB free."));return null;}
        int cap=Math.min(resolution,space<500*MB?486:mode==AUTO?768:960);
        String missKey=key+(fallback?".apple":".primary")+cap;
        Miss miss=missing.get(missKey);
        if(miss!=null && now<miss.until){
            trace.note(miss.reason+Labels.tr(" Check again in ")+((miss.until-now+59999)/60000)+Labels.tr(" min."));return null;
        }
        List<String> choices=search(title,artist,seconds,cap,active,trace,fallback);
        if(choices.isEmpty()){
            if(!active.getAsBoolean() || trace.retryAt>0)return null;
            if(missing.size()>=64)missing.clear();
            missing.put(missKey,new Miss(now,trace.detail));return null;
        }
        int attempts=0;
        for(String candidate:choices){
            if(!active.getAsBoolean() || ++attempts>3)break;
            trace.stage=Labels.tr("Apple download");
            File tmp=File.createTempFile("cover",".partial",dir);
            try{
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){transfer(candidate,out,LIMIT,active);}
                if(!active.getAsBoolean())return null;
                if(!check.valid(tmp)){trace.note(Labels.tr("Video failed format or audio track checks."));continue;}
                trace.stage=Labels.tr("TV storage");
                trim(now,MAX-tmp.length());
                Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                trace.note(trace.apple?Labels.tr("Apple Music · fallback"):"Better Lyrics · Apple");
                return target;
            }catch(Large smaller){trace.note(Labels.tr("Video exceeds 10 MB."));}
            finally{tmp.delete();}
        }
        return null;
    }
}
