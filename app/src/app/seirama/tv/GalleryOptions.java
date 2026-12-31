package app.seirama.tv;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.widget.Toast;
import java.io.File;
import java.util.*;
import static app.seirama.tv.GalleryMode.*;

final class GalleryOptions {
    static final int PICK=5821,PICK_SAVER=5822;
    static boolean search(boolean anime){
        return Prefs.store().getBoolean(anime?AnimeMode.key(SEARCH):SEARCH,false);
    }
    static boolean followMusic(boolean anime,int source,int rotation){
        return Prefs.store().getBoolean(anime?AnimeMode.key(FOLLOW_MUSIC):FOLLOW_MUSIC,
                GalleryMode.legacyFollow(anime,source,rotation));
    }
    static int pauseMode(boolean anime){
        return GalleryMode.valid(PAUSE,Prefs.store().getInt(anime?AnimeMode.key(PAUSE):PAUSE,2),3);
    }
    static boolean on(String key){return Prefs.store().getBoolean(key,true);}
    static int index(String key,int size){return valid(key,Prefs.store().getInt(key,-1),size);}
    static String key(String k){return MaterialStyle.anime()?AnimeMode.key(k):k;}
    static float type(){return TYPE_SCALE[index(key(TYPE),TYPE_SCALE.length)];}
    static List<String> selected(){
        return selected(MaterialStyle.anime());
    }
    static List<String> selected(boolean anime){
        List<String> keys=new ArrayList<>(Prefs.store().getStringSet(anime?AnimeMode.FILES:FILES,Collections.emptySet()));
        Collections.sort(keys);return keys;
    }
    private final Activity a;
    private final NeoSettings panel;
    final boolean saver;
    private String artKey(String k){return AnimeMode.artKey(saver,k);}
    private List<String> files(){
        return saver?new ArrayList<>(Prefs.store().getStringSet(artKey(AnimeMode.FILES),Collections.emptySet())):selected();
    }
    GalleryOptions(Activity activity,NeoSettings panel){this(activity,panel,false);}
    GalleryOptions(Activity activity,NeoSettings panel,boolean saver){a=activity;this.panel=panel;this.saver=saver;}
    private void row(String name,String value,Runnable action){
        String help=name.equals(Ui.tr("Online artist search"))?Ui.tr("The TV checks the shared cache first. Set sources in Screensaver → Artist photos. If no photo matches, the selected collection stays visible."):
            name.equals(Ui.tr("Change photo each song"))?Ui.tr("Keep the same photo if no other photo is available for this artist."):
            name.equals(Ui.tr("Manage local photos"))?Ui.tr("Choose files on TV or USB"):
            name.equals(Ui.tr("Theme preview"))?Ui.tr("Preview Home without starting cameras or music."):
            name.equals(Ui.tr("Hide this photo"))?Ui.tr("Hide this photo in Gallery and Ambient on this TV?"):
            name.equals(Ui.tr("Use album colors"))?Ui.tr("Match the accent to the playing album cover."):
            name.equals(Ui.tr("Use photo colors"))?Ui.tr("Use the wallpaper to set the accent color."):
            name.equals(Ui.tr("Location beside photo credit"))?Ui.tr("Show the location when the photographer provided it."):
            name.equals(Ui.tr("Shuffle photos"))?Ui.tr("Rotate photos in random order."):
            name.equals(Ui.tr("Photo credits and sources"))?Ui.tr("See photographers, sources and licenses for built-in and cached photos."):
            name+"  ·  "+value;
        panel.add(name,value,help,action);
    }
    private void option(String key,String title,String... values){
        int n=index(key,values.length);
        String help=key.equals(key(CAPTION))?Ui.tr("Text in the bottom left, including Panorama and Cinema. The timer starts with each new wallpaper."):
            key.equals(SOURCE)?Ui.tr("Choose the collection used for the Home wallpaper."):
            key.equals(ROTATION)?Ui.tr("Follow playback or show saved artists even without music."):
            key.equals(EXPLORE)?Ui.tr("Choose the wallpaper or artwork from the highlighted title."):
            key.equals(IDLE)?Ui.tr("Hide Home controls after inactivity. Press a direction to bring them back."):
            key.equals(TRANSITION)?Ui.tr("Adjust how long artist photos take to fade."):
            key.equals(INTERVAL)?Ui.tr("Choose how often the wallpaper changes."):
            key.equals(FIT)?Ui.tr("Blended softens the edges with mirrored colors. Classic blur keeps the photo. Fill screen crops the photo."):
            key.equals(GLASS)?Ui.tr("Adjust how much of the photo shows through widgets."):
            key.equals(TYPE)?Ui.tr("Adjust the clock and Home labels."):
            key.equals(SHADE)?Ui.tr("Darken the edges to keep text readable."):
            key.equals(BRIGHT)?Ui.tr("Adjust wallpaper brightness without changing TV settings."):
            title+"  ·  "+values[n];
        java.util.function.IntConsumer set=i->{
            Prefs.store().edit().putInt(key,i).apply();Prefs.changed();
            if(key.equals(SOURCE) && (i==FIXED || i==LOCAL && files().isEmpty()))library();
            else if(key.equals(ROTATION) && i==FAVORITE && favorites().isEmpty())chooseFavorites();
        };
        if(key.equals(SOURCE) || key.equals(ROTATION))panel.add(title,values[n],help,()->
            SettingsPage.builder(a).setTitle(title).setSingleChoiceItems(values,n,(d,i)->{set.accept(i);show();})
                .setNegativeButton(Ui.tr("Back"),null).show());
        else panel.choice(title,values[n],help,values,n,set);
    }
    private void toggle(String key,String label){
        row(label,on(key)?Ui.tr("On"):Ui.tr("Off"),()->AmbientPrefs.set(key,!on(key)));
    }
    private void show(){if(!a.isFinishing() && !a.isDestroyed())panel.refresh();}
    void populate(){
        if(saver || MaterialStyle.anime()){animeOptions();return;}
        int mode=index(SOURCE,SOURCES);
        option(SOURCE,Ui.tr("Wallpaper source"),Ui.tr("Ambient landscape cache"),Ui.tr("Local photos"),
                Ui.tr("Mix"),Ui.tr("Single photo"),"Wikimedia Commons · "+Ui.tr("Online"),Ui.tr("launcher|Artist photos"));
        int rotation=index(ROTATION,3);
        if(mode==ARTISTS){
            option(ROTATION,Ui.tr("Artist wallpaper"),Ui.tr("Follow music"),Ui.tr("Shuffle collection"),Ui.tr("Favorite artists"));
            if(rotation==FAVORITE)row(Ui.tr("Choose favorite artists"),String.valueOf(favorites().size()),this::chooseFavorites);
        }
        musicPhotos(false,mode,rotation);
        if(artists(mode) || followMusic(false,mode,rotation)){
            if(!followMusic(false,mode,rotation) || !search(false))
                row(Ui.tr("Ambient cache only"),"ⓘ",()->info(Ui.tr("Gallery uses artist photos already saved by Ambient. If no photo matches, a landscape appears. No new artist searches.")));
            AmbientSource.Photo photo=GalleryWall.displayedArtist;
            Set<String> hidden=ArtistChoices.blocked();
            if(photo!=null && !hidden.contains(Long.toString(photo.id)))
                row(Ui.tr("Hide this photo"),photo.performer,()->hide(photo));
        }
        int hiddenCount=ArtistChoices.blocked().size();
        if(hiddenCount>0)row(Ui.tr("Restore hidden artist photos"),String.valueOf(hiddenCount),()->hide(null));
        row(Ui.tr("Manage local photos"),String.valueOf(files().size()),this::library);
        if(mode!=FIXED){
            option(INTERVAL,Ui.tr("Photo interval"),"10 min","1 min","5 min","15 min","30 min","60 min");
            if(mode!=ONLINE && !(mode==ARTISTS && rotation==RANDOM))toggle(SHUFFLE,Ui.tr("Shuffle photos"));
        }
        option(EXPLORE,Ui.tr("Explore background"),Ui.tr("Gallery wallpaper"),Ui.tr("Dynamic poster"));
        option(IDLE,Ui.tr("Panorama after inactivity"),Ui.tr("15 sec"),Ui.tr("30 sec"),Ui.tr("1 min"),Ui.tr("Off"));
        option(BRIGHT,Ui.tr("Wallpaper brightness"),"85%","100%","70%","55%");
        option(SHADE,Ui.tr("Edge shading"),Ui.tr("Medium"),Ui.tr("Strong"),Ui.tr("Soft"));
        option(GLASS,Ui.tr("Widget transparency"),"25%","13%","36%");
        option(TYPE,Ui.tr("Text size"),Ui.tr("Small"),Ui.tr("Medium"),Ui.tr("Large"));
        option(FIT,Ui.tr("Adaptive photo style"),Ui.tr("Blended"),Ui.tr("Classic blur"),Ui.tr("Fill screen"));
        toggle(COLOR,Ui.tr("Use photo colors"));
        captionOptions(local(mode));
        row(Ui.tr("Photo credits and sources"),"›",()->NeoSettings.photoCredits(a,!artists(mode)));
        row(Ui.tr("Theme preview"),"›",()->ThemePreview.show(a));
    }
    private void musicPhotos(boolean anime,int mode,int rotation){
        boolean enabled=followMusic(anime,mode,rotation);
        panel.add(Ui.tr("Artist photos during music"),enabled?Ui.tr("On"):Ui.tr("Off"),
            Ui.tr("Show a matching artist while music plays. Otherwise keep this collection."),
            ()->AmbientPrefs.set(key(FOLLOW_MUSIC),!enabled));
        if(!enabled)return;
        row(Ui.tr("Online artist search"),search(anime)?Ui.tr("On"):Ui.tr("Off"),this::toggleSearch);
        if(search(anime))row(Ui.tr("Photo source"),Ui.tr("Follow Ambient"),this::sourceInfo);
        toggle(key(CHANGE),Ui.tr("Change photo each song"));
        option(key(TRANSITION),Ui.tr("Artist photo transition"),Ui.tr("1 sec"),Ui.tr("0.5 sec"),Ui.tr("2 sec"),Ui.tr("Off"));
        if(anime || on(COLOR))toggle(key(MUSIC_COLOR),Ui.tr("Use album colors"));
        String[] names={Ui.tr("Keep current photo"),Ui.tr("Return immediately"),Ui.tr("After 30 seconds")};
        int pause=pauseMode(anime);
        panel.choice(Ui.tr("When paused"),names[pause],Ui.tr("Return to the selected collection after pausing."),
            names,pause,i->{Prefs.store().edit().putInt(key(PAUSE),i).apply();Prefs.changed();});
        if(!anime && mode==ARTISTS && rotation==FOLLOW)
            option(STOP,Ui.tr("When music is off"),Ui.tr("Landscapes"),Ui.tr("Shuffle collection"));
        if(anime)row(Ui.tr("Artist photo credits"),"›",()->NeoSettings.photoCredits(a,false));
    }
    private void animeFlag(String key,String name,String help,boolean fallback){
        boolean enabled=Prefs.store().getBoolean(key,fallback);
        panel.add(name,enabled?Ui.tr("On"):Ui.tr("Off"),help,()->AmbientPrefs.set(key,!enabled));
    }
    private void captionOptions(boolean local){
        option(key(CAPTION),Ui.tr("Wallpaper credit"),Ui.tr("Always show"),Ui.tr("Show for 10 seconds"),Ui.tr("Hide"));
        if(index(key(CAPTION),3)==HIDDEN)return;
        if(!MaterialStyle.anime())toggle(CREDIT,Ui.tr("Location beside photo credit"));
        if(local){
            String pref=key(FILENAME);
            boolean enabled=Prefs.store().getBoolean(pref,false);
            panel.add(Ui.tr("Show local file name"),enabled?Ui.tr("On"):Ui.tr("Off"),
                    Ui.tr("Show just the file name for a photo from the TV or USB."),()->AmbientPrefs.set(pref,!enabled));
        }
    }
    private void providers(int selected){
        String title=Ui.tr("Online providers");
        boolean[] checked={(selected&AnimeMode.PEPPER)!=0,(selected&AnimeMode.WALL)!=0};
        SettingsPage.builder(a).setTitle(title)
            .setMultiChoiceItems(new String[]{"Pepper&Carrot","Wallhaven"},checked,(d,i,on)->checked[i]=on)
            .setPositiveButton(Ui.tr("Save"),(d,i)->{
                int mask=(checked[0]?AnimeMode.PEPPER:0)|(checked[1]?AnimeMode.WALL:0);
                if(mask==0){
                    Toast.makeText(a,Ui.tr("Select a provider or choose an offline source."),Toast.LENGTH_SHORT).show();
                    providers(selected);return;
                }
                String domains=mask==AnimeMode.BOTH?"www.peppercarrot.com + w.wallhaven.cc":
                        mask==AnimeMode.PEPPER?"www.peppercarrot.com":"w.wallhaven.cc";
                SettingsPage.builder(a).setTitle(title)
                    .setMessage(domains+"\n\n"+Ui.tr("Download reviewed illustrations from these sites? The shared cache holds up to 50 MB for 30 days."))
                    .setPositiveButton(Ui.tr("OK"),(dialog,which)->{
                        Prefs.store().edit().putInt(artKey(AnimeMode.SOURCE),AnimeMode.ONLINE).putInt(artKey(AnimeMode.PROVIDERS),mask).apply();
                        Prefs.changed();show();
                    }).setNegativeButton(Ui.tr("Cancel"),null).show();
            }).setNegativeButton(Ui.tr("Cancel"),null).show();
    }
    private void animeOptions(){
        if(!saver)option(AnimeMode.PALETTE,Ui.tr("Anime palette"),Ui.tr("Dynamic"),"Sakura","Midnight","Sunset","Winter","Slice of Life");
        String[] sources={Ui.tr("Built-in art"),Ui.tr("Online collection"),Ui.tr("Cached art"),Ui.tr("TV or USB")};
        int stored=index(artKey(AnimeMode.SOURCE),AnimeMode.SOURCES);
        int source=AnimeMode.source(stored);
        int selected=AnimeMode.selection(stored,Prefs.store().getInt(artKey(AnimeMode.PROVIDERS),0));
        panel.add(Ui.tr("Wallpaper source"),sources[source],Ui.tr("Mix both online providers, use saved art offline or choose your own files."),
            ()->SettingsPage.builder(a).setTitle(Ui.tr("Wallpaper source")).setSingleChoiceItems(sources,source,(d,i)->{
                if(i==AnimeMode.ONLINE)providers(selected);
                else if(i==AnimeMode.LOCAL){
                    SettingsPage.builder(a).setTitle(sources[i])
                        .setMessage(Ui.tr("Only pictures you select will be used. The family filter does not check your own files."))
                        .setPositiveButton(Ui.tr("OK"),(dialog,which)->animeSource(i))
                        .setNegativeButton(Ui.tr("Cancel"),null).show();
                }else animeSource(i);
            }).setNegativeButton(Ui.tr("Back"),null).show());
        if(source==AnimeMode.LOCAL)row(Ui.tr("Manage local photos"),String.valueOf(files().size()),this::library);
        else{
            boolean online=source==AnimeMode.ONLINE,cache=source==AnimeMode.CACHED;
            if(online)panel.add(Ui.tr("Online providers"),selected==AnimeMode.BOTH?"Pepper&Carrot + Wallhaven":
                    selected==AnimeMode.PEPPER?"Pepper&Carrot":"Wallhaven",
                    Ui.tr("Select one or both providers. Each collection has its own filter."),()->providers(selected));
            if(!online || (selected&AnimeMode.PEPPER)!=0){
                option(artKey(AnimeMode.GROUP),"Pepper&Carrot",Ui.tr("All illustrations"),"Pepper & Carrot","Shichimi & Yuzu",Ui.tr("Landscapes"));
                if(cache || online){
                    File dir=new File(a.getCacheDir(),"anime-art");
                    int count=0;
                    for(int j=0;j<AnimeLibrary.REMOTE.length;j++)if(AnimeLibrary.fresh(dir,j,System.currentTimeMillis()))count++;
                    panel.add(Ui.tr("Pepper&Carrot cache"),count+" / 4",Ui.tr("Built-in artwork is used when a download is unavailable."),this::credits);
                }
            }
            if(cache || online && (selected&AnimeMode.WALL)!=0)wallOptions();
            animeFlag(artKey(AnimeMode.TIME),Ui.tr("Match time of day"),Ui.tr("Prefer morning, daytime, sunset or night artwork using the TV clock."),true);
        }
        if(saver){
            row(Ui.tr("Photo credits and sources"),"›",this::credits);
            return;
        }
        musicPhotos(true,LOCAL,FOLLOW);
        captionOptions(source==AnimeMode.LOCAL);
        option(key(INTERVAL),Ui.tr("Photo interval"),"10 min","1 min","5 min","15 min","30 min","60 min");
        option(key(IDLE),Ui.tr("Panorama after inactivity"),Ui.tr("15 sec"),Ui.tr("30 sec"),Ui.tr("1 min"),Ui.tr("Off"));
        animeFlag(AnimeMode.CINEMA,Ui.tr("Cinema mode"),Ui.tr("Hide the clock and weather in Panorama. Press a direction to return."),false);
        animeFlag(AnimeMode.SMART,Ui.tr("Smart crop"),Ui.tr("Keep more of the upper portion of portraits in view."),true);
        animeFlag(AnimeMode.PETALS,Ui.tr("Sakura petals"),Ui.tr("Light petals on Home. Paused in power saver and reduced motion."),false);
        option(key(BRIGHT),Ui.tr("Wallpaper brightness"),"85%","100%","70%","55%");
        option(key(SHADE),Ui.tr("Edge shading"),Ui.tr("Medium"),Ui.tr("Strong"),Ui.tr("Soft"));
        option(key(GLASS),Ui.tr("Widget transparency"),"25%","13%","36%");
        option(key(TYPE),Ui.tr("Text size"),Ui.tr("Small"),Ui.tr("Medium"),Ui.tr("Large"));
        row(Ui.tr("Photo credits and sources"),"›",this::credits);
        row(Ui.tr("Theme preview"),"›",()->ThemePreview.show(a));
    }
    private void wallOptions(){
        option(artKey(Wallhaven.CATEGORY),Ui.tr("Wallhaven category"),Ui.tr("Random selection"),"Sakura",
                Ui.tr("Anime city"),Ui.tr("Anime night"),Ui.tr("Anime scenery"),Ui.tr("Slice of life"),Ui.tr("Anime characters"));
        Set<String> hidden=new HashSet<>(Prefs.store().getStringSet(Wallhaven.HIDDEN,Collections.emptySet()));
        int category=index(artKey(Wallhaven.CATEGORY),Wallhaven.CATEGORIES);
        int available=0,cached=0;
        File dir=new File(a.getCacheDir(),"anime-wallhaven");
        long now=System.currentTimeMillis();
        for(Wallhaven.Art art:Wallhaven.ART)if(art.matches(category,hidden)){
            available++;
            if(art.fresh(dir,now))cached++;
        }
        panel.add(Ui.tr("Wallhaven cache"),cached+" / "+available,available==0?
            Ui.tr("All wallpapers here are hidden. Restore one or choose another category."):
            Ui.tr("Up to 50 MB for 30 days. If offline, Home uses cached or built-in art."),this::credits);
        Wallhaven.Art shown=saver?null:GalleryWall.displayedWall();
        if(shown!=null && shown.matches(category,hidden)){
            String title=Ui.tr("Hide this wallpaper");
            panel.add(title,shown.title,shown.label(),()->SettingsPage.builder(a).setTitle(title)
                .setMessage(shown.label()).setPositiveButton(Ui.tr("Hide"),(d,i)->{
                    hidden.add(shown.id);saveHidden(hidden);
                }).setNegativeButton(Ui.tr("Cancel"),null).show());
        }
        panel.add(Ui.tr("Hidden wallpapers"),String.valueOf(hidden.size()),
            Ui.tr("Checked wallpapers are hidden. Uncheck to restore them on this TV."),()->{
                int size=Wallhaven.ART.length;
                boolean[] checked=new boolean[size];
                String[] labels=new String[size];
                for(int i=0;i<size;i++){
                    labels[i]=Wallhaven.ART[i].label();
                    checked[i]=hidden.contains(Wallhaven.ART[i].id);
                }
                SettingsPage.builder(a).setTitle(Ui.tr("Hidden wallpapers"))
                    .setMultiChoiceItems(labels,checked,(d,i,on)->checked[i]=on)
                    .setPositiveButton(Ui.tr("Save"),(d,index)->{
                        Set<String> saved=new HashSet<>();
                        for(int i=0;i<size;i++)if(checked[i])saved.add(Wallhaven.ART[i].id);
                        saveHidden(saved);
                    }).setNegativeButton(Ui.tr("Cancel"),null).show();
            });
    }
    private void saveHidden(Set<String> hidden){
        Prefs.store().edit().putStringSet(Wallhaven.HIDDEN,new HashSet<>(hidden)).apply();
        Prefs.changed();show();
    }
    private void credits(){
        SettingsPage.builder(a).setTitle(Ui.tr("Photo credits and sources")).article(
            Wallhaven.credits()+"\n\n"+AnimeLibrary.CREDITS+"\n\n"+
            String.join("\n",AnimeMode.NAMES)).setPositiveButton(Ui.tr("Close"),null).show();
    }
    private void animeSource(int index){
        SharedPreferences.Editor edit=Prefs.store().edit().putInt(artKey(AnimeMode.SOURCE),index);
        int old=index(artKey(AnimeMode.SOURCE),AnimeMode.SOURCES);
        if(old==AnimeMode.WALLHAVEN || old==AnimeMode.ONLINE)
            edit.putInt(artKey(AnimeMode.PROVIDERS),AnimeMode.selection(old,Prefs.store().getInt(artKey(AnimeMode.PROVIDERS),0)));
        edit.apply();
        Prefs.changed();show();
        if(index==AnimeMode.LOCAL && files().isEmpty())library();
    }
    private void toggleSearch(){
        if(search(MaterialStyle.anime())){AmbientPrefs.set(key(SEARCH),false);show();return;}
        ThemeDialogs.builder(a).setTitle(Ui.tr("Online artist search"))
            .setMessage(Ui.tr("Allow this theme to request missing artist photos using the artist name or public artist and album IDs? Lyrics and Spotify IDs stay on the TV."))
            .setPositiveButton(Ui.tr("Enable"),(d,i)->{AmbientPrefs.set(key(SEARCH),true);show();})
            .setNegativeButton(Ui.tr("Cancel"),(d,i)->show()).show();
    }
    private void sourceInfo(){
        ArtistSources src=AmbientPrefs.sources();
        List<String> active=new ArrayList<>();
        if(src.use(ArtistSources.AUDIO))active.add("TheAudioDB");
        if(src.use(ArtistSources.FAN))active.add("Fanart.tv"+(ArtistKey.configured()?"":" • "+Ui.tr("Key required")));
        if(src.use(ArtistSources.WIKI))active.add("Wikimedia Commons");
        info((active.isEmpty()?Ui.tr("No active sources"):String.join(" → ",active))+"\n\n"+
            Ui.tr("The TV checks the shared cache first. Set sources in Screensaver → Artist photos. If no photo matches, the selected collection stays visible."));
    }
    static Set<String> favorites(){
        return new HashSet<>(Prefs.store().getStringSet(FAVORITES,Collections.emptySet()));
    }
    private void info(String message){
        SettingsPage.builder(a).setTitle(Ui.tr("launcher|Artist photos")).setMessage(message)
            .setPositiveButton(Ui.tr("Back"),(d,i)->show()).show();
    }
    private void hide(AmbientSource.Photo photo){
        ThemeDialogs.builder(a).setTitle(photo==null?Ui.tr("Restore hidden artist photos"):GalleryArtists.credit(photo))
            .setMessage(photo==null?Ui.tr("Restore photos hidden from Gallery and Ambient? Song corrections will stay in place."):
                Ui.tr("Hide this photo in Gallery and Ambient on this TV?"))
            .setPositiveButton(android.R.string.ok,(d,i)->{ArtistChoices.block(photo==null?-1:photo.id);show();})
            .setNegativeButton(Ui.tr("Cancel"),(d,i)->show()).show();
    }
    private void chooseFavorites(){
        new Thread(()->{
            File dir=AmbientPhotos.folder(a);
            Map<String,String> names=new LinkedHashMap<>();
            for(AmbientSource.Photo p:GalleryArtists.collection(dir,AmbientPrefs.cache(),AmbientPrefs.sources(),
                    ArtistChoices.excluded(),null,AmbientCommons.credits(dir),System.currentTimeMillis()))
                names.put(GalleryArtists.key(p),p.performer);
            List<String> ids=new ArrayList<>(names.keySet());
            ids.sort((x,y)->names.get(x).compareToIgnoreCase(names.get(y)));
            a.runOnUiThread(()->{
                if(a.isFinishing() || a.isDestroyed())return;
                if(ids.isEmpty()){info(Ui.tr("No artist photos in the cache yet. Play music with artist photos enabled in Ambient."));return;}
                Set<String> selected=favorites();
                String[] labels=new String[ids.size()];
                boolean[] checked=new boolean[ids.size()];
                for(int i=0;i<ids.size();i++){
                    String id=ids.get(i),name=names.get(id);
                    boolean duplicate=i>0 && name.equalsIgnoreCase(names.get(ids.get(i-1))) ||
                        i+1<ids.size() && name.equalsIgnoreCase(names.get(ids.get(i+1)));
                    labels[i]=duplicate?name+" • "+id.substring(0,Math.min(8,id.length())):name;
                    checked[i]=selected.contains(id);
                }
                SettingsPage.builder(a).setTitle(Ui.tr("Favorite artists"))
                    .setMultiChoiceItems(labels,checked,(d,i,on)->{if(on)selected.add(ids.get(i));else selected.remove(ids.get(i));})
                    .setPositiveButton(Ui.tr("Save"),(d,i)->{
                        Prefs.store().edit().putStringSet(FAVORITES,selected).apply();Prefs.changed();show();
                    }).setNegativeButton(Ui.tr("Cancel"),(d,i)->show()).show();
            });
        },"GalleryFavorites").start();
    }
    private void library(){
        List<String> keys=files();
        for(File f:Photos.files(a)){
            String key="f:"+f.getName();
            if(!keys.contains(key))keys.add(key);
        }
        boolean anime=saver || MaterialStyle.anime(),single=!anime && index(SOURCE,SOURCES)==FIXED;
        String active=Prefs.store().getString(SINGLE,"");
        List<String> labels=new ArrayList<>();
        labels.add(Ui.tr("Choose files on TV or USB"));
        labels.add(Ui.tr("Open My Photos"));
        Set<String> enabled=Prefs.store().getStringSet(anime?AnimeMode.artKey(saver,AnimeMode.FILES):FILES,Collections.emptySet());
        for(String key:keys){
            String name=key.startsWith("f:")?key.substring(2):Uri.parse(key).getLastPathSegment();
            labels.add((single?key.equals(active):enabled.contains(key))?"✓  "+name:"    "+name);
        }
        SettingsPage.builder(a).setTitle(single?Ui.tr("Single photo"):Ui.tr("Local photos"))
            .setItems(labels.toArray(new String[0]),(d,i)->{
                if(i==0){pick(single);return;}
                if(i==1){a.startActivity(new Intent(a,PhotosActivity.class));return;}
                String key=keys.get(i-2);
                Set<String> saved=new HashSet<>(enabled);
                SharedPreferences.Editor e=Prefs.store().edit();
                if(single){saved.add(key);e.putString(SINGLE,key);}
                else if(!saved.add(key)){
                    saved.remove(key);
                    if(!anime && active.equals(key))e.remove(SINGLE);
                    if(key.startsWith("content://") && !selected(!anime).contains(key) &&
                            !(saver?selected(true):Prefs.store().getStringSet(AnimeMode.artKey(true,AnimeMode.FILES),Collections.emptySet())).contains(key))try{
                        a.getContentResolver().releasePersistableUriPermission(Uri.parse(key),Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }catch(RuntimeException ignored){}
                }
                if(!anime && !local(index(SOURCE,SOURCES)) && !saved.isEmpty())e.putInt(SOURCE,LOCAL);
                e.putStringSet(anime?AnimeMode.artKey(saver,AnimeMode.FILES):FILES,saved).apply();Prefs.changed();
                if(single)show();else library();
            }).setNegativeButton(Ui.tr("Back"),(d,i)->show()).show();
    }
    private void pick(boolean single){
        try{
            a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,!single)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),saver?PICK_SAVER:PICK);
        }catch(ActivityNotFoundException | SecurityException missing){
            Toast.makeText(a,Ui.tr("No file picker available on this TV."),Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(a,PhotosActivity.class));
        }
    }
    static void receive(Activity a,Intent data,boolean saver){
        boolean anime=saver || MaterialStyle.anime(),single=!anime && index(SOURCE,SOURCES)==FIXED;
        Set<String> saved=new HashSet<>(Prefs.store().getStringSet(anime?AnimeMode.artKey(saver,AnimeMode.FILES):FILES,Collections.emptySet()));
        ClipData clip=data.getClipData();
        int count=clip==null?1:Math.min(100,clip.getItemCount());
        String first=null;
        for(int i=0;i<count;i++){
            Uri uri=clip==null?data.getData():clip.getItemAt(i).getUri();
            if(uri==null || !"content".equals(uri.getScheme()) || saved.size()>=100 && !saved.contains(uri.toString()))continue;
            try{a.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(RuntimeException unavailable){continue;}
            saved.add(uri.toString());if(first==null)first=uri.toString();
            if(single)break;
        }
        if(first==null)Toast.makeText(a,Ui.tr("Could not keep access. Try My Photos."),Toast.LENGTH_LONG).show();
        else{
            SharedPreferences.Editor e=Prefs.store().edit().putStringSet(anime?AnimeMode.artKey(saver,AnimeMode.FILES):FILES,saved);
            if(single)e.putString(SINGLE,first);
            else if(!anime && !local(index(SOURCE,SOURCES)))e.putInt(SOURCE,LOCAL);
            e.apply();Prefs.changed();
        }
        if(a instanceof SettingsActivity && ((SettingsActivity)a).pageRoot()!=null)((SettingsActivity)a).pageRoot().refresh();
    }
}
