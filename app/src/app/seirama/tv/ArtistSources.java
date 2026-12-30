package app.seirama.tv;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;
import org.json.*;

/** Only artist wallpapers. Fanart receives just the matched MBID. */
final class ArtistSources {
    static final int AUTO=0,FAN=1,AUDIO=2,WIKI=3;
    static final String[] LABEL=Labels.options(new String[]{Labels.key("Automatic"),"Fanart.tv","TheAudioDB","Wikimedia Commons"});
    static final String FAN_API="https://webservice.fanart.tv/v3.2/music/";
    private static final String MBID="[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";
    final boolean audio,fan,wiki,local,aliases,discography,checkAlbum;
    final int mode;
    final Supplier<String> key;
    ArtistSources(int mode,boolean audio,boolean fan,boolean wiki,Supplier<String> key){
        this(mode,audio,fan,wiki,true,true,true,false,key);
    }
    ArtistSources(int mode,boolean audio,boolean fan,boolean wiki,boolean local,boolean aliases,
                  boolean catalog,boolean album,Supplier<String> key){
        this.mode=mode;this.audio=audio;this.fan=fan;this.wiki=wiki;
        this.local=local;this.aliases=aliases;this.discography=catalog;
        this.checkAlbum=album && audio && (mode==AUTO || mode==AUDIO);
        this.key=key;
    }
    boolean use(int id){
        return (mode==AUTO || mode==id) && (id==FAN?fan:id==AUDIO?audio:wiki);
    }
    boolean resolve(){return use(AUDIO) || use(FAN);}
    int priority(int source){return source==AUDIO?0:source==FAN?1:2;}
    String missScope(){
        boolean hasKey=use(FAN) && !key.get().isEmpty();
        return mode+"|"+audio+fan+wiki+local+aliases+discography+checkAlbum+hasKey;
    }
    static final int BRAINZ=4;
    static final String MB_API="https://musicbrainz.org/ws/2/artist";
    static String brainzUrl(String artist)throws Exception{
        if(artist.isEmpty() || !artist.equals(AmbientSource.artist(artist)))throw new IllegalArgumentException();
        return MB_API+"?query="+URLEncoder.encode("artist:\""+artist+"\"","UTF-8")+"&fmt=json&limit=50";
    }
    static String artistById(String id){
        if(!ArtistMatch.validId(id))throw new IllegalArgumentException();
        return "https://www.theaudiodb.com/api/v1/json/123/artist-mb.php?i="+id;
    }
    static String audioUrl(String name)throws Exception{
        if(name.isEmpty() || !Arrays.asList(AmbientSource.names(name)).contains(name))throw new IllegalArgumentException();
        return "https://www.theaudiodb.com/api/v1/json/123/search.php?s="+URLEncoder.encode(name,"UTF-8");
    }
    static boolean image(int source,String url){
        try{
            URI u=new URI(url);
            if(!"https".equals(u.getScheme()) || u.getRawQuery()!=null || u.getFragment()!=null ||
                !u.normalize().equals(u) || u.getPath().contains("..") || url.length()>1024)return false;
            String host=u.getRawAuthority(),path=u.getPath();
            if(!path.matches("(?i).+\\.(jpg|jpeg|png)"))return false;
            if(source==AUDIO)return ("r2.theaudiodb.com".equals(host) || "www.theaudiodb.com".equals(host) ||
                "theaudiodb.com".equals(host)) && path.startsWith("/images/media/artist/fanart/");
            return source==FAN && "assets.fanart.tv".equals(host) &&
                path.matches("/fanart/music/"+MBID+"/artistbackground/[^/]+");
        }catch(Exception bad){return false;}
    }
    static long id(String url)throws Exception{
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
        return (java.nio.ByteBuffer.wrap(digest).getLong() & 0x3fffffffffffffffL) | (1L<<62);
    }
    static final class Match {
        final List<AmbientSource.Photo> photos=new ArrayList<>();
        String mbid="";
        boolean matched,ambiguous,exact;
        String country="",provider="",subject="";
        int members;
    }
    private static String normalized(String s){
        return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replaceAll("[\\s_]+"," ").trim();
    }
    private static boolean matches(JSONObject row,String[] names){
        String aliases=row.optString("strArtist","")+"|"+row.optString("strArtistAlternate","");
        for(String a:aliases.split("[|;]"))for(String name:names)
            if(!name.isEmpty() && normalized(name).equals(normalized(a)))return true;
        return false;
    }
    static Match audio(String raw,String[] names)throws Exception{
        return audio(raw,names,"");
    }
    static Match audio(String raw,String[] names,String expected)throws Exception{
        return audio(raw,names,expected,false);
    }
    static Match audio(String raw,String[] names,String expected,boolean direct)throws Exception{
        if(direct && !ArtistMatch.validId(expected))throw new IllegalArgumentException();
        Match found=new Match();
        JSONArray rows=new JSONObject(raw).optJSONArray("artists");
        if(rows==null)return found;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null || !direct && !matches(row,names))continue;
            if(!expected.isEmpty() && !expected.equalsIgnoreCase(row.optString("strMusicBrainzID",""))){
                found.ambiguous=true;
                continue;
            }
            if(found.matched){Match conflict=new Match();conflict.ambiguous=true;return conflict;}
            found.matched=true;found.ambiguous=false;
            for(String name:names)if(normalized(name).equals(normalized(row.optString("strArtist",""))))found.exact=true;
            found.country=row.optString("strCountryCode","");
            found.provider=row.optString("idArtist","");
            found.subject=row.optString("strWikidataID","");
            found.members=row.optInt("intMembers",0);
            String id=row.optString("strMusicBrainzID","");
            if(id.matches(MBID))found.mbid=id.toLowerCase(Locale.ROOT);
            Set<String> seen=new HashSet<>();
            for(int j=1;j<=4;j++){
                String url=row.optString("strArtistFanart"+(j==1?"":j),"");
                if(image(AUDIO,url) && seen.add(url)){
                    AmbientSource.Photo photo=new AmbientSource.Photo(AUDIO,names[0],url);
                    photo.identity=found.mbid;photo.country=found.country;photo.members=found.members;
                    found.photos.add(photo);
                }
            }
        }
        return found;
    }
    static List<AmbientSource.Photo> fan(String raw,String mbid,String artist)throws Exception{
        List<AmbientSource.Photo> photos=new ArrayList<>();
        if(!mbid.matches(MBID))return photos;
        JSONObject obj=new JSONObject(raw);
        if(!mbid.equalsIgnoreCase(obj.optString("mbid_id",mbid)))return photos;
        JSONArray list=obj.optJSONArray("artistbackground");
        if(list==null)return photos;
        Set<String> seen=new HashSet<>();
        for(int i=0;i<list.length() && photos.size()<16;i++){
            JSONObject row=list.optJSONObject(i);
            if(row==null || !AmbientSource.artistSize(row.optInt("width",1920),row.optInt("height",1080)))continue;
            String url=row.optString("url","").replaceFirst("^http://assets[.]fanart[.]tv/","https://assets.fanart.tv/");
            if(image(FAN,url) && url.contains("/"+mbid+"/") && seen.add(url)){
                AmbientSource.Photo photo=new AmbientSource.Photo(FAN,artist,url);
                photo.identity=mbid;
                photos.add(photo);
            }
        }
        return photos;
    }
}
