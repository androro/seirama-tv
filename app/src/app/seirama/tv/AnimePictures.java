// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import app.seirama.tv.GalleryWall.Pick;

/** Decode only the chosen picture. Both surfaces use one verified disk cache and one download queue. */
final class AnimePictures<T> {
    interface Decoder<T> { T read(Pick pick)throws IOException; }
    static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
    private final Context ctx;
    private final boolean ambient,preview,adaptive,wall;
    final boolean pepper;
    final int downloads;
    private final int art,group,wallCategory;
    private final Set<String> wallHidden;
    private final Decoder<T> decoder;
    AnimePictures(Context context,boolean ambient,boolean preview,Decoder<T> decoder){
        ctx=context;this.ambient=ambient;this.preview=preview;this.decoder=decoder;
        adaptive=Prefs.store().getBoolean(key(AnimeMode.TIME),true);
        art=GalleryOptions.index(key(AnimeMode.SOURCE),AnimeMode.SOURCES);
        group=GalleryOptions.index(key(AnimeMode.GROUP),4);
        downloads=AnimeMode.downloads(art,Prefs.store().getInt(key(AnimeMode.PROVIDERS),0));
        wall=art==AnimeMode.CACHED || (downloads&AnimeMode.WALL)!=0;
        pepper=art==AnimeMode.CACHED || (downloads&AnimeMode.PEPPER)!=0;
        wallCategory=GalleryOptions.index(key(Wallhaven.CATEGORY),Wallhaven.CATEGORIES);
        wallHidden=new HashSet<>(Prefs.store().getStringSet(Wallhaven.HIDDEN,Collections.emptySet()));
    }
    private String key(String k){return AnimeMode.artKey(ambient,k);}
    static String wallId(String key){return key.startsWith("w:")?key.substring(2):"";}
    boolean download(String previous,BooleanSupplier live){
        if(preview || downloads==0 || !live.getAsBoolean())return false;
        boolean hit=wall && Wallhaven.preload(wallDir(),wallChoices(previous),live)!=null;
        if(pepper){
            int first=AnimeMode.period(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
            for(int n=0;n<4 && live.getAsBoolean();n++){
                int i=(first+n)%4;
                if(!AnimeLibrary.fresh(animeDir(),i,System.currentTimeMillis()) &&
                        !AnimeLibrary.fetch(animeDir(),i,live))break;
            }
        }
        return hit;
    }
    private File animeDir(){return new File(ctx.getCacheDir(),"anime-art");}
    private File wallDir(){return new File(ctx.getCacheDir(),"anime-wallhaven");}
    private List<Wallhaven.Art> wallChoices(String previous){
        return Wallhaven.order(wallCategory,wallHidden,previous,
                AnimeMode.period(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)),adaptive);
    }
    private T wallFrame(BooleanSupplier live,String last){
        File dir=wallDir();
        long now=System.currentTimeMillis();
        String previous=wallId(last);
        for(Wallhaven.Art a:wallChoices(previous)){
            if(!live.getAsBoolean())return null;
            if(!a.verified(dir,now))continue;
            if(a.id.equals(previous))return null;
            try{
                T frame=decoder.read(new Pick("w:"+a.id,AnimeMode.attribution(a.artist,true),a.file(dir),null));
                SmartCache.hit(a.file(dir));
                return frame;
            }catch(IOException | RuntimeException unavailable){}
        }
        return null;
    }
    T load(BooleanSupplier live,String last){
        if(art==AnimeMode.CACHED && !preview)Wallhaven.trim(wallDir(),System.currentTimeMillis(),0);
        if(art==AnimeMode.LOCAL){
            List<Pick> choices=new ArrayList<>();
            Set<String> selected=new HashSet<>(Prefs.store().getStringSet(key(AnimeMode.FILES),Collections.emptySet()));
            for(String key:selected)if(key.startsWith("content://"))choices.add(new Pick(key,"",null,Uri.parse(key)));
            for(File f:Photos.files(ctx))if(selected.contains("f:"+f.getName()))choices.add(new Pick("f:"+f.getName(),"",f,null));
            Collections.shuffle(choices);
            boolean keep=false;
            for(Pick item:choices){
                if(!live.getAsBoolean())return null;
                if(item.key.equals(last)){keep=true;continue;}
                try{return decoder.read(item);}catch(IOException | RuntimeException ignored){}
            }
            if(keep)return null;
        }
        // Try both collections without decoding two frames. A single available photo may stay in place.
        boolean mixed=wall && pepper;
        boolean wallFirst=wall && (!mixed || ThreadLocalRandom.current().nextBoolean());
        if(wallFirst){
            T frame=wallFrame(live,last);
            if(frame!=null || !live.getAsBoolean())return frame;
            if(!mixed && !wallId(last).isEmpty())return null;
        }
        if(pepper || !wall){
            T frame=pepperFrame(live,last,art==AnimeMode.LOCAL?0:group,pepper);
            if(frame!=null || !live.getAsBoolean())return frame;
        }
        if(wall && !wallFirst){
            T frame=wallFrame(live,last);
            if(frame!=null || !live.getAsBoolean())return frame;
        }
        return last.isEmpty()?pepperFrame(live,last,0,false):null;
    }
    private T pepperFrame(BooleanSupplier live,String last,int category,boolean cached){
        boolean[] available=new boolean[AnimeMode.COUNT];
        File dir=animeDir();
        long now=System.currentTimeMillis();
        for(int i=0;i<available.length;i++){
            if(!live.getAsBoolean())return null;
            available[i]=i<4 || cached && AnimeLibrary.fresh(dir,i-4,now);
            if(i>=4 && cached && !available[i] && !preview){
                File expired=AnimeLibrary.file(dir,i-4);
                if(expired.isFile() && !AnimeLibrary.fresh(dir,i-4,System.currentTimeMillis()))expired.delete();
            }
        }
        int previous=last.startsWith("a:")?Integer.parseInt(last.substring(2)):-1;
        int period=AnimeMode.period(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        while(live.getAsBoolean()){
            int i=AnimeMode.choose(category,period,adaptive,previous,available,ThreadLocalRandom.current().nextInt());
            if(i<0 || i==previous)return null;
            File file=i<4?null:AnimeLibrary.file(dir,i-4);
            if(file!=null && !AnimeLibrary.check(file,i-4)){available[i]=false;continue;}
            try{return decoder.read(new Pick("a:"+i,AnimeMode.attribution("David Revoy",false),file,null));}
            catch(IOException | RuntimeException invalid){available[i]=false;}
        }
        return null;
    }
}
