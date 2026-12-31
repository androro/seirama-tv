package app.seirama.tv;

import java.io.File;
import java.util.*;

/** Ambient owns source permissions, identity evidence and the on-disk cache. */
final class GalleryArtists {
    private GalleryArtists(){}
    static boolean maySearch(int source,int mode,boolean optedIn,boolean preview,boolean focused,boolean paused){
        return maySearch(GalleryMode.follows(source,mode),optedIn,preview,focused,paused);
    }
    static boolean maySearch(boolean follow,boolean optedIn,boolean preview,boolean focused,boolean paused){
        return follow && optedIn && !preview && focused && !paused;
    }
    static boolean rotate(boolean perSong,boolean playing,boolean changed,boolean hasPhoto){
        return perSong && playing && changed && hasPhoto;
    }
    // Called on the single search worker. Recheck the cache in case Ambient just saved an image.
    static AmbientCommons.Result find(AmbientCommons worker,String raw,int width,boolean aliases,
            java.util.function.BooleanSupplier live)throws Exception{
        if(!live.getAsBoolean() || worker.song==null || worker.song.stopped() || worker.song.title.isEmpty())return null;
        String[] names=AmbientSource.names(raw);
        if(names[0].isEmpty() || !names[0].equals(worker.song.artist))return null;
        if(!aliases)names=new String[]{names[0]};
        else if(ArtistMatch.KR.equals(worker.song.selected))names=new String[]{names[0],"세븐틴"};
        AmbientCommons.Result result=worker.choose(names,0,width,-1,live,new AmbientCommons.Lookup());
        return result!=null && live.getAsBoolean() && worker.song.accepts(result.photo)?result:null;
    }
    static String key(AmbientSource.Photo p){
        return ArtistMatch.validId(p.identity)?p.identity:"name:"+ArtistMatch.norm(p.performer);
    }
    static boolean eligible(AmbientSource.Photo p,ArtistSources sources,Set<String> excluded){
        if(p.nature>=0 || p.performer.isEmpty() || !sources.use(p.source) || p.regional && !sources.local ||
            p.rules!=ArtistEvidence.RULES || excluded.contains(Long.toString(p.id)))return false;
        if(ArtistMatch.validId(p.identity))return true;
        return p.source!=ArtistSources.FAN && p.identity.matches("song:[a-f0-9]{1,16}") &&
            !new ArtistMatch(p.performer,"","","",Collections.emptySet()).namesake;
    }
    static List<AmbientSource.Photo> collection(File dir,AmbientCache cache,ArtistSources sources,
            Set<String> excluded,Set<String> favorites,List<AmbientSource.Photo> photos,long now){
        List<AmbientSource.Photo> result=new ArrayList<>();
        for(AmbientSource.Photo p:photos){
            if(eligible(p,sources,excluded) && (favorites==null || favorites.contains(key(p))) &&
                    cache.usable(new File(dir,p.id+".img"),now))result.add(p);
        }
        return result;
    }
    static String credit(AmbientSource.Photo p){
        return p.author+" • "+p.performer;
    }
    static int accent(boolean colors,int fallback,int photo,int album){
        return !colors?fallback:album!=0?album:photo;
    }
}
