package app.seirama.tv;

import java.util.*;
import org.json.*;

/** A short index of verified track credits, not a list of songs played by the user.
 * Never infer an artist from the album name alone or from a featured guest. */
final class ArtistCatalog {
    final String owner,album,id;
    boolean audio;
    final Set<String> tracks=new LinkedHashSet<>();
    ArtistCatalog(ArtistMatch song,String id){
        owner=ArtistMatch.scope(song.artist,"","");
        album=ArtistMatch.scope(song.artist,"",ArtistMatch.titleKey(song.album));
        this.id=id;
    }
    static String track(ArtistMatch song,String title){
        return ArtistMatch.scope(song.artist,ArtistMatch.titleKey(title),"");
    }
    boolean matches(ArtistMatch song){
        return !song.album.isEmpty() && !song.title.isEmpty() && ArtistMatch.validId(id) &&
            owner.equals(ArtistMatch.scope(song.artist,"","")) && album.equals(ArtistMatch.scope(song.artist,"",ArtistMatch.titleKey(song.album)))
            && tracks.contains(track(song,song.title));
    }
    // An AudioDB search can return just one namesake. Require independent album
    // and track rows to agree on both provider IDs, artist MBID and exact credits.
    static boolean providerId(String id){return id!=null && id.matches("[1-9][0-9]{0,11}");}
    private static boolean credit(JSONObject row,ArtistMatch song,ArtistSources.Match match){
        return row!=null && providerId(match.provider) && ArtistMatch.validId(match.mbid)
            && match.provider.equals(row.optString("idArtist"))
            && match.mbid.equalsIgnoreCase(row.optString("strMusicBrainzArtistID"))
            && ArtistMatch.norm(song.artist).equals(ArtistMatch.norm(row.optString("strArtist")))
            && !song.album.isEmpty() && ArtistMatch.titleKey(song.album).equals(ArtistMatch.titleKey(row.optString("strAlbum")));
    }
    static JSONObject album(JSONObject response,ArtistMatch song,ArtistSources.Match match){
        JSONArray rows=response.optJSONArray("album");
        if(rows==null || match.ambiguous || !match.matched)return null;
        JSONObject album=null;
        for(int i=0;i<rows.length();i++){
            JSONObject r=rows.optJSONObject(i);
            if(!credit(r,song,match) || !providerId(r.optString("idAlbum")) ||
                    !ArtistMatch.validId(r.optString("strMusicBrainzID")))continue;
            if(album!=null && !album.optString("idAlbum").equals(r.optString("idAlbum")))return null;
            album=r;
        }
        return album;
    }
    static ArtistCatalog fromAudio(JSONObject response,JSONObject album,ArtistMatch song,ArtistSources.Match match){
        JSONArray rows=response.optJSONArray("track");
        if(rows==null || !credit(album,song,match) || match.ambiguous || !match.matched)return null;
        ArtistCatalog catalog=new ArtistCatalog(song,match.mbid);
        catalog.audio=true;
        for(int i=0;i<rows.length() && catalog.tracks.size()<100;i++){
            JSONObject r=rows.optJSONObject(i);
            if(!credit(r,song,match) || !album.optString("idAlbum").equals(r.optString("idAlbum")) ||
                    !album.optString("strMusicBrainzID").equalsIgnoreCase(r.optString("strMusicBrainzAlbumID")) ||
                    !ArtistMatch.validId(r.optString("strMusicBrainzID")))continue;
            String title=ArtistMatch.clean(r.optString("strTrack",""));
            if(!title.isEmpty())catalog.tracks.add(track(song,title));
        }
        return catalog.matches(song)?catalog:null;
    }
    JSONObject entry(long now)throws JSONException{
        JSONArray songs=new JSONArray();
        for(String key:tracks)songs.put(key);
        return new JSONObject().put("by",owner).put("album",album).put("id",id).put("tracks",songs)
            .put("audio",audio).put("at",now);
    }
    static String find(JSONObject data,ArtistMatch song,long now,boolean allowAudio)throws JSONException{
        if(song.album.isEmpty() || song.title.isEmpty())return "";
        String by=ArtistMatch.scope(song.artist,"",""),album=ArtistMatch.scope(song.artist,"",ArtistMatch.titleKey(song.album));
        String wanted=track(song,song.title),found="";
        for(Iterator<String> it=data.keys();it.hasNext();){
            String key=it.next();
            if(!key.startsWith("d"+by+"."))continue;
            JSONObject entry=data.optJSONObject(key);
            if(!BrainzQueue.fresh(entry,now) || entry.optBoolean("audio") && !allowAudio || !by.equals(entry.optString("by")) ||
                    !album.equals(entry.optString("album")))continue;
            String id=entry.optString("id","");
            if(!ArtistMatch.validId(id))continue;
            JSONArray songs=entry.optJSONArray("tracks");
            if(songs==null)continue;
            for(int i=0;i<songs.length();i++)if(wanted.equals(songs.optString(i))){
                if(!found.isEmpty() && !found.equals(id))return ArtistMatch.UNKNOWN;
                found=id;break;
            }
        }
        return found;
    }
}
