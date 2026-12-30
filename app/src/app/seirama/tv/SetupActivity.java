package app.seirama.tv;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.Callable;
import static app.seirama.tv.SetupFlow.*;

/** Remote-first onboarding and the re-entrant configuration center, both in the Home process. */
public final class SetupActivity extends Activity {
    private static final String FINISHED="setupFinished",PAGE="setupStep",MODE="setupPath",
        DONE="setupDone",SKIPPED="setupDeferred",NO_MUSIC="setupNoMusic";
    private static final int FILE=41;
    private final SetupFlow flow=new SetupFlow();
    private boolean hub,editing,stick,conserve,loading;
    private int selected,origin,lookupId;
    private int bg,fg,accent,panel,muted;
    private float k;
    private LinearLayout rows,foot;
    private final ArrayList<TextView> actions=new ArrayList<>();
    private int oldPage=-1;
    private static SharedPreferences store(){return Prefs.store();}
    static boolean pending(){return !store().getBoolean(FINISHED,false);}
    private static void load(SetupFlow s){
        s.done=store().getInt(DONE,0);s.skipped=store().getInt(SKIPPED,0);
        s.noMusic=store().getBoolean(NO_MUSIC,false);
        s.mode=store().getInt(MODE,FULL);
        s.page=Math.max(WELCOME,Math.min(END,store().getInt(PAGE,WELCOME)));
    }
    static String progress(){SetupFlow f=new SetupFlow();load(f);return f.progress();}
    static void open(Activity a,boolean center){
        a.startActivity(new Intent(a,SetupActivity.class).putExtra("center",center));
    }
    private void save(){
        SharedPreferences.Editor e=store().edit().putInt(DONE,flow.done).putInt(SKIPPED,flow.skipped)
            .putBoolean(NO_MUSIC,flow.noMusic);
        if(!hub)e.putInt(PAGE,flow.page).putInt(MODE,flow.mode);
        e.apply();
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Ui.init(this);
        load(flow);
        stick=SetupSystem.stick(this);conserve=SetupSystem.low(this);
        hub=b==null?getIntent().getBooleanExtra("center",false):b.getBoolean("hub");
        if(hub)flow.page=CENTER;
        if(b!=null){
            editing=b.getBoolean("editing");selected=b.getInt("selected");origin=b.getInt("origin");
            if(hub && editing)flow.page=b.getInt("page",CENTER);
        }
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putBoolean("hub",hub);b.putBoolean("editing",editing);b.putInt("selected",selected);b.putInt("origin",origin);b.putInt("page",flow.page);
        super.onSaveInstanceState(b);
    }
    @Override protected void onResume(){
        super.onResume();
        MediaAccess.returned(this);
        if(flow.noMusic && !store().getBoolean(NO_MUSIC,true)){flow.noMusic=false;save();}
        render();
    }
    @Override protected void onDestroy(){lookupId++;super.onDestroy();}
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){
        super.onRequestPermissionsResult(request,names,results);render();
    }
    private void go(int page){flow.page=page;selected=0;save();render();}
    private void start(int path){
        hub=editing=false;flow.mode=path;flow.page=WELCOME;
        store().edit().putBoolean(FINISHED,false).apply();
        go(flow.next(1));
    }
    private void home(){
        save();
        store().edit().putBoolean(FINISHED,true).apply();
        startActivity(new Intent(this,HomeMode.AMAZON?FireHomeActivity.class:HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
    private void center(){
        editing=false;hub=true;
        flow.page=CENTER;selected=origin;render();
    }
    private void next(boolean ok){
        if(ok && flow.page==DEVICE && !store().contains("setupStick")){
            store().edit().putBoolean("setupStick",stick).apply();
            Prefs.changed();
        }
        if(ok && flow.page==CAMERA && TerasCamera.book(this).size()==0
                && !store().getBoolean("setupNoCamera",false))ok=false;
        if(ok && flow.page==MUSIC && !flow.noMusic && !(Prefs.nowPlaying() && MediaAccess.granted(this)))ok=false;
        flow.mark(flow.page,ok);save();
        if(editing){center();return;}
        go(flow.next(1));
    }
    @Override public void onBackPressed(){
        if(loading){loading=false;lookupId++;say(Ui.tr("Back to setup."));return;}
        if(editing){center();return;}
        if(hub){finish();return;}
        if(flow.page==WELCOME){
            ThemeDialogs.builder(this).setTitle(Ui.tr("Set up later?"))
                .setMessage(Ui.tr("Resume in Settings → System → Setup center."))
                .setNegativeButton(Ui.tr("Back"),null).setPositiveButton(Ui.tr("Go to Home"),(d,i)->home()).show();
        }else go(flow.next(-1));
    }
    void say(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void lookup(String message,Callable<Runnable> task){
        if(loading)return;
        loading=true;say(message);
        int id=++lookupId;
        new Thread(()->{
            try{
                Runnable update=task.call();
                runOnUiThread(()->{
                    if(id!=lookupId || isFinishing() || isDestroyed())return;
                    loading=false;
                    if(active && !isFinishing())update.run();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(id!=lookupId || isFinishing() || isDestroyed())return;
                    loading=false;say(Ui.tr("Check your details, connection or TV permissions and try again."));
                });
            }
        },"SetupTask").start();
    }
    private boolean active;
    @Override protected void onStart(){super.onStart();active=true;}
    @Override protected void onStop(){active=false;super.onStop();}
    void editor(int section,String option){
        startActivity(new Intent(this,SettingsActivity.SetupEditor.class)
                .putExtra(SettingsActivity.EXTRA_SETTINGS,true).putExtra("page",section).putExtra("option",option));
    }
    private void editor(int section){editor(section,"");}
    int pageSection(){
        switch(flow.page){
            case CAMERA:return NeoSettings.CAMERA;
            case WEATHER:case LOCATION:return NeoSettings.WEATHER;
            case DEVICE:return NeoSettings.PERFORMANCE;
            case STYLE:return NeoSettings.STYLE;
            case MUSIC:case LYRICS:return NeoSettings.MUSIC;
            case APPS:return NeoSettings.APPS;
            case SAVER:return NeoSettings.SAVER;
            default:return NeoSettings.SYSTEM;
        }
    }
    String pagePath(){return (hub?Ui.tr("Setup center"):"Seirama TV")+"  ›  "+TITLE[flow.page];}
    private void choose(String name,String[] values,int index,java.util.function.IntConsumer accept){
        SettingsPage.builder(this).setTitle(name).setSingleChoiceItems(values,index,(d,i)->{
            d.dismiss();accept.accept(i);render();
        }).setNegativeButton(Ui.tr("Cancel"),null).show();
    }
    private void language(){
        String[] codes=Ui.languages(),labels=new String[codes.length];
        for(int i=0;i<codes.length;i++)labels[i]=Ui.languageName(codes[i]);
        choose(Ui.tr("App language"),labels,Arrays.asList(codes).indexOf(Prefs.language()),i->Prefs.setLanguage(codes[i]));
    }
    private void device(boolean box){
        store().edit().putBoolean("setupStick",box).apply();
        Prefs.setTopButtons(SetupFlow.buttons(HomeApps.topButtonKeys(),box));
    }
    private void startImport(){
        SettingsPage menu=SettingsPage.builder(this).setTitle(Ui.tr("launcher|Import settings"))
            .setMessage(Ui.tr("Select a Seirama TV or Free My TV JSON export. Accounts, cameras, API keys and permissions stay private."))
            .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Choose file"),(d,i)->{
                for(String action:new String[]{Intent.ACTION_OPEN_DOCUMENT,Intent.ACTION_GET_CONTENT}){
                    try{startActivityForResult(new Intent(action).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),FILE);return;}
                    catch(RuntimeException ignored){}
                }
                say(Ui.tr("No file picker. Transfer your export using tools/settings.py and choose Export on TV."));
            });
        if(Backup.file(this).isFile())menu.setNeutralButton(Ui.tr("Export on TV"),(d,i)->readImport(null));
        menu.show();
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==FILE && result==RESULT_OK && data!=null && data.getData()!=null && "content".equals(data.getData().getScheme()))
            readImport(data.getData());
    }
    private void readImport(android.net.Uri uri){
        lookup(Ui.tr("Checking file…"),()->{
            Map<String,Object> values;
            try(InputStream data=uri==null?new FileInputStream(Backup.file(this)):getContentResolver().openInputStream(uri)){
                values=SetupImport.compatible(SetupImport.read(data),Arrays.asList(Ui.languages()));
            }
            return ()->{
                if(values.isEmpty()){say(Ui.tr("No compatible settings."));return;}
                ThemeDialogs.builder(this).setTitle(Ui.tr("Apply ")+values.size()+Ui.tr(" settings?"))
                    .setMessage(Ui.tr("Only matching values will change.")+(values.containsKey("city")?Ui.tr(" Location will also be copied."):""))
                    .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Import"),(d,i)->merge(values)).show();
            };
        });
    }
    private void merge(Map<String,Object> values){
        SharedPreferences.Editor e=store().edit();
        if(values.containsKey("city"))e.remove("locationCountry").remove("locationZone").remove("locationProvince").remove("locationCounty").remove("locationDistrict")
                .remove(LocalWeather.VILLAGE).remove("wxProvince");
        for(Map.Entry<String,Object> pair:values.entrySet()){
            String key=pair.getKey();Object v=pair.getValue();
            if(v instanceof Boolean)e.putBoolean(key,(Boolean)v);
            if(v instanceof Integer)e.putInt(key,(Integer)v);
            if(v instanceof String)e.putString(key,(String)v);
        }
        e.apply();Prefs.changed();Ui.applyLanguage();HomeData.get(this).settingsChanged();
        if(values.containsKey("city"))flow.mark(LOCATION,true);
        if(values.containsKey("shelf"))flow.mark(APPS,true);
        if(values.containsKey("topButtons"))flow.mark(DEVICE,true);
        if(values.containsKey("matStyle"))flow.mark(STYLE,true);
        if(values.containsKey("neoOrder"))flow.mark(CARDS,true);
        if(values.containsKey("neoSaverSize"))flow.mark(SAVER,true);
        save();say(Ui.tr("Settings imported."));start(REMAINING);
    }

    private int px(int n){return Math.round(n*k);}
    private LinearLayout box(boolean vertical){
        LinearLayout v=new LinearLayout(this);v.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTypeface(bold?MaterialStyle.heading():Ui.medium);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private void gap(LinearLayout parent,int w,int h){parent.addView(new View(this),px(w),px(h));}
    private GradientDrawable shape(int fill,int rad){
        GradientDrawable d=MaterialStyle.rounded(fill,px(MaterialStyle.enabled()?rad:9));
        if(!MaterialStyle.enabled())d.setStroke(px(3),fg);
        return d;
    }
    private void action(String label,String value,Runnable run){button(rows,label,value,run);}
    private void button(LinearLayout parent,String label,String value,Runnable run){
        int pos=actions.size();
        boolean nav=parent==foot;
        TextView v=text(value.isEmpty()?label:label+"    ·    "+value,nav?31:33,fg,true);
        v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(nav?Gravity.CENTER:Gravity.START|Gravity.CENTER_VERTICAL);
        v.setPadding(px(nav?18:34),0,px(nav?18:26),0);
        v.setFocusable(true);v.setClickable(true);v.setDefaultFocusHighlightEnabled(false);
        v.setBackground(shape(panel,nav?44:29));
        v.setOnFocusChangeListener((b,on)->{
            if(on)selected=pos;
            v.setBackground(shape(on?accent:panel,on?44:nav?44:29));
            v.setTextColor(on?0xff171620:fg);
        });
        v.setOnClickListener(b->{if(!loading)run.run();});
        v.setId(View.generateViewId());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(nav?0:-1,px(nav?84:90),nav?1:0);
        if(nav && parent.getChildCount()>0)lp.leftMargin=px(18);
        if(!nav)lp.bottomMargin=px(14);
        parent.addView(v,lp);actions.add(v);
    }
    private String theme(){return MaterialPalette.OPTIONS[0][MaterialStyle.choice(0)];}
    private String city(){return SetupLocation.label();}
    private String performance(){return Labels.value(NeoPrefs.performance().label);}
    private String camera(){int n=TerasCamera.book(this).size();return n==0?Ui.tr("None yet"):n+Ui.tr(" cameras");}
    private String on(boolean value){return value?Ui.tr("Enabled"):Ui.tr("Off");}
    private String status(int step){
        switch(step){
            case DEVICE:return store().getBoolean("setupStick",stick)?"TV Stick":"Smart TV";
            case STYLE:return theme();
            case LOCATION:return city();
            case WEATHER:return !Prefs.weather()?Ui.tr("Off"):!LocalWeather.village().isEmpty() && LocalWeather.primary()?"BMKG":"Open-Meteo";
            case APPS:return Prefs.shelf()==null?Ui.tr("Automatic"):Prefs.shelf().size()+Ui.tr(" selected");
            case FEEDS:return WatchNext.allowed(this)?Ui.tr("History enabled"):Ui.tr("App feeds");
            case MUSIC:return MediaAccess.status(this);
            case LYRICS:return NeoPrefs.lyricStatus(false);
            case CAMERA:return camera();
            case HOME:return SetupSystem.home(this)?"Seirama TV":Ui.tr("Another launcher");
            case SAVER:return SetupSystem.dream(this)?(AmbientPrefs.enabled()?"Ambient":Ui.tr("Classic")):Ui.tr("TV screensaver");
            case ACCESS:return (MediaAccess.granted(this)?1:0)+(WatchNext.allowed(this)?1:0)+Ui.tr(" of 2 permissions");
            default:return "";
        }
    }
    private String detail(){
        switch(flow.page){
            case WELCOME:return Ui.tr("Make Home your own. Use the arrow keys and OK. You can resume at any time.");
            case DEVICE:return Build.MODEL+"  ·  Android "+Build.VERSION.RELEASE+Ui.tr("\nDetected device type: ")+(stick?"TV Stick":"Smart TV")+
                Ui.tr(". TV Stick hides Live TV and HDMI. Recommended mode for this device’s memory is ")+(conserve?Ui.tr("Power saver."):Ui.tr("Balanced."));
            case STYLE:return Ui.tr("Choose from five themes. Adjust colors and wallpaper in Personalization.");
            case LOCATION:return Ui.tr("Search by name or region. Preview and save your location for weather, prayer times and the screensaver. The clock follows the TV.");
            case WEATHER:return SetupLocation.indonesia()?Ui.tr("Select a village in Location for BMKG forecasts and alerts. Open-Meteo supplies air quality and backup forecasts."):Ui.tr("Set up Open-Meteo forecasts and air quality.");
            case APPS:return Ui.tr("Choose up to eight apps. Press OK to add or remove. Use left and right to reorder.");
            case FEEDS:return Ui.tr("Choose apps for Explore. Continue Watching uses history shared with Android TV.");
            case MUSIC:return Ui.tr("Show songs and playback controls on Home. Notification access needs your approval. Skipping music also skips lyrics.");
            case LYRICS:return Ui.tr("Online sources receive title and artist. Translation sends lyrics to Google Translate. Enable only services you agree to use.");
            case CAMERA:return Ui.tr("Add ONVIF cameras using credentials on the TV. Video is muted. Grid and patrol require two cameras.");
            case CARDS:return Ui.tr("Press OK to select a widget. Press right to move, then up or down and OK.");
            case SAVER:return (AmbientPrefs.enabled()?Ui.tr("Ambient shows full-screen photos. "):Ui.tr("Classic shows a clock, slideshow or cover art. "))+
                    Ui.tr("Switch modes in Screensaver. Preview keeps your Android TV settings.");
            case ACCESS:return Ui.tr("Media access  ·  ")+MediaAccess.status(this)+Ui.tr("\nContinue Watching  ·  ")+
                (WatchNext.allowed(this)?Ui.tr("Granted"):Ui.tr("Not granted"))+Ui.tr("\n\nManage access in Music and Explore. All permissions are optional.");
            case HOME:return Ui.tr("Choose the app opened by Home or keep your current choice.");
            case END:return flow.progress()+Ui.tr(" reviewed.\n")+city()+"   ·   "+performance()+"\n"+theme()+Ui.tr("\nMusic  ·  ")+MediaAccess.status(this)+"\nCCTV  ·  "+camera();
            default:return flow.progress()+Ui.tr(" reviewed. Select a step to revisit it. A check mark means the step was reviewed, even if you turned a feature off.");
        }
    }
    private void options(){
        switch(flow.page){
            case WELCOME:
                action(Ui.tr("Quick start"),Ui.tr("5 steps"),()->start(QUICK));
                action(Ui.tr("Full setup"),Ui.tr("Step by step"),()->start(FULL));
                action(Ui.tr("App language"),Ui.languageName(Prefs.language()),this::language);
                action(Ui.tr("launcher|Import settings"),Ui.tr("JSON file"),this::startImport);
                action(Ui.tr("Set up later"),Ui.tr("Go to Home"),this::home);
                break;
            case DEVICE:
                action(Ui.tr("Device type"),status(DEVICE),()->choose(Ui.tr("Device type"),new String[]{"TV Stick / Box","Smart TV"},
                    store().getBoolean("setupStick",stick)?0:1,i->device(i==0)));
                action(Ui.tr("Performance & storage"),performance(),()->editor(NeoSettings.PERFORMANCE));
                action(Ui.tr("Top buttons"),status(DEVICE),()->editor(NeoSettings.APPS,"buttons"));
                break;
            case STYLE:
                action(Ui.tr("Personalization"),theme(),()->editor(NeoSettings.STYLE));
                break;
            case LOCATION:
                locationAction();
                action(Ui.tr("TV date and time zone"),"Android",()->SetupSystem.open(this,Settings.ACTION_DATE_SETTINGS));
                break;
            case WEATHER:
                action(Ui.tr("Weather"),status(WEATHER),()->editor(NeoSettings.WEATHER));
                break;
            case APPS:
                action(Ui.tr("Select and reorder"),status(APPS),()->editor(NeoSettings.APPS,"favorites"));
                action(Ui.tr("Hold OK menu and hidden apps"),"",()->editor(NeoSettings.APPS));
                break;
            case FEEDS:
                watch();
                action(Ui.tr("Explore sources"),"",()->editor(NeoSettings.FEEDS));
                break;
            case MUSIC:
                media();
                action(Ui.tr("Artwork and background"),"",()->editor(NeoSettings.MUSIC,"art"));
                if(flow.noMusic)action(Ui.tr("Include lyrics setup"),"",()->{flow.noMusic=false;save();render();});
                else action(Ui.tr("Skip music and lyrics"),"",()->{flow.noMusic=true;next(true);});
                break;
            case LYRICS:
                action(Ui.tr("Music & lyrics"),status(LYRICS),()->editor(NeoSettings.MUSIC));
                if(NeoPrefs.on(NeoPrefs.LYRICS))action(Ui.tr("Providers and priority"),"",()->editor(NeoSettings.MUSIC,"providers"));
                break;
            case CAMERA:
                CameraBook book=TerasCamera.book(this);
                if(book.unreadable){
                    action(Ui.tr("Cannot read camera list"),Ui.tr("Check settings"),()->editor(NeoSettings.CAMERA));
                }else{
                    action(Ui.tr("Add camera"),"ONVIF",()->CameraMenu.edit(this,null));
                    if(book.size()>0){
                        action(Ui.tr("Manage cameras"),camera(),()->editor(NeoSettings.CAMERA));
                        action(Ui.tr("Muted preview"),"",()->CameraWallActivity.open(this,book.get(book.start()).id,CameraWallActivity.SINGLE));
                        if(book.size()>1){
                            action("Grid 2 × 2","",()->CameraWallActivity.open(this,book.get(book.start()).id,CameraWallActivity.GRID));
                            action(Ui.tr("Patrol"),"",()->CameraWallActivity.open(this,book.get(book.start()).id,CameraWallActivity.PATROL));
                        }
                    }else action(Ui.tr("I have no cameras"),Ui.tr("Hide card"),()->{
                        store().edit().putBoolean("setupNoCamera",true).apply();next(true);
                    });
                }
                action(CameraGuide.label(),Ui.tr("Guide"),()->CameraGuide.show(this));
                break;
            case CARDS:
                action(Ui.tr("Manage widgets"),"",()->editor(NeoSettings.CARDS));
                break;
            case SAVER:
                if(Config.SCREENSAVER){
                    action("Screensaver",AmbientPrefs.enabled()?"Ambient":Ui.tr("Classic"),()->editor(NeoSettings.SAVER));
                    action(Ui.tr("Android TV screensaver"),SetupSystem.dream(this)?"Seirama TV":Ui.tr("Default"),()->SetupSystem.saver(this));
                }else action(Ui.tr("Screensaver unavailable"),Ui.tr("Continue"),()->next(false));
                break;
            case ACCESS:
                action(Ui.tr("App info"),"Android TV",()->{
                    Intent details=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package",getPackageName(),null));
                    try{startActivity(details);}catch(RuntimeException unavailable){say(Ui.tr("App info is unavailable on this TV."));}
                });
                break;
            case HOME:
                action(Ui.tr("Home button"),status(HOME),()->SetupSystem.open(this,Settings.ACTION_HOME_SETTINGS));
                action(Ui.tr("Keep current choice"),"",()->next(true));
                break;
            case END:
                action(Ui.tr("Go to Home"),"",this::home);
                if(hasRemaining())action(Ui.tr("Review remaining steps"),"",()->start(REMAINING));
                action(Ui.tr("Back"),"",this::onBackPressed);
                break;
            case CENTER:
                for(int i=DEVICE;i<END;i++)if(flow.applies(i)){
                    int step=i;
                    action((flow.complete(i)?"✓  ":"")+TITLE[i],flow.deferred(i)?Ui.tr("Later"):status(i),()->{
                        origin=selected;editing=true;go(step);
                    });
                }
                break;
        }
    }
    private boolean hasRemaining(){
        for(int i=DEVICE;i<END;i++)if(flow.applies(i)&&!flow.complete(i))return true;
        return false;
    }
    private void locationAction(){action(Ui.tr("Location"),city(),()->LocationPicker.open(this,this::render));}
    private void media(){action(Ui.tr("Media access"),MediaAccess.status(this),()->{
        MediaAccess.prompt(this,()->{
            if(!store().getBoolean(NO_MUSIC,true))flow.noMusic=false;
            render();
        });
    });}
    private void watch(){action(Ui.tr("Continue Watching"),WatchNext.allowed(this)?Ui.tr("Granted"):Ui.tr("Request access"),()->SetupSystem.watch(this));}
    void render(){
        if(isDestroyed() || isFinishing())return;
        int index=selected;
        android.util.DisplayMetrics m=getResources().getDisplayMetrics();
        k=Math.min(m.widthPixels/1920f,m.heightPixels/1080f);
        boolean dark=MaterialStyle.dark(),mat=MaterialStyle.enabled(),mono=MaterialStyle.nothing();
        int seed=MaterialStyle.accent();
        bg=mat?MaterialPalette.base(seed,dark):dark?0xff151518:mono?0xffeeefef:0xfffff6df;
        panel=mat?MaterialPalette.surface(seed,dark):dark?0xff29292d:0xffffffff;
        accent=mono?0xffff7772:mat?Color.rgb(110+Color.red(seed)*145/255,140+Color.green(seed)*115/255,130+Color.blue(seed)*125/255):0xffffd442;
        fg=dark?0xfffaf9f7:0xff1a1a1d;muted=dark?0xffcecad3:0xff505055;
        LinearLayout root=box(true);root.setBackgroundColor(bg);root.setPadding(px(94),px(54),px(94),px(60));
        LinearLayout head=box(false);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.icon);
        head.addView(logo,px(80),px(80));gap(head,20,1);
        head.addView(text("Seirama TV",42,fg,true),new LinearLayout.LayoutParams(0,-1,1));
        if(hub)head.addView(text(Ui.tr("SETTINGS    /    SYSTEM"),28,muted,true));
        else for(int i=0;i<=END;i++)if(flow.included(i)){
            View dot=new View(this);boolean current=i==flow.page;
            GradientDrawable mark=new GradientDrawable();mark.setCornerRadius(px(9));
            mark.setColor(current?dark?accent:fg:flow.complete(i)?muted:dark?0xff515157:0xffc0babc);
            dot.setBackground(mark);gap(head,11,1);head.addView(dot,px(current?56:15),px(15));
        }
        root.addView(head,-1,px(84));gap(root,1,48);
        LinearLayout body=box(false),intro=box(true);
        intro.setGravity(Gravity.CENTER_VERTICAL);
        intro.addView(text(hub?editing?Ui.tr("SETUP CENTER"):Ui.tr("OVERVIEW"):flow.mode==QUICK&&flow.page>0?Ui.tr("QUICK START"):Ui.tr("INITIAL SETUP"),27,dark?accent:muted,true));
        gap(intro,1,21);intro.addView(text(TITLE[flow.page],flow.page==CENTER || flow.page==DEVICE?62:76,fg,true));
        gap(intro,1,25);TextView description=text(detail(),34,muted,false);description.setLineSpacing(px(6),1);
        intro.addView(description);
        if(flow.page==STYLE){gap(intro,1,24);intro.addView(new ThemePreview(this),px(590),px(332));}
        body.addView(intro,px(720),-1);gap(body,90,1);
        ScrollView scroll=new ScrollView(this);scroll.setFocusable(false);scroll.setFillViewport(true);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        rows=box(true);foot=box(false);actions.clear();options();
        scroll.addView(rows,-1,-2);body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        int count=actions.size();
        if(step(flow.page)){
            button(foot,Ui.tr("Back"),"",this::onBackPressed);
            if(!editing)button(foot,Ui.tr("Set up later"),"",()->next(false));
            button(foot,editing?Ui.tr("Done"):flow.page==HOME?Ui.tr("Summary"):Ui.tr("Next"),"",()->next(true));
        }else if(flow.page==CENTER){
            button(foot,Ui.tr("Back"),"",this::finish);
            if(hasRemaining())button(foot,Ui.tr("Resume setup"),"",()->start(REMAINING));
            button(foot,Ui.tr("Restart setup"),"",()->{hub=editing=false;flow.mode=FULL;store().edit().putBoolean(FINISHED,false).apply();go(WELCOME);});
        }
        if(actions.size()>count){
            gap(root,1,32);root.addView(foot,-1,px(84));
            int proceed=actions.get(actions.size()-1).getId();
            actions.get(count-1).setNextFocusDownId(proceed);
            for(int i=count;i<actions.size();i++)actions.get(i).setNextFocusUpId(actions.get(count-1).getId());
        }
        setContentView(root);
        TextView focus=actions.get(Math.min(index,actions.size()-1));
        focus.requestFocus();
        if(flow.page==CENTER && index>0 && index<count)
            scroll.post(()->scroll.scrollTo(0,Math.max(0,focus.getTop()-px(210))));
        if(flow.page!=oldPage && MaterialStyle.motion()!=1){
            body.setAlpha(0.4f);body.animate().alpha(1).setDuration(180).start();
        }
        oldPage=flow.page;
    }
}
