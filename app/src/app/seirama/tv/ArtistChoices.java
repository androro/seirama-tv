package app.seirama.tv;

import android.content.*;
import java.util.*;

/** Device-only choices. Last song is separate from the status report and prefetch results. */
final class ArtistChoices {
    @SuppressWarnings("deprecation")
    private static SharedPreferences prefs(){
        return Prefs.context().getSharedPreferences("ambientCorrections",Context.MODE_MULTI_PROCESS);
    }
    private static final String BLOCKED="hiddenPhotos";
    static Set<String> blocked(){
        return new HashSet<>(prefs().getStringSet(BLOCKED,Collections.emptySet()));
    }
    static void block(long id){
        Set<String> ids=blocked();
        if(id>0)ids.add(Long.toString(id));else ids.clear();
        prefs().edit().putStringSet(BLOCKED,ids).apply();
        Prefs.changed();
    }
    // A slideshow has no current song. Omit photos rejected for any song.
    static Set<String> excluded(){
        SharedPreferences p=prefs();
        Set<String> ids=blocked();
        for(String key:p.getAll().keySet())if(key.startsWith("hide."))
            ids.addAll(p.getStringSet(key,Collections.emptySet()));
        return ids;
    }
    static ArtistMatch read(String artist,String title,String album){
        SharedPreferences p=prefs();
        String key=ArtistMatch.scope(artist,title,album);
        ArtistMatch song=new ArtistMatch(artist,title,album,
            p.getString("choice."+key,""),new HashSet<>(p.getStringSet("hide."+key,Collections.emptySet())));
        song.blocked=blocked();
        return song;
    }
    static ArtistMatch last(){
        SharedPreferences p=prefs();
        return read(p.getString("artist",""),p.getString("title",""),p.getString("album",""));
    }
    static void current(ArtistMatch track,long id){
        prefs().edit().putString("artist",track.artist).putString("title",track.title).putString("album",track.album)
            .putLong("photo",id).apply();
    }
    static void clearLast(){prefs().edit().remove("artist").remove("title").remove("album").remove("photo").apply();}
    static long photo(){return prefs().getLong("photo",-1);}
    static void save(ArtistMatch song,String value,long hidden){
        SharedPreferences.Editor e=prefs().edit();
        if(hidden>0){
            Set<String> ids=new HashSet<>(song.hidden);
            ids.add(Long.toString(hidden));
            e.putStringSet("hide."+song.key,ids);
        }else if(value.isEmpty()){
            e.remove("choice."+song.key).remove("hide."+song.key);
        }else e.putString("choice."+song.key,value);
        if(song.key.equals(last().key))e.remove("photo");
        e.apply();
        AmbientCommons.retry(song.artist);
    }
}
