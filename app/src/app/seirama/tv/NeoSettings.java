package app.seirama.tv;

import android.content.Intent;
import android.graphics.*;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.*;
import static app.seirama.tv.NeoHome.*;

/** Two-pane settings for the Neo home. The existing settings view still owns the system dialogs. */
final class NeoSettings {
    static final int STYLE=0, CARDS=1, WEATHER=2, CAMERA=3, MUSIC=4, SAVER=5, FEEDS=6, APPS=7, PERFORMANCE=8, SYSTEM=9, MORE=10;
    private static final String[] TITLES=Labels.options(new String[]{Labels.key("Personalization"),Labels.key("Manage widgets"),Labels.key("Weather"),Labels.key("CCTV cameras"),Labels.key("Music & lyrics"),
            "Screensaver",Labels.key("Explore"),Labels.key("Apps"),Labels.key("Performance & storage"),Labels.key("System"),Labels.key("Advanced")});
    private static final String[] ICONS={"sparkles","apps","cloud","live_tv","speaker","bedtime","play","store","bolt","settings","toggle"};
    private static final int[] TINT={0xFFB19AFF,0xFF67EBA6,0xFF97DCFF,0xFF7EDAFF,0xFFFF88B3,SUN,0xFFFF8668,0xFF9FAAFF,0xFF87DBEB,0xFF74E0CC,0xFFFFBE7D};
    static int performanceTint(){return TINT[PERFORMANCE];}
    private static final int LIMIT=7;
    private final SettingsActivity.SettingsView host;
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint normal=Ui.text(Ui.medium,33,PAPER), bold=Ui.text(Ui.bold,34,INK);
    private final RectF rect=new RectF();
    private final List<Row> rows=new ArrayList<>();
    private List<String[]> sources;
    private boolean loadingSources;
    private boolean inside, moving;
    private boolean providers,artistPage,artistBusy,cachePage,cacheBusy;
    private int artistReturn,cacheReturn,artworkIndex,providerReturn,galleryReturn;
    private int artistStart,cacheStart,providerStart,galleryStart;
    private GalleryOptions gallery;
    private final android.content.Context context;
    private String childPath,childTitle;
    private final int[] lastRow=new int[TITLES.length],lastTop=new int[TITLES.length];
    private int index, start;
    int category;
    private static final class Row {
        final String label,value,help;
        final Runnable run;
        java.util.function.IntConsumer step;
        Row(String label,String value,String help,Runnable run){
            this.label=label;this.value=value;this.help=help;this.run=run;
        }
    }
    NeoSettings(SettingsActivity.SettingsView host){
        this.host=host;context=host.getContext();
        refresh();
    }
    // Draw the same navigation rail for native lists, reports and text editors.
    NeoSettings(android.content.Context context,int section){
        this.context=context;host=null;category=section;inside=true;
    }
    private String heading(){
        return gallery!=null?(gallery.saver?Ui.tr("Ambient illustrations"):MaterialStyle.anime()?"Anime":"Gallery"):cachePage?Ui.tr("Ambient photo cache"):artistPage?Ui.tr("launcher|Artist photos"):
            providers?Ui.tr("Lyrics providers"):TITLES[category];
    }
    String path(){
        String name=heading();
        return name.equals(TITLES[category])?name:TITLES[category]+"  ›  "+name;
    }
    void drawPage(Canvas c,float k,String parent,String title){
        childPath=parent;childTitle=title;
        draw(c,k);
    }
    private boolean pageHeader(Canvas c,int fg,int title){
        if(childTitle==null){
            if(!heading().equals(TITLES[category]))label(c,TITLES[category]+"  ›  "+heading(),711,120,32,850,fg,true);
            return false;
        }
        label(c,childPath,717,121,34,850,fg,true);
        label(c,childTitle,735,232,39,1052,title,true);
        guide(c,Ui.tr("↑ ↓   Select      OK   Confirm      Back   Return"),90,1045,26,1710,fg,true);
        c.restore();return true;
    }
    void loadSources(){
        if(loadingSources)return;
        loadingSources=true;
        final android.content.Context context=host.getContext().getApplicationContext();
        new Thread(()->{
            List<String[]> found=new ArrayList<>();
            try{
                Set<String> publishers=WatchNext.publishers(context);
                for(String[] app:HomeApps.launchable(context))
                    if(publishers.contains(app[0]) || Explore.shortcut(app[0],app[1]))found.add(app);
                found.sort((a,b)->a[1].compareToIgnoreCase(b[1]));
            }catch(RuntimeException ignored){}
            host.post(()->{loadingSources=false;sources=found;if(category==FEEDS)refresh();});
        },"neo-sources").start();
    }
    void add(String label,String value,String help,Runnable run){
        rows.add(new Row(label,value,help,run));
    }
    void adjustable(String label,String value,String help,Runnable run,java.util.function.IntConsumer step){
        add(label,value,help,run);rows.get(rows.size()-1).step=step;
    }
    void choice(String label,String value,String help,String[] values,int current,java.util.function.IntConsumer apply){
        Runnable open=()->SettingsPage.builder(context).setTitle(label)
            .setSingleChoiceItems(values,current,(d,i)->{apply.accept(i);refresh();host.neoChanged();})
            .setNegativeButton(Ui.tr("Back"),null).show();
        if(values.length>7)add(label,value,help,open);
        else adjustable(label,value,help,open,delta->apply.accept(SettingsNav.step(current,delta,values.length)));
    }
    private static String[] units(int[] values,String unit){
        String[] labels=new String[values.length];
        for(int i=0;i<labels.length;i++)labels[i]=values[i]+unit;
        return labels;
    }
    private void indexed(String label,String value,String help,String key,String[] names,int current){
        choice(label,value,help,names,current,i->{Prefs.store().edit().putInt(key,i).apply();Prefs.changed();});
    }
    private void lyricSource(){
        java.util.List<Integer> ids=new java.util.ArrayList<>();
        ids.add(0);
        for(int i=1;i<LyricProvider.YOUTUBE;i++)if(NeoPrefs.allowed(i))ids.add(i);
        String[] names=new String[ids.size()];
        for(int i=0;i<names.length;i++)names[i]=NeoPrefs.SOURCES[ids.get(i)];
        int current=ids.indexOf(NeoPrefs.source());
        choice(Ui.tr("Lyrics source"),names[current],
                Ui.tr("Automatic tries syllables, lines, YouTube Music, then plain text."),names,current,
                i->{Prefs.store().edit().putInt("neoLyricSource",ids.get(i)).apply();Prefs.changed();});
    }
    private void palette(String label,String value,String help,String[] names,int[] colors,int selected,java.util.function.IntConsumer set){
        add(label,value,help,()->SettingsPage.builder(context).setTitle(label).colors(colors)
            .setSingleChoiceItems(names,selected,(d,i)->{set.accept(i);refresh();host.neoChanged();})
            .setNegativeButton(Ui.tr("Back"),null).show());
    }
    private static String state(boolean on){return on?Ui.tr("On"):Ui.tr("Off");}
    private void toggle(String label,String key,String help){
        add(label,state(NeoPrefs.on(key)),help,()->NeoPrefs.toggle(key));
    }
    private void cameraOptions(){
        android.app.Activity a=(android.app.Activity)host.getContext();
        CameraBook b=TerasCamera.book(a);
        if(b.unreadable){
            add(Ui.tr("Cannot read camera list"),"",Ui.tr("Your cameras are saved. Check their network settings in this version of the app."),()->{});
            return;
        }
        if(b.size()==0){
            add(Ui.tr("Add camera"),"›",Ui.tr("No cameras yet. Connect an ONVIF camera to see it on Home."),()->CameraMenu.edit(a,null));
            return;
        }
        for(int i=0;i<b.size();i++){
            int index=i;
            CameraBook.Entry e=b.get(i);
            String label=(e.id.equals(b.primary) && b.size()>1?"★  ":"")+e.name;
            add(label,Ui.savedStatus(CameraMenu.status.getOrDefault(e.id,Ui.tr("Not checked"))),Ui.tr("Check ONVIF tests access. Choose View camera to test video."),
                    ()->CameraMenu.manage(a,b,index,this::refresh));
        }
        add(Ui.tr("Add camera"),"›",Ui.tr("Connect another ONVIF camera on your local network."),()->CameraMenu.edit(a,null));
        toggle(Ui.tr("Auto-load"),NeoPrefs.AUTO,Ui.tr("When off, video starts only when the card is in focus."));
        toggle(Ui.tr("LIVE, date and time"),TerasClock.KEY,Ui.tr("Show the themed indicator and clock on the card, grid and full screen."));
        if(NeoPrefs.on(TerasClock.KEY))add(Ui.tr("Time zone"),CameraZones.value(a,b),CameraZones.help(a),()->CameraZones.show(a,b,this::refresh));
        choice(Ui.tr("Video quality"),CameraBook.QUALITY[b.quality],Ui.tr("Auto uses low quality on the card and high quality in full screen. The grid uses the lowest quality."),CameraBook.QUALITY,b.quality,i->{
            b.quality=i;TerasCamera.update(a,b);
        });
        if(b.size()>1){
            add("Grid 2 × 2","›",Ui.tr("View up to four cameras per page. Press OK to enlarge."),
                    ()->CameraWallActivity.open(a,b.get(b.start()).id,CameraWallActivity.GRID));
            choice(Ui.tr("Patrol interval"),CameraBook.INTERVAL[b.period]+Ui.tr(" sec"),Ui.tr("Choose how long each camera stays on screen. Start patrol manually."),units(CameraBook.INTERVAL,Ui.tr(" sec")),b.period,i->{
                b.period=i;TerasCamera.update(a,b);
            });
            add(Ui.tr("Start patrol"),"›",Ui.tr("Cycle through cameras in full screen. Press Back to stop."),
                    ()->CameraWallActivity.open(a,b.get(b.start()).id,CameraWallActivity.PATROL));
        }
    }
    private HomeData weatherData;
    private final HomeData.Listener weatherChanged=this::refresh;
    private void observeWeather(){
        if(category!=WEATHER || !Prefs.weather()){pause();return;}
        if(weatherData==null){
            weatherData=HomeData.get(host.getContext());
            weatherData.addListener(weatherChanged);
        }
        weatherData.refreshIfStale();
    }
    void pause(){
        if(weatherData!=null)weatherData.removeListener(weatherChanged);
        weatherData=null;
    }
    void resume(){
        observeWeather();
        refresh();
        if(category==FEEDS || !NeoPrefs.on(NeoPrefs.LAZY))loadSources();
    }
    void appMenuOptions(){
        String[] names={Ui.tr("Home + Apps"),Ui.tr("Apps only"),Ui.tr("Off")};
        String[] values={"all","apps","off"};
        int selected=Arrays.asList(values).indexOf(Prefs.appOptions());
        choice(Ui.tr("Hold OK menu"),names[selected],Ui.tr("Choose where the menu appears. When off, hold OK to move favorites or pin apps."),
                names,selected,i->Prefs.setAppOptions(values[i]));
        List<String> hidden=Prefs.hiddenApps();
        add(Ui.tr("Hidden apps"),hidden.isEmpty()?Ui.tr("Empty"):hidden.size()+Ui.tr(" apps"),
                hidden.isEmpty()?Ui.tr("Hold OK on an app to hide it."):Ui.tr("Choose an app to restore it to Apps and Home favorites."),
                ()->{if(!hidden.isEmpty())restoreApps(hidden);});
        if(!Prefs.gridOrder().isEmpty())add(Ui.tr("Sort A–Z"),"›",Ui.tr("Restore alphabetical order in Apps. Favorites stay in place."),()->
                ThemeDialogs.builder(host.getContext()).setTitle(Ui.tr("Reset the order in Apps?"))
                        .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Sort A–Z"),(d,i)->{
                            Prefs.setGridOrder(Collections.emptyList());
                            refresh();
                        }).show());
    }

    private void restoreApps(List<String> hidden){
        android.content.pm.PackageManager pm=host.getContext().getPackageManager();
        new Thread(()->{
            String[] names=hidden.toArray(new String[0]);
            for(int i=0;i<names.length;i++){
                try{names[i]=pm.getApplicationLabel(pm.getApplicationInfo(names[i],0)).toString();}
                catch(android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored){}
            }
            host.post(()->{
                if(!host.isAttachedToWindow() || category!=APPS || !hidden.equals(Prefs.hiddenApps()))return;
                SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Show again"))
                        .setItems(names,(d,i)->{
                            List<String> remaining=Prefs.hiddenApps();
                            remaining.remove(hidden.get(i));
                            Prefs.setHiddenApps(remaining);
                            refresh();
                        }).setNeutralButton(Ui.tr("Show all"),(d,i)->{
                            Prefs.setHiddenApps(Collections.emptyList());
                            refresh();
                        }).setNegativeButton(Ui.tr("Cancel"),null).show();
            });
        },"NeoAppLabels").start();
    }

    private void themeOption(int slot,String label,String help){
        String[] options=MaterialPalette.OPTIONS[slot];
        int current=MaterialStyle.choice(slot);
        String display=slot==2 && MaterialStyle.choice(1)!=MaterialPalette.MANUAL?Ui.tr("Dynamic"):options[current];
        if(slot==2)palette(label,display,help,options,MaterialPalette.PALETTE,current,i->MaterialStyle.set(slot,i));
        else choice(label,display,help,options,current,i->MaterialStyle.set(slot,i));
    }
    private void themeOptions(){
        themeOption(0,Ui.tr("Theme"),Ui.tr("Choose a look for Home and apps. Your screensaver is selected separately."));
        String[] keys={"dark","light","auto","schedule"};
        String[] names={Ui.tr("Dark"),Ui.tr("Light"),Ui.tr("Automatic"),Ui.tr("Schedule")};
        int mode=Arrays.asList(keys).indexOf(Prefs.theme());
        choice(Ui.tr("Color mode"),names[mode],Ui.tr("Automatic follows sunrise and sunset. The player and screensaver stay dim."),
                names,mode,i->{Prefs.setTheme(keys[i]);SleepOverlay.update(context);});
        host.scheduleOptions(this);
        if(MaterialStyle.gallery()){
            add(MaterialStyle.anime()?"Anime":"Gallery","›",Ui.tr("Choose wallpapers and Panorama timing. A navigation key brings the controls back."),()->{
                    galleryReturn=index;galleryStart=start;gallery=new GalleryOptions((android.app.Activity)context,this);index=start=0;
                });
        }else if(MaterialStyle.nothing()){
            toggle(Ui.tr("Dot matrix clock"),NothingUi.MATRIX,Ui.tr("Show dotted digits on Home and the screensaver."));
            toggle(Ui.tr("Dot pattern"),NothingUi.DOTS,Ui.tr("Subtle dots on Nothing backgrounds and cards."));
            themeOption(5,Ui.tr("Animation"),Ui.tr("Choose how focus moves. Minimal reduces motion."));
        }else if(MaterialStyle.enabled()){
            themeOption(1,Ui.tr("Color source"),Ui.tr("Automatic follows the app or album art. Without wallpaper colors, the palette follows the time."));
            themeOption(2,Ui.tr("Accent color"),Ui.tr("Choose one of seven colors to switch to Manual."));
            themeOption(3,Ui.tr("Color intensity"),Ui.tr("Adjust the strength of accent and background colors."));
            themeOption(4,Ui.tr("Card shape"),Ui.tr("Adjust the corners of cards, covers and app icons."));
            themeOption(5,Ui.tr("Animation"),Ui.tr("Balanced fades colors over 400 ms. Minimal switches instantly. Fluid fades more slowly."));
            themeOption(6,Ui.tr("Wallpaper"),Ui.tr("Dynamic uses adaptive colors and Expressive shapes. Gradient and Solid are simpler."));
        }
        add(Ui.tr("Theme preview"),"›",Ui.tr("Preview Home without starting cameras or music."),()->ThemePreview.show(host.getContext()));
    }
    private int weatherCardIndex;
    private void openWeatherCard(){
        section(WEATHER);
        index=Prefs.weather()?weatherCardIndex:1;
        clamp();
    }
    static SettingsRules rules(){
        return new SettingsRules(AmbientPrefs.enabled(),NeoPrefs.on(NeoPrefs.MUSIC_SAVER),NeoPrefs.on(NeoPrefs.SLIDES),
                !AmbientPrefs.anime() && AmbientPrefs.flag(AmbientPrefs.PERSONAL),NeoPrefs.PAUSE_SECONDS[NeoPrefs.pauseDelay()]>0,AmbientPrefs.artists(),
                AmbientPrefs.index(AmbientPrefs.PICTURE,4),AmbientPrefs.index(AmbientPrefs.FALLBACK,2)==1,
                NeoPrefs.on(AlbumBlur.ENABLE),NeoPrefs.on(NeoPrefs.LYRICS));
    }
    void weatherOptions(){
        HomeData data=HomeData.get(host.getContext());
        boolean local=!LocalWeather.village().isEmpty();
        if(local){
            add(Ui.tr("Weather source"),LocalWeather.primary()?Ui.tr("Automatic"):"Open-Meteo",
                    Ui.tr("Automatic uses BMKG. Open-Meteo fills in missing or outdated forecasts."),()->{
                        boolean next=!LocalWeather.primary();
                        Prefs.store().edit().putBoolean(LocalWeather.PRIMARY,next)
                            .putBoolean(LocalWeather.FORECAST,next).apply();
                        Prefs.changed();data.refreshIfStale();
                    });
        }
        add(Ui.tr("Active source"),data.weather.bmkg?"BMKG":Double.isNaN(data.weather.temp)?Ui.tr("Waiting"):"Open-Meteo",
                data.source(),data::refreshIfStale);
        add(Ui.tr("Air quality (AQI)"),state(LocalWeather.enabled(LocalWeather.AQI)),
                Ui.tr("Show hourly US AQI estimates."),()->{
                    NeoPrefs.toggle(LocalWeather.AQI);data.refreshIfStale();
                });
        if(LocalWeather.enabled(LocalWeather.AQI)){
            WeatherModel.Air air=data.local.quality(System.currentTimeMillis());
            add(Ui.tr("Current AQI"),data.local.airStatus(),air==null?Ui.tr("CAMS estimate via Open-Meteo."):
                    air.category()+" · "+air.particles()+Ui.tr(" · CAMS estimate via Open-Meteo"),data::refreshIfStale);
        }
        weatherCardIndex=rows.size();
        toggle(Ui.tr("Home card"),"neoCard"+NeoPrefs.WEATHER,
                Ui.tr("Change the card position in Manage widgets."));
        toggle(Ui.tr("Temperature below clock"),NeoPrefs.TEMP,Ui.tr("Show temperature even when the weather card is hidden."));
        toggle(Ui.tr("Card color"),LocalWeather.COLOR,Ui.tr("Match local weather."));
        toggle(Ui.tr("Weather animation"),LocalWeather.MOTION,Ui.tr("Clouds, rain and lightning follow the performance mode."));
        choice(Ui.tr("Open-Meteo refresh"),LocalWeather.MINUTES[LocalWeather.interval()]+Ui.tr(" min"),
                Ui.tr("Choose how often to refresh."),units(LocalWeather.MINUTES,Ui.tr(" min")),LocalWeather.interval(),i->{
                    Prefs.store().edit().putInt(LocalWeather.INTERVAL,i).apply();
                    Prefs.changed();data.refreshIfStale();
                });
        if(local){
            add("BMKG Nowcast",state(LocalWeather.enabled(LocalWeather.CAP)),
                    Ui.tr("Check local alerts every 5 minutes on Home and the screensaver."),()->{
                        NeoPrefs.toggle(LocalWeather.CAP);data.refreshIfStale();
                    });
            if(LocalWeather.enabled(LocalWeather.CAP))toggle(Ui.tr("Screensaver alerts"),LocalWeather.SAVER,Ui.tr("Show BMKG alerts over the clock, music and photos."));
        }
        if(rules().clock){
            indexed(Ui.tr("3-hour forecast"),NeoPrefs.FORECAST_NAMES[NeoPrefs.saverForecast()],
                    Ui.tr("Automatic hides the forecast when the mini player appears."),"neoSaverForecast",NeoPrefs.FORECAST_NAMES,NeoPrefs.saverForecast());
            toggle(Ui.tr("Rain alerts"),NeoPrefs.RAIN,Ui.tr("Show the chance of rain over the next 3 hours on the full-screen clock."));
            toggle(Ui.tr("Sun countdown"),NeoPrefs.SOLAR_COUNTDOWN,Ui.tr("Time until sunrise or sunset."));
            toggle(Ui.tr("Dynamic sky"),NeoPrefs.SKY,Ui.tr("Sky colors change throughout the day."));
            toggle(Ui.tr("Moon phase"),NeoPrefs.MOON,Ui.tr("Show the moon phase for the current date."));
        }
        if(local)add(Ui.tr("Compare sources"),"›",Ui.tr("View forecasts, alerts and air quality."),()->{
            WeatherDetail dialog=new WeatherDetail((android.app.Activity)host.getContext(),data);
            dialog.compare=true;dialog.show();
        });
        add("Open-Meteo",data.weatherStatus(),Ui.tr("Press OK to check for updates."),data::refreshIfStale);
        if(local){
            add("BMKG",data.local.status(false),Ui.tr("Press OK to check the village forecast."),data::refreshIfStale);
            add(Ui.tr("Nowcast status"),data.local.status(true),Ui.tr("Weather can still be hazardous without an alert."),data::refreshIfStale);
        }
    }
    void refresh(){
        rows.clear();
        if(gallery!=null){gallery.populate();clamp();host.invalidate();return;}
        if(cachePage){cacheOptions();clamp();host.invalidate();return;}
        if(artistPage){artistOptions();clamp();host.invalidate();return;}
        if(providers){
            LyricReport.reload();
            String order=NeoPrefs.lyricOrder();
            for(int i=0;i<order.length();i++){
                int id=order.charAt(i)-'0';
                long last=LyricReport.read().getLong("at",Prefs.store().getLong("lyricChecked"+id,0));
                String note=!NeoPrefs.ready(id)?Ui.tr("Press OK to set up ")+LyricProvider.NAMES[id]+".":
                        last>0?Ui.tr("Last search ")+Ui.date(last)+" "+Ui.time(last)+Ui.tr(". Order breaks ties in quality."):
                        Ui.tr("When enabled, song title, artist and duration may be sent to find lyrics.");
                add(LyricProvider.NAMES[id],state(NeoPrefs.allowed(id)),note,()->{
                    if(!NeoPrefs.ready(id))configure(id);
                    else NeoPrefs.toggleProvider(id);
                });
            }
            add("YouTube Music",state(NeoPrefs.allowed(LyricProvider.YOUTUBE)),
                    Ui.tr("Automatic sends the title and artist if synced lyrics are missing."),
                    ()->NeoPrefs.toggleProvider(LyricProvider.YOUTUBE));
            add(Ui.tr("LRC.red contact"),NeoPrefs.ready(7)?Ui.tr("Saved"):Ui.tr("Enter email"),
                    Ui.tr("Only LRC.red receives the email address with each request."),()->configure(7));
            add(Ui.tr("Spicy Lyrics server"),NeoPrefs.ready(8)?Ui.tr("Saved"):Ui.tr("Set address"),
                    Ui.tr("Enter your private HTTPS server address. The API key stays on your server."),()->configure(8));
            clamp();host.invalidate();return;
        }
        switch(category){
            case STYLE:
                themeOptions();
                toggle(Ui.tr("Night mode"),NeoPrefs.NIGHT,Ui.tr("Dim Home, player and screensaver from 22:00 to 06:00 TV time. Reduce animation."));
                toggle(Ui.tr("Quick settings"),NeoPrefs.QUICK,Ui.tr("Hold OK on Settings for Wi-Fi, Bluetooth, screensaver and lyrics."));
                if(!MaterialStyle.enabled())palette(Ui.tr("Accent color"),NeoPrefs.ACCENTS[NeoPrefs.accent()],Ui.tr("Pick a fixed color or match the highlighted app."),
                    NeoPrefs.ACCENTS,NeoPrefs.COLORS,NeoPrefs.accent(),i->{Prefs.store().edit().putInt("neoAccent",i).apply();Prefs.changed();});
                break;
            case PERFORMANCE:
                NeoPerformance profile=NeoPrefs.performance();
                String[] modes=new String[NeoPerformance.MODES.length];
                for(int i=0;i<modes.length;i++)modes[i]=Labels.value(NeoPerformance.MODES[i].label);
                indexed(Ui.tr("Performance mode"),Labels.value(profile.label),
                        profile==NeoPerformance.SAVE?Ui.tr("Minimal effects and covers up to 360p. Press OK to change modes."):
                        profile==NeoPerformance.BALANCED?Ui.tr("Light effects and covers up to 486p. Press OK to change modes."):
                        Ui.tr("Full effects and covers up to 960p when available. Press OK to change modes."),
                        NeoPerformance.KEY,modes,profile.ordinal());
                add(Ui.tr("Performance monitor"),Ui.tr("Open"),Ui.tr("See Seirama RAM, graphics memory, available TV RAM, Home CPU, FPS and music cache."),
                        ()->NeoRuntime.monitor(host.getContext()));
                toggle(Ui.tr("Adaptive performance"),NeoPrefs.ADAPT,Ui.tr("When RAM runs low, free unused images sooner and temporarily reduce motion."));
                toggle(Ui.tr("Idle power saving"),NeoPrefs.IDLE,Ui.tr("Refresh Home and still Ambient photos less often. Keep music and lyrics in sync."));
                toggle(Ui.tr("Fast Home"),NeoPrefs.FAST,Ui.tr("Show shortcuts first. Load widgets after Home appears."));
                toggle(Ui.tr("Load on demand"),NeoPrefs.LAZY,Ui.tr("Prepare apps and Explore sources when needed."));
                toggle(Ui.tr("Smart music cache"),NeoPrefs.SMART,Ui.tr("Favor frequent tracks. Limits are 8 MB for lyrics, 4 MB for translations and 24 MB for covers."));
                toggle(Ui.tr("Light transitions"),NeoPrefs.SMOOTH,Ui.tr("Skip full-screen fades on low-memory TVs. Keep focus animations."));
                toggle(Ui.tr("Storage warning"),NeoPrefs.LOW_SPACE,Ui.tr("Show on Home when less than 500 MB is free."));
                cacheLink();
                break;
            case CARDS:
                CameraBook cameras=TerasCamera.book(host.getContext());
                for(int id:NeoPrefs.order()){
                    if(id==NeoPrefs.CAMERA && cameras.size()==0)continue;
                    if(id==NeoPrefs.WEATHER){
                        // Keep one row per card so reordering still addresses the correct widget.
                        add(NeoPrefs.NAMES[id],"›",Ui.tr("OK for weather settings. → to move the card."),this::openWeatherCard);
                        continue;
                    }
                    String hint=id==NeoPrefs.MUSIC?Ui.tr("Appears during playback and while paused."):id==NeoPrefs.CAMERA?Ui.tr("Camera video is always muted."):
                            id==NeoPrefs.WATCH?Ui.tr("All titles move as a group."):Ui.tr("Move or hide this card.");
                    toggle(NeoPrefs.NAMES[id],"neoCard"+id,hint);
                }
                break;
            case CAMERA:
                cameraOptions();
                add(CameraGuide.label(),"›",Ui.tr("From camera setup on your phone to live video on TV."),
                        ()->CameraGuide.show((android.app.Activity)host.getContext()));
                break;
            case MUSIC:
                toggle(Ui.tr("Show lyrics"),NeoPrefs.LYRICS,Ui.tr("When off, Now Playing shows artwork and controls. Screensaver lyrics are also off."));
                if(NeoPrefs.on(NeoPrefs.LYRICS)){
                    add(Ui.tr("Lyrics providers"),NeoPrefs.lyricStatus(false),
                            NeoPrefs.onlineLyrics()?Ui.tr("Manage active sources, priority and recent results."):
                            Ui.tr("Local files only. Enable an online source and select Automatic to search."),
                            this::providers);
                    add(Ui.tr("Lyrics status"),"›",Ui.tr("See the song, provider results and why lyrics are missing."),this::showLyricReport);
                    lyricSource();
                    toggle(Ui.tr("Tap to Seek"),NeoPrefs.TAP_SEEK,Ui.tr("Select a line with ↑ ↓ and OK, or click it to seek if the player supports seeking."));
                    add(Ui.tr("Karaoke highlight"),NeoPrefs.wordSync()?Ui.tr("Detailed"):Ui.tr("By line"),
                            Ui.tr("Detailed follows syllable or word timing in the selected lyrics."),()->NeoPrefs.toggle("neoWordSync"));
                    displayOptions(false);
                    toggle(Ui.tr("Duet mode"),NeoPrefs.DUET,Ui.tr("Align the second voice to the right when singers are tagged. Also applies to the screensaver."));
                    toggle(Ui.tr("Backing vocals"),NeoPrefs.BACKING,Ui.tr("Smaller text on both screens. When enabled, Google Translate also translates backing vocals."));
                    if(NeoPrefs.on(NeoPrefs.BACKING))toggle(Ui.tr("Backing karaoke"),NeoPrefs.BACKING_SYNC,
                            Ui.tr("Highlight backing vocals by syllable when timing is available."));
                    toggle(Ui.tr("Lyrics indicator"),NeoPrefs.INDICATORS,Ui.tr("Show three dots for breaks over 3 seconds in the player and screensaver."));
                    if(NeoPrefs.translations(false) || rules().lyrics && NeoPrefs.saverLyrics() && NeoPrefs.translations(true))
                        translationLanguage();
                    adjustable(Ui.tr("Timing offset"),NeoPrefs.offsetName(NeoPrefs.lyricOffset()),
                            Ui.tr("Positive values advance lyrics in Now Playing and the screensaver."),this::offsetDialog,delta->{
                                Prefs.store().edit().putInt("neoLyricOffset",SettingsNav.timing(NeoPrefs.lyricOffset(),delta)).apply();
                                Prefs.changed();
                            });
                    add(Ui.tr("Import LRC or TTML"),"›",Ui.tr("Pick a file for the song playing or paused on this TV."),
                            ()->((SettingsActivity)host.getContext()).importLyrics());
                }
                artworkIndex=rows.size();
                if(!MaterialStyle.nothing())toggle(Ui.tr("Cover colors"),NeoPrefs.ART,Ui.tr("Use cover colors in Now Playing."));
                blurOptions();
                artworkOptions(NeoPrefs.ART_DETAIL);
                artworkOptions(NeoPrefs.ART_HOME);
                add(Ui.tr("Apple Music fallback"),state(NeoPrefs.artOption(NeoPrefs.APPLE_ART)),
                        Ui.tr("If artwork is missing, search Apple by title and artist. Duration is matched on the TV for all screens."),
                        ()->NeoPrefs.toggleArtOption(NeoPrefs.APPLE_ART));
                add(Ui.tr("Retry artwork"),state(NeoPrefs.artOption(NeoPrefs.RETRY_ART)),
                        Ui.tr("If the service is busy, retry up to twice after at least 90 seconds while the track is visible."),
                        ()->NeoPrefs.toggleArtOption(NeoPrefs.RETRY_ART));
                break;
            case SAVER:
                SettingsRules rules=rules();
                add(Ui.tr("Screensaver mode"),rules.ambient?"Ambient":Ui.tr("Classic"),
                        Ui.tr("Ambient shows full-screen photos. Classic shows a clock, slideshow or album art."),
                        ()->AmbientPrefs.set(AmbientPrefs.MODE,!rules.ambient));
                if(rules.ambient)ambientOptions();
                else{
                    add(Ui.tr("When music is off"),rules.slides?Ui.tr("Slideshow"):Ui.tr("Clock"),
                            Ui.tr("Use photos or recommendations for the slideshow. Show the clock if neither is available."),()->NeoPrefs.toggle(NeoPrefs.SLIDES));
                    classicMusicOptions(rules);
                    if(rules.clock)indexed(Ui.tr("Layout rotation"),NeoPrefs.ROTATION_NAMES[NeoPrefs.rotation()],
                            Ui.tr("Move the clock between left, right and center."),
                            NeoPrefs.ROTATION,NeoPrefs.ROTATION_NAMES,NeoPrefs.rotation());
                }
                indexed(Ui.tr("Auto dim"),NeoPrefs.DIM_NAMES[NeoPrefs.dim()],
                        NeoPrefs.dim()==2?Ui.tr("Dim to 90%, 75% and 60% after 5, 15 and 30 minutes.")
                                :Ui.tr("Normal dims to 75%, 50% and 30% after 5, 15 and 30 minutes."),
                        NeoPrefs.DIM,NeoPrefs.DIM_NAMES,NeoPrefs.dim());
                break;
            case FEEDS:
                toggle(Ui.tr("Shortcuts without a feed"),NeoPrefs.LINKS,Ui.tr("Show supported service shortcuts when feeds are empty."));
                Set<String> off=NeoPrefs.excluded();
                if(sources!=null)for(String[] app:sources){
                    add(app[1],state(!off.contains(app[0])),Ui.tr("Show in Explore if the app offers a feed or shortcut."),
                            ()->NeoPrefs.toggleApp(app[0]));
                }
                if(sources==null || sources.isEmpty())add(Ui.tr("App sources"),sources==null?Ui.tr("Loading…"):Ui.tr("Rescan"),
                        Ui.tr("The list follows installed apps."),this::loadSources);
                break;
        }
        host.fillNeo(this);
        clamp();
        host.invalidate();
    }
    private void showLyricReport(){
        SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Lyrics status"))
                .setMessage(LyricReport.summary()).setPositiveButton(Ui.tr("Close"),null).show();
    }
    private void configure(int id){
        boolean email=id==LyricProvider.RED;
        android.widget.EditText input=new android.widget.EditText(host.getContext());
        input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | (email?
                android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS:android.text.InputType.TYPE_TEXT_VARIATION_URI));
        input.setHint(email?Ui.tr("Contact email"):"https://…");
        input.setText(email?NeoPrefs.contact():NeoPrefs.server());
        input.setSelection(input.length());
        SettingsPage dialog=SettingsPage.builder(host.getContext())
                .setTitle(email?Ui.tr("LRC.red contact"):Ui.tr("Private Spicy Lyrics server"))
                .setMessage(email?Ui.tr("Your email is sent with each LRC.red request. Clear the field to remove it."):
                        Ui.tr("Use a private HTTPS server with API v1. Do not enter an API key. Clear to remove."))
                .setView(input).setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Save"),null);
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{
            String value=input.getText().toString().trim();
            if(!value.isEmpty() && (email?!LyricProvider.contact(value):LyricProvider.server(value).isEmpty())){
                input.setError(email?Ui.tr("Check your email address"):Ui.tr("Use HTTPS without keys or parameters"));return;
            }
            android.content.SharedPreferences.Editor edit=Prefs.store().edit();
            String key=email?"lyricContact":"lyricServer";
            if(value.isEmpty())edit.remove(key);else edit.putString(key,value);
            if(NeoPrefs.source()==id)edit.putInt("neoLyricSource",0);
            edit.remove("lyricStatus"+id).remove("lyricChecked"+id).putBoolean("allowLyrics"+id,false).apply();
            Prefs.changed();dialog.dismiss();refresh();
            if(!value.isEmpty())android.widget.Toast.makeText(host.getContext(),
                    Ui.tr("Saved. Press OK on the provider name to enable it."),android.widget.Toast.LENGTH_LONG).show();
        });
    }
    private void translationLanguage(){
        android.content.SharedPreferences report=LyricReport.reload();
        String key=report.getString("trackKey","");
        String track=report.getString("track","");
        if(key.isEmpty())return;
        String[] modes={"auto","skip","force"};
        String[] names={Ui.tr("Automatic"),Ui.tr("Indonesian / regional"),Ui.tr("Translate")};
        int current=Math.max(0,Arrays.asList(modes).indexOf(NeoPrefs.translationMode(key)));
        add(Ui.tr("Last song language"),names[current],track+Ui.tr(" · Applies to both screens."),
                ()->SettingsPage.builder(host.getContext()).setTitle(track)
                    .setSingleChoiceItems(new String[]{Ui.tr("Automatic"),Ui.tr("Indonesian / regional · skip this song"),
                            Ui.tr("Translate even if detected as local")},current,(d,i)->{
                        NeoPrefs.translationMode(key,modes[i]);
                        d.dismiss();refresh();
                    }).setNegativeButton(Ui.tr("Cancel"),null).show());
    }
    private void offsetDialog(){
        String[] options=new String[41];
        for(int i=0;i<options.length;i++)options[i]=NeoPrefs.offsetName((i-20)*250);
        SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Lyrics timing"))
                .setSingleChoiceItems(options,20+NeoPrefs.lyricOffset()/250,(dialog,i)->{
                    Prefs.store().edit().putInt("neoLyricOffset",(i-20)*250).apply();
                    Prefs.changed();dialog.dismiss();refresh();
                }).show();
    }
    private void clamp(){
        index=Math.max(0,Math.min(index,rows.size()-1));
        start=Math.max(0,Math.min(Math.max(0,rows.size()-LIMIT),Math.max(index-LIMIT+1,Math.min(index,start))));
    }
    boolean canReturn(){return gallery==null && !moving && !providers && !artistPage && !cachePage && !backHeld;}
    void focusArtwork(){if(category==MUSIC){index=artworkIndex;clamp();host.invalidate();}}
    void providers(){if(!NeoPrefs.on(NeoPrefs.LYRICS))return;providerReturn=index;providerStart=start;providers=true;index=start=0;refresh();}
    void section(int next){category(next);inside=true;host.invalidate();}
    private void blurOptions(){
        boolean enabled=NeoPrefs.on(AlbumBlur.ENABLE);
        add(Ui.tr("Now Playing background"),enabled?Ui.tr("Album Blur"):Ui.tr("Theme"),
                Ui.tr("Blur the album cover. Use the theme background if the cover is missing."),
                ()->NeoPrefs.toggle(AlbumBlur.ENABLE));
        if(!enabled)return;
        toggle(Ui.tr("Background motion"),AlbumBlur.MOVE,Ui.tr("Slows when paused. Battery saver, night mode and minimal motion use a still image."));
        indexed(Ui.tr("Blur intensity"),AlbumField.INTENSITY[AlbumBlur.choice(AlbumBlur.STRENGTH)]+"%",
                Ui.tr("Adjust the softness of the cover behind lyrics."),AlbumBlur.STRENGTH,units(AlbumField.INTENSITY,"%"),AlbumBlur.choice(AlbumBlur.STRENGTH));
        indexed(Ui.tr("Background brightness"),AlbumField.LIGHT[AlbumBlur.choice(AlbumBlur.BRIGHTNESS)]+"%",
                Ui.tr("Bright areas are dimmed to keep lyrics readable."),AlbumBlur.BRIGHTNESS,units(AlbumField.LIGHT,"%"),AlbumBlur.choice(AlbumBlur.BRIGHTNESS));
        if(NeoPrefs.on(AlbumBlur.MOVE)){
            indexed(Ui.tr("Background speed"),AlbumField.SPEED[AlbumBlur.choice(AlbumBlur.SPEED_KEY)],
                    Ui.tr("Balanced limits background updates to about 15 per second."),AlbumBlur.SPEED_KEY,AlbumField.SPEED,AlbumBlur.choice(AlbumBlur.SPEED_KEY));
            indexed(Ui.tr("Color transition"),new String[]{Ui.tr("0.75 sec"),Ui.tr("1.5 sec"),Ui.tr("2.5 sec")}[AlbumBlur.choice(AlbumBlur.CROSS)],
                    Ui.tr("How long covers blend during a song change."),AlbumBlur.CROSS,new String[]{Ui.tr("0.75 sec"),Ui.tr("1.5 sec"),Ui.tr("2.5 sec")},AlbumBlur.choice(AlbumBlur.CROSS));
        }
    }
    private void artworkOptions(int surface){
        int mode=NeoPrefs.artMode(surface);
        String screen=NeoPrefs.ART_SCREENS[surface];
        boolean home=surface==NeoPrefs.ART_HOME;
        String[] items={Ui.tr("Automatic · download on unmetered networks"),Ui.tr("Static · player image only"),
                Ui.tr("Animated · also download on metered networks")};
        add(home?Ui.tr("Home artwork"):Ui.tr("Album art"),NeoPrefs.ART_MODES[mode],
                screen+Ui.tr(" · Title, artist and duration go to Better Lyrics. Muted video from Apple. Shared 24 MB cache."),
                ()->SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Album art · ")+screen)
                        .setSingleChoiceItems(items,mode,(d,i)->{
                            NeoPrefs.artMode(surface,i);d.dismiss();refresh();
                        }).setNegativeButton(Ui.tr("Cancel"),null).show());
        add(home?Ui.tr("Home artwork status"):Ui.tr("Album art status"),mode==ArtSource.STATIC?Ui.tr("Static"):ArtworkReport.label(surface),
                Ui.tr("See recent results, resolution, video size and why a cover stays still."),
                ()->SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Album art status"))
                        .setMessage(ArtworkReport.summary(surface)).setPositiveButton(Ui.tr("Close"),null).show());
    }
    private void ambientToggle(String title,String key,String help){
        add(title,state(AmbientPrefs.flag(key)),help,()->AmbientPrefs.set(key,!AmbientPrefs.flag(key)));
    }
    private void ambientChoice(String title,String key,String[] options,String help){
        int index=key.equals(AmbientPrefs.INFO_MODE)?AmbientPrefs.deviceMode():AmbientPrefs.index(key,options.length);
        choice(title,options[index],help,options,index,i->{
                android.content.SharedPreferences.Editor edit=Prefs.store().edit().putInt(key,i);
                if(key.equals(AmbientPrefs.SOURCE) && i==ArtistSources.WIKI)
                    edit.remove("ambientArtistVerification").remove("ambientArtistPolicy");
                edit.apply();Prefs.changed();
            });
    }
    private void ambientInfo(){
        photoCredits((android.app.Activity)host.getContext(),false);
    }
    static void photoCredits(android.app.Activity a,boolean landscapes){
        new Thread(()->{
            java.util.List<AmbientSource.Photo> photos=AmbientCommons.credits(AmbientPhotos.folder(a));
            if(landscapes)photos.removeIf(p->!GalleryMode.landscape(p.nature,p.performer));
            String[] labels=new String[photos.size()+1];
            labels[0]=AmbientSource.selfoss();
            for(int i=0;i<photos.size();i++)labels[i+1]=photos.get(i).credit()+"   ·   "+photos.get(i).title;
            a.runOnUiThread(()->{
                if(a.isFinishing() || a.isDestroyed())return;
                SettingsPage.builder(a).setTitle(Ui.tr("Photo credits and sources")).setItems(labels,(d,i)->{
                    String info=i==0?AmbientSource.info():photos.get(i-1).info();
                    SettingsPage.builder(a).setTitle(Ui.tr("Photo information")).setMessage(info+
                        Ui.tr("\n\nTV layouts may resize, crop or blur images. Original licenses still apply."))
                        .setNegativeButton(Ui.tr("Back"),(q,j)->photoCredits(a,landscapes)).show();
                }).setNegativeButton(Ui.tr("Back"),null).show();
            });
        },"AmbientCredits").start();
    }
    private void artistOptions(){
        ArtistSources src=AmbientPrefs.sources();
        ambientChoice(Ui.tr("Photo source"),AmbientPrefs.SOURCE,ArtistSources.LABEL,Ui.tr("Automatic checks the TV cache, TheAudioDB, Fanart.tv and Wikimedia in order."));
        add("Fanart.tv",!src.fan?Ui.tr("Off"):!ArtistKey.configured()?Ui.tr("Key required"):Ui.tr("On"),
            Ui.tr("Uses your key and the matched artist ID."),()->{
                AmbientPrefs.set(AmbientPrefs.FAN,!src.fan);
            });
        add(Ui.tr("Fanart.tv key"),ArtistKey.configured()?Ui.tr("Saved"):Ui.tr("Enter on TV"),Ui.tr("Enter your personal key from fanart.tv/get-an-api-key/ or remove the old key."),this::artistKey);
        add("TheAudioDB",state(src.audio),Ui.tr("Use an exact artist name or a saved ID. Conflicting profile details block the photo."),()->{
            if(src.audio)AmbientPrefs.set(AmbientPrefs.AUDIO,false);
            else ThemeDialogs.builder(host.getContext()).setTitle(Ui.tr("Enable TheAudioDB?"))
                .setMessage(Ui.tr("Send artist names to TheAudioDB to find photos and artist IDs?"))
                .setPositiveButton(Ui.tr("Enable"),(d,i)->{AmbientPrefs.set(AmbientPrefs.AUDIO,true);refresh();}).setNegativeButton(Ui.tr("Cancel"),null).show();
        });
        if(src.use(ArtistSources.AUDIO))
            add(Ui.tr("Check TheAudioDB album credits"),state(AmbientPrefs.checkAlbum()),
                Ui.tr("Album and track credits help identify the artist. Missing credits do not rule out a full name match."),()->{
                    if(AmbientPrefs.checkAlbum())AmbientPrefs.set(AmbientPrefs.DB_BACKUP,false);
                    else ThemeDialogs.builder(host.getContext()).setTitle(Ui.tr("Enable TheAudioDB track matching?"))
                        .setMessage(Ui.tr("Send the artist name and public artist and album IDs to TheAudioDB? Song titles, lyrics and Spotify IDs stay private."))
                        .setPositiveButton(Ui.tr("Enable"),(d,i)->{AmbientPrefs.set(AmbientPrefs.DB_BACKUP,true);refresh();})
                        .setNegativeButton(Ui.tr("Cancel"),null).show();
                });
        add(Ui.tr("Artist identity cache"),AmbientPrefs.flag(AmbientPrefs.CACHE_MB)?Ui.tr("30 days"):Ui.tr("Off"),
            Ui.tr("View saved artists and album credits, change caching or clear both."),()->identityCache(false));
        add(Ui.tr("Empty photo searches"),AmbientPrefs.flag(AmbientPrefs.EMPTY_DAY)?Ui.tr("24 hours"):Ui.tr("Off"),
            Ui.tr("Remember empty results for 24 hours. Connection errors and busy servers are excluded."),this::emptyPhotos);
        add("Wikimedia Commons",state(src.wiki),Ui.tr("Match full artist names and music categories. Landscape settings are separate."),()->{
            Prefs.store().edit().remove("ambientArtistPolicy").remove("ambientArtistVerification").putBoolean(AmbientPrefs.WIKI,!src.wiki).apply();
            Prefs.changed();
        });
        if(src.use(ArtistSources.WIKI))ambientToggle(Ui.tr("Local artist matching"),AmbientPrefs.LOCAL,
            Ui.tr("Check music captions and Indonesian government photos tagged PD-IDGov on Commons."));
        if(!rules().artists)return;
        ambientChoice(Ui.tr("Adaptive photo style"),AmbientPrefs.STYLE,
            new String[]{Ui.tr("Blended"),Ui.tr("Classic blur"),Ui.tr("Fill screen")},
            Ui.tr("Blended softens the edges with mirrored colors. Classic blur keeps sharp edges. Fill screen crops the photo."));
        ambientChoice(Ui.tr("Photo interval"),AmbientPrefs.ROTATE,new String[]{Ui.tr("30 sec"),Ui.tr("1 min"),Ui.tr("2 min"),Ui.tr("Every song")},
            Ui.tr("Keep the same photo if no other photo is available for this artist."));
        ambientToggle(Ui.tr("Keep previous photo"),AmbientPrefs.HOLD,
            Ui.tr("Show the previous photo and credit while the next artist loads."));
        ambientChoice(Ui.tr("Search timeout"),AmbientPrefs.WAIT,new String[]{Ui.tr("5 sec"),Ui.tr("8 sec"),Ui.tr("12 sec"),Ui.tr("15 sec")},
            Ui.tr("Use a fallback after this time. Keep the current photo for the same artist."));
        if(AmbientPrefs.flag(AmbientPrefs.FADE))ambientChoice(Ui.tr("Transition duration"),AmbientPrefs.DURATION,new String[]{Ui.tr("1 sec"),Ui.tr("2 sec"),Ui.tr("3 sec"),Ui.tr("4 sec")},
            Ui.tr("How long artist photos blend. Credits change halfway through."));
        if(AmbientPrefs.index(AmbientPrefs.ROTATE,4)!=3)
            ambientToggle(Ui.tr("Change with song"),AmbientPrefs.SONG,Ui.tr("Only artist photos change with the song. Landscapes keep their own interval."));
        ambientToggle(Ui.tr("Search local spellings"),AmbientPrefs.NATIVE,Ui.tr("Try alternate artist names such as BTS and 방탄소년단."));
        if(AmbientPrefs.index(AmbientPrefs.PICTURE,4)==0)ambientToggle(Ui.tr("Prepare next photo"),AmbientPrefs.PREFETCH,Ui.tr("Cache one extra image in Artist photos mode."));
        ambientChoice(Ui.tr("If search fails"),AmbientPrefs.FALLBACK,new String[]{Ui.tr("Selected collection"),Ui.tr("Blurred cover")},
            Ui.tr("Fallback for missing photos and timeouts. Blur requires cover art and the blur effect."));
        add(Ui.tr("Correct artist photo"),"›",Ui.tr("Choose an artist via MusicBrainz, hide this photo or use landscapes for the last song."),this::correctPhoto);
        add(Ui.tr("Artist photo status"),"›",Ui.tr("Results by source, current photo and cache size."),()->artistTask(0));
        add(Ui.tr("Search again"),artistBusy?Ui.tr("Processing…"):"›",Ui.tr("Skip the empty result cache for this song. Service limits still apply."),()->artistTask(1));
    }
    private void correctionMessage(String message){
        SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Correct artist photo")).setMessage(message)
            .setPositiveButton(Ui.tr("Close"),null).show();
    }
    private void applyPhotoChoice(ArtistMatch song,String value,long photo){
        ArtistChoices.save(song,value,photo);
        correctionMessage(Ui.tr("Saved on this TV. The change applies next time Ambient shows this song."));
    }
    private void correctPhoto(){
        if(artistBusy)return;
        ArtistMatch song=ArtistChoices.last();
        if(song.artist.isEmpty() || song.title.isEmpty()){
            correctionMessage(Ui.tr("Play a song in Ambient first."));return;
        }
        long photo=ArtistChoices.photo();
        String[] options={Ui.tr("Choose the correct artist")+" • MusicBrainz",Ui.tr("Hide this photo for this song"),
                Ui.tr("Use landscapes for this song"),Ui.tr("Reset this song")};
        SettingsPage.builder(host.getContext()).setTitle(song.artist+" • "+song.title+
                (song.album.isEmpty()?"":"\n"+song.album))
            .setItems(options,(d,i)->{
                if(i==0)choosePhotoArtist(song);
                else if(i==1 && photo<=0)correctionMessage(Ui.tr("No artist photo was shown for this song."));
                else applyPhotoChoice(song,i==2?ArtistMatch.LAND:"",i==1?photo:-1);
            }).setNegativeButton(Ui.tr("Cancel"),null).show();
    }
    private void choosePhotoArtist(ArtistMatch song){
        android.app.Activity a=(android.app.Activity)host.getContext();
        boolean online=AmbientPrefs.artists();
        artistBusy=true;
        new Thread(()->{
            java.util.List<ArtistMatch.Candidate> options=song.defaults();
            String reason=online?Ui.tr("No exact artist match. Try again later."):Ui.tr("Select Artist photos under Music background first.");
            if(online)try{
                options=AmbientCommons.candidates(song,()->!a.isFinishing() && !a.isDestroyed(),AmbientPrefs.queue(a));
            }catch(Exception failure){reason=AmbientCommons.Lookup.message(failure);}
            java.util.List<ArtistMatch.Candidate> items=options;
            String empty=reason;
            host.post(()->{
                artistBusy=false;
                if(a.isFinishing() || a.isDestroyed() || !artistPage)return;
                if(items.isEmpty()){correctionMessage(empty);return;}
                String[] labels=new String[items.size()];
                int selected=-1;
                for(int j=0;j<labels.length;j++){
                    labels[j]=items.get(j).label;
                    if(items.get(j).id.equals(song.selected))selected=j;
                }
                SettingsPage.builder(a).setTitle(Ui.tr("Choose the correct artist"))
                    .setSingleChoiceItems(labels,selected,(d,i)->{
                        d.dismiss();applyPhotoChoice(song,items.get(i).id,-1);
                    }).setNegativeButton(Ui.tr("Cancel"),null).show();
            });
        },"ArtistCandidates").start();
    }
    private void artistKey(){
        android.widget.EditText field=new android.widget.EditText(host.getContext());
        field.setSingleLine();field.setSaveEnabled(false);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setHint(Ui.tr("Personal API Key"));
        SettingsPage dialog=SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Personal Fanart.tv key"))
            .setMessage(Ui.tr("Get a Personal API Key from fanart.tv/get-an-api-key/. It is encrypted on this TV and sent only to Fanart.tv with the artist ID."))
            .setView(field).setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Save"),null)
            .setNeutralButton(Ui.tr("Delete"),null);
        dialog.show();
        dialog.protect();
        for(int button:new int[]{-1,-3})dialog.getButton(button).setOnClickListener(v->{
            String key=button==-3?"":field.getText().toString().trim();
            if(button==-1 && key.isEmpty()){field.setError(Ui.tr("Enter your personal key"));return;}
            if(!ArtistKey.save(key)){field.setError(Ui.tr("Check the key or TV storage"));return;}
            AmbientPrefs.set(AmbientPrefs.FAN,!key.isEmpty());field.setText("");dialog.dismiss();refresh();
        });
    }
    private void emptyPhotos(){
        if(artistBusy)return;
        android.app.Activity a=(android.app.Activity)host.getContext();
        BrainzQueue queue=AmbientPrefs.queue(a);
        artistBusy=true;
        new Thread(()->{
            int count=queue.missCount(System.currentTimeMillis(),false);
            host.post(()->{
                artistBusy=false;
                if(a.isDestroyed() || a.isFinishing() || !artistPage)return;
                SettingsPage box=SettingsPage.builder(a).setTitle(Ui.tr("Empty photo searches"))
                    .setMessage((count<0?Ui.tr("Cannot access the identity cache"):Ui.tr("Saved empty results")+" • "+count)
                        +"\n"+Ui.tr("Search again skips this cache. Clearing it keeps photos, verified credits and manual corrections."))
                    .setPositiveButton(queue.rememberEmpty?Ui.tr("Disable"):Ui.tr("Enable"),(d,i)->{
                        AmbientPrefs.set(AmbientPrefs.EMPTY_DAY,!queue.rememberEmpty);refresh();
                    }).setNegativeButton(Ui.tr("Close"),null);
                if(count>0)box.setNeutralButton(Ui.tr("Clear empty results"),(d,i)->{
                    artistBusy=true;
                    new Thread(()->{
                        int left=queue.missCount(System.currentTimeMillis(),true);
                        host.post(()->{
                            artistBusy=false;
                            if(a.isDestroyed() || a.isFinishing() || !artistPage)return;
                            if(left==0)emptyPhotos();
                            else SettingsPage.builder(a).setMessage(Ui.tr("Cannot access the identity cache")).setPositiveButton(Ui.tr("Close"),null).show();
                        });
                    },"ClearEmptyPhotos").start();
                });
                box.show();
            });
        },"EmptyPhotoStatus").start();
    }
    private void identityCache(boolean clear){
        if(artistBusy)return;
        android.app.Activity a=(android.app.Activity)host.getContext();
        artistBusy=true;
        BrainzQueue queue=AmbientPrefs.queue(a);
        new Thread(()->{
            boolean ok=!clear || queue.clear();
            int count=queue.count(System.currentTimeMillis());
            int tracks=queue.tracks(System.currentTimeMillis());
            host.post(()->{
                artistBusy=false;
                if(a.isDestroyed() || a.isFinishing() || !artistPage)return;
                String body=!ok || count<0?Ui.tr("Cannot access the identity cache"):
                    Ui.tr("Saved artists")+" • "+count+"\n"+Ui.tr("Verified album tracks")+" • "+Math.max(0,tracks)+"\n"+Ui.tr("Clearing identities also clears discography. Photos and manual corrections stay on this TV.");
                SettingsPage box=SettingsPage.builder(a).setTitle(Ui.tr("Artist identity cache"))
                    .setMessage(body).setNegativeButton(Ui.tr("Close"),null)
                    .setPositiveButton(queue.cache?Ui.tr("Disable"):Ui.tr("Enable"),(d,i)->{
                        AmbientPrefs.set(AmbientPrefs.CACHE_MB,!queue.cache);refresh();
                    });
                if(count>0)box.setNeutralButton(Ui.tr("Clear identities"),(d,i)->
                    ThemeDialogs.builder(a).setTitle(Ui.tr("Clear identities?"))
                        .setMessage(Ui.tr("Artist names and album credits will be checked again when needed."))
                        .setPositiveButton(Ui.tr("Clear identities"),(x,j)->identityCache(true))
                        .setNegativeButton(Ui.tr("Cancel"),null).show());
                box.show();
            });
        },"IdentityCacheStatus").start();
    }
    private void artistTask(int action){
        if(artistBusy)return;
        android.app.Activity a=(android.app.Activity)host.getContext();
        artistBusy=true;
        ArtistSources sources=AmbientPrefs.sources();
        java.io.File dir=AmbientPhotos.folder(a);
        BrainzQueue queue=AmbientPrefs.queue(a);
        new Thread(()->{
            String message;
            try{
                ArtistMatch lastSong=ArtistChoices.last();
                String artist=lastSong.artist.isEmpty()?AmbientReport.artist():lastSong.artist;
                if(action==1 && !AmbientPrefs.artists())message=Ui.tr("Select Artist photos under Music background first.");
                else if(action==1 && lastSong.artist.isEmpty())message=Ui.tr("No artist name yet. Play music in Ambient first.");
                else{
                    if(action==1){
                        String[] names=AmbientPrefs.flag(AmbientPrefs.NATIVE)?AmbientSource.names(artist):new String[]{artist};
                        AmbientCommons worker=new AmbientCommons(dir,sources,AmbientPrefs.cache(),lastSong,queue);
                        AmbientCommons.Lookup status=new AmbientCommons.Lookup();
                        worker.retryNow(status);
                        AmbientCommons.Result result=worker.choose(names,0,1280,-1,()->!a.isDestroyed() && !a.isFinishing(),status);
                        AmbientCommons.Lookup count=new AmbientCommons.Lookup();
                        worker.cached(artist,0,-1,count);status.cached=count.cached;
                        AmbientReport.save(artist,status,result==null?Ui.tr("No new photos"):Ui.tr("Ready • ")+status.origin());
                    }
                    message=AmbientReport.summary(AmbientCommons.size(dir),AmbientPrefs.cache().budget);
                }
            }catch(Exception failed){message=Ui.tr("Search failed. Try again later.");}
            String body=message;
            host.post(()->{
                artistBusy=false;
                if(a.isFinishing() || a.isDestroyed() || !artistPage)return;
                refresh();
                SettingsPage.builder(a).setTitle(Ui.tr("Artist photo status"))
                    .setMessage(body).setPositiveButton(Ui.tr("Close"),null).show();
            });
        },"ArtistStatus").start();
    }
    private void cacheLink(){
        add(Ui.tr("Ambient photo cache"),"›",Ui.tr("Set artist priority, storage limit, expiry and cleanup."),()->{
            cacheReturn=index;cacheStart=start;cachePage=true;index=start=0;
        });
    }
    private void cacheOptions(){
        ambientToggle(Ui.tr("Smart Cache"),AmbientPrefs.SMART,
            Ui.tr("Favor frequently played artists when the cache is full. Photos still expire on schedule."));
        ambientChoice(Ui.tr("Cache limit"),AmbientPrefs.BUDGET,new String[]{"25 MB","50 MB","100 MB","200 MB"},
            Ui.tr("Shared by artist photos and landscapes, up to 100 photos. Applies next time Ambient opens."));
        ambientChoice(Ui.tr("Expiry"),AmbientPrefs.EXPIRY,new String[]{Ui.tr("7 days"),Ui.tr("14 days"),Ui.tr("30 days"),Ui.tr("No limit")},
            Ui.tr("From the download date. Old photos are removed when Ambient opens or the cache refreshes."));
        add(Ui.tr("Cache statistics"),cacheBusy?Ui.tr("Processing…"):"›",Ui.tr("See photo count, artists and storage used."),()->cacheTask(0));
        add(Ui.tr("Clear photo cache"),"›",Ui.tr("Choose artists, landscapes or both. Personal and built-in photos are kept."),()->{
            String[] choices={Ui.tr("Artist photos"),Ui.tr("Landscapes"),Ui.tr("All Ambient photos")};
            SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Clear photo cache")).setItems(choices,(dialog,i)->{
                int type=i+1;
                String extra=type==AmbientCache.LANDSCAPES?"":Ui.tr(" Search status and artist priorities will also be removed.");
                ThemeDialogs.builder(host.getContext()).setTitle(Ui.tr("Clear cache • ")+choices[i]+"?")
                    .setMessage(Ui.tr("Photos will download again when needed.")+extra+Ui.tr(" Personal photos, keys and settings will be kept."))
                    .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Delete"),(d,which)->cacheTask(type)).show();
            }).setNegativeButton(Ui.tr("Cancel"),null).show();
        });
    }
    private void cacheTask(int type){
        if(cacheBusy || artistBusy)return;
        cacheBusy=true;
        android.app.Activity a=(android.app.Activity)host.getContext();
        java.io.File dir=AmbientPhotos.folder(a);
        AmbientCache policy=AmbientPrefs.cache();
        new Thread(()->{
            String message;
            try{
                int cleared=type==0?0:AmbientCache.clear(dir,type);
                if((type&AmbientCache.ARTISTS)!=0){AmbientReport.clear();ArtistChoices.clearLast();}
                message=(type==0?"":cleared+Ui.tr(" photos deleted.\n\n"))+AmbientCache.stats(dir).summary(policy.budget);
            }catch(RuntimeException failed){message=Ui.tr("Cannot read cache. Try again later.");}
            String body=message;
            host.post(()->{
                cacheBusy=false;
                if(a.isFinishing() || a.isDestroyed() || !cachePage)return;
                refresh();
                SettingsPage.builder(a).setTitle(Ui.tr("Cache statistics")).setMessage(body).setPositiveButton(Ui.tr("Close"),null).show();
            });
        },"AmbientCache").start();
    }
    private void classicMusicOptions(SettingsRules rules){
        add(Ui.tr("Music mode"),!NeoPrefs.on(NeoPrefs.MUSIC_SAVER)?Ui.tr("Off"):NeoPrefs.nowPlayingReady()?Ui.tr("Ready"):Ui.tr("Media access needed"),
                Ui.tr("Show artwork and progress during playback. Enable media access in Music & lyrics."),
                ()->NeoPrefs.toggle(NeoPrefs.MUSIC_SAVER));
        if(!rules.music)return;
        artworkOptions(NeoPrefs.ART_SAVER);
        if(rules.lyrics && NeoPrefs.saverLyrics())toggle(Ui.tr("Large cover"),NeoPrefs.BIG_ART,Ui.tr("Enlarge the cover while lyrics appear. The record stays behind it."));
        toggle(Ui.tr("Vinyl record"),NeoPrefs.VINYL,Ui.tr("Spin the record behind the cover during playback and stop when paused."));
        saverMusicOptions(rules);
        if(!MaterialStyle.nothing() && (!NeoPrefs.on(AlbumBlur.ENABLE) || !NeoPrefs.on(AlbumBlur.SAVER)))
            toggle(Ui.tr("Dynamic gradient"),NeoPrefs.GRADIENT,Ui.tr("Move cover colors slowly behind the music screensaver."));
        indexed(Ui.tr("Clock on pause"),NeoPrefs.PAUSE_NAMES[NeoPrefs.pauseDelay()],
                Ui.tr("Switch to the clock and mini player after a pause."),"neoPauseDelay",NeoPrefs.PAUSE_NAMES,NeoPrefs.pauseDelay());
        if(MaterialStyle.nothing())toggle(Ui.tr("LED visualizer"),NothingUi.LED,Ui.tr("Animate red dots during playback."));
        else toggle(Ui.tr("Album glow"),NeoPrefs.AMBIENT,Ui.tr("Spread cover colors behind the title with an animated equalizer."));
        toggle(Ui.tr("Cover motion"),NeoPrefs.MOTION,Ui.tr("Float the cover and rotate stars during playback."));
        toggle(Ui.tr("Song transition"),NeoPrefs.CROSSFADE,Ui.tr("Fade between backgrounds, covers and titles when the song changes."));
        if(!MaterialStyle.enabled())toggle(Ui.tr("Bold progress bar"),NeoPrefs.RAIL,Ui.tr("Thick frame and square marker with a shadow."));
        toggle(Ui.tr("Time remaining"),NeoPrefs.REMAINING,Ui.tr("Show time left on the right. Turn off for total duration."));
        indexed(Ui.tr("Cover rotation"),NeoPrefs.ROTATION_NAMES[NeoPrefs.musicSwap()],
                Ui.tr("Swap the cover and song information periodically."),NeoPrefs.SWAP,NeoPrefs.ROTATION_NAMES,NeoPrefs.musicSwap());
    }
    private void saverMusicOptions(SettingsRules rules){
        if(rules.blur)toggle(Ui.tr("Screensaver cover blur"),AlbumBlur.SAVER,
                Ui.tr("Use a blurred cover. Adjust intensity, brightness and motion in Music & lyrics."));
        if(!rules.lyrics)return;
        add(Ui.tr("Screensaver lyrics"),NeoPrefs.lyricStatus(true),
                Ui.tr("Find lyrics during playback. Online sources receive the title and artist. Set sources in Music & lyrics."),
                NeoPrefs::toggleSaverLyrics);
        if(!NeoPrefs.saverLyrics())return;
        displayOptions(true);
        indexed(Ui.tr("Lyric size"),NeoPrefs.SIZE_NAMES[NeoPrefs.saverSize()],
                rules.ambient?Ui.tr("Up to two lines at the bottom left."):Ui.tr("Up to two lines below the artist."),
                "neoSaverSize",NeoPrefs.SIZE_NAMES,NeoPrefs.saverSize());
        if(!rules.ambient)toggle(Ui.tr("Immersive karaoke"),NeoPrefs.IMMERSIVE,Ui.tr("Enlarge lyrics and shrink the cover during active lines."));
    }
    private void ambientMusicBackground(){
        android.app.Activity a=(android.app.Activity)host.getContext();
        int stored=AmbientPrefs.index(AmbientPrefs.PICTURE,4);
        int selected=!AmbientPrefs.artists() && (stored==0 || stored==3)?1:stored;
        String title=Ui.tr("Music background");
        String[] labels={Ui.tr("Artist photos"),Ui.tr("Keep selected collection"),Ui.tr("Blurred cover"),Ui.tr("Mix")};
        add(title,labels[selected],Ui.tr("Only Ambient changes. Artist photos use shared sources and return to your collection if unavailable."),()->
            SettingsPage.builder(a).setTitle(title).setSingleChoiceItems(labels,selected,(d,i)->{
                boolean artist=i==0 || i==3;
                Runnable save=()->{
                    Prefs.store().edit().putInt(AmbientPrefs.PICTURE,i).putBoolean(AmbientPrefs.ARTIST,artist).apply();
                    Prefs.changed();refresh();
                };
                if(!artist || AmbientPrefs.artists())save.run();
                else SettingsPage.builder(a).setTitle(Ui.tr("Show artist photos?"))
                    .setMessage(Ui.tr("Send artist names to enabled photo sources? MusicBrainz is used only when you choose it for a correction."))
                    .setPositiveButton(Ui.tr("Enable"),(dialog,which)->save.run())
                    .setNegativeButton(Ui.tr("Cancel"),null).show();
            }).setNegativeButton(Ui.tr("Back"),null).show());
    }
    private void ambientOptions(){
        boolean anime=AmbientPrefs.anime();
        ambientChoice(Ui.tr("Image collection"),AmbientPrefs.BACKDROP,new String[]{"Gallery","Anime"},
            Ui.tr("Select landscapes and personal photos or illustrations. Home stays unchanged."));
        if(anime)add(Ui.tr("Ambient illustrations"),"›",Ui.tr("Choose Anime sources, categories and local files for Ambient only."),()->{
            galleryReturn=index;galleryStart=start;gallery=new GalleryOptions((android.app.Activity)host.getContext(),this,true);index=start=0;
        });
        toggle(Ui.tr("Music in Ambient"),NeoPrefs.MUSIC_SAVER,Ui.tr("Show artwork, title and artist. Requires media access in Music & lyrics."));
        if(!anime && !AmbientPrefs.flag(AmbientPrefs.PERSONAL))ambientToggle(Ui.tr("Wikimedia landscapes"),AmbientPrefs.ONLINE,Ui.tr("Download landscapes. The Selfoss photo is available offline."));
        boolean online=AmbientPrefs.flag(AmbientPrefs.ONLINE);
        if(NeoPrefs.on(NeoPrefs.MUSIC_SAVER)){
            ambientMusicBackground();
            add(Ui.tr("launcher|Artist photos"),"›",Ui.tr("Photo sources are shared across Gallery, Anime and Ambient. Playback choices are separate."),()->{
                artistReturn=index;artistStart=start;artistPage=true;index=start=0;
            });
            indexed(Ui.tr("When paused"),NeoPrefs.PAUSE_NAMES[NeoPrefs.pauseDelay()],Ui.tr("Hide the player and return to your selected collection."),"neoPauseDelay",NeoPrefs.PAUSE_NAMES,NeoPrefs.pauseDelay());
            saverMusicOptions(rules());
        }
        if(!anime)ambientToggle(Ui.tr("Personal photos"),AmbientPrefs.PERSONAL,Ui.tr("Use selections from My Photos in place of landscapes."));
        if(!anime && online && !AmbientPrefs.flag(AmbientPrefs.PERSONAL)){
            ambientChoice(Ui.tr("Photo collection"),AmbientPrefs.COLLECTION,AmbientSource.CATEGORIES,Ui.tr("Choose a Wikimedia Commons collection. Mix can follow the time and weather."));
            if(AmbientPrefs.index(AmbientPrefs.COLLECTION,AmbientSource.CATEGORIES.length)==0){
                ambientToggle(Ui.tr("Follow time"),AmbientPrefs.TIME,Ui.tr("Select mountains, sunsets or night skies based on TV time."));
                ambientToggle(Ui.tr("Follow weather"),AmbientPrefs.WEATHER,Ui.tr("Favor forests during rain. Selection happens on the TV."));
            }
        }
        String[] captions={Ui.tr("Always show"),Ui.tr("Show for 10 seconds"),Ui.tr("Hide")};
        int credit=AmbientPrefs.caption();
        choice(Ui.tr("Wallpaper credit"),captions[credit],Ui.tr("Required photo credits remain visible."),captions,credit,i->{
            Prefs.store().edit().putInt(AmbientPrefs.CAPTION,i).apply();Prefs.changed();
        });
        ambientChoice(Ui.tr("Photo interval"),AmbientPrefs.INTERVAL,new String[]{Ui.tr("1 min"),Ui.tr("5 min"),Ui.tr("10 min"),Ui.tr("15 min")},Ui.tr("How long to display each image in the selected collection."));
        ambientChoice(Ui.tr("Photo brightness"),AmbientPrefs.BRIGHT,new String[]{"56%","75%","100%"},Ui.tr("Keep text bright over photos."));
        ambientToggle(Ui.tr("Smooth transitions"),AmbientPrefs.FADE,Ui.tr("Collection images fade over two seconds. Adjust music transitions in Artist photos."));
        ambientToggle(Ui.tr("Slow zoom"),AmbientPrefs.ZOOM,Ui.tr("Subtle motion. Stops when performance is limited."));
        ambientChoice(Ui.tr("Chromecast and Wi-Fi"),AmbientPrefs.INFO_MODE,AmbientBanner.MODES,
            Ui.tr("Device and network names at the top right. The timer starts when Ambient opens and continues across songs."));
        if(AmbientPrefs.deviceMode()!=4){
            boolean allowed=AmbientNetwork.allowed(host.getContext());
            add(Ui.tr("Wi-Fi name"),allowed?state(AmbientPrefs.ssid()):Ui.tr("Permission needed"),
                Ui.tr("Android needs precise location permission and location services to show the network name. Otherwise it shows Wi-Fi connected."),()->{
                    android.app.Activity a=(android.app.Activity)host.getContext();
                    if(AmbientNetwork.allowed(a)){AmbientPrefs.set(AmbientPrefs.SSID,!AmbientPrefs.ssid());return;}
                    ThemeDialogs.builder(a).setTitle(Ui.tr("Show Wi-Fi name?"))
                        .setMessage(Ui.tr("Android requires precise location while using the app. Ambient reads only the connected Wi-Fi name. It does not get coordinates or save the name. If no prompt appears, check location permissions for Seirama TV in TV settings."))
                        .setPositiveButton(Ui.tr("Continue"),(d,i)->a.requestPermissions(new String[]{
                            android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION},AmbientNetwork.REQUEST))
                        .setNegativeButton(Ui.tr("Cancel"),null).show();
                });
        }
        if(Prefs.weather())ambientToggle(Ui.tr("Temperature and weather"),AmbientPrefs.TEMP,Ui.tr("Show weather next to the clock when available."));
        add(Ui.tr("Photo information"),"›",Ui.tr("See photographers, sources and licenses for built-in and cached photos."),this::ambientInfo);
    }
    private void displayOptions(boolean saver){
        String[] choices={Ui.tr("Original"),Ui.tr("Original + Latin"),Ui.tr("Original + translation"),Ui.tr("All")};
        int mode=NeoPrefs.lyricDisplay(saver);
        add(Ui.tr("Lyrics display"),choices[mode],Ui.tr("Translation sends foreign lyrics to Google Translate. Latin reading is for non-Latin scripts."),
                ()->SettingsPage.builder(host.getContext()).setTitle(Ui.tr("Lyrics display · ")+(saver?"Screensaver":Ui.tr("Now Playing")))
                        .setSingleChoiceItems(choices,mode,(d,i)->{
                            NeoPrefs.lyricDisplay(saver,i);d.dismiss();refresh();
                        }).setNegativeButton(Ui.tr("Cancel"),null).show());
    }
    private void category(int next){
        if(next<0 || next>=TITLES.length)return;
        lastRow[category]=gallery!=null?galleryReturn:cachePage?cacheReturn:artistPage?artistReturn:providers?providerReturn:index;
        lastTop[category]=gallery!=null?galleryStart:cachePage?cacheStart:artistPage?artistStart:providers?providerStart:start;
        cachePage=artistPage=providers=inside=moving=false;gallery=null;
        category=next;index=lastRow[next];start=lastTop[next];
        if(category==FEEDS && sources==null)loadSources();
        observeWeather();
        refresh();
    }
    private void move(int step){
        if(!inside){category(category+step);return;}
        int next=index+step;
        if(next<0 || next>=rows.size())return;
        if(moving && providers){
            if(next>=LyricProvider.DEFAULT.length())return;
            NeoPrefs.moveProvider(index,next);
        }else if(moving){
            int from=index,to=next;
            if(rows.size()<NeoPrefs.NAMES.length){
                int[] order=NeoPrefs.order();
                for(int i=0;i<order.length;i++)if(order[i]==NeoPrefs.CAMERA){
                    if(from>=i)from++;
                    if(to>=i)to++;
                    break;
                }
            }
            NeoPrefs.move(from,to);
        }
        index=next;
        if(moving)refresh();else clamp();
    }
    void click(){
        if(!inside){inside=true;return;}
        if(moving){moving=false;return;}
        if(index>=rows.size())return;
        rows.get(index).run.run();
        refresh();
    }
    private boolean adjustable(){
        return inside && !moving && index<rows.size() && rows.get(index).step!=null;
    }
    boolean key(KeyEvent e){
        int code=e.getKeyCode();
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(adjustable() && (code==KeyEvent.KEYCODE_DPAD_LEFT || code==KeyEvent.KEYCODE_DPAD_RIGHT)){
            if(down && e.getRepeatCount()==0){
                rows.get(index).step.accept(code==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);
                refresh();host.neoChanged();
            }
            return true;
        }
        switch(code){
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if(down)move(code==KeyEvent.KEYCODE_DPAD_UP?-1:1);
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if(down && e.getRepeatCount()==0){
                    if(!inside)inside=true;
                    else if(category==CARDS || providers && index<LyricProvider.DEFAULT.length())moving=!moving;
                }
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_BACK:
                if(code==KeyEvent.KEYCODE_BACK && !inside && !backHeld)return false;
                if(down && e.getRepeatCount()==0){
                    backHeld=code==KeyEvent.KEYCODE_BACK;
                    if(moving)moving=false;
                    else if(gallery!=null){gallery=null;index=galleryReturn;start=galleryStart;refresh();}
                    else if(cachePage){cachePage=false;index=cacheReturn;start=cacheStart;refresh();}
                    else if(artistPage){artistPage=false;index=artistReturn;start=artistStart;refresh();}
                    else if(providers){providers=false;index=providerReturn;start=providerStart;refresh();}
                    else inside=false;
                }
                if(!down)backHeld=false;
                break;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if(!down && !e.isCanceled() && host.neoClick())click();
                break;
            default:return false;
        }
        host.neoChanged();
        return true;
    }
    private boolean backHeld;
    private int visible(){return Math.min(LIMIT,rows.size()-start);}
    int count(){return TITLES.length+visible();}
    int focused(){return 1+(inside?TITLES.length+index-start:category);}
    void focus(int id){
        if(id<1 || id>count())return;
        moving=false;
        if(id<=TITLES.length)category(id-1);
        else{inside=true;index=start+id-TITLES.length-1;}
        host.invalidate();
    }
    private int providerAt(int pos){
        String order=NeoPrefs.lyricOrder();
        return pos==order.length()?LyricProvider.YOUTUBE:order.charAt(pos)-'0';
    }
    String text(int id){
        if(id<1 || id>count())return "";
        if(id<=TITLES.length)return TITLES[id-1];
        int pos=start+id-1-TITLES.length;
        Row r=rows.get(pos);
        return r.label+(r.value.equals("›")?"":", "+r.value)+(providers && pos<=LyricProvider.DEFAULT.length()?", "+NeoPrefs.providerState(providerAt(pos)):"")
                +(moving && id==focused()?Ui.tr(", move with up and down"):"");
    }
    private void advancedHeading(Canvas c,int i,int color){
        if(category!=MORE || i%3!=0)return;
        String group=i==0?Ui.tr("System"):i==3?Ui.tr("Updates"):Ui.tr("About");
        label(c,group,739,SettingsNav.advancedTop(i)-11,25,960,color,true);
    }
    private RectF box(int i){
        if(i<TITLES.length){int y=203+70*i;rect.set(88,y,626,y+62);}
        else if(category==MORE){int y=SettingsNav.advancedTop(i-TITLES.length);rect.set(717,y,1807,y+62);}
        else{int y=267+(i-TITLES.length)*93;rect.set(717,y,1807,y+78);}
        return rect;
    }
    boolean bounds(int id,Rect out,float k,int dx,int dy){
        if(id<1 || id>count())return false;
        RectF r=box(id-1);
        out.set((int)(r.left*k)+dx,(int)(r.top*k)+dy,(int)(r.right*k)+dx,(int)(r.bottom*k)+dy);
        return true;
    }
    boolean pointer(MotionEvent e,float k,int dx,int dy){
        if(e.getActionMasked()==MotionEvent.ACTION_SCROLL)move(e.getAxisValue(MotionEvent.AXIS_VSCROLL)<0?1:-1);
        else if(e.getActionMasked()==MotionEvent.ACTION_UP){
            for(int i=0;i<count();i++)if(box(i).contains((e.getX()-dx)/k,(e.getY()-dy)/k)){
                focus(i+1);
                if(i>=TITLES.length)click();
                break;
            }
        }
        host.neoChanged();return true;
    }
    private void block(Canvas c,float l,float t,float r,float b,int color){
        fill.setColor(color);c.drawRect(l,t,r,b,fill);
    }
    private void panel(Canvas c,RectF b,int face,int shadow){
        if(shadow!=0)block(c,b.left+7,b.top+7,b.right+7,b.bottom+7,INK);
        block(c,b.left,b.top,b.right,b.bottom,INK);
        block(c,b.left+4,b.top+4,b.right-4,b.bottom-4,face);
    }
    private void label(Canvas c,String s,float x,float y,float size,float room,int color,boolean heavy){
        Paint p=heavy?bold:normal;
        p.setTextSize(size);p.setColor(color);
        Frames.line(c,s,x,y,room,p);
    }
    private void adjustValue(Canvas c,Row row,float y,int color){
        ArrowIcons.draw(c,Direction.LEFT,1395,y-10,32,color);
        ArrowIcons.draw(c,Direction.RIGHT,1757,y-10,32,color);
        bold.setTextSize(28);
        label(c,row.value,1576-Math.min(302,bold.measureText(row.value))/2,y-2,28,302,color,true);
    }
    private String adjustHint(){return Ui.tr("← →   Change      OK   Select      Back   Return");}
    private void moveIcons(Canvas c,float x,float y,int color){
        ArrowIcons.draw(c,Direction.UP,x+10,y,25,color);
        ArrowIcons.draw(c,Direction.DOWN,x+38,y,25,color);
    }
    private void guide(Canvas c,String s,float x,float y,float size,float room,int color,boolean heavy){
        Paint p=heavy?bold:normal;
        p.setTextSize(size);p.setColor(color);
        ArrowIcons.line(c,s,x,y,room,p);
    }
    private void icon(Canvas c,String name,float x,float y,float size,int color){
        Symbols.draw(context,c,name,x,y,size,color);
    }
    void editorBrand(Canvas c,float k){
        c.save();c.scale(k,k);
        if(MaterialStyle.enabled()){
            int a=MaterialStyle.accent();
            boolean dark=MaterialStyle.dark();
            background.draw(c,a,dark);
            int fg=MaterialPalette.text(a,dark);
            float radius=MaterialStyle.radius()+22;
            MaterialStyle.panel(c,fill,117,264,851,803,radius,MaterialPalette.surface(a,dark));
            rounded(c,388,333,580,525,MaterialStyle.expressive()?96:61,a);
            icon(c,ICONS[category],484,429,94,INK);
            bold.setTypeface(MaterialStyle.heading());
            bold.setTextSize(55);
            String name=TITLES[category];
            label(c,name,484-Math.min(644,bold.measureText(name))/2,634,55,644,fg,true);
            String sub="Seirama TV";
            normal.setTextSize(31);
            label(c,sub,484-normal.measureText(sub)/2,697,31,560,MaterialPalette.primary(a,dark),false);
            c.restore();return;
        }
        NeoPalette palette=MaterialStyle.neoPalette();
        rect.set(355,256,625,526);
        panel(c,rect,TINT[category],7);
        icon(c,ICONS[category],490,391,152,INK);
        String name=TITLES[category];
        bold.setTextSize(61);
        label(c,name,490-bold.measureText(name)/2,633,61,830,palette.text,true);
        c.restore();
    }
    private final MaterialStyle.Backdrop background=new MaterialStyle.Backdrop();
    private void rounded(Canvas c,float l,float t,float r,float b,float radius,int color){
        fill.setColor(color);
        c.drawRoundRect(l,t,r,b,radius,radius,fill);
    }
    private void drawMaterial(Canvas c,float k){
        c.save();c.scale(k,k);
        boolean dark=MaterialStyle.dark();
        int a=MaterialStyle.accent(),fg=MaterialPalette.text(a,dark),primary=MaterialPalette.primary(a,dark);
        int surface=MaterialPalette.surface(a,dark),base=MaterialPalette.base(a,dark);
        int muted=MaterialPalette.mix(fg,surface,.23f);
        float radius=MaterialStyle.radius();
        background.draw(c,a,dark);
        bold.setTypeface(MaterialStyle.heading());
        rounded(c,90,63,187,160,49,a);
        icon(c,"settings",139,111,54,INK);
        label(c,Ui.tr("Settings"),214,135,72,444,fg,true);
        String clock=Ui.minuteTime();
        bold.setTextSize(44);
        if(MaterialStyle.nothing())NothingUi.clock(c,clock,1614,130,200,49,fg,primary,bold);
        else label(c,clock,1814-bold.measureText(clock),127,44,310,fg,true);
        rounded(c,65,184,650,1000,radius+16,surface);
        for(int i=0;i<TITLES.length;i++){
            RectF b=box(i);
            boolean on=i==category;
            int active=on?INK:fg;
            if(on)rounded(c,b.left,b.top,b.right,b.bottom,40,inside?MaterialPalette.mix(a,surface,.18f):a);
            if(on && MaterialStyle.nothing())NothingUi.marker(c,b.left+17,b.centerY(),6,false);
            icon(c,ICONS[i],b.left+48,b.centerY(),35,on?INK:primary);
            label(c,TITLES[i],b.left+87,b.centerY()+11,i==PERFORMANCE?29:33,388,active,on);
            if(on)ArrowIcons.draw(c,Direction.RIGHT,b.right-42,b.centerY(),35,INK);
        }
        rounded(c,681,184,1843,1000,radius+16,surface);
        if(pageHeader(c,fg,primary))return;
        label(c,heading(),737,241,42,780,primary,true);
        String counter=inside?(index+1)+" / "+rows.size():rows.size()+Ui.tr(" options");
        bold.setTextSize(28);
        label(c,counter,1780-bold.measureText(counter),236,28,240,muted,true);
        for(int i=0;i<visible();i++){
            int pos=start+i;
            Row row=rows.get(pos);
            RectF b=box(TITLES.length+i);
            boolean on=inside && pos==index;
            int text=on?INK:fg;
            rounded(c,b.left,b.top,b.right,b.bottom,on?MaterialStyle.design().control:Math.min(25,radius),on?a:MaterialPalette.mix(surface,base,.49f));
            if(on && MaterialStyle.nothing())NothingUi.marker(c,b.left+17,b.centerY(),7,false);
            advancedHeading(c,i,primary);
            float x=747,y=b.centerY()+12;
            boolean provider=providers && pos<LyricProvider.DEFAULT.length();
            if(category==CARDS || provider){
                if(moving && on)moveIcons(c,x,b.centerY(),text);
                else label(c,String.format(Locale.ROOT,"%02d",pos+1),x,y,28,53,text,true);
                x+=67;
            }
            boolean sw=row.step==null && (row.value.equals(Ui.tr("On")) || row.value.equals(Ui.tr("Off")));
            boolean go=row.value.isEmpty() || row.value.equals("›");
            float labelWidth=(provider?1232:go?1698:sw?1570:1324)-x;
            if(Ui.tr("Hold OK menu").equals(row.label))guide(c,row.label,x,y,33,labelWidth,text,on);
            else label(c,row.label,x,y,33,labelWidth,text,on);
            if(provider)label(c,NeoPrefs.providerState(providerAt(pos)),1244,y-2,24,357,on?INK:primary,false);
            if(row.step!=null && on)adjustValue(c,row,y,text);
            else if(sw){
                MaterialStyle.toggle(c,fill,1728,b.centerY(),row.value.equals(Ui.tr("On")),on,a,dark);
            }else if(go)ArrowIcons.draw(c,Direction.RIGHT,1754,b.centerY(),37,text);
            else{
                bold.setTextSize(29);
                float left=1770-Math.min(437,bold.measureText(row.value));
                if(category==STYLE && row.label.equals(Ui.tr("Accent color"))){
                    fill.setColor(on?INK:a);c.drawCircle(left-38,y-10,16,fill);
                }
                label(c,row.value,left,y-2,29,437,on?INK:primary,true);
            }
        }
        if(rows.size()>LIMIT){
            float unit=640f/rows.size();
            rounded(c,1818,268+start*unit,1825,268+(start+LIMIT)*unit,4,primary);
        }
        if(!rows.isEmpty())guide(c,moving?Ui.tr("↑ ↓ to move. OK to save."):rows.get(index).help,
                738,961,26,1046,muted,false);
        guide(c,adjustable()?adjustHint():!inside?Ui.tr("↑ ↓   Category      →   Open      Back   Exit"):
                moving?Ui.tr("↑ ↓   Move      OK   Done"):Ui.tr("↑ ↓   Option      OK   Open / change      ←   Categories")+
                (providers || category==CARDS?Ui.tr("      →   Reorder"):""),90,1047,26,1700,fg,true);
        c.restore();
    }
    void draw(Canvas c,float k){
        if(MaterialStyle.enabled()){drawMaterial(c,k);return;}
        bold.setTypeface(Ui.bold);
        NeoPalette palette=MaterialStyle.neoPalette();
        boolean light=palette==NeoPalette.LIGHT;
        c.drawColor(palette.background);
        c.save();c.scale(k,k);
        int accent=TINT[category];
        // The heading and navigation share the launcher's flat inks and hard offset shadows.
        rect.set(87,65,180,157);panel(c,rect,accent,7);
        icon(c,"settings",134,111,59,INK);
        label(c,Ui.tr("Settings"),211,140,78,440,palette.text,true);
        String clock=Ui.minuteTime();
        bold.setTextSize(43);
        label(c,clock,1814-bold.measureText(clock),129,43,300,palette.text,true);
        for(int i=0;i<TITLES.length;i++){
            RectF b=box(i);
            boolean on=i==category;
            int fg=on?INK:palette.text;
            if(on)panel(c,b,inside?accent:SUN,7);
            else if(i%2==0)block(c,b.left,b.top,b.right,b.bottom,palette.stripe);
            icon(c,ICONS[i],b.left+48,b.centerY(),35,on||light?INK:TINT[i]);
            label(c,TITLES[i],b.left+87,b.centerY()+11,i==PERFORMANCE?29:33,388,fg,on);
            if(on)ArrowIcons.draw(c,Direction.RIGHT,b.right-42,b.centerY(),35,INK);
        }
        rect.set(681,180,1843,990);panel(c,rect,palette.card,7);
        block(c,685,184,1839,251,accent);
        block(c,685,251,1839,255,INK);
        if(pageHeader(c,palette.text,INK))return;
        label(c,heading(),733,232,42,735,INK,true);
        String counter=inside?(index+1)+" / "+rows.size():rows.size()+Ui.tr(" options");
        bold.setTextSize(29);
        label(c,counter,1790-bold.measureText(counter),229,29,230,INK,true);
        for(int i=0;i<visible();i++){
            int pos=start+i;
            Row row=rows.get(pos);
            RectF b=box(TITLES.length+i);
            boolean on=inside && index==pos;
            if(on)panel(c,b,moving?accent:SUN,7);
            else if(i>0 && !(category==MORE && i%3==0) && !(inside && index==pos-1))block(c,739,b.top-7,1780,b.top-5,0xFFD6D0BF);
            advancedHeading(c,i,INK);
            float x=744,y=b.centerY()+12;
            if(category==CARDS || providers && pos<LyricProvider.DEFAULT.length()){
                if(moving && on)moveIcons(c,x,b.centerY(),INK);
                else label(c,"0"+(pos+1),x,y,28,53,INK,true);
                x+=69;
            }
            boolean sw=row.step==null && (row.value.equals(Ui.tr("On")) || row.value.equals(Ui.tr("Off")));
            boolean go=row.value.isEmpty() || row.value.equals("›");
            float room=providers && sw?514:go?951:sw?810:620;
            if(Ui.tr("Hold OK menu").equals(row.label))guide(c,row.label,x,y,34,room-(x-744),INK,on);
            else label(c,row.label,x,y,34,room-(x-744),INK,on);
            if(providers && sw){
                int id=providerAt(pos);
                String status=NeoPrefs.providerState(id);
                int point=(Ui.tr("Found").equals(status) || status.startsWith(Ui.tr("By ")) || status.equals(Ui.tr("Text")))?0xFF09774E:!NeoPrefs.ready(id)?0xFFC46113:
                        Ui.tr("Disabled").equals(status) || Ui.tr("Not tested").equals(status) || Ui.tr("Fallback").equals(status) || Ui.tr("Skipped").equals(status)?0xFF74717B:0xFF9F475B;
                fill.setColor(point);c.drawCircle(1290,y-10,8,fill);
                label(c,status,1310,y-2,24,234,INK,false);
            }
            if(row.step!=null && on)adjustValue(c,row,y,INK);
            else if(go)ArrowIcons.draw(c,Direction.RIGHT,1754,b.centerY(),37,INK);
            else if(sw){
                boolean yes=row.value.equals(Ui.tr("On"));
                float at=b.centerY();
                block(c,1686,at-21,1771,at+21,INK);
                block(c,1690,at-17,1767,at+17,yes?0xFF58E5A2:0xFFD8D4CC);
                block(c,yes?1734:1695,at-13,yes?1762:1723,at+13,INK);
                label(c,row.value,1570,y-2,27,101,INK,true);
            }else{
                bold.setTextSize(29);
                float left=1770-Math.min(375,bold.measureText(row.value));
                if(category==STYLE && row.label.equals(Ui.tr("Accent color"))){
                    block(c,left-53,y-30,left-20,y+3,INK);
                    int tone=NeoPrefs.accent();
                    block(c,left-49,y-26,left-24,y-1,tone==0?accent:NeoPrefs.COLORS[tone]);
                }
                label(c,row.value,left,y-2,29,375,INK,true);
            }
        }
        if(rows.size()>LIMIT){
            float unit=640f/rows.size();
            block(c,1818,268,1826,908,0xFFDDD6C6);
            block(c,1818,268+start*unit,1826,268+(start+LIMIT)*unit,INK);
        }
        if(!rows.isEmpty()){
            Row r=rows.get(index);
            String note=moving?Ui.tr("↑ ↓ to move. Press OK when done."):r.help;
            block(c,711,926,1811,929,INK);
            guide(c,note,734,966,26,1040,0xFF46414B,false);
        }
        String guide=!inside?Ui.tr("↑ ↓   Category       →   Open       Back   Exit"):
                moving?Ui.tr("↑ ↓   Move widget       OK   Done"):category==CARDS?
                Ui.tr("↑ ↓   Widget       OK   Open / change       →   Reorder       ←   Categories"):
                Ui.tr("↑ ↓   Option       OK   Open / change       ←   Categories");
        if(providers)guide=moving?Ui.tr("↑ ↓   Priority       OK   Done"):
                Ui.tr("OK   Enable / set up       →   Priority       ↑ ↓   Select       ←   Music & lyrics");
        guide(c,adjustable()?adjustHint():guide,90,1040,27,1690,palette.muted,true);
        c.restore();
    }
}
