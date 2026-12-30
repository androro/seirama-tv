package app.seirama.tv;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.widget.Toast;
import java.io.File;
import java.util.*;
import static app.seirama.tv.GalleryMode.*;

final class GalleryOptions {
    static final int PICK=5821;
    static boolean search(){return Prefs.store().getBoolean(SEARCH,false);}
    static boolean on(String key){return Prefs.store().getBoolean(key,true);}
    static int index(String key,int size){return valid(key,Prefs.store().getInt(key,-1),size);}
    static float type(){return TYPE_SCALE[index(TYPE,TYPE_SCALE.length)];}
    static List<String> selected(){
        List<String> keys=new ArrayList<>(Prefs.store().getStringSet(FILES,Collections.emptySet()));
        Collections.sort(keys);return keys;
    }
    private final Activity a;
    private final NeoSettings panel;
    GalleryOptions(Activity activity,NeoSettings panel){a=activity;this.panel=panel;}
    private void row(String name,String value,Runnable action){
        String help=name.equals(Ui.tr("Online artist search"))?Ui.tr("Gallery checks the Ambient cache first. Manage sources in Screensaver → Artist photos. If no match is found, a landscape appears."):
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
        String help=key.equals(SOURCE)?Ui.tr("Choose the collection used for the Home wallpaper."):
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
            if(key.equals(SOURCE) && (i==FIXED || i==LOCAL && selected().isEmpty()))library();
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
        int mode=index(SOURCE,SOURCES);
        option(SOURCE,Ui.tr("Wallpaper source"),Ui.tr("Ambient landscape cache"),Ui.tr("Local photos"),
                Ui.tr("Mix"),Ui.tr("Single photo"),"Wikimedia Commons · "+Ui.tr("Online"),Ui.tr("launcher|Artist photos"));
        int rotation=index(ROTATION,3);
        if(mode==ARTISTS){
            option(ROTATION,Ui.tr("Artist wallpaper"),Ui.tr("Follow music"),Ui.tr("Shuffle collection"),Ui.tr("Favorite artists"));
            if(rotation==FAVORITE)row(Ui.tr("Choose favorite artists"),String.valueOf(favorites().size()),this::chooseFavorites);
            if(rotation==FOLLOW){
                row(Ui.tr("Online artist search"),search()?Ui.tr("On"):Ui.tr("Off"),this::toggleSearch);
                if(search())row(Ui.tr("Photo source"),Ui.tr("Follow Ambient"),this::sourceInfo);
                toggle(CHANGE,Ui.tr("Change photo each song"));
                option(TRANSITION,Ui.tr("Artist photo transition"),Ui.tr("1 sec"),Ui.tr("0.5 sec"),Ui.tr("2 sec"),Ui.tr("Off"));
                if(on(COLOR))toggle(MUSIC_COLOR,Ui.tr("Use album colors"));
                option(PAUSE,Ui.tr("When paused"),Ui.tr("Keep current photo"),Ui.tr("Landscapes"));
                option(STOP,Ui.tr("When music is off"),Ui.tr("Landscapes"),Ui.tr("Shuffle collection"));
            }
        }
        if(artists(mode)){
            if(!follows(mode,rotation) || !search())
                row(Ui.tr("Ambient cache only"),"ⓘ",()->info(Ui.tr("Gallery uses artist photos already saved by Ambient. If no photo matches, a landscape appears. No new artist searches.")));
            AmbientSource.Photo photo=GalleryWall.displayedArtist;
            Set<String> hidden=ArtistChoices.blocked();
            if(photo!=null && !hidden.contains(Long.toString(photo.id)))
                row(Ui.tr("Hide this photo"),photo.performer,()->hide(photo));
        }
        int hiddenCount=ArtistChoices.blocked().size();
        if(hiddenCount>0)row(Ui.tr("Restore hidden artist photos"),String.valueOf(hiddenCount),()->hide(null));
        row(Ui.tr("Manage local photos"),String.valueOf(selected().size()),this::library);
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
        toggle(CREDIT,Ui.tr("Location beside photo credit"));
        row(Ui.tr("Photo credits and sources"),"›",()->NeoSettings.photoCredits(a,!artists(mode)));
        row(Ui.tr("Theme preview"),"›",()->ThemePreview.show(a));
    }
    private void toggleSearch(){
        if(search()){AmbientPrefs.set(SEARCH,false);show();return;}
        ThemeDialogs.builder(a).setTitle(Ui.tr("Online artist search"))
            .setMessage(Ui.tr("When Gallery is visible and a photo is missing, send the artist name or public artist and album IDs to enabled Ambient sources? Song titles, lyrics and Spotify IDs stay on the TV."))
            .setPositiveButton(Ui.tr("Enable"),(d,i)->{AmbientPrefs.set(SEARCH,true);show();})
            .setNegativeButton(Ui.tr("Cancel"),(d,i)->show()).show();
    }
    private void sourceInfo(){
        ArtistSources src=AmbientPrefs.sources();
        List<String> active=new ArrayList<>();
        if(src.use(ArtistSources.AUDIO))active.add("TheAudioDB");
        if(src.use(ArtistSources.FAN))active.add("Fanart.tv"+(ArtistKey.configured()?"":" • "+Ui.tr("Key required")));
        if(src.use(ArtistSources.WIKI))active.add("Wikimedia Commons");
        info((active.isEmpty()?Ui.tr("No active sources"):String.join(" → ",active))+"\n\n"+
            Ui.tr("Gallery checks the Ambient cache first. Manage sources in Screensaver → Artist photos. If no match is found, a landscape appears."));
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
        List<String> keys=selected();
        for(File f:Photos.files(a)){
            String key="f:"+f.getName();
            if(!keys.contains(key))keys.add(key);
        }
        boolean single=index(SOURCE,SOURCES)==FIXED;
        String active=Prefs.store().getString(SINGLE,"");
        List<String> labels=new ArrayList<>();
        labels.add(Ui.tr("Choose files on TV or USB"));
        labels.add(Ui.tr("Open My Photos"));
        Set<String> enabled=Prefs.store().getStringSet(FILES,Collections.emptySet());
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
                    if(active.equals(key))e.remove(SINGLE);
                    if(key.startsWith("content://"))try{
                        a.getContentResolver().releasePersistableUriPermission(Uri.parse(key),Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }catch(RuntimeException ignored){}
                }
                if(!local(index(SOURCE,SOURCES)) && !saved.isEmpty())e.putInt(SOURCE,LOCAL);
                e.putStringSet(FILES,saved).apply();Prefs.changed();
                if(single)show();else library();
            }).setNegativeButton(Ui.tr("Back"),(d,i)->show()).show();
    }
    private void pick(boolean single){
        try{
            a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,!single)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK);
        }catch(ActivityNotFoundException | SecurityException missing){
            Toast.makeText(a,Ui.tr("No file picker available on this TV."),Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(a,PhotosActivity.class));
        }
    }
    static void receive(Activity a,Intent data){
        boolean single=index(SOURCE,SOURCES)==FIXED;
        Set<String> saved=new HashSet<>(selected());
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
            SharedPreferences.Editor e=Prefs.store().edit().putStringSet(FILES,saved);
            if(single)e.putString(SINGLE,first);
            else if(!local(index(SOURCE,SOURCES)))e.putInt(SOURCE,LOCAL);
            e.apply();Prefs.changed();
        }
        if(a instanceof SettingsActivity && ((SettingsActivity)a).pageRoot()!=null)((SettingsActivity)a).pageRoot().refresh();
    }
}
