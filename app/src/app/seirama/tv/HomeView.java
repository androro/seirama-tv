package app.seirama.tv;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Color;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.hardware.usb.UsbManager;
import android.media.tv.TvContract;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserHandle;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.text.InputFilter;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Choreographer;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Seirama TV home. The clock, recommendations or Continue Watching share a header and a shelf.
 * Artwork has its own focus mount so the TV's banners and the user's photos stay intact.
 *  - ↓ on the shelf: everything moves up and the bottom drawer appears (inputs, shortcuts, weather for the next hours or days
 *    and quotes with the 24 h change); the background lightens (darkens at night). ↑ or Back closes it;
 *  - the palette follows the existing theme and solar schedule.
 * Measurements are in a 1920×1080 space (k = width / 1920). The screen is split into layers so the TV's weak GPU only
 * redraws what changed.
 */
final class HomeView extends ViewGroup implements Choreographer.FrameCallback, HomeData.Listener, Recs.Listener {
    // Keep content within the television safe area.
    private static final float MARGIN = 80, CONTENT_R = 1840;
    // Hero, anchored at the bottom (a two-line title grows upward).
    private static final float HERO_TITLE_W = 900;
    // The shelf fits 16:9 TV banners. Leave room for the focus frame and scrolling arrows.
    private static final float SHELF_PAD = 40, TILE_GAP = 48;
    private static final float TILE_RADIUS = Frames.RADIUS;
    private static final float FOCUS_GROW = 0.09f;
    // Corner capsule.
    // Corner capsule: the height and top offset of the tvOS tab bar (68 and 46).
    private static final float CAPSULE_TOP = 46, CAPSULE_H = 68, BUTTON = 56;
    // Bottom drawer (measured with it open; everything moves up by SHIFT).
    private static final float SHIFT = 642, ROW_TITLE = 433, ROW_TOP = 462, ROW_H = 144, CARDS_TOP = 658, CARDS_H = 350;
    // "All Apps" sheet.
    private static final int COLUMNS = AppGrid.COLUMNS;
    private static final int VISIBLE_ROWS = 3;
    private static final float GRID_W = 300, GRID_H = 169, GRID_GAP = 40, GRID_ROW = 239, GRID_TOP = 196, GRID_RADIUS = Frames.RADIUS;
    private static final int INK = Frames.BLACK, WHITE = Frames.PAPER;
    private static final int UP_COLOR = 0xFF30D158, DOWN_COLOR = Frames.RED;
    private static final long TOAST_MS = 6000, FADE_MS = 800;
    private static final int SKY = 0, HERO = 1, STATUS = 2, TILES = 3, DRAWER = 4, SHEET = 5, TOAST = 6, MENU = 7, RECENT = 8;
    private static final int Z_STATUS = 0, Z_HERO = 1, Z_SHELF = 2, Z_DRAWER = 3;
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor();
    // Light design (the L_ constants): title, tab bar, three recommendation cards and the shelf.
    // The tab bar is a 68 px capsule; the cards sit on the 5-column grid (the wide one spans 3).
    private static final float L_TITLE_BASE = 130, L_TABBAR_TOP = 158, L_TABBAR_H = 68, L_CARDS_TOP = 262, L_CARD_H = 442;
    // In Continue Watching the three tabs precede the shortcuts. The player has a separate hit target.
    private static final int HOME_TAB = 0, EXPLORE_TAB = 1, APPS_TAB = 2, MEDIA = 3 + HomeApps.MAX_TOP;
    private final NeoHome neo;
    private final GalleryWall gallery;
    private final GalleryPoster poster;
    private final int panoramaDelay;
    private float controls=1;
    private boolean panorama,consumeTap;
    private int wakingKey=-1;
    private long fadeAt;
    private final Runnable panoramaTimer=this::enterPanorama,panoramaFrame=this::fadeControls;
    private boolean galleryReady(){
        return gallery!=null && GalleryMode.eligible(running,hasWindowFocus(),
            sheetOpen || drawerOpen || menuOpen || detailDialog!=null || appMenu!=null || recents!=null && recents.visible(),
            okHeld || holdArmed || reordering || gridOrigin!=null || !continueMode());
    }
    private void enterPanorama(){
        if(!galleryReady()){resetPanorama();return;}
        panorama=true;fadeAt=SystemClock.uptimeMillis();
        syncTeras();fadeControls();
    }
    private void fadeControls(){
        if(!panorama)return;
        float t=runtime.calm() || MaterialStyle.motion()==1?1:Ui.clamp((SystemClock.uptimeMillis()-fadeAt)/520f);
        controls=1-t*t*(3-2*t);
        heroLayer.invalidate();updateMotion();
        if(t<1)handler.postDelayed(panoramaFrame,NeoPrefs.performance().detailMs);
    }
    private void resetPanorama(){
        if(gallery==null)return;
        handler.removeCallbacks(panoramaTimer);
        handler.removeCallbacks(panoramaFrame);
        if(panorama){
            panorama=false;controls=1;
            heroLayer.invalidate();updateMotion();syncTeras();
        }
        if(running && panoramaDelay>0 && hasWindowFocus())handler.postDelayed(panoramaTimer,panoramaDelay);
    }
    private boolean wakeGallery(KeyEvent e){
        int code=e.getKeyCode();
        if(code==wakingKey){
            if(e.getAction()==KeyEvent.ACTION_UP)wakingKey=-1;
            if(e.getAction()!=KeyEvent.ACTION_DOWN || e.getRepeatCount()!=0)return true;
            wakingKey=-1;
        }
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
        boolean wakeOnly=panorama && (code>=KeyEvent.KEYCODE_DPAD_UP && code<=KeyEvent.KEYCODE_DPAD_CENTER
                || code==KeyEvent.KEYCODE_ENTER || code==KeyEvent.KEYCODE_NUMPAD_ENTER || code==KeyEvent.KEYCODE_BACK);
        resetPanorama();
        if(wakeOnly)wakingKey=code;
        return wakeOnly;
    }
    private void wallpaperChanged(){
        sky.invalidate();
        if(sheetOpen)sheetLayer.invalidate();
        if(running && neo.tint!=GalleryWall.accent)wake();
    }
    private long progressSecond;
    private static final float L_TALL_W = 320, L_CARD_GAP = 40, L_BUTTON = 68, L_BUTTON_GAP = 20, L_BUTTON_CY = 103;
    private static final float L_STATUS = 25, L_STATUS_GAP = 22;
    private static final String[] STATUS_SYMBOLS = {"wifi", "ethernet", "bluetooth", "usb"};
    private static final float TILE_BOTTOM = 990, L_TILE_H = 145;
    private static final float L_DATE_BASE = 330, L_CLOCK_BASE = 540, L_WEATHER_BASE = 626, L_QUOTES_BASE = 694;
    private static final int L_INK = INK, L_DIM = Frames.GREY, L_FAINT = L_DIM;
    private static String[] tabs;
    private static int tabsGeneration = -1;
    private static final String[] TAB_KIND = {null, "movie", "tv"};
    private static final int Z_TOP = 4, Z_CARDS = 5, Z_WATCH = 6, Z_TERAS = 14, Z_WEATHER = 15;
    private static final int Z_WIDGET = 16;
    private final WidgetData extras;
    private final NeoRuntime runtime=new NeoRuntime(this::performanceChanged);
    private final boolean fastHome=NeoPrefs.on(NeoPrefs.FAST),lazy=NeoPrefs.on(NeoPrefs.LAZY),
            smoothPages=NeoPrefs.on(NeoPrefs.SMOOTH),idleSaver=NeoPrefs.on(NeoPrefs.IDLE);
    private boolean warming,gridPending=true,gridLoading;
    private final Runnable warmUp=this::startExtras;
    private final NeoPages pagesByCard;
    private final boolean showMusic=NeoPrefs.visible(NeoPrefs.MUSIC), showWatch=NeoPrefs.visible(NeoPrefs.WATCH);
    private final boolean autoCamera=NeoPrefs.on(NeoPrefs.AUTO), showTemp=NeoPrefs.on(NeoPrefs.TEMP);
    private int extraIndex;
    private android.app.Dialog detailDialog;
    private final FramePulse heroPulse;
    private boolean detailCoversHome(){
        return detailDialog instanceof WidgetDetail || detailDialog instanceof WeatherDetail;
    }
    private final TerasView teras;

    private final Activity activity;
    private final Frames frames = new Frames();
    private final HomeData data;
    private final Recs recs;
    private final NowPlaying.Watch playing;
    private final android.widget.FrameLayout homeArtLayer;
    private final AnimatedCover homeArtwork;
    private final Click click;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** The background follows the focused pick once it has been there this long (see bgFollow). */
    private static final long BG_FOLLOW_MS = 500;
    private final SharedPreferences ui;
    private final TvInputManager tvInputs;
    private final ConnectivityManager connectivity;
    private final BluetoothAdapter bluetooth;
    private boolean networkRegistered, devicesRegistered, mediaRegistered;
    private int network;   // 0 = not connected, 1 = Wi-Fi, 2 = Ethernet
    private boolean bluetoothConnected, usbConnected;
    private final Spoken spoken = new Spoken(this, new Spoken.Source() {
        @Override public void items(List<Integer> out) { a11yItems(out); }
        @Override public String text(int id) { return a11yText(id); }
        @Override public boolean bounds(int id, Rect out) { return a11yBounds(id, out); }
        @Override public int focused() { return a11yFocused(); }
        @Override public void focus(int id) { a11yFocus(id); }
        @Override public void click(int id) { if (recentsOpen()) recents.openFocused(); else activate(); }
        @Override public boolean clickable(int id) { int g = (id - 1) / 1000; return g != WIDGETS && g != WATCH_NOTE; }
        @Override public boolean holdable(int id) { return a11yHolds(id); }
        @Override public void hold(int id) {
            if (recentsOpen()) recents.closeFocused();
            else if (sheetOpen) a11yHold();
            else if (musicFocused()) HomeView.this.hold();
            else if (zone == Z_TERAS) cameraMenu();
            else if (canShelfMenu()) showShelfMenu();
            else if (canReorder()) startReorder();
            else showMenu();
        }
    });
    private final RectF a11yRect = new RectF();
    private final Layer sky, heroLayer, status, tiles, drawerLayer, sheetLayer, toastLayer, menuLayer, recentLayer;
    private RecentApps recents;
    private int zone = Z_SHELF;

    // Burn-in: where the drawn content rests this minute (BurnIn), in pixels.
    private int burnX, burnY;
    private int burnStep = -1;
    // How far past the screen's sides the top layer reaches (BurnIn.reach): a row of cards that runs off the edge is
    // drawn that much further, so a step away from that edge opens no gap there. 0 with the protection off.
    private int bleed;

    // Night look (like Apple's "Automatic" appearance): darker from sunset to sunrise, with a 2 s transition.
    private static final long NIGHT_MS = 2000;
    private boolean nightTarget;
    private float night, nightFrom;     // 0 = day, 1 = night
    private long nightAt;

    // At the top: tabs (0 to 2) and icon-only buttons (3 to 5); the three cards
    private int tab, topIndex, cardIndex;
    private int widgetIndex;    // with TalkBack on, the drawer's weather (0) or quotes (1) card can take the focus
    private List<Recs.Pick> cards = new ArrayList<>();
    // The three tabs, then the round buttons at the top right (up to HomeApps.MAX_TOP).
    private final Spring[] topFocus = new Spring[MEDIA + 1];
    private final RectF[] topRects = new RectF[MEDIA + 1];
    private final Spring[] cardFocus = new Spring[Recs.MAX_CARDS];
    /** How open (wide) each card is: 1 for the one at cardIndex, 0 for the others; the widths always add up to the same. */
    private final Spring[] cardOpen = new Spring[Recs.MAX_CARDS];
    /** Picks per tab (Prefs.cards()), read when the cards update, not on every frame. */
    private int cardSlots = 3;
    /** The row scrolls in whole cards: the focused one stays among the first three. */
    private final Spring cardScroll = new Spring(0.22f, 0.85f, 0);
    // The selected Watch Next item shares a panel with the active media session.
    private String topMode = Prefs.TOP_PICKS;
    private List<WatchNext.Item> watching = new ArrayList<>();
    private int watchIndex;
    private boolean watchAllowed = true;
    private boolean watchLoaded;   // read at least once: before that, no "nothing half-watched"
    private WatchArt watchArt;
    // Holding OK on a card: a small menu (hide it, open the app, cancel) on its own layer, drawn only while it shows.
    private static final float MENU_W = 720, MENU_PAD = 44, MENU_INSET = 16, MENU_ROW = 76, MENU_STEP = 80;
    private final Spring menu = new Spring(0.26f, 0.86f, 0), menuPick = new Spring(0.22f, 0.9f, 0);
    private final String[] menuOptions = new String[3];
    private final RectF menuPanel = new RectF();
    private final Set<String> hiddenNow = new HashSet<>();   // hidden this session (a reload already under way may not know)
    private boolean menuOpen;
    private int menuIndex;
    private WatchNext.Item menuItem;
    private String menuTitle = "", menuSub = "";
    private float menuOptionsTop;
    private Paint menuTitlePaint, menuSubPaint, menuOptionPaint;
    private final RectF[] cardRects = new RectF[Recs.MAX_CARDS];
    private final List<HomeApps.Item> lightButtons = new ArrayList<>();
    private Paint lTitle, lTab, lTabOn, lCardTitle, lCardMeta, lQuote, lTip, lDate, lClock, lWeather, lClockQuote;
    // Shelf
    private List<HomeApps.Item> shelf = new ArrayList<>();
    private Spring[] tileFocus = new Spring[0];
    private RectF[] tileRects = new RectF[0];
    private final Map<String, Bitmap> crispLogos = new HashMap<>();   // logos already sized for the focused tile
    /** Brand background and logo mode (0 = original, 1 = white, 2 = dark). */
    private static final Map<String, int[]> TILE_STYLE = new HashMap<>();
    static {
        TILE_STYLE.put("netflix", new int[] {0xFF0A0A0A, 0});
        TILE_STYLE.put("youtube", new int[] {0xFF1C1C1E, 0});
        TILE_STYLE.put("globoplay", new int[] {0xFFBC410C, 1});
        TILE_STYLE.put("prime", new int[] {0xFF006BAD, 1});
        TILE_STYLE.put("disney", new int[] {0xFF173584, 0});
        TILE_STYLE.put("max", new int[] {0xFF5C30E8, 0});
        TILE_STYLE.put("appletv", new int[] {0xFF1C1C1E, 0});
    }
    private final android.graphics.PorterDuffColorFilter whiteLogo =
            new android.graphics.PorterDuffColorFilter(0xFFFFFFFF, android.graphics.PorterDuff.Mode.SRC_IN);
    private final RectF platterRect = new RectF();
    private int shelfIndex;
    /** The first app the shelf shows: with more apps than fit, it scrolls with the focus. */
    private int shelfFirst;
    private int recentVersion;   // Recent.version when the shelf was last put in "Last opened first" order
    private final int shelfVisible;

    // Moving shelf apps or top buttons: hold OK, then ← → move it, OK drops it, Back cancels. The
    // lifted tile wiggles; the others slide to their new places (each slot's x offset is a spring that returns to 0).
    private static final long HOLD_MS = 500, WIGGLE_MS = 300;
    private static final float LIFT_GROW = 0.08f, WIGGLE_DEG = 1.5f;
    private boolean reordering, reorderTop, reorderAnim, okHeld, holdArmed;
    private int orderRevision, pendingOrderSaves;
    private int liftIndex = -1;
    private long reorderAt;
    private float wiggle;
    private Spring[] tileSlide = new Spring[0];
    private final Spring[] topSlide = new Spring[HomeApps.MAX_TOP];
    private final Spring moveLift = new Spring(0.3f, 0.72f, 0);
    private List<HomeApps.Item> reorderOrigin;
    private final Runnable holdStart = () -> { if (this.okDown && this.holdArmed) hold(); };

    // Corner capsule
    private List<HomeApps.Item> statusItems = new ArrayList<>();
    private Spring[] statusFocus = new Spring[0];
    private RectF[] statusRects = new RectF[0];
    private final RectF capsuleRect = new RectF();
    private float capsuleInfoW;
    private int statusIndex;

    // Hero and background
    private List<Recs.Pick> picks = new ArrayList<>();
    private int pickIndex, heroSlide = 1;
    private Hero hero, heroFrom;
    private long heroFadeAt, bgFadeAt;
    private final Spring heroFocus = MaterialStyle.focusSpring(0);
    private final RectF heroButton = new RectF();
    private Backdrop bgFrom, bgTo;     // null = solid background (no photo)

    // Bottom drawer
    private List<HomeApps.Item> drawerItems = new ArrayList<>();
    private int drawerInputs;          // how many leading items are inputs (the rest are shortcuts)
    private int drawerHome;            // where the Home Assistant tiles start (the list's size without them)
    private int drawerBt;              // where the Bluetooth audio tiles start (drawerHome when there are none)
    private Spring[] drawerFocus = new Spring[0];
    private RectF[] drawerRects = new RectF[0];
    private final RectF weatherCard = new RectF(), quotesCard = new RectF();
    private final Spring drawer = new Spring(0.46f, 0.92f, 0);
    private boolean drawerOpen;
    private int drawerIndex;

    // "All Apps" sheet
    private List<HomeApps.Item> others = new ArrayList<>();   // what All Apps shows now: the root list, or a folder's apps
    private List<HomeApps.Item> rootOthers = new ArrayList<>();
    private HomeApps.Item openFolder;
    private final RectF folderCell = new RectF();
    private android.app.Dialog appMenu;
    private List<HomeApps.Item> gridOrigin;
    private int gridFromIndex;
    private Spring[] gridFocus = new Spring[0];
    private String[] gridLabels;
    private final Spring sheet = new Spring(smoothPages?.22f:.38f, smoothPages?1f:.9f, 0);
    private final Spring scroll = new Spring(0.34f, 1f, 0);
    private final RectF focusedCell = new RectF();
    private boolean sheetOpen, shelfEdited;
    private int gridIndex, sheetNav = -1;
    private Explore explore;
    private final Paint feedHeading = Ui.text(Ui.bold, 38, NeoHome.PAPER);
    private final TextPaint feedTitle = new TextPaint(Ui.text(Ui.bold, 26, NeoHome.PAPER));
    private final Paint feedNumber = Ui.numbers(Ui.bold, 23, NeoHome.INK);
    private int gridColor = NeoHome.SUN, gridFrom = NeoHome.SUN, gridTo = NeoHome.SUN;
    private Bitmap sampledCover;
    private int coverTone, materialFrom, materialTarget;
    private long materialStart, materialFrame;
    private boolean materialTick(long now) {
        if (!continueMode() || !MaterialStyle.enabled()) return false;
        Bitmap cover = playing.artwork;
        if (gallery==null && !MaterialStyle.nothing() && sampledCover != cover) {
            sampledCover = cover;
            coverTone = MusicSaver.coverColor(cover, 0);
        }
        int app = sheetOpen ? (explore == null ? gridTo : explore.accent())
                : shelfIndex < shelf.size() ? shelf.get(shelfIndex).gridAccent : 0;
        boolean album = !sheetOpen && musicOn() && (musicFocused() || zone != Z_SHELF && currentPage()==0);
        int target = gallery!=null?GalleryWall.accent:MaterialStyle.select(app, musicOn()?coverTone:0, album);
        if (target != materialTarget) {
            materialFrom = materialTarget==0 ? target : neo.tint;
            materialTarget = target;
            materialStart = now;
        }
        if (neo.tint == target && neo.dark == nightTarget) return false;
        if (now-materialFrame < 34 && materialFrame!=0) return true;
        materialFrame = now;
        float f = runtime.calm() || (App.compact && smoothPages && sheetOpen)?1:
                MaterialPalette.fraction(now-materialStart, MaterialStyle.motion());
        neo.tint = MaterialPalette.mix(materialFrom,target,f);
        neo.dark = nightTarget;
        if(!sheetOpen || !sheet.settled())sky.invalidate();
        tilesDirty = statusDirty = heroDirty = gridDirty = true;
        return f<1;
    }
    private long toggledAt;

    // Toasts
    private final ArrayDeque<String> toasts = new ArrayDeque<>();
    private StaticLayout toast;
    private long toastAt;

    // Frames
    private boolean running, tilesDirty, statusDirty, heroDirty, drawerDirty, gridDirty, motionDirty = true;
    private boolean idle;
    private long lastNanos, resumedAt, lastStep;
    private static final long BURST_MS = 1500;
    private int w, h;
    private float k = 1;
    private String clockText = "", dateText = "", weatherLine = "";
    /** "Off in 42 min" next to the round buttons while the sleep timer runs (Settings > Sleep Timer); "" otherwise. */
    private String sleepText = "";
    private float smallClockW, smallClockCap;   // the small clock's width as the top buttons were laid out; 0 while it doesn't show
    // The weather beside the small clock ("☾ 19°  23:55"): measured with it, drawn without measuring. "" without weather.
    private String smallTemp = "", smallSymbol = "";
    private float smallSymbolW, smallTempW;
    private long weatherLineAt = -1;
    private int weatherLinePrefs = -1;
    private String weatherLineLanguage = "";
    private long clockMinute = -1;
    private boolean okDown, backDown;
    private float touchX, touchY;
    private final RectF hitBox = new RectF();   // the mouse's hit tests (menu rows, Continue Watching cards)

    private Paint labelPaint, metaPaint, clockPaint, buttonPaint, capsuleText, tipPaint, quotePaint, staleQuote;
    private Paint lSmallClock;
    private Paint rowTitle, drawerLabel, cardTitle, cardText, cardDim, cardDimRight, rainPaint, bigTemp, hourPaint, hourTemp, dayLow;
    private Paint pricePaint, changePaint, sheetTitle;
    private TextPaint titlePaint, gridLabel, toastPaint;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint imageFill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private boolean thickFocus;   // Home Settings > Thick focus frame, read at each reload (not while drawing)
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader nightSky;
    private final RectF tmp = new RectF(), cell = new RectF(), screen = new RectF();
    private final TextPaint fitPaint = new TextPaint();
    private final RectF gridCell = new RectF();
    private android.graphics.ColorFilter veilFilter;
    private float veilAmount = -1;
    private int veilColor;
    private HomeData.Weather textWeather;
    private long textPricesAt = -1, textMinute = -1, textRainMinute = -1;
    private int textPrefs = -1;
    private boolean clock24;
    private String textLanguage;
    private String weatherTitle, nowTemp, highLow, rainText, sunriseText, sunsetText, staleText;
    private final String[] hourText = new String[6], hourTempText = new String[6];
    private final String[] dayText = new String[5], dayMaxText = new String[5], dayMinText = new String[5];
    private boolean textDays;   // the weather card shows the next days (Home Settings → Forecast) and has them
    private final String[] priceText = new String[HomeData.COINS.length], changeText = new String[HomeData.COINS.length];

    /** What the hero shows: a recommendation or, without any, the date, the time and the weather. */
    private static final class Hero {
        String label = "", title = "", meta = "";
        boolean clock, button;
        int dots, dot;
        StaticLayout titleLayout;

        boolean sameText(Hero o) {
            return o != null && clock == o.clock && label.equals(o.label) && title.equals(o.title) && meta.equals(o.meta);
        }
    }

    /** One layer of the screen. It draws in full-screen coordinates: all layers share the same layout. */
    private final class Layer extends View {
        private final int kind;

        Layer(Context c, int kind) {
            super(c);
            this.kind = kind;
        }

        @Override protected void onDraw(Canvas c) {
            if (labelPaint == null) return;
            c.translate(-getLeft(), -getTop());
            switch (kind) {
                case SKY: drawSky(c); break;
                case HERO: drawLightTop(c); break;
                case STATUS: drawLightButtons(c); break;
                case TILES: drawTiles(c); break;
                case DRAWER: drawDrawer(c); break;
                case SHEET: drawSheet(c); break;
                case MENU: drawMenu(c); break;
                case RECENT: if (recents != null) recents.draw(c, w, h); break;
                default: drawToast(c); break;
            }
        }
    }

    private final Runnable reloadSoon = this::reload;
    /** The debounced reload as one stable instance: the field above runs reload() straight away, which is not what
     *  a caller on the CVTE read thread may do. */
    private final Runnable askReload = this::reloadSoon;
    /** The generation of the CVTE rows (#577) the drawer and the top buttons were built from, compared with the
     *  firmware's on resume and at each reload: rows that arrived while the screen was away still get drawn.
     *  Written and read on the main thread only. */
    private int cvteGenDrawn;
    private static final long APPS_MAX_AGE_MS = 15 * 60_000;
    private final LauncherApps launcherApps;
    private boolean appsStale = true;
    private int appsVersion, appsGeneration;
    private long appsAt;

    private final TvInputManager.TvInputCallback inputCallback = new TvInputManager.TvInputCallback() {
        @Override public void onInputStateChanged(String inputId, int state) { reloadSoon(); }
        @Override public void onInputAdded(String inputId) { reloadSoon(); }
        @Override public void onInputRemoved(String inputId) { reloadSoon(); }
    };

    private void reloadSoon() {
        handler.removeCallbacks(reloadSoon);
        handler.postDelayed(reloadSoon, 500);
    }

    // Apps write Watch Next as they go to the background, often a second after Home brought us back (#579): while
    // Continue Watching shows, a change there reads the row again, once per burst.
    private final ContentObserver watchObserver = new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) {
            if (!running || watchPending) return;
            watchPending = true;
            handler.postDelayed(watchSoon, 1000);
        }
    };
    private final Runnable watchSoon = this::reloadWatching;
    private boolean watchObserved, watchPending;

    private void observeWatch(boolean on) {
        if (on == watchObserved) return;
        ContentResolver cr = getContext().getContentResolver();
        try {
            if (on) cr.registerContentObserver(TvContract.WatchNextPrograms.CONTENT_URI, true, watchObserver);
            else cr.unregisterContentObserver(watchObserver);
            watchObserved = on;
        } catch (RuntimeException e) {   // the row is still read at every Home, as before
            AppLog.w("continue watching observer: " + e.getMessage());
        }
    }

    private void reloadWatching() {
        watchPending = false;
        if (!running) return;
        final Context c = getContext().getApplicationContext();
        LOADER.execute(() -> {
            final boolean allowed = WatchNext.allowed(c);
            final List<WatchNext.Item> w = WatchNext.load(c);
            handler.post(() -> {
                if (running && topMode.equals(Prefs.TOP_CONTINUE)) setTopContent(Prefs.TOP_CONTINUE, w, allowed);
            });
        });
    }

    private final ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            setNetwork(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? 2
                    : caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? 1 : 0);
        }

        @Override public void onLost(Network network) {
            setNetwork(0);
        }
    };

    /** Wi-Fi or Ethernet, for the icon at the top; none when the TV has no network. */
    private void setNetwork(int type) {
        if (type == network) return;
        network = type;
        status.invalidate();
        if (sheetOpen && continueMode()) sheetLayer.invalidate();
    }

    private final BroadcastReceiver deviceCallback = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateDevices();
        }
    };

    /** The drive broadcasts, in a filter of their own (see startStatus). */
    private final BroadcastReceiver mediaCallback = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateDevices();
        }
    };

    /**
     * Bluetooth (when something is connected) and a USB drive, for the icons at the top. Only the audio profiles count:
     * a Bluetooth remote is always connected, and its HID connection would keep the icon on for good. The queries go to
     * LOADER: a Bluetooth remote that reconnects on the first key press after a while would otherwise pay for the
     * profile states, the storage volumes and the binder calls on that very press.
     */
    private void updateDevices() {
        LOADER.execute(() -> {
            boolean bt = false;
            try {
                if (bluetooth != null && bluetooth.isEnabled()) {
                    bt = bluetooth.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
                            || bluetooth.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED;
                }
            } catch (RuntimeException ignored) {
            }
            boolean drive = false;
            try {
                StorageManager sm = (StorageManager) getContext().getSystemService(Context.STORAGE_SERVICE);
                if (sm != null) {
                    for (StorageVolume v : sm.getStorageVolumes()) {
                        // Only a mounted one: #192's unmounted drive doesn't show.
                        if (v.isRemovable() && Environment.MEDIA_MOUNTED.equals(v.getState())) {
                            drive = true;
                            break;
                        }
                    }
                }
            } catch (RuntimeException ignored) {
            }
            boolean btOn = bt, driveOn = drive;
            handler.post(() -> setDevices(btOn, driveOn));
        });
    }

    private void setDevices(boolean bt, boolean drive) {
        if (bt == bluetoothConnected && drive == usbConnected) return;
        bluetoothConnected = bt;
        usbConnected = drive;
        status.invalidate();
        if (sheetOpen && continueMode()) sheetLayer.invalidate();
    }

    /** Reads the icons' state and listens for changes only while the setting is on (nothing runs with it off). */
    private void startStatus() {
        if (!Prefs.statusIcons()) return;
        updateDevices();
        // The registration hands the current network over at once, so the first read is this callback. With no
        // network at all it hands nothing, and the icon would keep the one from before the pause (Wi-Fi turned off).
        if (connectivity != null && !networkRegistered) {
            try {
                if (connectivity.getActiveNetwork() == null) setNetwork(0);
                connectivity.registerDefaultNetworkCallback(networkCallback, handler);
                networkRegistered = true;
            } catch (RuntimeException ignored) {
            }
        }
        if (!devicesRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            f.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
            f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            // Headphones connect their link first and the audio a moment later; with a Bluetooth remote already
            // connected the adapter's own state doesn't change then, so the profiles' broadcasts say it.
            f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
            f.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
            f.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
            f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
            try {
                if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(deviceCallback, f, Context.RECEIVER_NOT_EXPORTED);
                else getContext().registerReceiver(deviceCallback, f);
                devicesRegistered = true;
            } catch (RuntimeException ignored) {
            }
        }
        // A mounted drive's broadcast carries a file:// URI: in the same filter as the Bluetooth actions it would make
        // those never match (they have no data), so it gets a filter of its own.
        if (!mediaRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_MEDIA_MOUNTED);
            f.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
            f.addAction(Intent.ACTION_MEDIA_EJECT);
            f.addAction(Intent.ACTION_MEDIA_REMOVED);
            f.addDataScheme("file");
            try {
                if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(mediaCallback, f, Context.RECEIVER_NOT_EXPORTED);
                else getContext().registerReceiver(mediaCallback, f);
                mediaRegistered = true;
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void stopStatus() {
        if (connectivity != null && networkRegistered) {
            try {
                connectivity.unregisterNetworkCallback(networkCallback);
            } catch (RuntimeException ignored) {
            }
            networkRegistered = false;
        }
        if (devicesRegistered || mediaRegistered) {
            // Registered once per filter, so unregistered once per filter.
            if (devicesRegistered) {
                try {
                    getContext().unregisterReceiver(deviceCallback);
                } catch (RuntimeException ignored) {
                }
                devicesRegistered = false;
            }
            if (mediaRegistered) {
                try {
                    getContext().unregisterReceiver(mediaCallback);
                } catch (RuntimeException ignored) {
                }
                mediaRegistered = false;
            }
        }
    }

    /** What an empty Continue Watching row says, painted and spoken: nothing there, or the permission is missing. */
    private String emptyWatchText() {
        return watchAllowed ? Ui.tr("Nothing half-watched in your apps.")
                : Ui.tr("Missing permission: pick Continue Watching again in Home Settings.");
    }

    /** The line under a row with cards: the missing permission (the other apps' titles are hidden while Plex's show). */
    private String watchNote() {
        return watchAllowed ? null : emptyWatchText();
    }

    /** What TalkBack reads below the cards (WATCH_NOTE): the empty row's text, or watchNote. */
    private String spokenWatchNote() {
        if (!watching.isEmpty()) return watchNote();
        return watchLoaded ? emptyWatchText() : null;
    }

    /** Plex brought a new list (on its own thread): Continue Watching is read again. */
    private final Runnable plexChanged = () -> handler.post(() -> { if (running) reload(); });

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            updateBurn();
            wake();
            playing.start();   // the listener allowed after the screen showed (a no-op once watching)
            if(continueMode())extras.storage(false);
            data.refreshIfStale();
            if(!lazy || picksMode())recs.refreshIfStale();
            if (showWatch && Prefs.topContent().equals(Prefs.TOP_CONTINUE)) Plex.refreshIfStale(getContext());
            checkNotices();
            checkNight(true);
            updatePicks();      // new ones every hour
            updateSleep();
            handler.postDelayed(this, 15_000);
        }
    };

    HomeView(Activity a) {
        super(a);
        activity = a;
        neo = new NeoHome(a);
        data = HomeData.get(a);
        recs = Recs.get(a);
        playing = new NowPlaying.Watch(a, this::onPlaying);
        extras = new WidgetData(a, playing, this::refreshWidget,runtime);
        click = new Click(a);
        gallery=neo.gallery==null?null:new GalleryWall(a,this::wallpaperChanged,false);
        panoramaDelay=gallery==null?0:1000*GalleryMode.SECONDS[GalleryOptions.index(GalleryOptions.key(GalleryMode.IDLE),4)];
        shelfVisible = gallery==null?HomeApps.shelfVisible(a):7;
        if(gallery!=null){feedHeading.setTextSize(30);feedTitle.setTextSize(23);}
        ui = a.getSharedPreferences("home-ui", Context.MODE_PRIVATE);
        tvInputs = (TvInputManager) a.getSystemService(Context.TV_INPUT_SERVICE);
        connectivity = (ConnectivityManager) a.getSystemService(Context.CONNECTIVITY_SERVICE);
        BluetoothManager bm = (BluetoothManager) a.getSystemService(Context.BLUETOOTH_SERVICE);
        bluetooth = bm == null ? null : bm.getAdapter();
        launcherApps = (LauncherApps) a.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        try {
            if (launcherApps != null) launcherApps.registerCallback(packages, handler);
        } catch (RuntimeException e) {   // some projectors (Rockchip rk3566 HY300) ship without the launcherapps service
            AppLog.w("no app-change callback: " + e.getMessage());
        }
        setFocusable(true);
        sky = new Layer(a, SKY);
        heroLayer = new Layer(a, HERO);
        heroPulse=new FramePulse(heroLayer);
        status = new Layer(a, STATUS);
        tiles = new Layer(a, TILES);
        drawerLayer = new Layer(a, DRAWER);
        sheetLayer = new Layer(a, SHEET);
        poster=gallery!=null && !MaterialStyle.anime() && GalleryOptions.index(GalleryMode.EXPLORE,2)==GalleryMode.POSTER
                ?new GalleryPoster(sheetLayer):null;
        toastLayer = new Layer(a, TOAST);
        menuLayer = new Layer(a, MENU);
        recentLayer = new Layer(a, RECENT);
        // Hardware layers on the GPU: only the one that changed is redrawn; moving, fading and scaling stay cheap.
        // Not on Android 8 to 11: on older GPUs (a Mi Box 3's Mali-450) redrawing and compositing a big layer on every
        // frame cost more than drawing straight to the screen (measured: focus on the picks 33 → 12 ms a frame, the
        // drawer 19 → 17 ms).
        for (View v : new View[] {heroLayer, status, tiles, drawerLayer, sheetLayer}) v.setLayerType(Ui.LEGACY ? LAYER_TYPE_NONE : LAYER_TYPE_HARDWARE, null);
        for (View v : new View[] {sky, heroLayer, status, tiles, drawerLayer, sheetLayer, menuLayer, toastLayer, recentLayer}) {
            v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);   // TalkBack reads the items (Spoken)
            addView(v);
        }
        // Above the static sleeve, below all menus, sheets and other overlays.
        homeArtLayer=new android.widget.FrameLayout(a);
        homeArtLayer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        homeArtwork=new AnimatedCover(homeArtLayer,NeoPrefs.ART_HOME);
        addView(homeArtLayer,indexOfChild(heroLayer)+1);
        CameraBook cameras=TerasCamera.book(a);
        teras = cameras.size()==0 || !NeoPrefs.visible(NeoPrefs.CAMERA) ? null :
                new TerasView(a,cameras,cameras.start(),TerasView.PREVIEW,() -> {heroLayer.invalidate();wake();},heroLayer::invalidate);
        boolean[] enabled = new boolean[NeoPrefs.NAMES.length];
        for (int id=0;id<enabled.length;id++) enabled[id]=NeoPrefs.visible(id);
        enabled[NeoPrefs.CAMERA] &= teras!=null;
        enabled[NeoPrefs.WEATHER] &= Prefs.weather();
        pagesByCard=new NeoPages(NeoPrefs.order(),enabled);
        if (teras != null) addView(teras);
        setContentDescription("Seirama TV");
        recentLayer.setVisibility(INVISIBLE);
        drawerLayer.setVisibility(INVISIBLE);
        menuLayer.setVisibility(INVISIBLE);
        for (int i = 0; i < topFocus.length; i++) {
            topFocus[i] = MaterialStyle.focusSpring(0);
            topRects[i] = new RectF();
        }
        for (int i = 0; i < topSlide.length; i++) topSlide[i] = new Spring(0.32f, 0.86f, 0);
        for (int i = 0; i < Recs.MAX_CARDS; i++) {
            cardFocus[i] = new Spring(0.22f, 0.85f, 0);
            cardOpen[i] = new Spring(0.22f, 0.85f, i == 0 ? 1 : 0);
            cardRects[i] = new RectF();
        }
        topMode = Prefs.topContent();
        watchArt = new WatchArt(a, () -> {
            if(!running)return;
            if(sheetOpen && explore!=null)gridDirty=true;
            else if(!sheetOpen && continueMode() && pageZone(currentPage())==Z_WATCH)heroDirty=true;
            else return;
            wake();
        });
        setLightButtons(HomeApps.topButtons(null));
        recs.setLight(true);
        recs.setBlur(Prefs.blur());   // before anything asks for a backdrop
        checkNight(false);
        sheetLayer.setVisibility(INVISIBLE);
        // First time: right away (a cold start opens with the apps already there); missing logos come from reload().
        setShelf(HomeApps.shelf(a, false));
        setStatusItems(statusList(a));
        HomeApps.whenCvteArrives(askReload);   // #577: the CVTE sources arrive after this first draw
        setDrawerItems(drawerList(a));
        cvteGenDrawn = HomeApps.cvteGeneration();
    }

    // MARK: - Lifecycle (called by HomeActivity)

    private void performanceChanged(){
        if(!running)return;
        watchArt.visible(runtime.low(),sheetOpen && explore!=null);
        if(runtime.low())trimImages();
        extras.performanceChanged();
        syncTeras();
        motionDirty=true;
        invalidate();wake();
    }
    void trimImages(){
        if(gallery!=null)gallery.trim();
        if(!running)watchArt.trimHidden();
        else watchArt.visible(true,sheetOpen && explore!=null);
        if(extras.active!=WidgetData.NEWS)extras.photos.clear();
        if(App.compact){
            handler.removeCallbacks(releaseGrid);
            releaseUnusedGrid();
            if(!running)dropHiddenImages();
        }
    }
    private final Runnable releaseGrid=this::releaseUnusedGrid;
    private void deferGridTrim(){
        if(!App.compact && !runtime.low())return;
        handler.removeCallbacks(releaseGrid);
        handler.postDelayed(releaseGrid,NeoLoad.gridDelay(running,runtime.low()));
    }
    private void dropHiddenImages(){
        if(running || getWindowVisibility()==VISIBLE)return;
        crispLogos.clear();
        sampledCover=null;
        weatherSnapshot.clear();
        quotesSnapshot.clear();
        if(gallery!=null)gallery.trim();
        watchArt.releaseHidden();
        heroPulse.cancel();
    }
    private void releaseUnusedGrid(){
        if(!running)dropHiddenImages();
        // Resume closes the sheet before the first frame. A temporarily covered
        // screen can still be visible during an Android permission dialog.
        if((sheetOpen && (running || getWindowVisibility()==VISIBLE)) || gridOrigin!=null
                || reordering || appMenu!=null || (running && openFolder!=null))return;
        if(gridLoading || (running && !sheet.settled())){
            deferGridTrim();
            return;
        }
        explore=null;
        if(!lazy)return;
        if(!rootOthers.isEmpty()){
            gridPending=true;
            setOthers(new ArrayList<>());
        }
        java.util.Set<String> keep=new java.util.HashSet<>();
        for(HomeApps.Item item:shelf){
            keep.add(item.key);
            keep.add(item.pkg);
            keep.add(item.key+"-dark");
        }
        LOADER.execute(()->HomeApps.trimTiles(keep));
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(continueMode() && runtime.night())canvas.drawColor(0x2604000A);
    }
    private void startExtras(){
        if(!running)return;
        warming=false;
        if(continueMode())extras.storage(true);
        data.refreshIfStale();
        if(!lazy || picksMode())recs.refreshIfStale();
        Photos.importInbox(getContext(),ownReady);
        ImmichPhotos.syncIfDue(getContext(),ownReady);
        playing.start();
        syncTeras();
        checkNotices();
        wake();
    }
    void resume() {
        if (running) return;
        handler.removeCallbacks(releaseGrid);
        running = true;
        if(gallery!=null){gallery.music(playing);gallery.focus(hasWindowFocus() && getWindowVisibility()==VISIBLE);gallery.start();resetPanorama();}
        runtime.start(activity.getWindow());
        watchArt.visible(runtime.low(),sheetOpen && explore!=null);
        extras.performanceChanged();
        warming=fastHome && continueMode();
        if (zone == Z_WEATHER && !Prefs.weather()) zone = Z_SHELF;
        HomeApps.whenCvteArrives(askReload);   // told again after a pause
        // Only a reload's own build advances the marker: burning it here would leave a pause inside the debounce
        // with the reload cancelled and nothing left to ask for. The generation rises once per process, so asking
        // again on every resume cannot loop.
        if (HomeApps.cvteGeneration() != cvteGenDrawn) askReload.run();
        checkNight(false);
        boolean h24 = Ui.h24();
        if (h24 != clock24) {   // 12/24 hours changed (the TV's or the Clock row's): the clock and the drawer's times again
            clock24 = h24;
            clockMinute = -1;
            textPrefs = -1;
        }
        long now = SystemClock.uptimeMillis();
        // Some remotes (Xiaomi's) send one Home press as a burst of 5 to 8, and each one pauses and resumes the home
        // screen: those after the first change nothing, so the lists are read only once.
        boolean again = resumedAt != 0 && now - resumedAt < BURST_MS;
        resumedAt = now;
        lastNanos = 0;
        lastStep = 0;
        data.addListener(this);
        recs.addListener(this);
        Plex.setListener(plexChanged);
        recs.setBlur(Prefs.blur());   // Home Settings may have changed it: the backdrops are built again
        if (tvInputs != null) tvInputs.registerCallback(inputCallback, handler);
        observeWatch(showWatch && Prefs.topContent().equals(Prefs.TOP_CONTINUE) && WatchNext.allowed(getContext()));
        startStatus();
        handler.postDelayed(tick, 15_000);
        if(warming)postOnAnimationDelayed(warmUp,140);
        else startExtras();
        hiddenNow.retainAll(Prefs.watchHidden());   // Home Settings may have shown the hidden ones again
        if (Prefs.shelfRecent()) reorderRecent();
        if (!again) reload();
        updatePicks();
        updateSleep();      // a timer just set in Settings shows at once, not at the next tick
        if (allAppsOnResume) {
            allAppsOnResume = false;
            reset(false);
            openSheet();
        } else if (inputsOnResume) {
            inputsOnResume = false;
            reset(false);
            openInputs();
        } else if (sheetOpen) {
            closeSheet();
        }
        syncTeras();
        sheet.snap(sheet.target);
        motionDirty = true;
        updateBurn();
        invalidateAll();
        idle = false;
        Choreographer.getInstance().postFrameCallback(this);
        spoken.readAgain();
    }

    void pause() {
        finishGridMove(false);
        HomeApps.forgetCvteArrives(askReload);   // even a screen destroyed without ever running
        if (!running) return;
        running = false;
        if(poster!=null)poster.clear();
        if(gallery!=null){gallery.stop();resetPanorama();consumeTap=false;wakingKey=-1;}
        heroPulse.cancel();
        removeCallbacks(warmUp);
        runtime.stop();
        closeDetail();
        extras.select(-1);
        homeArtwork.stop();
        watchArt.trimHidden();
        deferGridTrim();
        if (teras != null) teras.select(false);
        Plex.setListener(null);
        handler.removeCallbacks(bgFollow);
        cancelReorder(true);
        if (recents != null) recents.closeNow();
        handler.removeCallbacks(holdStart);
        okHeld = holdArmed = false;
        closeMenu(true);
        closeAppMenu();
        Choreographer.getInstance().removeFrameCallback(this);
        handler.removeCallbacks(tick);
        handler.removeCallbacks(homeTick);
        handler.removeCallbacks(bluetoothTick);
        handler.removeCallbacks(reloadSoon);
        handler.removeCallbacks(watchSoon);
        watchPending = false;
        observeWatch(false);
        handler.removeCallbacks(bars);
        playing.stop();
        data.removeListener(this);
        recs.removeListener(this);
        if (tvInputs != null) tvInputs.unregisterCallback(inputCallback);
        stopStatus();
    }

    void destroy() {
        pause();
        handler.removeCallbacks(releaseGrid);
        try {
            if (launcherApps != null) launcherApps.unregisterCallback(packages);
        } catch (RuntimeException ignored) {
        }
        click.release();
        watchArt.close();   // its thread is shared: nothing is left running for this view
    }

    /**
     * Starting state (Home pressed while the home screen is showing): first app focused, the first tab at its first
     * pick, drawer and sheet closed.
     */
    void reset(boolean animated) {
        finishGridMove(false);
        closeDetail();
        wake();
        cancelReorder(!animated);
        closeMenu(!animated);
        closeAppMenu();
        if (recents != null) recents.close();   // Home closes Recent Apps too (twice opens it: HomeActivity)
        zone = Z_SHELF;
        shelfIndex = 0;
        cardIndex = 0;
        sheetOpen = false;
        if(running)watchArt.visible(runtime.low(),false);
        deferGridTrim();
        if(poster!=null)poster.clear();
        if(gallery!=null)resetPanorama();
        drawerOpen = false;
        if (animated) {
            sheet.target = 0;
            drawer.target = 0;
        } else {
            sheet.snap(0);
            drawer.snap(0);
        }
        if (pickIndex != 0 && !picks.isEmpty()) {
            pickIndex = 0;
            updatePicks();
        }
        if (tab != 0) selectTab(0);
        retarget(!animated);
        motionDirty = true;
    }

    /** The round buttons at the top right (Settings > Top Buttons), with their names in the current language. */
    private void setLightButtons(List<HomeApps.Item> list) {
        if (reorderTop) cancelReorder(true);
        lightButtons.clear();
        lightButtons.addAll(list);
        if (sheetNav >= 3 + lightButtons.size()) sheetNav = APPS_TAB;
        if (zone == Z_TOP && topIndex != MEDIA && topIndex >= 3 + lightButtons.size()) {
            topIndex = 2 + lightButtons.size();
            if (topIndex < 3 && !picksOn()) zone = Z_SHELF;   // without the picks the tabs can't hold focus
            else if (topIndex < 3) selectTab(topIndex);
            retarget(true);
        }
        layoutLight();
        statusDirty = true;
    }

    /** The tab names, made again only when the language changes (they are drawn on every frame). */
    private static String[] tabs() {
        if (tabsGeneration != Ui.generation) {
            tabs = new String[] {Ui.tr("Explore"), Ui.tr("Movies"), Ui.tr("Shows")};
            tabsGeneration = Ui.generation;
        }
        return tabs;
    }

    @Override public void onData() {
        wake();
        checkNight(true);
        layoutStatus();
        heroDirty = statusDirty = drawerDirty = true;
    }

    @Override public void onRecs() {
        wake();
        updatePicks();
    }

    private void invalidateAll() {
        for (View v : new View[] {sky, heroLayer, status, tiles, drawerLayer}) v.invalidate();
    }

    // MARK: - Size and layers

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
        float kk = width / 1920f;
        measure(sky, width, height);
        bleed = BurnIn.reach(kk);
        measure(heroLayer, width + 2 * bleed, Math.round(808 * kk));   // metadata baseline at 784 plus descenders
        int artSize=Math.round(NeoHome.MUSIC_ART_SIDE*kk*cardScale());
        measure(homeArtLayer,artSize,artSize);
        // Icons, timer and buttons all share the upper right corner.
        measure(status, Math.min(width, Math.round(1260 * kk)), Math.round(270 * kk));
        // Include the focused tiles' shadows and the drawer's section titles.
        measure(tiles, width, Math.round(310 * kk));
        measure(drawerLayer, width, Math.round(680 * kk));
        measure(sheetLayer, width, height);
        measure(menuLayer, width, height);
        measure(toastLayer, width, Math.round(220 * kk));   // full width: a toast may sit right of a long title
        measure(recentLayer, width, height);
        if (teras != null) measure(teras,Math.round(420*kk*cardScale()),Math.round(236*kk*cardScale()));
        setMeasuredDimension(width, height);
    }

    private float cardScale(){return gallery==null?1:GalleryMode.SCALE;}
    private int cardX(float x,float k){return Math.round((gallery==null?x:GalleryMode.x(x))*k);}
    private int cardY(float y,float k){return Math.round((gallery==null?y:GalleryMode.y(y))*k);}
    private static void measure(View v, int width, int height) {
        v.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l, height = b - t;
        float kk = width / 1920f;
        sky.layout(0, 0, width, height);
        place(heroLayer, -bleed, 0);
        place(homeArtLayer,cardX(NeoHome.MUSIC_ART_LEFT,kk),cardY(NeoHome.MUSIC_ART_TOP,kk));
        homeArtwork.place(0,0,homeArtLayer.getWidth(),1);
        place(status, width - status.getMeasuredWidth(), 0);
        place(tiles, 0, Math.round(750 * kk));
        place(drawerLayer, 0, Math.round(390 * kk));
        sheetLayer.layout(0, 0, width, height);
        menuLayer.layout(0, 0, width, height);
        sheetLayer.setPivotX(width / 2f);
        sheetLayer.setPivotY(height / 2f);
        place(toastLayer, 0, 0);
        recentLayer.layout(0, 0, width, height);
        if (teras != null) place(teras,cardX(1001,kk),cardY(351,kk));
    }

    private static void place(View v, int x, int y) {
        v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
    }

    /**
     * Burn-in: what stays on screen (the clock, the tabs and cards, the shelf and the corner buttons) is drawn a few
     * pixels off its resting place, while the background stays. The layers cache their pixels, so moving them costs one
     * translation, not a redraw. The overlays (the drawer, All Apps, the menu, Recents) are not moved: they are open for
     * a moment and would leave an edge of the screen uncovered. Here and not in dispatchDraw, which only calls this for
     * the layers that are visible (a faded-out layer, and all of them under Recent Apps, are not drawn at all).
     */
    @Override protected boolean drawChild(Canvas c, View v, long time) {
        boolean still = (burnX != 0 || burnY != 0) && (v == heroLayer || v == homeArtLayer || v == status || v == tiles
                || v == teras);
        if (!still) return super.drawChild(c, v, time);
        int save = c.save();
        c.translate(burnX, burnY);
        boolean more = super.drawChild(c, v, time);
        c.restoreToCount(save);
        return more;
    }

    private void updateBurn() {
        int step = BurnIn.step();
        if (step == burnStep) return;
        burnStep = step;
        burnX = BurnIn.x(step, k);
        burnY = BurnIn.y(step, k);
        invalidate();   // the parent draws the layers: moving them changes its display list, not theirs
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        w = width;
        h = height;
        k = w / 1920f;
        burnStep = -1;
        updateBurn();
        screen.set(0, 0, w, h);
        nightSky = new LinearGradient(0, 0, w, h, 0xFF262A36, 0xFF101115, Shader.TileMode.CLAMP);
        watchArt.setScale(k);
        makePaints();
        gridLabels = null;
        clockMinute = -1;
        updateClock();
        Symbols.warm(getContext(), "bell", 26 * k);
        Symbols.warm(getContext(), "bedtime", 21 * k);   // the sleep timer's "Off in", at lQuote's size
        layoutShelf();
        layoutStatus();
        layoutDrawer();
        layoutLight();
        hero = null;
        heroFrom = null;
        updatePicks();
        motionDirty = true;
        wake();
    }

    private void makePaints() {
        labelPaint = Ui.text(Ui.medium, 25 * k, 0xC7FFFFFF);
        labelPaint.setLetterSpacing(0.1f);
        titlePaint = new TextPaint(Ui.text(Ui.displayMedium, 76 * k, 0xFFFFFFFF));
        titlePaint.setLetterSpacing(0.005f);
        metaPaint = Ui.text(Ui.medium, 29 * k, 0xD1FFFFFF);
        metaPaint.setLetterSpacing(0.014f);
        clockPaint = Ui.numbers(Ui.thin, 176 * k, 0xFFFFFFFF);
        clockPaint.setLetterSpacing(-0.01f);
        lTitle = Ui.text(Ui.bold, 76 * k, L_INK);
        lTitle.setLetterSpacing(0.004f);
        lTab = Ui.text(Ui.medium, 30 * k, L_DIM);
        lTabOn = Ui.text(Ui.semibold, 30 * k, L_INK);
        lCardTitle = Ui.text(Ui.semibold, 31 * k, L_INK);
        lCardTitle.setLetterSpacing(0.012f);
        lCardMeta = Ui.text(Ui.medium, 25 * k, L_DIM);
        lQuote = Ui.numbers(Ui.regular, 21 * k, L_FAINT);
        lTip = Ui.text(Ui.semibold, 25 * k, L_INK);
        lTip.setTextAlign(Paint.Align.CENTER);
        lDate = Ui.text(Ui.semibold, 34 * k, L_DIM);
        lClock = Ui.numbers(Ui.bold, 200 * k, L_INK);
        lClock.setLetterSpacing(-0.01f);
        lWeather = Ui.text(Ui.medium, 34 * k, L_DIM);
        lClockQuote = Ui.numbers(Ui.medium, 28 * k, L_DIM);
        lSmallClock = Ui.numbers(Ui.medium, 29 * k, L_INK);
        smallClockCap = Ui.cap(lSmallClock);
        buttonPaint = Ui.text(Ui.semibold, 29 * k, INK);
        capsuleText = Ui.numbers(Ui.medium, 29 * k, 0xF2FFFFFF);
        tipPaint = Ui.text(Ui.semibold, 25 * k, 0xF2FFFFFF);
        tipPaint.setTextAlign(Paint.Align.CENTER);
        // Quotes: a subtle detail, smaller and dimmer than the rest.
        quotePaint = Ui.numbers(Ui.regular, 21 * k, 0xB8FFFFFF);
        staleQuote = Ui.text(Ui.medium, 21 * k, 0x99FFFFFF);
        staleQuote.setTextAlign(Paint.Align.RIGHT);
        rowTitle = Ui.text(Ui.semibold, 25 * k, 0xB3FFFFFF);
        drawerLabel = Ui.text(Ui.semibold, 23 * k, 0xEBFFFFFF);
        drawerLabel.setTextAlign(Paint.Align.CENTER);
        cardTitle = Ui.text(Ui.semibold, 25 * k, 0xB3FFFFFF);
        cardText = Ui.text(Ui.medium, 29 * k, 0xF2FFFFFF);
        cardDim = Ui.numbers(Ui.medium, 23 * k, 0xADFFFFFF);
        rainPaint = Ui.numbers(Ui.medium, 23 * k, 0xFFFFFFFF);
        rainPaint.setTextAlign(Paint.Align.RIGHT);
        cardDimRight = Ui.text(Ui.medium, 21 * k, 0x99FFFFFF);
        cardDimRight.setTextAlign(Paint.Align.RIGHT);
        bigTemp = Ui.numbers(Ui.light, 100 * k, 0xFFFFFFFF);
        hourPaint = Ui.numbers(Ui.medium, 22 * k, 0xADFFFFFF);
        hourPaint.setTextAlign(Paint.Align.CENTER);
        hourTemp = Ui.numbers(Ui.medium, 26 * k, 0xF2FFFFFF);
        hourTemp.setTextAlign(Paint.Align.CENTER);
        dayLow = Ui.numbers(Ui.medium, 22 * k, 0xADFFFFFF);
        dayLow.setTextAlign(Paint.Align.CENTER);
        pricePaint = Ui.numbers(Ui.medium, 26 * k, 0xF2FFFFFF);
        pricePaint.setTextAlign(Paint.Align.RIGHT);
        changePaint = Ui.numbers(Ui.semibold, 21 * k, 0xFFFFFFFF);
        changePaint.setTextAlign(Paint.Align.CENTER);
        sheetTitle = Ui.text(Ui.displaySemibold, 40 * k, 0xFFFFFFFF);
        sheetTitle.setTextAlign(Paint.Align.CENTER);
        gridLabel = new TextPaint(Ui.text(Ui.medium, 24 * k, 0x99FFFFFF));
        gridLabel.setTextAlign(Paint.Align.CENTER);
        toastPaint = new TextPaint(Ui.text(Ui.medium, 26 * k, 0xF2FFFFFF));
        menuTitlePaint = Ui.text(Ui.semibold, 34 * k, L_INK);
        menuSubPaint = Ui.text(Ui.medium, 25 * k, L_DIM);
        menuOptionPaint = Ui.text(Ui.medium, 30 * k, L_INK);
        if (menuOpen) layoutMenu();
        onPlaying();   // the line fits the new size; a title that came before the first layout bounces and is said now
    }

    // MARK: - Frames: 60 per second while something moves; nothing is redrawn when still

    @Override public void doFrame(long frameTimeNanos) {
        if (!running) return;
        // Leave dirty flags intact. Closing the opaque dialog restarts the loop.
        if(detailCoversHome()){idle=true;return;}
        float dt = lastNanos == 0 ? 1 / 60f : Math.min(0.05f, (frameTimeNanos - lastNanos) / 1e9f);
        lastNanos = frameTimeNanos;
        long up = SystemClock.uptimeMillis();

        settleWhileSliding();
        boolean materialMoving = materialTick(up);
        boolean tilesMoving = step(tileFocus, dt);
        boolean topReorderFrame = reorderTop && reorderAnim;
        if (reorderAnim) {
            boolean moving = stepReorder(dt, up);
            if (!topReorderFrame) tilesMoving |= moving;
        }
        boolean statusMoving = step(statusFocus, dt);
        boolean heroMoving = heroFocus.step(dt);
        boolean topMoving = step(topFocus, dt) | topReorderFrame, cardsMoving = step(cardFocus, dt) | step(cardOpen, dt) | cardScroll.step(dt);
        if (topMoving && (!continueMode() || topReorderFrame)) status.invalidate();
        if(!continueMode())heroMoving |= topMoving | cardsMoving;
        boolean drawerItemsMoving = step(drawerFocus, dt);
        boolean gridMoving = step(gridFocus, dt) | scroll.step(dt);
        if (sheetOpen && explore != null) gridMoving |= explore.step(dt);
        boolean drawerMoving = drawer.step(dt);
        if(continueMode() && NeoLoad.directTabs(runtime.low(),App.compact,smoothPages,android.animation.ValueAnimator.areAnimatorsEnabled())
                && !sheet.settled()){sheet.snap(sheet.target);motionDirty=true;}
        boolean sheetMoving = sheet.step(dt);
        boolean toastFading = tickToast(up);
        boolean heroFading = tickHeroFade(up);
        boolean bgFading = tickBackgroundFade(up);
        boolean nightMoving = tickNight(up);
        boolean menuMoving = menu.step(dt) | menuPick.step(dt);
        if (menuMoving || nightMoving && menuOpen) menuLayer.invalidate();
        else if (!menuOpen && menuLayer.getVisibility() == VISIBLE) menuLayer.setVisibility(INVISIBLE);
        boolean recentMoving = recents != null && recents.step(dt);
        if (recents != null) {
            if (recents.visible() != (recentLayer.getVisibility() == VISIBLE)) {
                recentLayer.setVisibility(recents.visible() ? VISIBLE : INVISIBLE);
                syncTeras();
            }
            if (recentMoving) recentLayer.invalidate();   // idle, the cards are drawn once
            setUnderRecents(recents.covering());
        }

        if (drawerMoving || sheetMoving || motionDirty) updateMotion();
        // Translate cached layers during drawer motion. Opaque frames are independent of backdrop fades.
        if (tilesMoving || tilesDirty) tiles.invalidate();
        if (statusMoving || statusDirty) status.invalidate();
        if (heroMoving || heroDirty || heroFading) heroLayer.invalidate();
        if (drawerItemsMoving || drawerDirty) drawerLayer.invalidate();
        if (gridMoving || gridDirty || sheetOpen && continueMode() && statusDirty) sheetLayer.invalidate();
        if (drawerMoving || bgFading) sky.invalidate();
        tilesDirty = statusDirty = heroDirty = drawerDirty = gridDirty = motionDirty = false;
        if (updateClock()) {
            // 9:59 to 10:00 (or 12 to 24 hours): the small clock got wider or narrower, and the buttons follow.
            if (smallClockWidth() != smallClockW) layoutLight();
            layoutStatus();
            status.invalidate();
            if (hero != null && hero.clock) {
                refreshHero(false);
                heroLayer.invalidate();
            }
            if (clockMode() || continueMode()) heroLayer.invalidate();
            if (sheetOpen && continueMode()) sheetLayer.invalidate();
        }
        if (!panorama && continueMode() && musicOn() && !playing.paused && !drawerOpen && !menuOpen
                && !sheetOpen && !underHidden && progressSecond != up / 1000
                && pageZone(currentPage())==Z_TOP) {
            progressSecond = up / 1000;
            heroLayer.invalidate();
        }

        // A static grid can sleep. Remote input wakes it before focus starts moving.
        boolean busy = materialMoving || tilesMoving || statusMoving || heroMoving || drawerItemsMoving || gridMoving || drawerMoving
                || menuMoving || sheetMoving || toastFading || heroFading || bgFading || nightMoving
                || recentMoving || (!continueMode() && (drawerOpen || drawer.value > 0.001f))
                || toast != null || !toasts.isEmpty();
        idle = !busy;
        if (busy) Choreographer.getInstance().postFrameCallback(this);
        else {
            boolean progress=musicOn() && !playing.paused && !panorama && !sheetOpen
                    && (!continueMode() || pageZone(currentPage())==Z_TOP);
            Choreographer.getInstance().postFrameCallbackDelayed(this,
                    NeoLoad.homeDelay(idleSaver && continueMode(),progress,System.currentTimeMillis()));
        }
    }

    private final int[] underState = new int[8];
    private boolean underHidden;

    /** Recent Apps covers the screen: the layers below aren't drawn (on slower TVs they cost more than the cards). */
    private void setUnderRecents(boolean covered) {
        if (covered == underHidden) return;
        underHidden = covered;
        View[] under = {sky, heroLayer, status, tiles, drawerLayer, sheetLayer, menuLayer, toastLayer};
        for (int i = 0; i < under.length; i++) {
            if (covered) {
                underState[i] = under[i].getVisibility();
                under[i].setVisibility(INVISIBLE);
            } else {
                under[i].setVisibility(underState[i]);
            }
        }
    }

    private void wake() {
        if (!running || !idle || detailCoversHome()) return;
        idle = false;
        lastNanos = 0;
        Choreographer.getInstance().removeFrameCallback(this);
        Choreographer.getInstance().postFrameCallback(this);
    }

    private static boolean step(Spring[] springs, float dt) {
        boolean moving = false;
        for (Spring s : springs) moving |= s.step(dt);
        return moving;
    }

    /** Drawer and sheet: the layers' positions and opacity (without redrawing their content). */
    private void updateMotion() {
        float d = drawer.value, dc = Ui.clamp(d), s = Ui.clamp(sheet.value);
        float home = 1 - s, top = home * (1 - smoothstep(0, 0.32f, dc));
        // Only the favourites and shortcuts remain when the forecast lives upstairs.
        float shift = (continueMode() ? SHIFT - 134 : SHIFT) * k;
        float lift = -d * shift;
        show(heroLayer, top, lift);
        show(homeArtLayer,top*controls,lift);
        show(status, top*controls, lift);
        show(tiles, home*controls, lift - (continueMode() ? (1 - d) * 50 * k : 0));
        float da = home * smoothstep(0.1f, 0.6f, dc);
        drawerLayer.setTranslationY(SHIFT * k + lift);
        drawerLayer.setAlpha(da);
        drawerLayer.setVisibility(da > 0.002f ? VISIBLE : INVISIBLE);
        sheetLayer.setVisibility(s > 0.001f || sheetOpen ? VISIBLE : INVISIBLE);
        // The modern tabs draw their own opaque background. Skip the wallpaper behind them.
        if(continueMode() && !underHidden)sky.setVisibility(sheetOpen && s>=1f && sheet.settled()?INVISIBLE:VISIBLE);
        sheetLayer.setAlpha(s);
        float scale = smoothPages || runtime.calm()?1:1.04f - 0.04f * s;
        sheetLayer.setScaleX(scale);
        sheetLayer.setScaleY(scale);
    }

    /**
     * While the drawer slides, the focus in the drawer, the hero and the capsule jumps instead of animating: the shelf's
     * focus alone is cheap over the sliding sky (10 ms a frame on a Realtek TCL), but a redraw of the drawer's cards or
     * of the hero on top of it took 35 to 45 ms of GPU there (most frames dropped when a key came during the slide).
     */
    private void settleWhileSliding() {
        if (drawer.settled()) return;
        if (settle(drawerFocus)) drawerDirty = true;
        if (settle(cardFocus) | settle(topFocus)) heroDirty = statusDirty = true;
        if (settle(statusFocus)) statusDirty = true;
        if (!heroFocus.settled()) {
            heroFocus.snap(heroFocus.target);
            heroDirty = true;
        }
    }

    private static boolean settle(Spring[] springs) {
        boolean moved = false;
        for (Spring s : springs) {
            if (s.settled()) continue;
            s.snap(s.target);
            moved = true;
        }
        return moved;
    }

    private static void show(View v, float alpha, float translationY) {
        v.setAlpha(alpha);
        v.setTranslationY(translationY);
        v.setVisibility(alpha > 0.002f ? VISIBLE : INVISIBLE);
    }

    private void updateSleep() {
        boolean here = Prefs.sleepShown() && !android.provider.Settings.canDrawOverlays(getContext());   // else SleepOverlay
        int left = here ? SleepTimer.minutesLeft(getContext()) : 0;
        String text = left == 0 ? "" : Ui.trf("Off in {time}", "time", SleepTimer.duration(left));
        if (text.equals(sleepText)) return;
        sleepText = text;
        statusDirty = true;
    }

    private boolean updateClock() {
        long now = System.currentTimeMillis();
        long minute = now / 60_000;
        if (minute == clockMinute || clockPaint == null) return false;
        clockMinute = minute;
        clockText = Ui.clock(now);
        dateText = Ui.date(now);
        return true;
    }

    // MARK: - Recommendations: hero and background

    private Recs.Pick currentPick() {
        return picks.isEmpty() ? null : picks.get(Math.min(pickIndex, picks.size() - 1));
    }

    /** This hour's picks: the cards and the background image (called when Recs notifies and every 15 s). */
    private void updatePicks() {
        if (labelPaint == null) return;
        updateCards();
    }

    private static boolean samePicks(List<Recs.Pick> a, List<Recs.Pick> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!Recs.key(a.get(i)).equals(Recs.key(b.get(i)))) return false;
        return true;
    }

    /**
     * Rebuilds the hero. With `animate`, a different title slides in while the previous one slides out; details that
     * arrive later (genre, runtime) just appear.
     */
    private void refreshHero(boolean animate) {
        Hero next = makeHero();
        if (next.sameText(hero) && hero.dots == next.dots && hero.dot == next.dot && hero.button == next.button) return;
        boolean other = hero != null && (hero.clock != next.clock || !hero.title.equals(next.title));
        if (animate && other) {
            heroFrom = hero;
            heroFadeAt = SystemClock.uptimeMillis();
        }
        boolean layoutChanged = hero == null || hero.clock != next.clock;
        hero = next;
        heroDirty = true;
        if (layoutChanged) layoutStatus();
    }

    private Hero makeHero() {
        Hero h = new Hero();
        Recs.Pick p = currentPick();
        if (p == null) {
            h.clock = true;
            h.label = Ui.date(System.currentTimeMillis()).toUpperCase(Ui.locale());
            return h;
        }
        h.label = Recs.periodLabel();
        h.title = p.title == null ? "" : p.title;
        h.meta = p.meta == null ? "" : p.meta;
        h.button = p.pkg != null;
        h.dots = picks.size();
        h.dot = pickIndex;
        h.titleLayout = StaticLayout.Builder.obtain(h.title, 0, h.title.length(), titlePaint, Math.max(1, Math.round(HERO_TITLE_W * k)))
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setLineSpacing(0, 0.94f)
                .setIncludePad(false)
                .build();
        return h;
    }

    /** ←/→ on the hero: the next (or previous) of this hour's picks. */
    private boolean browse(int dir) {
        if (picks.size() < 2) return false;
        int next = pickIndex;
        for (int i = 0; i < picks.size(); i++) {
            next = (next + dir + picks.size()) % picks.size();
            if (zone != Z_HERO || picks.get(next).pkg != null) break;
        }
        if (next == pickIndex) return false;
        pickIndex = next;
        heroSlide = dir;
        refreshHero(true);
        Backdrop b = pickBackdrop(currentPick());
        if (b != null) showBackdrop(b);
        spoken.focusMoved();
        return true;
    }

    /** The pick's backdrop, ready to go behind the screen; null while it's being made (onRecs comes back then). */
    private Backdrop pickBackdrop(Recs.Pick p) {
        Backdrop b = recs.backdrop(p);
        return b == null || !recs.sharpReady(p, b) ? null : b;
    }

    /** Swaps the background with a cross-fade (from one image to another, from a solid colour to an image, or back). */
    private void showBackdrop(Backdrop b) {
        if (b == bgTo) return;
        long up = SystemClock.uptimeMillis();
        // In the middle of another swap, start from whichever is more visible.
        if (bgFadeAt == 0 || fadeEase(bgFadeAt, up) >= 0.5f) bgFrom = bgTo;
        bgTo = b;
        bgFadeAt = up;
    }

    // MARK: - Night look

    /** Day or night right now (from the sun at your location); `animate`: with the transition. */
    private void checkNight(boolean animate) {
        boolean want = data.isNight(System.currentTimeMillis());
        if(continueMode() && !MaterialStyle.enabled())neo.dark=want;
        if (want == nightTarget) return;
        nightTarget = want;
        if (animate && running) {
            nightFrom = night;
            nightAt = SystemClock.uptimeMillis();
        } else {
            night = want ? 1 : 0;
            nightAt = 0;
            nightChanged();
        }
    }

    /** Advances the day ⇄ night transition; true while it runs. */
    private boolean tickNight(long up) {
        if (nightAt == 0) return false;
        float t = Ui.clamp((up - nightAt) / NIGHT_MS), to = nightTarget ? 1 : 0;
        night = nightFrom + (to - nightFrom) * t * t * (3 - 2 * t);
        if (t >= 1) {
            night = to;
            nightAt = 0;
        }
        nightChanged();
        return true;
    }

    private void nightChanged() {
        heroDirty = statusDirty = tilesDirty = drawerDirty = true;
        sky.invalidate();
    }

    /** How dark it is: 0 = day, 1 = night (in between during the transition). */
    private float dark() {
        return night;
    }

    /** The day color or the night color, depending on the night value (blended during the transition). */
    private int tone(int onLight, int onDark) {
        return blend(onLight, onDark, dark());
    }

    private float tone(float onLight, float onDark) {
        return onLight + (onDark - onLight) * dark();
    }

    /** Text colors for the current night value (dark by day, white at night). */
    private void applyTone() {
        lTitle.setColor(tone(L_INK, WHITE));
        lTab.setColor(tone(L_DIM, Frames.MUTED));
        lTabOn.setColor(tone(L_INK, WHITE));
        lCardTitle.setColor(tone(L_INK, WHITE));
        lCardMeta.setColor(tone(L_DIM, Frames.MUTED));
        lQuote.setColor(tone(L_FAINT, Frames.MUTED));
        lTip.setColor(tone(L_INK, WHITE));
        lDate.setColor(tone(L_DIM, Frames.MUTED));
        lClock.setColor(tone(L_INK, WHITE));
        lWeather.setColor(tone(L_DIM, Frames.MUTED));
        lClockQuote.setColor(tone(L_DIM, Frames.MUTED));
        lSmallClock.setColor(Ui.alpha(tone(L_INK, 0xEBFFFFFF), 0.85f));   // as the status icons on the same line
        staleQuote.setColor(tone(L_FAINT, 0x99FFFFFF));
    }

    private boolean tickBackgroundFade(long up) {
        if (bgFadeAt == 0) return false;
        float e = fadeEase(bgFadeAt, up);
        if (e >= 1) {
            bgFadeAt = 0;
            bgFrom = null;
            if (bgTo == null && clockMode()) heroDirty = true;   // restore the test card after the last photo
        }
        return true;
    }

    private boolean tickHeroFade(long up) {
        if (heroFadeAt == 0) return false;
        if (fadeEase(heroFadeAt, up) >= 1) {
            heroFadeAt = 0;
            heroFrom = null;
        }
        return true;
    }

    private float fadeEase(long start, long up) {
        return fadeEase(start, up, FADE_MS);
    }

    private static float fadeEase(long start, long up, float duration) {
        float t = Ui.clamp((up - start) / duration);
        return t * t * (3 - 2 * t);
    }

    // MARK: - Background

    private void drawSky(Canvas c) {
        if(gallery!=null){
            gallery.draw(c,k,false);
            if(gallery.petals(c,k,running && hasWindowFocus() && !sheetOpen && !runtime.calm() && !panorama))
                sky.postInvalidateDelayed(NeoPrefs.performance()==NeoPerformance.MAX?50:100);
            return;
        }
        if (continueMode()) neo.background(c, k, Ui.clamp(drawer.value), tone(NeoPalette.LIGHT.background, 0xFF1A191E));
        else drawLightSky(c);
    }

    /** Blends a color on top (the drawer's veil) as part of drawing the image, without another layer. */
    private android.graphics.ColorFilter veil(float amount, int color) {
        if (amount <= 0.002f) return null;
        amount = Math.round(amount * 255) / 255f;
        if (amount == veilAmount && color == veilColor) return veilFilter;
        veilAmount = amount;
        veilColor = color;
        float keep = 1 - amount;
        return veilFilter = new android.graphics.ColorMatrixColorFilter(new float[] {
            keep, 0, 0, 0, ((color >> 16) & 255) * amount,
            0, keep, 0, 0, ((color >> 8) & 255) * amount,
            0, 0, keep, 0, (color & 255) * amount,
            0, 0, 0, 1, 0});
    }

    private void drawImage(Canvas c, Bitmap image, float alpha) {
        if (image == null || alpha <= 0.004f) return;
        imagePaint.setAlpha(Math.round(255 * Math.min(1, alpha)));
        c.drawBitmap(image, null, screen, imagePaint);
    }

    // MARK: - Hero

    private static void text(Canvas c, String s, float x, float y, Paint p, int color, float alpha) {
        if (s == null || s.isEmpty()) return;
        p.setColor(Ui.alpha(color, alpha));
        c.drawText(s, x, y, p);
    }

    // MARK: - Corner capsule: time and weather (when the hero shows a recommendation) and icon-only buttons

    /** Live TV, the inputs with a device on, All Apps and Settings. */
    private static List<HomeApps.Item> statusList(Context c) {
        List<HomeApps.Item> list = new ArrayList<>();
        list.addAll(HomeApps.shortcuts(c));
        list.add(HomeApps.settings());
        return list;
    }

    private void setStatusItems(List<HomeApps.Item> list) {
        boolean same = list.size() == statusItems.size();
        for (int i = 0; same && i < list.size(); i++) same = list.get(i).key.equals(statusItems.get(i).key);
        String focusedKey = statusIndex < statusItems.size() ? statusItems.get(statusIndex).key : null;
        statusItems = list;
        if (!same || statusFocus.length != list.size()) {
            statusFocus = new Spring[list.size()];
            statusRects = new RectF[list.size()];
            int index = Math.min(statusIndex, Math.max(0, list.size() - 1));
            for (int i = 0; i < statusFocus.length; i++) {
                statusFocus[i] = MaterialStyle.focusSpring(0);
                statusRects[i] = new RectF();
                if (list.get(i).key.equals(focusedKey)) index = i;   // a device came on: keep focus on the same button
            }
            statusIndex = index;
            if (zone == Z_STATUS && list.isEmpty()) zone = Z_SHELF;
            aim(statusFocus, zone == Z_STATUS ? statusIndex : -1, true);   // only the capsule's springs
            statusDirty = true;
        }
        layoutStatus();
    }

    private boolean showInfo() {
        return hero != null && !hero.clock;
    }

    private void layoutStatus() {
        if (capsuleText == null) return;
        int n = statusItems.size();
        float b = BUTTON * k, gap = 4 * k, pad = 6 * k;
        float info = 0;
        if (showInfo()) {
            info = 26 * k + capsuleText.measureText(clockText);
            HomeData.Weather wx = data.weather;
            if (!Double.isNaN(wx.temp) && Prefs.weather()) {
                info += 22 * k + Symbols.width(getContext(), Symbols.weather(wx.code, wx.isDay), 24 * k) + 8 * k
                        + capsuleText.measureText(HomeData.degrees(wx.temp));
            }
            info += 22 * k;
        }
        capsuleInfoW = info;
        float buttons = n * b + Math.max(0, n - 1) * gap;
        float right = CONTENT_R * k, top = CAPSULE_TOP * k;
        float left = right - pad - buttons - (info > 0 ? info + 12 * k : pad);
        capsuleRect.set(left, top, right, top + CAPSULE_H * k);
        float x = right - pad - buttons, cy = capsuleRect.centerY();
        for (int i = 0; i < n; i++) {
            statusRects[i].set(x, cy - b / 2, x + b, cy + b / 2);
            x += b + gap;
        }
        statusDirty = true;
    }

    // MARK: - Quotes and shelf

    /** "Last opened first": the app just left comes first, focused, before the screen shows (no file or package reads). */
    private void reorderRecent() {
        int v = Recent.version;
        if (v == recentVersion || reordering || pendingOrderSaves > 0) return;   // a move being saved goes first
        recentVersion = v;
        showRecent(Recent.orderKnown(shelf));
    }

    /** The shelf in this order, focused on its first app (nothing changes when it's already so). */
    private void showRecent(List<HomeApps.Item> ordered) {
        boolean same = true;
        for (int i = 0; same && i < ordered.size(); i++) same = ordered.get(i) == shelf.get(i);
        if (same) return;
        shelfIndex = 0;
        shelfFirst = 0;
        setShelf(ordered);
    }

    private void setShelf(List<HomeApps.Item> list) {
        wake();
        cancelReorder(true);    // the list changed under the move (an app installed or removed)
        boolean same = list.size() == shelf.size();
        for (int i = 0; same && i < list.size(); i++) same = list.get(i).key.equals(shelf.get(i).key);
        shelf = list;
        if (!same || tileFocus.length != list.size()) {
            tileFocus = new Spring[list.size()];
            tileSlide = new Spring[list.size()];
            tileRects = new RectF[list.size()];
            for (int i = 0; i < tileFocus.length; i++) {
                tileFocus[i] = MaterialStyle.focusSpring(0);
                tileSlide[i] = new Spring(0.32f, 0.86f, 0);
                tileRects[i] = new RectF();
            }
            shelfIndex = Math.min(shelfIndex, Math.max(0, list.size() - 1));
            retarget(true);
            layoutShelf();
        }
        tilesDirty = true;
    }

    private void layoutShelf() {
        int n = Math.min(shelf.size(), shelfVisible);
        float pad = SHELF_PAD * k, gap = TILE_GAP * k;
        float full = (CONTENT_R - MARGIN) * k;
        // Tiles in the TV banners' own 16:9, so an app's art is never stretched; never taller than L_TILE_H. The shelf
        // keeps its bottom edge, so with more apps it only gets lower.
        float tw = Math.min((gallery==null?L_TILE_H:109) * 16f / 9 * k, (full - Math.max(0, n - 1) * gap) / Math.max(1, n));
        float th = tw * 9f / 16;
        float width = n * tw + Math.max(0, n - 1) * gap, left = (w - width) / 2f;
        float top = TILE_BOTTOM * k - th - pad;
        platterRect.set(left - pad, top, left + width + pad, top + th + 2 * pad);
        snap(platterRect);
        shelfFirst = Math.max(0, Math.min(shelfFirst, shelf.size() - n));
        float x = left - shelfFirst * (tw + gap), y = top + pad;
        for (int i = 0; i < shelf.size(); i++) {
            tileRects[i].set(x, y, x + tw, y + th);
            snap(tileRects[i]);
            x += tw + gap;
        }
        crispLogos.clear();
    }

    /** Scrolls the shelf, one app at a time, so the focused app is shown: the tiles slide there (unless `snap`). */
    private void revealShelf(boolean snap) {
        int n = Math.min(shelf.size(), shelfVisible);
        int first = Math.max(0, Math.min(Math.max(shelfFirst, shelfIndex - n + 1), Math.min(shelfIndex, shelf.size() - n)));
        if (first == shelfFirst || tileRects.length == 0) return;
        float dx = (shelfFirst - first) * (tileRects[0].width() + TILE_GAP * k);
        for (int i = 0; i < tileRects.length; i++) {
            tileRects[i].offset(dx, 0);
            if (!snap && i < tileSlide.length) tileSlide[i].value -= dx;
        }
        shelfFirst = first;
        tilesDirty = true;
        if (snap) return;
        reorderAnim = true;   // the same slides as moving an app
        wake();
    }

    private int edge() {
        return tone(INK, Frames.EDGE);
    }

    private int surface() {
        return tone(Frames.WHITE, Frames.SURFACE);
    }

    private void control(Canvas c, RectF bounds, float focus) {
        boolean active = focus > 0.4f;
        frames.panel(c, bounds, k, active ? Frames.YELLOW : surface(),
                active ? INK : edge(), active ? Frames.BLUE : 0xFF000000);
    }

    /** The quotes row's text and sizes, for one set of coins, prices and text size. */
    private final class Quotes {
        final int[] coins;
        final double[] prices;
        final float size, cap, halfCap;
        final String[] values;
        final float[] glyphs, widths;

        Quotes(int[] coins, double[] all, Paint text) {
            this.coins = coins;
            size = text.getTextSize();
            cap = Ui.cap(text);
            halfCap = Ui.halfCap(text);
            int n = coins.length;
            prices = new double[n];
            values = new String[n];
            glyphs = new float[n];
            widths = new float[n];
            for (int i = 0; i < n; i++) {
                prices[i] = all[coins[i]];
                values[i] = HomeData.compact(prices[i]);
                glyphs[i] = Glyphs.width(getContext(), HomeData.COINS[coins[i]], cap);
                widths[i] = text.measureText(values[i]);
            }
        }

        boolean matches(int[] now, double[] all, float textSize) {
            if (now != coins || textSize != size) return false;
            for (int i = 0; i < coins.length; i++) if (Double.compare(all[coins[i]], prices[i]) != 0) return false;
            return true;
        }
    }

    private Quotes quotes;
    // What's playing, cut to fit the tab row and the clock's row: once per title, never while drawing.
    private String playingTab, playingClock;
    private float playingTabWidth, playingTabCap, playingClockCap;
    private final RectF barRect = new RectF();
    // The bars bounce for a few seconds when the title changes, then stand still: bouncing all along redrew the top
    // layer 10 times a second (~8% of a core on a Skyworth's Cortex-A55), the still screen nothing.
    private static final long BAR_FRAME_MS = 100, BARS_BOUNCE_MS = 3000;
    private long barsUntil;
    private String shownTitle;   // kept while the screen is hidden: showing it again with the same title is no change
    private final Runnable bars = new Runnable() {
        @Override public void run() {
            if (!running || playingTab == null) return;
            heroDirty = true;
            wake();
            if (SystemClock.uptimeMillis() < barsUntil) handler.postDelayed(this, BAR_FRAME_MS);
        }
    };

    private void bounceBars() {
        handler.removeCallbacks(bars);
        if (continueMode() || playingTab == null || runtime.calm()) return;
        barsUntil = SystemClock.uptimeMillis() + BARS_BOUNCE_MS;
        handler.post(bars);
    }

    /** What's playing changed (or stopped). */
    private void onPlaying() {
        if(running && gallery!=null)gallery.music(playing);
        if(running)extras.mediaChanged();
        fitPlaying();
        tilesDirty = true;
        if (musicFocused() && !musicOn()) {
            // If the track stops during the press, don't send its release to a shelf app.
            okDown = holdArmed = false;
            handler.removeCallbacks(holdStart);
            zone = Z_SHELF;
            retarget(false);
        }
        syncTeras();
        heroDirty = true;
        wake();
        // Only a new title bounces the bars and is said to TalkBack: not a subtitle some players rewrite every second (the
        // time), and not the same title again when the screen shows.
        String title = playing.title, now = playing.text;
        if (title != null && now != null && running && playingTab != null && !title.equals(shownTitle)) {
            shownTitle = title;
            bounceBars();
            if (readerOn()) announceForAccessibility(Ui.trf("Now playing: {what}", "what", now.replace(" · ", ", ")));
        }
    }

    /**
     * A screen reader is on (TalkBack, or another service that speaks): only then is a new title announced. Other
     * accessibility services (a button mapper, a sleep timer) would get the announcement too, for nothing.
     */
    private boolean readerOn() {
        AccessibilityManager am = getContext().getSystemService(AccessibilityManager.class);
        return am != null && am.isEnabled()
                && !am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN).isEmpty();
    }

    private void fitPlaying() {
        String now = playing.text;
        if (now == null || lQuote == null) {
            playingTab = playingClock = null;
            return;
        }
        fitPaint.set(lQuote);
        playingTab = TextUtils.ellipsize(now, fitPaint, 640 * k, TextUtils.TruncateAt.END).toString();
        playingTabWidth = lQuote.measureText(playingTab);
        playingTabCap = Ui.cap(lQuote);
        playingClockCap = Ui.cap(lClockQuote);
        fitPaint.set(lClockQuote);
        playingClock = TextUtils.ellipsize(now, fitPaint, (CONTENT_R - MARGIN - 60) * k, TextUtils.TruncateAt.END).toString();
    }

    /** Coin logo + price in the configured currency, in a row at the right end of the tab bar. */
    private void drawQuotes(Canvas c) {
        boolean clock = clockMode();
        // At the right margin, under the shortcuts: the shelf is narrower and centred with few apps.
        float right = CONTENT_R * k;
        applyTone();
        Paint text = clock ? lClockQuote : lQuote;
        // The corner buttons' names appear in this row: the quotes fade out while one of them has focus.
        float fade = 1;
        for (int i = 3; i < 3 + lightButtons.size() && !clock; i++) fade = Math.min(fade, 1 - Ui.clamp(topFocus[i].value));
        if (fade <= 0.01f) return;
        int textColor = text.getColor();
        text.setColor(Ui.alpha(textColor, fade));
        // What an app is playing takes the quotes' place while it plays.
        String line = clock ? playingClock : playingTab;
        if (line != null) {
            float cap = clock ? playingClockCap : playingTabCap, gap = cap * 0.6f;
            float base = clock ? L_QUOTES_BASE * k : (L_TABBAR_TOP + L_TABBAR_H / 2) * k + cap / 2;
            float x = clock ? MARGIN * k : right - playingTabWidth - gap - NowPlaying.barsWidth(cap);
            NowPlaying.drawBars(c, x, base, cap, text, SystemClock.uptimeMillis() < barsUntil, barRect);
            c.drawText(line, x + NowPlaying.barsWidth(cap) + gap, base, text);
            text.setColor(textColor);
            return;
        }
        // One read of the list, so n always matches the coins drawn below.
        int[] coins = HomeData.active();
        int n = coins.length;
        if (n == 0) { text.setColor(textColor); return; }
        // Measured once per set of prices: this row is redrawn on every frame of the cards' focus animation, and
        // measuring text there cost ~3 ms a frame on a Mi Box 3.
        Quotes q = quotes;
        if (q == null || !q.matches(coins, data.prices, text.getTextSize())) {
            q = quotes = new Quotes(coins, data.prices, text);
        }
        // On the tab row, at the right.
        float base = clock ? L_QUOTES_BASE * k : (L_TABBAR_TOP + L_TABBAR_H / 2) * k + q.halfCap;
        float cap = q.cap, gap = (clock ? 8 : 6) * k, spacing = (clock ? 32 : 24) * k;
        float total = spacing * (n - 1);
        for (int i = 0; i < n; i++) total += q.glyphs[i] + gap + q.widths[i];
        float x = clock ? MARGIN * k : right - total;
        int coinColor = clock ? text.getColor() : Ui.alpha(tone(0xB38E8E93, 0x8CFFFFFF), fade);
        for (int i = 0; i < n; i++) {
            Glyphs.coin(getContext(), c, HomeData.COINS[coins[i]], x + q.glyphs[i] / 2, base - cap / 2, cap, coinColor);
            x += q.glyphs[i] + gap;
            c.drawText(q.values[i], x, base, text);
            x += q.widths[i] + spacing;
        }
        text.setColor(textColor);
        String stale = HomeData.staleness(data.pricesAt, 5 * 60_000L);
        if (stale.isEmpty()) return;
        if (clock) c.drawText(stale, x - spacing + 24 * k + staleQuote.measureText(stale), base, staleQuote);
        else c.drawText(stale, right - total - 24 * k, base, staleQuote);
    }

    private void drawTiles(Canvas c) {
        // The focused one last: it grows over its neighbors without being covered by them.
        int top = -1;
        float most = 0.02f;
        for (int i = 0; i < shelf.size(); i++) {
            if (tileFocus[i].value > most) {
                most = tileFocus[i].value;
                top = i;
            }
        }
        if (!reorderTop && liftIndex >= 0 && liftIndex < shelf.size() && moveLift.value > 0.02f) top = liftIndex;
        int last = Math.min(shelf.size(), shelfFirst + shelfVisible);
        // Scrolling, tiles slide in and out through the shelf's sides (only those that show any part are drawn). Only
        // then: on a shelf that fits, the clip would cut the end tiles' shadows in a straight line.
        boolean scrolls = shelf.size() > shelfVisible;
        if (scrolls) {
            c.save();
            c.clipRect(platterRect.left, 0, platterRect.right, h);
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < shelf.size(); i++) {
                if ((pass == 0) == (i == top)) continue;
                float slid = i < tileSlide.length ? tileSlide[i].value : 0;
                if (tileRects[i].right + slid <= platterRect.left || tileRects[i].left + slid >= platterRect.right) continue;
                // Moving apps: the tile slides from where it was and the lifted one wiggles (only then: no extra work
                // otherwise).
                float dx = i < tileSlide.length ? tileSlide[i].value : 0;
                float angle = !reorderTop && i == liftIndex ? wiggle * moveLift.value : 0;
                if (dx == 0 && angle == 0) {
                    drawShelfTile(c, i);
                    continue;
                }
                c.save();
                c.translate(dx, 0);
                c.rotate(angle, tileRects[i].centerX(), tileRects[i].centerY());
                drawShelfTile(c, i);
                c.restore();
            }
        }
        if (scrolls) c.restore();
        if(gallery!=null && !drawerOpen && !reordering){
            if(shelfIndex>=shelfFirst && shelfIndex<last)
                neo.gallery.caption(c,k,tileRects[shelfIndex],shelf.get(shelfIndex).label);
        }else if (continueMode() && !drawerOpen && !reordering) {
            for (int i = shelfFirst; i < last; i++) {
                HomeApps.Item it = shelf.get(i);
                if (playing.playingIn(it.pkg)) neo.playerLabel(c, k, tileRects[i], it.label);
            }
        }
        // More apps than fit: a small arrow inside the shelf's edge on each side that has more, where no tile reaches
        // even focused (inside the screen's safe area).
        float cy = platterRect.centerY(), size = 28 * k, inset = 14 * k;
        int ink = tone(0x99000000, 0xCCFFFFFF);
        if (last < shelf.size()) ArrowIcons.draw(c,Direction.RIGHT,platterRect.right-inset,cy,size,ink);
        if (shelfFirst > 0) ArrowIcons.draw(c,Direction.LEFT,platterRect.left+inset,cy,size,ink);
    }

    /** Keep the logo and banner at their native aspect ratio, even during reorder. */
    private void drawShelfTile(Canvas c, int i) {
        HomeApps.Item it = shelf.get(i);
        // Lifted to be moved: a little bigger than focused, with a small rotation.
        float l = !reorderTop && i == liftIndex ? Math.max(0, moveLift.value) : 0;
        float f = tileFocus[i].value, fc = Ui.clamp(f), s = 1 + FOCUS_GROW * f + LIFT_GROW * l;
        RectF base = tileRects[i];
        float bw = base.width(), bh = base.height(), r0 = TILE_RADIUS * k;
        float cx = base.centerX(), cy = base.centerY();
        cell.set(cx - bw * s / 2, cy - bh * s / 2, cx + bw * s / 2, cy + bh * s / 2);
        boolean mat = continueMode() && MaterialStyle.enabled();
        float r = mat ? MaterialStyle.radius()*k*s : r0 * s;
        if (mat) MaterialStyle.focus(c,fill,cell,r,k,fc,neo.primary(),thickFocus);
        else frames.media(c, cell, k, fc, thickFocus, edge(), 1);
        if (it.logo != null) {
            int[] style = TILE_STYLE.get(it.key);
            frames.solid(c, cell, r, style == null ? Frames.BLACK : style[0]);
            drawLogo(c, it, cell, s, style == null ? 0 : style[1]);
        } else if (it.tile != null) {
            roundImage(c, it.tile, it.tileShader, cell, r);
        }
        if (!mat) frames.outline(c, cell, k, fc > 0.08f ? INK : edge());
    }

    /**
     * `image` stretched over `cell`, with corners of radius `r`: the shader of an anti-aliased rounded rectangle. A
     * clipPath there isn't anti-aliased on some GPUs (stair-stepped corners on a MediaTek TV), and on Android 8 to 11 it
     * cost a mask on every frame of a focus animation (measured on a Mi Box 3: most of a 49 ms frame). `shader` is the
     * image's own, made with it (HomeApps.Item, Backdrop) and dropped with it; the canvas does the scaling, so drawing
     * changes nothing in it and allocates nothing.
     */
    private void roundImage(Canvas c, Bitmap image, BitmapShader shader, RectF cell, float r) {
        float sx = cell.width() / image.getWidth(), sy = cell.height() / image.getHeight();
        c.save();
        c.translate(cell.left, cell.top);
        c.scale(sx, sy);
        imageFill.setShader(shader);
        c.drawRoundRect(0, 0, image.getWidth(), image.getHeight(), r / sx, r / sy, imageFill);
        imageFill.setShader(null);
        c.restore();
    }

    /** The image cropped at the center to the cell's shape (not stretched), at `alpha`. */
    private void coverImage(Canvas c, Bitmap image, BitmapShader shader, RectF cell, float r, float alpha) {
        float iw = image.getWidth(), ih = image.getHeight();
        float sw = Math.min(iw, cell.width() / cell.height() * ih), sl = (iw - sw) / 2;
        float sx = cell.width() / sw, sy = cell.height() / ih;
        c.save();
        c.translate(cell.left, cell.top);
        c.scale(sx, sy);
        c.translate(-sl, 0);
        imageFill.setShader(shader);
        imageFill.setAlpha(Math.round(255 * alpha));
        c.drawRoundRect(sl, 0, sl + sw, ih, r / sx, r / sy, imageFill);
        imageFill.setAlpha(255);
        imageFill.setShader(null);
        c.restore();
    }

    /**
     * Logo at its "optical" size (all with the same amount of ink, plus each one's own adjustment, never past 80% × 62%
     * of the tile), centered and already filtered down to the focused tile size and to the resting one: focused or at
     * rest it is drawn pixel for pixel, without resampling (on a 720p UI, shrinking at draw time made it look jagged).
     */
    private void drawLogo(Canvas c, HomeApps.Item it, RectF box, float s, int mode) {
        boolean rest = s < 1 + FOCUS_GROW / 2;
        Bitmap logo = crispLogo(it, mode == 2 && it.logoDark != null, rest);
        if (logo == null) return;
        float scale = rest ? s : s / (1 + FOCUS_GROW);
        float dw = logo.getWidth() * scale, dh = logo.getHeight() * scale;
        float left = box.centerX() - dw / 2, top = box.centerY() - dh / 2;
        if (rest ? Math.abs(scale - 1) < 0.002f : scale > 0.998f) {
            left = Math.round(left);
            top = Math.round(top);
        }
        tmp.set(left, top, left + dw, top + dh);
        bitmapPaint.setColorFilter(mode == 1 ? whiteLogo : null);
        c.drawBitmap(logo, null, tmp, bitmapPaint);
        bitmapPaint.setColorFilter(null);
    }

    private Bitmap crispLogo(HomeApps.Item it, boolean dark, boolean rest) {
        Bitmap src = dark ? it.logoDark : it.logo;
        if (tileRects.length == 0) return src;
        String key = it.key + "@" + System.identityHashCode(src) + "@" + Math.round(tileRects[0].width()) + (rest ? "@rest" : "");
        Bitmap cached = crispLogos.get(key);
        if (cached != null) return cached;
        float bw = tileRects[0].width() * (1 + FOCUS_GROW), bh = tileRects[0].height() * (1 + FOCUS_GROW);
        float lw = src.getWidth(), lh = src.getHeight();
        float scale = (float) Math.sqrt(bw * bh * 0.085f / (lw * lh * Math.max(0.08f, it.logoInk))) * it.logoScale;
        scale = Math.min(scale, Math.min(bw * 0.76f / lw, bh * 0.58f / lh));
        if (rest) scale /= 1 + FOCUS_GROW;
        Bitmap out = Ui.downscale(src, Math.round(lw * scale), Math.round(lh * scale));
        crispLogos.put(key, out);
        return out;
    }

    // MARK: - Bottom drawer

    private static List<HomeApps.Item> drawerList(Context c) {
        if (Prefs.TOP_CONTINUE.equals(Prefs.topContent())) return HomeApps.drawerShortcuts(c);
        List<HomeApps.Item> list = HomeApps.orderedInputs(c);
        list.addAll(HomeApps.drawerShortcuts(c));
        list.addAll(BluetoothAudio.items(c));   // empty unless on in Home Settings, and until the drawer has read the speakers
        list.addAll(HomeAssistant.items(c));   // empty unless configured and on in Home Settings
        return list;
    }

    private void setDrawerItems(List<HomeApps.Item> list) {
        String focusKey = drawerIndex >= 0 && drawerIndex < drawerItems.size() ? drawerItems.get(drawerIndex).key : null;
        int inputs = 0;
        while (inputs < list.size() && (list.get(inputs).kind == HomeApps.INPUT || list.get(inputs).kind == HomeApps.LIVE_TV)) inputs++;
        boolean same = list.size() == drawerItems.size();
        for (int i = 0; same && i < list.size(); i++) {
            same = list.get(i).key.equals(drawerItems.get(i).key) && list.get(i).connected == drawerItems.get(i).connected;
        }
        int home = inputs;
        while (home < list.size() && list.get(home).kind != HomeApps.HOME_ASSISTANT) home++;
        int bt = inputs;
        while (bt < home && list.get(bt).kind != HomeApps.BLUETOOTH) bt++;
        drawerItems = list;
        drawerInputs = inputs;
        drawerBt = bt;
        drawerHome = home;
        int was = drawerIndex;
        if (focusKey != null) {   // a group that comes or goes before the focused tile must not move the focus to another one
            for (int i = 0; i < list.size(); i++) if (list.get(i).key.equals(focusKey)) { drawerIndex = i; break; }
        }
        if (drawerFocus.length != list.size()) {
            drawerFocus = new Spring[list.size()];
            drawerRects = new RectF[list.size()];
            for (int i = 0; i < drawerFocus.length; i++) {
                drawerFocus[i] = MaterialStyle.focusSpring(0);
                drawerRects[i] = new RectF();
            }
            drawerIndex = Math.min(drawerIndex, Math.max(0, list.size() - 1));
            retarget(true);
        } else if (drawerIndex != was) {
            retarget(false);   // same size, the focused tile moved (two speakers swapped): the highlight follows what OK acts on
        }
        layoutDrawer();
        if (!same) drawerDirty = true;
    }

    private void layoutDrawer() {
        int n = drawerItems.size();
        float left = MARGIN * k, right = CONTENT_R * k;
        float gap = (n <= 5 ? TILE_GAP : 18) * k, groupGap = 56 * k;
        int groups = Math.max(1, (drawerInputs > 0 ? 1 : 0) + (drawerBt > drawerInputs ? 1 : 0) + (drawerHome > drawerBt ? 1 : 0)
                + (n > drawerHome ? 1 : 0));
        float gaps = Math.max(0, n - groups) * gap + (groups - 1) * groupGap;
        float tw = Math.min(258 * k, (right - left - gaps) / Math.max(1, n));
        float x = (left + right - n * tw - gaps) / 2, top = ROW_TOP * k;
        for (int i = 0; i < n; i++) {
            if ((i == drawerInputs || i == drawerBt || i == drawerHome) && i > 0) x += groupGap - gap;
            drawerRects[i].set(x, top, x + tw, top + ROW_H * k);
            snap(drawerRects[i]);
            x += tw + gap;
        }
        float cardsTop = CARDS_TOP * k, split = left + (right - left) * 0.585f;
        boolean wx = Prefs.weather(), qt = Prefs.quotes() && HomeData.active().length > 0;
        // A card that is off gives its room to the other one.
        weatherCard.set(left, cardsTop, qt ? split - 16 * k : right, cardsTop + CARDS_H * k);
        quotesCard.set(wx ? split + 16 * k : left, cardsTop, right, cardsTop + CARDS_H * k);
        snap(weatherCard);
        snap(quotesCard);
        // The symbols at their sizes at rest and focused: drawing them never scales one.
        for (HomeApps.Item it : drawerItems) {
            Symbols.warm(getContext(), it.symbol, 34 * k);
            Symbols.warm(getContext(), it.symbol, 34 * k * 1.07f);
        }
        Symbols.warmWeather(getContext(), 52 * k);
        Symbols.warmWeather(getContext(), 30 * k);
        Symbols.warm(getContext(), "sunrise", 22 * k);
        Symbols.warm(getContext(), "sunset", 22 * k);
        drawerDirty = true;
    }

    private void openDrawer() {
        if(gallery!=null)resetPanorama();
        if (drawerItems.isEmpty()) return;
        drawerOpen = true;
        tilesDirty = true;
        drawer.target = 1;
        zone = Z_DRAWER;
        drawerIndex = shelf.isEmpty() ? 0 : nearest(drawerRects, tileRects[shelfIndex].centerX());
        for (int i = 0; i < drawerFocus.length; i++) drawerFocus[i].snap(i == drawerIndex ? 1 : 0);
        drawerDirty = true;
        readHome();
        readBluetooth(false);
    }

    private void closeDrawer() {
        drawerOpen = false;
        tilesDirty = true;
        drawer.target = 0;
        zone = Z_SHELF;
        for (Spring f : drawerFocus) f.snap(0);   // the drawer goes away: its focus doesn't need to animate
        handler.removeCallbacks(homeTick);
        handler.removeCallbacks(bluetoothTick);
        if (!shelf.isEmpty() && drawerIndex < drawerRects.length)
            shelfIndex = nearest(tileRects, drawerRects[drawerIndex].centerX());
    }

    // MARK: - Bluetooth audio tiles

    /** Reads the paired speakers now and every BluetoothAudio.REFRESH_MS while the drawer is open (and the row is on). */
    private final Runnable bluetoothTick = () -> readBluetooth(true);

    private void readBluetooth(boolean tick) {
        handler.removeCallbacks(bluetoothTick);
        if (!running || !drawerOpen || continueMode() || !BluetoothAudio.available(getContext())) return;
        BluetoothAudio.refresh(getContext(), tick, this::bluetoothChanged);
        handler.postDelayed(bluetoothTick, BluetoothAudio.REFRESH_MS);
    }

    /** The list or a state changed: the group is rebuilt in place (it sits before the Home Assistant tiles). */
    private void bluetoothChanged() {
        if (continueMode()) return;
        int ha = drawerItems.size();
        for (int i = 0; i < drawerItems.size(); i++) if (drawerItems.get(i).kind == HomeApps.HOME_ASSISTANT) { ha = i; break; }
        List<HomeApps.Item> list = new ArrayList<>();
        for (int i = 0; i < ha; i++) if (drawerItems.get(i).kind != HomeApps.BLUETOOTH) list.add(drawerItems.get(i));
        list.addAll(BluetoothAudio.items(getContext()));
        list.addAll(drawerItems.subList(ha, drawerItems.size()));
        setDrawerItems(list);
        drawerDirty = true;
        wake();
    }

    private void pressBluetooth(HomeApps.Item it) {
        boolean connect = !it.connected;
        BluetoothAudio.toggle(getContext(), it.address, ok -> {
            if (!ok) {
                showToast(connect ? Ui.trf("Couldn't connect {device}.", "device", it.label)
                        : Ui.trf("Couldn't disconnect {device}.", "device", it.label));
            }
            bluetoothChanged();
            readBluetooth(false);
        });
        bluetoothChanged();   // the tile shows its new state at once
    }

    // MARK: - Home Assistant tiles

    /** Reads the tiles' states now and every HomeAssistant.REFRESH_MS while the drawer is open. */
    private final Runnable homeTick = this::readHome;

    private void readHome() {
        handler.removeCallbacks(homeTick);
        if (!running || !drawerOpen || drawerHome >= drawerItems.size()) return;
        HomeAssistant.refresh(getContext(), this::homeChanged);
        handler.postDelayed(homeTick, HomeAssistant.REFRESH_MS);
    }

    /** A state or a name changed: the tiles are drawn again (and TalkBack reads the new state). */
    private void homeChanged() {
        if (continueMode()) return;
        // A cover shows once its class is read, and a garage door or a gate goes: then the tiles themselves change.
        List<HomeApps.Item> tiles = HomeAssistant.itemsNow(getContext());
        boolean same = tiles.size() == drawerItems.size() - drawerHome;
        for (int i = 0; same && i < tiles.size(); i++) same = tiles.get(i).key.equals(drawerItems.get(drawerHome + i).key);
        if (!same) {
            List<HomeApps.Item> list = new ArrayList<>(drawerItems.subList(0, drawerHome));
            list.addAll(tiles);
            setDrawerItems(list);
        }
        for (int i = drawerHome; i < drawerItems.size(); i++) {
            HomeApps.Item it = drawerItems.get(i);
            if (it.control != null) it.label = it.control.name;
        }
        drawerDirty = true;
        wake();
    }

    private void pressHome(HomeApps.Item it) {
        if (it.control == null) return;
        HomeAssistant.activate(getContext(), it.control, ok -> {
            if (!ok) showToast(Ui.tr("Couldn't reach Home Assistant."));
            homeChanged();
        });
        homeChanged();   // a light shows its new state at once
    }

    /** Color for the drawer's text and symbols: dark by day, white at night. */
    private int drawerInk(float alpha) {
        return Ui.alpha(tone(L_INK, 0xFFFFFFFF), alpha);
    }

    private void drawerCard(Canvas c, RectF r) {
        frames.panel(c, r, k, surface(), edge(), 0xFF000000);
        tmp.set(r.left + 3 * k, r.top + 28 * k, r.left + 12 * k, r.top + 60 * k);
        frames.solid(c, tmp, 0, r == weatherCard ? Frames.BLUE : Frames.RED);
    }

    private void drawDrawer(Canvas c) {
        if (drawerItems.isEmpty()) return;
        rowTitle.setColor(tone(L_DIM, 0xB3FFFFFF));
        cardTitle.setColor(tone(L_DIM, 0xB3FFFFFF));
        cardText.setColor(drawerInk(0.95f));
        cardDim.setColor(tone(L_DIM, 0xADFFFFFF));
        cardDimRight.setColor(tone(L_FAINT, 0x99FFFFFF));
        bigTemp.setColor(drawerInk(1));
        hourPaint.setColor(tone(L_DIM, 0xADFFFFFF));
        hourTemp.setColor(drawerInk(0.95f));
        dayLow.setColor(tone(L_DIM, 0xADFFFFFF));
        pricePaint.setColor(drawerInk(0.95f));
        float titleBase = ROW_TITLE * k;
        if (drawerInputs > 0) c.drawText(Ui.tr("Inputs"), drawerRects[0].left + 4 * k, titleBase, rowTitle);
        if (drawerInputs < drawerBt) c.drawText(Ui.tr("Shortcuts"), drawerRects[drawerInputs].left + 4 * k, titleBase, rowTitle);
        if (drawerBt < drawerHome) c.drawText(Ui.tr("Bluetooth"), drawerRects[drawerBt].left + 4 * k, titleBase, rowTitle);
        if (drawerHome < drawerItems.size()) c.drawText("Home Assistant", drawerRects[drawerHome].left + 4 * k, titleBase, rowTitle);
        int top = -1;
        for (int i = 0; i < drawerItems.size(); i++) if (drawerFocus[i].value > 0.02f && (top < 0 || drawerFocus[i].value > drawerFocus[top].value)) top = i;
        for (int i = 0; i < drawerItems.size(); i++) if (i != top) drawDrawerTile(c, i);
        if (top >= 0) drawDrawerTile(c, top);
        if (continueMode()) return;
        if (Prefs.weather()) drawWeatherCard(c, weatherCard);
        if (Prefs.quotes() && HomeData.active().length > 0) drawQuotesCard(c, quotesCard);
    }

    /** Square drawer button: symbol and name; an input with no device is dimmed. Focused: white, with dark text. */
    private void drawDrawerTile(Canvas c, int i) {
        HomeApps.Item it = drawerItems.get(i);
        float f = Ui.clamp(drawerFocus[i].value), s = 1 + 0.07f * f;
        RectF base = drawerRects[i];
        float cx = base.centerX(), cy = base.centerY();
        cell.set(cx - base.width() * s / 2, cy - base.height() * s / 2, cx + base.width() * s / 2, cy + base.height() * s / 2);
        control(c, cell, f);
        boolean off = (it.kind == HomeApps.INPUT || it.kind == HomeApps.BLUETOOTH) && !it.connected
                || it.kind == HomeApps.HOME_ASSISTANT && it.control != null && !it.control.on();
        int ink = f > 0.4f ? INK : off ? tone(L_DIM, Frames.MUTED) : tone(L_INK, WHITE);
        Symbols.draw(getContext(), c, it.symbol, cx, cell.top + cell.height() * 0.4f, 34 * k * s, ink);
        drawerLabel.setColor(ink);
        drawerLabel.setTextSize(23 * k * s);
        float room = cell.width() - 16 * k, wide = drawerLabel.measureText(it.label);
        // A long name ("Home Settings", an input you renamed) shrinks a little before it gets cut.
        if (wide > room) drawerLabel.setTextSize(Math.max(18 * k * s, 23 * k * s * room / wide));
        fitPaint.set(drawerLabel);
        String label = TextUtils.ellipsize(it.label, fitPaint, room, TextUtils.TruncateAt.END).toString();
        c.drawText(label, cx, cell.top + cell.height() * 0.8f, drawerLabel);
        drawerLabel.setTextSize(23 * k);
    }

    /** Weather for your location: now (large), the next 6 hours or 5 days, and sunrise and sunset. */
    private void drawWeatherCard(Canvas c, RectF r) {
        drawerCard(c, r);
        if (Ui.LEGACY) weatherSnapshot.draw(c, r, drawerCardsKey(), cc -> drawWeather(cc, r));
        else drawWeather(c, r);
    }

    private void drawWeather(Canvas c, RectF r) {
        refreshDrawerText();
        float x = r.left + 34 * k;
        float split = r.left + Math.max(392 * k, r.width() * 0.27f);
        float room = split - x - 28 * k;
        Frames.line(c, weatherTitle, x, r.top + 54 * k, room, cardTitle);
        HomeData.Weather wx = textWeather;
        if (Double.isNaN(wx.temp)) {
            c.drawText(Ui.tr("No weather data right now."), x, r.top + 120 * k, cardDim);
            return;
        }
        if (!rainText.isEmpty()) {
            rainPaint.setColor(tone(L_FAINT, 0x99FFFFFF));   // the card's quiet tone, as the prices' note beside it
            c.drawText(rainText, r.right - 34 * k, r.top + 54 * k, rainPaint);
        }
        String symbol = Symbols.weather(wx.code, wx.isDay);
        float sw = Symbols.width(getContext(), symbol, 52 * k);
        Symbols.draw(getContext(), c, symbol, x + sw / 2, r.top + 153 * k, 52 * k, drawerInk(0.95f));
        c.drawText(nowTemp, x + sw + 18 * k - Ui.leftBearing(bigTemp, nowTemp), r.top + 191 * k, bigTemp);
        Frames.line(c, wx.summary(), x, r.top + 253 * k, room, cardText);
        Frames.line(c, highLow, x, r.top + 303 * k, room, cardDim);
        fill.setShader(null);
        fill.setColor(tone(0x1A000000, 0x24FFFFFF));
        c.drawRoundRect(split - k, r.top + 34 * k, split + k, r.bottom - 34 * k, k, k, fill);
        float hx = split + 30 * k;
        float forecastWidth = r.right - 30 * k - hx;
        c.save();
        c.translate(0, 20 * k);
        if (textDays) {
            float hw = forecastWidth / 5;
            for (int i = 0; i < wx.days.size() && i < 5; i++) {
                float hc = hx + hw * (i + 0.5f);
                c.drawText(dayText[i], hc, r.top + 96 * k, hourPaint);
                Symbols.draw(getContext(), c, Symbols.weather(wx.dayCode.get(i), true), hc, r.top + 142 * k, 30 * k, drawerInk(0.9f));
                // The high, then the low dimmed, centered together (closer than the next day, so the pairs read apart).
                float maxW = hourTemp.measureText(dayMaxText[i]), minW = dayLow.measureText(dayMinText[i]), gap = 6 * k;
                float left = hc - (maxW + gap + minW) / 2;
                c.drawText(dayMaxText[i], left + maxW / 2, r.top + 196 * k, hourTemp);
                c.drawText(dayMinText[i], left + maxW + gap + minW / 2, r.top + 196 * k, dayLow);
            }
        } else {
            float hw = forecastWidth / 6;
            for (int i = 0; i < wx.hours.size() && i < 6; i++) {
                float hc = hx + hw * (i + 0.5f);
                c.drawText(hourText[i], hc, r.top + 96 * k, hourPaint);
                Symbols.draw(getContext(), c, Symbols.weather(wx.hourCode.get(i), wx.hourDay.get(i)), hc, r.top + 142 * k, 30 * k, drawerInk(0.9f));
                c.drawText(hourTempText[i], hc, r.top + 196 * k, hourTemp);
            }
        }
        c.restore();
        // Fit each translated label with its time, even on the narrower two-widget layout.
        float base = r.top + 303 * k;
        float span = wx.sunrise != 0 && wx.sunset != 0 ? forecastWidth / 2 : forecastWidth;
        if (wx.sunrise != 0) sunItem(c, "sunrise", sunriseText, hx, base, span);
        if (wx.sunset != 0) sunItem(c, "sunset", sunsetText, hx + forecastWidth - span, base, span);
    }

    private void refreshDrawerText() {
        HomeData.Weather wx = data.weather;
        boolean settings = Prefs.version != textPrefs || !Ui.language.equals(textLanguage);
        textPrefs = Prefs.version;
        textLanguage = Ui.language;
        if (wx != textWeather || settings) {
            textWeather = wx;
            textRainMinute = -1;   // new weather or a new language: the rain text is built again, not a minute later
            weatherTitle = Prefs.city().isEmpty() ? Ui.tr("Weather") : Prefs.city();
            nowTemp = HomeData.degrees(wx.temp);
            highLow = HomeData.highLow(wx, "   ");
            textDays = Prefs.forecast().equals("days") && !wx.days.isEmpty();   // no days yet (an older forecast, offline): the hours
            for (int i = 0; textDays && i < wx.days.size() && i < 5; i++) {
                dayText[i] = HomeData.weekday(wx.days.get(i));
                dayMaxText[i] = HomeData.degrees(wx.dayMax.get(i));
                dayMinText[i] = HomeData.degrees(wx.dayMin.get(i));
            }
            for (int i = 0; !textDays && i < wx.hours.size() && i < 6; i++) {
                hourText[i] = HomeData.hour(wx.hours.get(i));
                hourTempText[i] = HomeData.degrees(wx.hourTemp.get(i));
            }
            sunriseText = Ui.trf("Sunrise {time}", "time", Ui.time(wx.sunrise));
            sunsetText = Ui.trf("Sunset {time}", "time", Ui.time(wx.sunset));
        }
        // From the hours already fetched: the first rain in them, and the count down to it ("Rain in 1 h"). Once a
        // minute: the count moves, and the text must not be built again on every frame.
        long minute = System.currentTimeMillis() / 60_000;
        if (minute != textRainMinute) {
            textRainMinute = minute;
            int rain = HomeData.rainInHours(wx, System.currentTimeMillis());
            rainText = rain < 0 ? "" : rain == 0 ? Ui.tr("Rain now") : Ui.trf("Rain in {hours} h", "hours", rain);
        }
        if (data.pricesAt != textPricesAt || minute != textMinute || settings) {
            textPricesAt = data.pricesAt;
            textMinute = minute;
            String stale = HomeData.staleness(data.pricesAt, 5 * 60_000L);
            staleText = stale.isEmpty() ? Ui.tr("24h change") : Ui.trf("quotes|{ago}", "ago", stale);
            for (int i = 0; i < HomeData.COINS.length; i++) {
                priceText[i] = HomeData.coinPrice(i, data.prices[i]);
                changeText[i] = HomeData.change(data.changes[i]);
            }
        }
    }

    private void sunItem(Canvas c, String symbol, String label, float x, float base, float span) {
        float size = 22 * k, sw = Symbols.width(getContext(), symbol, size);
        float room = span - sw - 26 * k;
        x += (span - sw - 10 * k - Math.min(room, cardDim.measureText(label))) / 2;
        Symbols.draw(getContext(), c, symbol, x + sw / 2, base - Ui.halfCap(cardDim), size, tone(L_DIM, 0xB3FFFFFF));
        Frames.line(c, label, x + sw + 10 * k, base, room, cardDim);
    }

    /** Prices in the configured currency with the 24 h change (green/red, like Apple's Stocks app). */
    private void drawQuotesCard(Canvas c, RectF r) {
        drawerCard(c, r);
        if (Ui.LEGACY) quotesSnapshot.draw(c, r, drawerCardsKey(), cc -> drawPrices(cc, r));
        else drawPrices(c, r);
    }

    /**
     * What the drawer cards show depends on: the data, the settings, the language, day or night, and the minute (the
     * sunrise and sunset, "12 min ago").
     */
    private String drawerCardsKey() {
        return data.weatherRevision + "|" + data.pricesAt + "|" + Prefs.version + "|" + Ui.language + "|"
                + Float.floatToIntBits(dark()) + "|" + System.currentTimeMillis() / 60_000;
    }

    /**
     * Android 8 to 11: a drawer card's content (its text and symbols, without the panel) kept as a bitmap. The drawer is
     * redrawn on every frame of its focus animation, and laying that text out again took ~15 ms a frame on a Mi Box 3.
     */
    private static final class Snapshot {
        private Bitmap bitmap;
        private String key = "";
        void clear(){bitmap=null;key="";}

        void draw(Canvas c, RectF r, String key, Consumer<Canvas> content) {
            int left = Math.round(r.left), top = Math.round(r.top);
            int w = Math.max(1, Math.round(r.right) - left), h = Math.max(1, Math.round(r.bottom) - top);
            if (bitmap == null || bitmap.getWidth() != w || bitmap.getHeight() != h) {
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                this.key = "";
            }
            if (!key.equals(this.key)) {
                bitmap.eraseColor(0);
                Canvas cc = new Canvas(bitmap);
                cc.translate(-left, -top);
                content.accept(cc);
                this.key = key;
            }
            c.drawBitmap(bitmap, left, top, null);
        }
    }

    private final Snapshot weatherSnapshot = new Snapshot(), quotesSnapshot = new Snapshot();

    private void drawPrices(Canvas c, RectF r) {
        float x = r.left + 34 * k, right = r.right - 34 * k;
        refreshDrawerText();
        c.drawText(Ui.tr("Crypto"), x, r.top + 54 * k, cardTitle);
        c.drawText(staleText, right, r.top + 54 * k, cardDimRight);
        float cap = Ui.cap(cardText);
        int[] coins = HomeData.active();
        for (int j = 0; j < coins.length; j++) {
            int i = coins[j];
            float base = r.top + (110 + 52 * j) * k, mid = base - cap / 2;
            float gw = Glyphs.width(getContext(), HomeData.COINS[i], cap);
            Glyphs.coin(getContext(), c, HomeData.COINS[i], x + 14 * k, mid, cap, tone(L_DIM, 0xCCFFFFFF));
            c.drawText(HomeData.coinName(i), x + Math.max(gw, 28 * k) / 2 + 30 * k, base, cardText);
            c.drawText(priceText[i], right - 128 * k, base, pricePaint);
            double change = data.changes[i];
            if (Double.isNaN(change)) continue;
            int color = change >= 0 ? tone(0xFF248A3D, UP_COLOR) : tone(0xFFD70015, DOWN_COLOR);
            tmp.set(right - 108 * k, mid - 17 * k, right, mid + 17 * k);
            fill.setShader(null);
            fill.setColor(change >= 0 ? Ui.alpha(color, 0.2f) : Frames.RED);
            c.drawRoundRect(tmp, 4 * k, 4 * k, fill);
            changePaint.setColor(change >= 0 ? color : INK);
            c.drawText(changeText[i], tmp.centerX(), mid + Ui.halfCap(changePaint), changePaint);
        }
    }

    // MARK: - Focus

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if(gallery!=null)gallery.focus(visibility==VISIBLE && hasWindowFocus());
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(gallery!=null){gallery.focus(focused && getWindowVisibility()==VISIBLE);resetPanorama();}
        if(!focused)heroPulse.cancel();
        else if(running){heroDirty=true;wake();}
        syncTeras();
    }

    private void cameraMenu(){
        if(teras!=null)CameraMenu.preview(activity,teras);
    }
    private boolean cameraOnScreen() {
        return !panorama && running && continueMode() && hasWindowFocus() && !sheetOpen && !drawerOpen && !menuOpen
                && (autoCamera || zone == Z_TERAS)
                && (recents == null || !recents.visible()) && pageZone(currentPage()) == Z_TERAS;
    }

    private void refreshWidget() {
        heroLayer.invalidate();
    }

    private void syncTeras() {
        if(warming && running && !inCarousel())return;
        if(!panorama && running && !runtime.low() && continueMode() && hasWindowFocus() && detailDialog==null && musicOn()
                && !drawerOpen && !sheetOpen && !menuOpen && (recents==null || !recents.visible())
                && pageZone(currentPage())==Z_TOP)homeArtwork.select(playing);
        else homeArtwork.stop();
        // A full-screen widget owns its data even if opened from a different card.
        if (extras != null && extras.detail == null) extras.select(!panorama && running && continueMode() && !drawerOpen && !sheetOpen
                && !menuOpen && detailDialog==null
                && (recents == null || !recents.visible()) && hasWindowFocus()
                && pageZone(currentPage()) == Z_WIDGET ? widgetAt(currentPage()) : -1);
        if (teras == null) return;
        teras.limited=runtime.low();
        teras.select(cameraOnScreen());
    }

    private void closeDetail() {
        if (detailDialog != null) detailDialog.dismiss();
        detailDialog = null;
    }

    private void showDetail() {
        if (!running || activity.isFinishing() || activity.isDestroyed() || detailDialog != null) return;
        int widget = musicFocused() ? WidgetData.LYRICS : extraIndex;
        android.app.Dialog dialog = zone == Z_WEATHER
                ? new WeatherDetail(activity, data) : new WidgetDetail(activity, extras, widget);
        dialog.setOnDismissListener(d -> {
            if (detailDialog == d) {
                detailDialog = null;
                heroDirty=true;
                syncTeras();
            }
            wake();
        });
        try {
            dialog.show();
            detailDialog = dialog;
            heroPulse.cancel();
            syncTeras();
            click.open();
        } catch (android.view.WindowManager.BadTokenException ignored) {
            // Home lost its window while the remote event was in flight.
        }
    }

    /** Sets the springs' targets from the current focus (snap: no animation). */
    private void retarget(boolean snap) {
        syncTeras();
        revealShelf(snap);
        // Only the group whose focus changed is redrawn (moving along the shelf doesn't redraw the hero or capsule).
        boolean tilesChanged = aim(tileFocus, !sheetOpen && zone == Z_SHELF ? shelfIndex : -1, snap);
        boolean statusChanged = aim(statusFocus, !sheetOpen && zone == Z_STATUS ? statusIndex : -1, snap);
        boolean drawerChanged = aim(drawerFocus, !sheetOpen && zone == Z_DRAWER ? drawerIndex : -1, snap);
        boolean heroChanged = heroFocus.target != (!sheetOpen && zone == Z_HERO ? 1 : 0);
        heroFocus.target = !sheetOpen && zone == Z_HERO ? 1 : 0;
        if (snap) heroFocus.snap(heroFocus.target);
        // Neo buttons draw the selected state directly. Only the classic capsule uses these springs.
        boolean topChanged = aim(topFocus, !sheetOpen && zone == Z_TOP ? topIndex : -1, snap || continueMode());
        heroChanged |= aim(cardFocus, !sheetOpen && zone == Z_CARDS ? cardIndex : -1, snap) | topChanged;
        heroChanged |= aim(cardOpen, cardIndex, snap);
        float scrollTo = Math.max(0, cardIndex - 2);
        heroChanged |= cardScroll.target != scrollTo;
        cardScroll.target = scrollTo;
        if (snap) cardScroll.snap(scrollTo);
        if (picksMode() && !cards.isEmpty()) {
            handler.removeCallbacks(bgFollow);
            handler.postDelayed(bgFollow, BG_FOLLOW_MS);
        }
        if (continueMode()) {
            HomeApps.Item selected = shelfIndex < shelf.size() ? shelf.get(shelfIndex) : null;
            boolean accentChanged=neo.select(selected == null ? null : selected.key);
            if(accentChanged && !MaterialStyle.enabled())sky.invalidate();
            statusDirty = heroDirty = true;
        }
        statusChanged |= topChanged;
        tilesDirty |= snap || tilesChanged;
        statusDirty |= snap || statusChanged;
        heroDirty |= snap || heroChanged;
        drawerDirty |= snap || drawerChanged;
        spoken.focusMoved();
    }

    /** Aims a group's springs (only `focused` at 1); returns true if any target changed. */
    private static boolean aim(Spring[] springs, int focused, boolean snap) {
        boolean changed = false;
        for (int i = 0; i < springs.length; i++) {
            float target = i == focused ? 1 : 0;
            changed |= springs[i].target != target;
            springs[i].target = target;
            if (snap) springs[i].snap(target);
        }
        return changed;
    }

    // MARK: - "All Apps" sheet

    private void setOthers(List<HomeApps.Item> list) {
        finishGridMove(false);
        rootOthers = list;
        HomeApps.Item inside = null;   // the open folder, as the new list has it (gone: back to the list)
        if (sheetOpen && openFolder != null) {
            for (HomeApps.Item it : list) if (it.kind == HomeApps.FOLDER && it.key.equals(openFolder.key)) inside = it;
        }
        openFolder = inside;
        showOthers(inside == null ? list : inside.children);
    }

    private void showOthers(List<HomeApps.Item> list) {
        others = list;
        gridFocus = new Spring[list.size()];
        for (int i = 0; i < gridFocus.length; i++) gridFocus[i] = MaterialStyle.focusSpring(0);
        gridLabels = null;
        gridIndex = Math.min(gridIndex, Math.max(0, list.size() - 1));
        retargetGrid(true);
        gridDirty = true;
    }

    /** All Apps from the remote's button: opens the sheet, or closes it when it is already open. */
    void showAllApps() {
        if (!running) {   // pressed inside another app: All Apps on the way back, not the home screen
            allAppsOnResume = true;
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - allAppsAt < 400) return;   // one press can arrive twice (the Apps key and ACTION_ALL_APPS)
        allAppsAt = now;
        if (sheetOpen) {
            closeSheet();
            return;
        }
        reset(false);
        openSheet();
    }

    private boolean allAppsOnResume;
    private long allAppsAt;

    /** The remote's Input key (RemoteKeys, through HomeActivity): the drawer on the first input, as the top button. */
    void showInputs() {
        if (!running) {
            inputsOnResume = true;
            return;
        }
        reset(false);
        openInputs();
    }

    private boolean inputsOnResume;

    private void openInputs() {
        openDrawer();
        for (int i = 0; i < drawerItems.size(); i++) {
            if (drawerItems.get(i).kind == HomeApps.INPUT) {
                drawerIndex = i;
                break;
            }
        }
        retarget(false);
    }

    private void openSheet() {
        openSheet(false);
    }

    // Queue icons ahead of feed population on the same serial loader, only on first use.
    private void loadGrid(){
        if(!lazy || !gridPending || gridLoading)return;
        gridLoading=true;gridPending=false;
        Context c=getContext().getApplicationContext();
        int revision=orderRevision;
        LOADER.execute(()->{
            List<HomeApps.Item> list=HomeApps.groupFolders(HomeApps.others(c));
            handler.post(()->{
                gridLoading=false;
                if(orderRevision!=revision || reordering || gridOrigin!=null){gridPending=true;return;}
                setOthers(list);
                sheetLayer.invalidate();wake();
            });
        });
    }
    private void openSheet(boolean feed) {
        wake();
        handler.removeCallbacks(releaseGrid);
        watchArt.visible(runtime.low(),feed);
        loadGrid();
        boolean changing=continueMode() && sheet.value>.95f && (explore!=null)!=feed;
        if (openFolder != null) {
            openFolder = null;
            showOthers(rootOthers);
        }
        if(poster!=null)poster.clear();
        explore = feed ? new Explore() : null;
        sheetOpen = true;
        if(gallery!=null)resetPanorama();
        sheetNav = -1;
        gridIndex = 0;
        scroll.snap(0);
        retargetGrid(true);
        retarget(false);
        if(changing && smoothPages && !runtime.calm() && android.animation.ValueAnimator.areAnimatorsEnabled())
            sheet.snap(.88f);
        sheet.target = 1;
        gridDirty = true;
        if (feed) {
            Explore request = explore;
            Context context = getContext().getApplicationContext();
            LOADER.execute(() -> {
                List<WatchNext.Item> programs = WatchNext.recommendations(context);
                handler.post(() -> {
                    if (!sheetOpen || explore != request || !running) return;
                    request.populate(rootOthers, programs);
                    if (request.rows.isEmpty()) sheetNav = EXPLORE_TAB;
                    sheetLayer.invalidate();
                    spoken.focusMoved();
                });
            });
        }
    }

    private void closeSheet() {
        finishGridMove(false);
        wake();
        if (openFolder != null) {
            openFolder = null;
            showOthers(rootOthers);
        }
        sheetOpen = false;
        if(running)watchArt.visible(runtime.low(),false);
        deferGridTrim();
        if(poster!=null)poster.clear();
        if(gallery!=null)resetPanorama();
        sheet.target = 0;
        retarget(false);
        if (shelfEdited) {
            shelfEdited = false;
            reload();
        }
    }

    private void retargetGrid(boolean snap) {
        if (sheetOpen && explore != null) {
            spoken.focusMoved();
            return;
        }
        if (sheetOpen && continueMode() && gridIndex < others.size()) {
            int color = others.get(gridIndex).gridAccent;
            if (color == 0) color = NeoHome.SUN;
            if (color != gridTo || snap) {
                gridFrom = snap ? color : gridColor;
                gridTo = color;
            }
        }
        for (int i = 0; i < gridFocus.length; i++) {
            gridFocus[i].target = sheetOpen && sheetNav < 0 && i == gridIndex ? 1 : 0;
            if (snap) gridFocus[i].snap(gridFocus[i].target);
        }
        scroll.target = AppGrid.scrollTarget(others.size(), gridIndex, gridRows(), scroll.target);
        if (snap) scroll.snap(scroll.target);
        spoken.focusMoved();
    }

    private int gridRows() { return continueMode() ? AppGrid.TAB_ROWS : VISIBLE_ROWS; }
    private void gallerySheet(Canvas c,String title){
        if(poster!=null && explore!=null && running && sheetOpen){
            WatchNext.Item item=sheetNav<0?explore.get(explore.id()):null;
            poster.draw(c,k,gallery,watchArt,item,!runtime.calm() && MaterialStyle.motion()!=1);
        }else gallery.draw(c,k,true);
        galleryHeader(c,1);
        if(title!=null)neo.appsTitle(c,k,title,Color.WHITE,GalleryWall.accent);
    }

    // The renderer, pointer and TalkBack all use the same scrolling coordinates.
    private void gridBounds(RectF out, int i, float offset) {
        boolean tab = continueMode();
        float width = tab ? AppGrid.WIDTH : GRID_W;
        float height = tab ? AppGrid.HEIGHT : GRID_H;
        float gap = tab ? AppGrid.GAP : GRID_GAP;
        float left = (1920 - COLUMNS * width - (COLUMNS - 1) * gap) / 2;
        float x = (left + (i % COLUMNS) * (width + gap)) * k;
        float y = ((tab ? AppGrid.TOP : GRID_TOP) + (i / COLUMNS - offset) * (tab ? AppGrid.STRIDE : GRID_ROW)) * k;
        out.set(x, y, x + width * k, y + height * k);
    }

    private void drawSheet(Canvas c) {
        if (explore != null) {
            drawExplore(c);
            return;
        }
        int n = others.size();
        boolean tab = continueMode();
        String name = gridOrigin != null ? Ui.tr("Move · ") + others.get(gridIndex).label
                : openFolder != null ? openFolder.label : Ui.tr("All Apps");
        c.save();
        if (tab) {
            float f = sheetNav >= 0 || n == 0 ? 1 : Ui.clamp(gridFocus[gridIndex].value);
            gridColor = blend(gridFrom, gridTo, f);
            if(gallery!=null)gallerySheet(c,name);
            else neo.apps(c, k, gridColor, blend(NeoHome.INK, gridColor, 0.095f), clockText, dateText, neoWeather(), name);
            drawNeoButtons(c, true);
            c.clipRect(0, AppGrid.CLIP_TOP * k, w, 1033 * k);
            gridLabel.setColor(gallery!=null?Color.WHITE:MaterialStyle.enabled()?neo.ink():neo.palette().text);
            if(n==0 && gridLoading)c.drawText(Ui.tr("Loading apps…"),960*k,545*k,gridLabel);
        } else {
            c.drawColor(Frames.BLACK);
            Frames.line(c, name, w / 2f, (124 - scroll.value * GRID_ROW) * k, (CONTENT_R - MARGIN) * k, sheetTitle);
        }
        if (gridLabels == null || gridLabels.length != n) {
            gridLabel.setTextSize((tab ? AppGrid.LABEL_SIZE : 24) * k);
            gridLabels = new String[n];
            for (int i = 0; i < n; i++) {
                gridLabels[i] = TextUtils.ellipsize(others.get(i).label, gridLabel, (GRID_W - 10) * k, TextUtils.TruncateAt.END).toString();
            }
        }
        for (int i = 0; i < n; i++) {
            gridBounds(gridCell, i, scroll.value);
            if (gridCell.top > h || gridCell.bottom + 70 * k < (tab ? AppGrid.CLIP_TOP * k : 0)) continue;
            float f = gridFocus[i].value;
            drawCard(c, others.get(i), gridCell, GRID_RADIUS * k, f, tab ? 0.105f : 0.08f);
            if (sheetOpen && i == gridIndex) focusedCell.set(cell);
            gridLabel.setColor(gallery!=null?blend(0xFFDFE1E7,Color.WHITE,Ui.clamp(f)):tab && MaterialStyle.enabled() ? blend(neo.ink(),neo.primary(),Ui.clamp(f))
                    : tab && !neo.dark ? blend(NeoPalette.LIGHT.muted,NeoHome.INK,Ui.clamp(f))
                    : blend(tab ? 0xFFDAD6D3 : Frames.MUTED, Frames.YELLOW, Ui.clamp(f)));
            float captionY=gridCell.bottom+((tab?47:40)+6*f)*k;
            if(gridOrigin!=null && i==gridIndex)
                ArrowIcons.line(c,Ui.tr("OK to save"),gridCell.centerX(),captionY,gridCell.width(),gridLabel,true);
            else c.drawText(gridLabels[i],gridCell.centerX(),captionY,gridLabel);
        }
        c.restore();
    }

    private void drawExplore(Canvas c) {
        boolean mat=MaterialStyle.enabled();
        int color = mat ? neo.tint : explore.accent();
        feedHeading.setColor(gallery!=null?Color.WHITE:mat?neo.ink():neo.palette().text);
        if(gallery!=null)gallerySheet(c,null);
        else neo.apps(c, k, color, blend(NeoHome.INK, color, 0.085f), clockText, dateText, neoWeather(),
                explore.rows.isEmpty() ? Ui.tr("Explore") : null);
        drawNeoButtons(c, true);
        c.save();
        c.clipRect(70 * k, 316 * k, w, 1038 * k);
        c.scale(k, k);
        if (explore.rows.isEmpty()) {
            c.drawText(explore.loaded ? Ui.tr("No recommendations yet.") : "…", 106, 530, feedHeading);
        }
        for (int i = 0; i < explore.rows.size(); i++) {
            Explore.Row row = explore.rows.get(i);
            float y = 399 + 355 * (i - explore.vertical.value);
            if (y < 30 || y > 1110) continue;
            boolean active = i == explore.row && sheetNav < 0;
            if(gallery!=null)neo.gallery.category(c,row.title,row.column,row.cards.size(),y,active,color);
            else{
                fill.setColor(MaterialStyle.nothing()?(active?neo.primary():neo.ink()):
                        active ? color : !mat && !neo.dark ? NeoPalette.LIGHT.stripe : NeoHome.PAPER);
                c.drawRoundRect(106, y - 66, 117, y - 31, mat?6:0, mat?6:0, fill);
                Frames.line(c, row.title, 136, y - 35, 560, feedHeading);
                float x = 161 + Math.min(560, feedHeading.measureText(row.title));
                String count = (row.column + 1) + " / " + row.cards.size();
                c.drawRoundRect(x, y - 65, x + 27 + feedNumber.measureText(count), y - 31, mat?17:0,mat?17:0,fill);
                c.drawText(count, x + 13, y - 40, feedNumber);
            }
            for (int j = 0; j < row.cards.size(); j++) {
                int id = i * Explore.LIMIT + j;
                explore.bounds(gridCell, id, 1, false);
                if (gridCell.right < 60 || gridCell.left > 1920 || gridCell.bottom < 240 || y > 1044) continue;
                WatchNext.Item it = row.cards.get(j);
                HomeApps.Item app = explore.apps.get(it.pkg);
                boolean selected = active && j == row.column;
                float f = selected ? Ui.clamp(explore.zoom.value) : 0;
                cell.set(gridCell);
                cell.inset(-10 * f, -5.6f * f);
                float radius = mat ? MaterialStyle.radius() : GRID_RADIUS;
                if (mat) MaterialStyle.focus(c,fill,cell,radius,1,f,neo.primary(),thickFocus);
                else frames.media(c, cell, 1, f, thickFocus, neo.dark?Frames.EDGE:INK, 1);
                Bitmap art = it.pictureUri == null ? null : !sheetOpen ? watchArt.cachedPoster(it.pictureKey)
                        : watchArt.get(it.pictureUri, it.pictureKey, it.bannerKey, it.pkg);
                if (art != null) roundImage(c, art, watchArt.shader(art), cell, radius);
                else if (app.tile != null) roundImage(c, app.tile, app.tileShader, cell, radius);
                if(!mat)frames.outline(c, cell, 1, selected || !neo.dark ? INK : Frames.EDGE);
                feedTitle.setColor(gallery!=null?(selected?neo.tint:Color.WHITE):mat ? (selected ? neo.primary() : neo.ink())
                        : !neo.dark ? (selected?INK:NeoPalette.LIGHT.muted) : selected ? Frames.YELLOW : NeoHome.PAPER);
                String caption = TextUtils.ellipsize(it.title, feedTitle, 383, TextUtils.TruncateAt.END).toString();
                c.drawText(caption, gridCell.left, gridCell.bottom + 44, feedTitle);
            }
        }
        c.restore();
    }

    /** All Apps and folder contents use the same focus frame as the shelf. */
    private void drawCard(Canvas c, HomeApps.Item it, RectF base, float radius, float f, float grow) {
        float s = 1 + grow * f;
        float cx = base.centerX(), cy = base.centerY();
        cell.set(cx - base.width() * s / 2, cy - base.height() * s / 2, cx + base.width() * s / 2, cy + base.height() * s / 2);
        float r = radius * s;
        float fc = Ui.clamp(f);
        boolean mat=continueMode() && MaterialStyle.enabled();
        if(mat){
            r=MaterialStyle.radius()*k*s;
            MaterialStyle.focus(c,fill,cell,r,k,fc,neo.primary(),thickFocus);
        }else frames.media(c, cell, k, fc, thickFocus, continueMode()&&!neo.dark?INK:Frames.EDGE, 1);
        if (it.kind == HomeApps.FOLDER) drawFolderFace(c, it, cell, r);
        else if (it.tile != null) roundImage(c, it.tile, it.tileShader, cell, r);
        if(!mat)frames.outline(c, cell, k, fc > 0.08f || continueMode()&&!neo.dark ? INK : Frames.EDGE);
    }

    // MARK: - Toasts

    void showToast(String text) {
        toasts.add(text);
        announceForAccessibility(text);
        wake();
    }

    /** Advances the toast queue; returns true while a toast fades in or out (animation). */
    private boolean tickToast(long up) {
        if (toast != null && up - toastAt > TOAST_MS) {
            toast = null;
            toastLayer.invalidate();
        }
        if (toast == null && toastPaint != null) {
            String next = toasts.poll();
            if (next != null) {
                toast = layout(next);
                toastAt = up;
            }
        }
        if (toast == null) return false;
        long age = up - toastAt;
        boolean fading = age < 350 || age > TOAST_MS - 450;
        if (fading) toastLayer.invalidate();
        return fading;
    }

    private float titleRight;   // where the top title ends (0: none), so toasts don't cover it

    private void drawToast(Canvas c) {
        if (toast == null) return;
        float age = (SystemClock.uptimeMillis() - toastAt) / 1000f;
        float a = Math.min(Ui.clamp(age / 0.3f), Ui.clamp((TOAST_MS / 1000f - age) / 0.4f));
        if (a <= 0) return;
        float padX = 28 * k, padY = 18 * k, icon = 26 * k, iconW = Symbols.width(getContext(), "bell", icon);
        float tw = toast.getWidth() + iconW + 16 * k, th = toast.getHeight();
        float toastTop = 64 * k - (1 - a) * 16 * k;
        // Centered, unless that covers the title (a long one, such as Continue Watching): then just right of it.
        float left = Math.max((w - tw) / 2f - padX, Math.min(titleRight + 40 * k, w - tw - 2 * padX - MARGIN * k));
        tmp.set(left, toastTop, left + tw + 2 * padX, toastTop + th + 2 * padY);
        int save = c.saveLayerAlpha(tmp.left, tmp.top, tmp.right + 7 * k, tmp.bottom + 7 * k, Math.round(255 * a));
        boolean light=continueMode()&&!MaterialStyle.enabled()&&!neo.dark;
        frames.panel(c, tmp, k, light?Frames.YELLOW:Frames.RAISED, light?INK:Frames.PAPER, light?INK:Frames.BLUE);
        toast.getPaint().setColor(light?INK:0xF2FFFFFF);
        Symbols.draw(getContext(), c, "bell", tmp.left + padX + iconW / 2, tmp.centerY(), icon, light?INK:Frames.YELLOW);
        c.translate(tmp.left + padX + iconW + 16 * k, tmp.top + padY);
        toast.draw(c);
        c.restoreToCount(save);
    }

    private static String moveHint(){return Ui.tr("Use arrows to move · OK to save · Back to cancel");}
    private StaticLayout layout(String text) {
        int max = Math.round(720 * k);
        CharSequence message=moveHint().equals(text) || text.equals(Ui.tr("← → to move · OK to drop · Back to cancel"))
                ?ArrowIcons.spans(text):text;
        int width = (int) Math.min(max, Math.ceil(Layout.getDesiredWidth(message, toastPaint)));
        return StaticLayout.Builder.obtain(message, 0, message.length(), toastPaint, Math.max(1, width))
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
    }

    /** New notices from the main process (mode switches, the check after the TV boots): those from the last 24 h. */
    private void checkNotices() {
        final Context c = getContext().getApplicationContext();
        LOADER.execute(() -> {
            JSONArray list = HomeMode.state(c).optJSONArray("notices");
            if (list == null) return;
            long seen = ui.getLong("seenNotice", 0), newest = seen;
            long cutoff = System.currentTimeMillis() - 24 * 3600_000L;
            final List<String> fresh = new ArrayList<>();
            for (int i = list.length() - 1; i >= 0; i--) {   // the list comes newest first
                JSONObject o = list.optJSONObject(i);
                if (o == null) continue;
                long at = o.optLong("at");
                if (at <= seen || at < cutoff) continue;
                fresh.add(o.optString("text"));
                newest = Math.max(newest, at);
            }
            if (newest > seen) ui.edit().putLong("seenNotice", newest).apply();
            if (!fresh.isEmpty()) handler.post(() -> { for (String t : fresh) showToast(t); });
        });
    }

    // MARK: - Lists (in the background, so returning to the home screen isn't delayed)

    private void reload() {
        final Context c = getContext().getApplicationContext();
        final int orderAtLoad = orderRevision;
        // The shelf and All Apps (100 to 500 ms of package queries on a TV) only when they can have changed.
        long up = SystemClock.uptimeMillis();
        final boolean apps = appsStale || Prefs.version != appsVersion || Ui.generation != appsGeneration
                || up - appsAt > APPS_MAX_AGE_MS;
        if (apps) {
            if(lazy)gridPending=true;
            appsStale = false;
            appsVersion = Prefs.version;
            appsGeneration = Ui.generation;
            appsAt = up;
        }
        // Without a full reload, "Last opened first" still reads the list again: an app opened from the screensaver in
        // another process (Android 11 to 12L) changed only the file.
        final List<HomeApps.Item> from = !apps && Prefs.shelfRecent() ? shelf : null;
        // CVTE boards (#577): the firmware's sources arrive a moment after the first lists were built, and the top
        // button set to an input (Home Settings > Live TV button) is made from them as the drawer is. Read before
        // the lists are built, so rows that arrive meanwhile are asked for again rather than taken as drawn.
        final int cvteGen = HomeApps.cvteGeneration();
        final boolean cvteNew = cvteGen != cvteGenDrawn;
        LOADER.execute(() -> {
            // An input on the shelf follows its device (its name, its icon): the shelf alone is read again for that,
            // on every return to the home screen too, since the inputs change while it isn't showing.
            final List<HomeApps.Item> s = apps || HomeApps.shelfInputsChanged(c) ? HomeApps.shelf(c, true) : null;
            final List<HomeApps.Item> recent = from != null ? Recent.order(c, from) : null;
            final List<HomeApps.Item> st = statusList(c);
            final List<HomeApps.Item> d = drawerList(c);
            final List<HomeApps.Item> o = apps && !lazy ? HomeApps.groupFolders(HomeApps.others(c)) : null;
            final List<HomeApps.Item> top = apps || cvteNew ? HomeApps.topButtons(c) : null;   // they change with Prefs too
            // Only read when it's shown: with the picks or the clock, Continue Watching costs nothing.
            final String mode = Prefs.topContent();
            final boolean allowed = WatchNext.allowed(c);
            final List<WatchNext.Item> w = showWatch && mode.equals(Prefs.TOP_CONTINUE) ? WatchNext.load(c) : new ArrayList<>();
            handler.post(() -> {
                // A provider/package refresh must not cancel a drag or undo a move that was just saved.
                boolean keepOrder = reordering || pendingOrderSaves > 0 || orderAtLoad != orderRevision;
                if (top != null && !keepOrder) setLightButtons(top);
                setTopContent(mode, w, allowed);
                if (s != null && !keepOrder) setShelf(s);
                else if (s == null && recent != null && shelf == from && !keepOrder) showRecent(recent);
                if (s != null && keepOrder) appsStale = true;
                setStatusItems(st);
                if (thickFocus != Prefs.thickFocus()) {
                    thickFocus = !thickFocus;
                    tilesDirty = gridDirty = true;
                }
                setDrawerItems(d);
                if (!(cvteNew && keepOrder)) cvteGenDrawn = cvteGen;   // built from these rows (the buttons too)
                if (o != null && (!sheetOpen || others.isEmpty())) setOthers(o);
                else if (o != null) appsStale = true;   // All Apps is open: its list comes next time
            });
        });
    }

    /** Apps installed, removed or updated (also while another app is open): the next reload reads them again. */
    private final LauncherApps.Callback packages = new LauncherApps.Callback() {
        @Override public void onPackageAdded(String pkg, UserHandle user) {
            HomeMode.packageChanged(getContext(), pkg);   // a package turned back on can come as added
            appsChanged();
        }
        @Override public void onPackageRemoved(String pkg, UserHandle user) { appsChanged(); }
        @Override public void onPackageChanged(String pkg, UserHandle user) {
            HomeMode.packageChanged(getContext(), pkg);
            appsChanged();
        }
        @Override public void onPackagesAvailable(String[] pkgs, UserHandle user, boolean replacing) { appsChanged(); }
        @Override public void onPackagesUnavailable(String[] pkgs, UserHandle user, boolean replacing) { appsChanged(); }
    };

    private void appsChanged() {
        appsStale = true;
        if (running) reloadSoon();
    }

    // MARK: - Keys: only the arrows, OK, Back and Settings (system keys pass through to the system)

    /** A mouse (or a touch screen) clicks what is under it, like OK on the focused item. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if(gallery!=null){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){consumeTap=panorama;resetPanorama();}
            if(consumeTap){
                if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL)consumeTap=false;
                return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchX = e.getX();
                touchY = e.getY();
                return true;
            case MotionEvent.ACTION_UP:
                if (Math.hypot(e.getX() - touchX, e.getY() - touchY) < 24 * k) tap(e.getX(), e.getY());
                return true;
            default:
                return true;
        }
    }

    /** A mouse moves the focus to what is under the pointer, like a trackpad on tvOS. */
    @Override public boolean onHoverEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_HOVER_MOVE) hover(e.getX(), e.getY());
        return true;
    }

    /** The mouse wheel moves through the shelf, the cards, the drawer and All Apps. */
    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (v != 0) {
                wheel(v < 0 ? 1 : -1);
                return true;
            }
        }
        return super.onGenericMotionEvent(e);
    }

    /**
     * The item the pointer was last over (zone * 1000 + index, -1: none). Hover moves the focus only when the pointer
     * comes onto another item, as LG's mouseover does: a resting pointer nudged by a hand (an air mouse) doesn't pull
     * the focus back from where the arrows took it.
     */
    private int hovered = -1;
    private static final int H_MENU = 7, H_GRID = 8;   // hover's codes for the menu's rows and All Apps' cells

    /** True when the pointer has just come onto (zone, index); index -1 (nothing there) only forgets the last one. */
    private boolean entered(int zone, int index) {
        int code = index < 0 ? -1 : zone * 1000 + index;
        if (code == hovered) return false;
        hovered = code;
        return code >= 0;
    }

    private void hover(float x, float y) {
        if(gallery!=null)resetPanorama();
        if (zone == Z_TERAS && topRects[MEDIA].contains(x - burnX, y - burnY)) return;
        wake();
        if (reordering || gridOrigin != null) return;
        if (menuOpen) {   // only the menu's rows: what's behind it stays as it was
            int row = menuAt(x, y);
            if (entered(H_MENU, row)) moveMenu(row - menuIndex);
            return;
        }
        if (sheetOpen) {
            int tab = continueMode() ? topAt(x, y) : -1;
            if (tab >= HOME_TAB) {
                if (entered(Z_TOP, tab)) focusSheetNav(tab);
                return;
            }
            if (explore != null) {
                int id = explore.at(x, y, k);
                if (entered(FEED, id)) focusFeed(id);
                return;
            }
            int hit = gridAt(x, y, true);
            if (entered(H_GRID, hit) && (sheetNav >= 0 || hit != gridIndex)) {
                sheetNav = -1;
                gridIndex = hit;
                retargetGrid(false);
                gridDirty = true;
            }
            return;
        }
        if (drawerOpen) {
            int hit = hit(drawerRects, x, y - drawerLayer.getTranslationY());
            if (entered(Z_DRAWER, hit) && (zone != Z_DRAWER || drawerIndex != hit)) {
                zone = Z_DRAWER;
                drawerIndex = hit;
                retarget(false);
            }
            return;
        }
        x -= burnX;   // the layers below are drawn that far from their resting places (BurnIn)
        y -= burnY;
        if (onCarousel(x, y)) {
            int page = currentPage();
            if (entered(pageZone(page), page) && !inCarousel()) {
                selectPage(page);
                retarget(false);
            }
            return;
        }
        int z = Z_TOP, hit = topAt(x, y);
        if (hit < 0) {
            z = Z_CARDS;
            hit = cardAt(x, y, true);
        }
        if (hit < 0) {
            z = Z_SHELF;
            hit = tileAt(x, y);
        }
        if (!entered(z, hit)) return;
        int now = zone == Z_TOP ? topIndex : zone == Z_CARDS ? cardIndex : zone == Z_WATCH ? watchIndex : shelfIndex;
        if (zone == z && now == hit) return;
        zone = z;
        if (z == Z_TOP) {
            topIndex = hit;
            if (hit < 3 && picksMode()) selectTab(hit);
        } else if (z == Z_CARDS) {
            cardIndex = hit;
        } else if (z == Z_WATCH) {
            watchIndex = hit;
        } else {
            shelfIndex = hit;
        }
        retarget(false);
    }

    private void wheel(int dir) {
        wake();
        if (reordering || gridOrigin != null) return;   // the arrows move the lifted app; the wheel would move the focus off it
        if (menuOpen) {
            moveMenu(dir);
        } else if (sheetOpen) {
            if (explore != null) {
                moveGrid(0, dir);
                return;
            }
            int next = Math.max(0, Math.min(others.size() - 1, gridIndex + dir * COLUMNS));
            if (next != gridIndex) {
                sheetNav = -1;
                gridIndex = next;
                retargetGrid(false);
                gridDirty = true;
            }
        } else if (drawerOpen) {
            int next = Math.max(0, Math.min(drawerItems.size() - 1, drawerIndex + dir));
            if (next != drawerIndex) {
                zone = Z_DRAWER;
                drawerIndex = next;
                retarget(false);
            }
        } else if (zone == Z_CARDS && !cards.isEmpty()) {
            int next = Math.max(0, Math.min(cards.size() - 1, cardIndex + dir));
            if (next != cardIndex) {
                cardIndex = next;
                retarget(false);
            }
        } else if (continueMode() && inCarousel()) {
            moveNeo(dir, 0);
        } else if (zone == Z_WATCH && !watching.isEmpty()) {
            int next = Math.max(0, Math.min(watching.size() - 1, watchIndex + dir));
            if (next != watchIndex) {
                watchIndex = next;
                retarget(false);
            }
        } else if (!shelf.isEmpty()) {
            int next = Math.max(0, Math.min(shelf.size() - 1, shelfIndex + dir));
            if (next != shelfIndex) {
                zone = Z_SHELF;
                shelfIndex = next;
                retarget(false);
            }
        }
    }

    private void tap(float x, float y) {
        wake();
        if (reordering || gridOrigin != null) return;
        if (menuOpen) {   // a click on a row picks it; anywhere else closes the menu (never what's behind it)
            int row = menuAt(x, y);
            if (row < 0) {
                closeMenu(false);
                click.move();
                return;
            }
            menuIndex = row;
            menuPick.target = row;
            pickMenu();
            return;
        }
        if (sheetOpen) {
            int tab = continueMode() ? topAt(x, y) : -1;
            if (tab >= HOME_TAB) {
                focusSheetNav(tab);
                activate();
                return;
            }
            if (explore != null) {
                int id = explore.at(x, y, k);
                if (id >= 0) {
                    focusFeed(id);
                    activate();
                }
                return;
            }
            int hit = gridAt(x, y, false);
            if (hit >= 0) {
                sheetNav = -1;
                gridIndex = hit;
                retargetGrid(false);
                click.move();
                gridDirty = true;
                activate();
            }
            return;
        }
        if (drawerOpen) {
            int hit = hit(drawerRects, x, y - drawerLayer.getTranslationY());
            if (hit >= 0) {
                zone = Z_DRAWER;
                drawerIndex = hit;
                retarget(false);
                activate();
            }
            return;
        }
        x -= burnX;   // as in hover
        y -= burnY;
        if (onCarousel(x, y)) {
            boolean firstCameraTap = zone != Z_TERAS && pageZone(currentPage()) == Z_TERAS;
            selectPage(currentPage());
            retarget(false);
            if (firstCameraTap) return;
            activate();
            return;
        }
        int hit = topAt(x, y);
        if (hit >= 0) {
            zone = Z_TOP;
            topIndex = hit;
            retarget(false);
            activate();
            return;
        }
        hit = cardAt(x, y, false);
        if (hit >= 0) {
            zone = Z_CARDS;
            cardIndex = hit;
            retarget(false);
            activate();
            return;
        }
        hit = tileAt(x, y);
        if (hit >= 0) {
            zone = Z_SHELF;
            shelfIndex = hit;
            retarget(false);
            activate();
        }
    }

    /** The menu's row under a point, if any. */
    private int menuAt(float x, float y) {
        for (int i = 0; i < menuOptions.length; i++) {
            menuRow(i, hitBox);
            if (hitBox.contains(x, y)) return i;
        }
        return -1;
    }

    /**
     * The tab or round button under a point: the tabs only with the picks, and only the buttons there now (a shorter
     * list leaves the old places of the others in topRects).
     */
    private int topAt(float x, float y) {
        int hit = hit(topRects, x, y);
        if (hit == MEDIA) return -1;
        if (hit < 0 || hit >= 3 + lightButtons.size()) return -1;
        if (continueMode()) return hit;
        return hit < 3 && !picksMode() ? -1 : hit;
    }

    /**
     * The picks' card under a point, if any. Hovering (`still`) only takes a card that keeps its row where it is: the
     * row scrolls so the focused card is the third (retarget), so hovering the one peeking in at the edge, or the first
     * one of a scrolled row, would slide the next one under the pointer, and the focus would run along the row as the
     * pointer moves. A click takes any card.
     */
    private int cardAt(float x, float y, boolean still) {
        int hit = hit(cardRects, x, y);
        if (hit < 0 || hit >= cards.size()) return -1;
        return still && Math.max(0, hit - 2) != cardScroll.target ? -1 : hit;
    }

    /** The whole card is one target. Only the visible page can be tapped. */
    private boolean onCarousel(float x, float y) {
        return continueMode() && !sheetOpen && !drawerOpen && pageCount() > 0 && topRects[MEDIA].contains(x, y);
    }

    /**
     * The shelf tile under a point, if any: only the ones on screen. The next tile's place is just past the shelf, at the
     * screen's edge, and a pointer resting there would scroll the shelf one app at a time to its end.
     */
    private int tileAt(float x, float y) {
        y -= tiles.getTranslationY();
        int last = Math.min(tileRects.length, shelfFirst + Math.min(shelf.size(), shelfVisible));
        for (int i = shelfFirst; i < last; i++) if (tileRects[i].contains(x, y)) return i;
        return -1;
    }

    private static int hit(RectF[] rects, float x, float y) {
        for (int i = 0; i < rects.length; i++) if (!rects[i].isEmpty() && rects[i].contains(x, y)) return i;
        return -1;
    }

    /**
     * The All Apps cell under a point, if any (the sheet's own layout, scrolled). Hovering (`still`) only takes the
     * rows on screen: a row peeks in at the bottom (and at the top once scrolled), and focusing it would scroll the
     * next one under the pointer (retargetGrid's rows).
     */
    private int gridAt(float x, float y, boolean still) {
        if (continueMode() && (y < AppGrid.CLIP_TOP * k || y >= 1033 * k)) return -1;
        for (int i = 0; i < others.size(); i++) {
            gridBounds(gridCell, i, scroll.value);
            if (gridCell.contains(x, y)) {
                int r = i / COLUMNS;
                if (still && (r < scroll.target || r > scroll.target + gridRows() - 1)) return -1;
                focusedCell.set(gridCell);
                return i;
            }
        }
        return -1;
    }

    boolean onKey(KeyEvent e) {
        if(gallery!=null && wakeGallery(e))return true;
        wake();
        if (menuOpen) return menuKey(e);
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (recents != null && recents.isOpen()) {   // not as it fades out: an OK or ▲ then is the home screen's, not a card's
            int was = recents.focus();
            boolean handled = recents.key(e);
            recentLayer.invalidate();
            if (recents.focus() != was) spoken.focusMoved();
            if (!recents.visible() || recents.count() == 0) spoken.readAgain();
            return handled;
        }
        if (gridOrigin != null) return gridMoveKey(e, down);
        if (down && e.getKeyCode() == KeyEvent.KEYCODE_APP_SWITCH && !Prefs.recents().equals("off")) {
            openRecents();
            return true;
        }
        if (reordering) return reorderKey(e, down);
        int code = e.getKeyCode();
        if (down && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER
                && code != KeyEvent.KEYCODE_NUMPAD_ENTER) {
            holdArmed = false;      // another key while OK is held: no move mode, no menu
            handler.removeCallbacks(holdStart);
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) move(-1, 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) move(1, 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) move(0, -1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) move(0, 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                // Opens on release, and only if the press happened here: the release of an OK pressed inside another
                // app opens nothing.
                // Held (~0.5 s) on a shelf app: move mode (its menu, with App options on the shelf too); on an
                // app in All Apps: on or off the shelf (its menu, with Folders in All Apps on or where the app options
                // can run, and a folder's); on a Continue Watching card: its menu. A timer, since not
                // every remote repeats a held key, or the long-press repeat, whichever comes first; the release after
                // a hold opens nothing.
                if (down) {
                    if (e.getRepeatCount() == 0) {
                        okDown = true;
                        okHeld = false;
                        handler.removeCallbacks(holdStart);
                        holdArmed = quickFocused() || (sheetOpen ? explore == null && sheetNav < 0 && canHold(gridIndex)
                                : musicFocused() || zone == Z_TERAS || canShelfMenu() || canReorder() || canHold());
                        if (holdArmed) handler.postDelayed(holdStart, HOLD_MS);
                    } else if (okDown && holdArmed && e.isLongPress()) {
                        hold();
                    }
                } else {
                    holdArmed = false;
                    handler.removeCallbacks(holdStart);
                    if (okDown && !okHeld && !e.isCanceled() && spoken.keyClick()) activate();
                    okDown = okHeld = false;
                }
                return true;
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_NOTIFICATION:
                // The remote's Settings button opens TV Settings; ours stay on the gear on screen. TCL's and Hisense's
                // gear (NOTIFICATION) is a Remote Buttons choice (RemoteKeys, first): with Nothing, the key is left alone.
                // Where the system takes the key first, it never gets here.
                if (RemoteKeys.HISENSE || RemoteKeys.TCL || RemoteKeys.HAIER) return false;
                if (down && e.getRepeatCount() == 0) HomeApps.open(activity, HomeApps.tvSettings(), this, w / 2, h / 2, 1, 1);
                return true;
            case KeyEvent.KEYCODE_MENU:
                // Philips' Google TV TA7 sends a plain MENU from its Menu button (scan code 139, #522), which nothing on
                // our home screen answered: there it opens TV Settings. Only here, never through the key service, so
                // Menu inside other apps stays theirs; on other brands the key is left alone.
                if (!RemoteKeys.PHILIPS_GTV) return false;
                if (down && e.getRepeatCount() == 0) HomeApps.open(activity, HomeApps.tvSettings(), this, w / 2, h / 2, 1, 1);
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (down) {
                    if (e.getRepeatCount() == 0) backDown = true;
                } else {
                    if (backDown && !e.isCanceled()) back();
                    backDown = false;
                }
                return true;
            default:
                return false;
        }
    }

    private void back() {
        if (sheetOpen && openFolder != null) {
            leaveFolder();
        } else if (sheetOpen) {
            closeSheet();
        } else if (zone == Z_DRAWER || zone == WIDGETS) {
            closeDrawer();
            retarget(false);
        } else if (zone != Z_SHELF) {
            zone = Z_SHELF;
            retarget(false);
        } else {
            return;
        }
        click.move();
    }

    private void move(int dx, int dy) {
        if(zone==Z_TERAS && dy!=0 && teras!=null && teras.book.size()>1 && !sheetOpen){
            int next=teras.index+dy;
            if(next>=0 && next<teras.book.size()){
                teras.choose(next);click.move();spoken.readAgain();return;
            }
        }
        if (sheetOpen) {
            moveGrid(dx, dy);
            return;
        }
        if (moveLight(dx, dy)) return;
        switch (zone) {
            case Z_SHELF:
                if (dx != 0) {
                    int next = Math.max(0, Math.min(shelf.size() - 1, shelfIndex + dx));
                    if (next == shelfIndex) return;
                    shelfIndex = next;
                } else if (dy < 0) {
                    if (hero != null && hero.button) {
                        zone = Z_HERO;
                    } else if (!statusItems.isEmpty()) {
                        zone = Z_STATUS;
                        statusIndex = shelf.isEmpty() ? 0 : nearest(statusRects, tileRects[shelfIndex].centerX());
                    } else {
                        return;
                    }
                } else {
                    if (drawerItems.isEmpty()) return;
                    openDrawer();
                }
                break;
            case Z_HERO:
                if (dx != 0) {
                    if (!browse(dx)) return;
                } else if (dy < 0) {
                    if (statusItems.isEmpty()) return;
                    zone = Z_STATUS;
                    statusIndex = 0;
                } else {
                    zone = Z_SHELF;
                }
                break;
            case Z_STATUS:
                if (dx != 0) {
                    int next = Math.max(0, Math.min(statusItems.size() - 1, statusIndex + dx));
                    if (next == statusIndex) return;
                    statusIndex = next;
                } else if (dy > 0) {
                    if (hero != null && hero.button) {
                        zone = Z_HERO;
                    } else {
                        zone = Z_SHELF;
                        if (!shelf.isEmpty()) shelfIndex = nearest(tileRects, statusRects[statusIndex].centerX());
                    }
                } else {
                    return;
                }
                break;
            case WIDGETS: {
                List<Integer> on = widgets();
                int at = on.indexOf(widgetIndex);
                if (dy < 0 || at < 0) {
                    zone = Z_DRAWER;
                } else if (dx != 0 && at + dx >= 0 && at + dx < on.size()) {
                    widgetIndex = on.get(at + dx);
                } else {
                    return;
                }
                break;
            }
            default:
                if (dx != 0) {
                    int next = Math.max(0, Math.min(drawerItems.size() - 1, drawerIndex + dx));
                    if (next == drawerIndex) return;
                    drawerIndex = next;
                } else if (dy < 0) {
                    closeDrawer();
                } else if (talkBack() && !widgets().isEmpty()) {
                    // Only with TalkBack: the widgets are there to be read, and this is how it gets to them.
                    zone = WIDGETS;
                    widgetIndex = widgets().get(0);
                } else {
                    return;
                }
                break;
        }
        retarget(false);
        click.move();
    }

    private static int nearest(RectF[] rects, float x) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < rects.length; i++) {
            float d = Math.abs(rects[i].centerX() - x);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }

    private void focusSheetNav(int tab) {
        if (sheetNav == tab) return;
        sheetNav = tab;
        gridFrom = gridTo;
        retargetGrid(false);
        click.move();
        gridDirty = true;
    }

    private void focusFeed(int id) {
        if (explore.get(id) == null) return;
        boolean changed = explore.focus(id);
        if (sheetNav >= 0) focusSheetNav(-1);
        else if (changed) {
            spoken.focusMoved();
            click.move();
            gridDirty = true;
        }
    }

    private void moveGrid(int dx, int dy) {
        if (sheetNav >= 0) {
            if (dy > 0 && (explore == null || !explore.rows.isEmpty())) focusSheetNav(-1);
            else if (dx != 0) focusSheetNav(Math.max(HOME_TAB, Math.min(2 + lightButtons.size(), sheetNav + dx)));
            return;
        }
        if (explore != null) {
            if (dy < 0 && explore.row == 0) focusSheetNav(EXPLORE_TAB);
            else if (explore.move(dx, dy)) {
                spoken.focusMoved();
                click.move();
                gridDirty = true;
            }
            return;
        }
        if (continueMode() && dy < 0 && gridIndex < COLUMNS) {
            focusSheetNav(APPS_TAB);
            return;
        }
        int n = others.size();
        if (n == 0) return;
        int next = AppGrid.focus(gridIndex, n, dx, dy);
        if (next == gridIndex) return;
        gridIndex = next;
        retargetGrid(false);
        click.move();
        gridDirty = true;
    }

    /** Home pressed twice (HomeActivity). */
    void showRecents() {
        openRecents();
    }

    /** Recent Apps over a blurred copy of the screen (without the copy, over a dark veil). */
    private void openRecents() {
        closeDetail();
        boolean cameraVisible = teras != null && teras.getVisibility() == VISIBLE;
        if (zone == Z_TERAS) {
            zone = Z_SHELF;
            retarget(true);
        }
        if (recents == null) {
            recents = new RecentApps(activity, new RecentApps.Host() {
                @Override public void open(HomeApps.Item item) {
                    handler.post(() -> {
                        if (!HomeApps.open(activity, item, HomeView.this, getWidth() / 2, getHeight() / 2, 1, 1)) {
                            showToast(Ui.trf("Couldn't open {app}.", "app", item.label));
                        }
                    });
                }
                @Override public void repaint() {
                    recentLayer.postInvalidate();
                    handler.post(() -> { wake(); spoken.readAgain(); });   // the list arrived: TalkBack reads the cards
                }
            }, k);
        }
        ScreenBlur.Done display = blurred -> {
            if (!running) return;
            recents.setBackdrop(blurred);
            recents.open();
            syncTeras();
            recentLayer.setVisibility(VISIBLE);
            recentLayer.invalidate();
            spoken.readAgain();
            wake();
        };
        if (cameraVisible) display.run(null);
        else ScreenBlur.capture(activity, handler, display);
    }

    private void activate() {
        wake();
        if (gridOrigin != null) { finishGridMove(true); return; }
        if (reordering) {   // TalkBack's click while moving an app: drop it
            dropReorder();
            return;
        }
        if (menuOpen) {
            pickMenu();
            return;
        }
        HomeApps.Item it;
        RectF r;
        if (!sheetOpen && zone == WIDGETS) return;   // a widget is only read
        if (sheetOpen && sheetNav >= 0) {
            if (sheetNav == (explore == null ? APPS_TAB : EXPLORE_TAB)) {
                if (openFolder != null) leaveFolder();
                if (explore == null || !explore.rows.isEmpty()) focusSheetNav(-1);
                return;
            }
            if (drawerOpen) closeDrawer();
            zone = Z_TOP;
            topIndex = sheetNav;
            closeSheet();
            // Dispatch Home and the configured shortcuts through the normal top-button actions.
        }
        if (sheetOpen) {
            if (explore != null) {
                WatchNext.Item card = explore.get(explore.id());
                if (card != null) {
                    click.open();
                    openWatching(card);
                }
                return;
            }
            if (others.isEmpty()) return;
            it = others.get(gridIndex);
            r = focusedCell;
        } else if (zone == Z_HERO) {
            Recs.Pick p = currentPick();
            if (p == null || p.pkg == null) return;
            it = HomeApps.app(p.pkg, Recs.serviceName(p), p.link);
            r = heroButton;
        } else if (zone == Z_STATUS) {
            if (statusItems.isEmpty()) return;
            it = statusItems.get(statusIndex);
            r = statusRects[statusIndex];
        } else if (zone == Z_DRAWER) {
            if (drawerItems.isEmpty()) return;
            it = drawerItems.get(drawerIndex);
            r = drawerRects[drawerIndex];
        } else if (zone == Z_TOP) {
            if (topIndex < 3 || topIndex == MEDIA) {
                if (!continueMode()) selectTab(topIndex);
                else if (topIndex == MEDIA) showDetail();
                else if (topIndex == EXPLORE_TAB) openSheet(true);
                else if (topIndex == APPS_TAB) openSheet();
                else {
                    zone = Z_SHELF;
                    retarget(false);
                }
                return;
            }
            it = lightButtons.get(topIndex - 3);
            r = topRects[topIndex];
        } else if (zone == Z_WEATHER || zone == Z_WIDGET) {
            showDetail();
            return;
        } else if (zone == Z_TERAS) {
            teras.activate();
            return;
        } else if (zone == Z_WATCH) {
            if (watchIndex >= watching.size()) return;
            click.open();
            openWatching(watching.get(watchIndex));
            return;
        } else if (zone == Z_CARDS) {
            Recs.Pick p = cardIndex < cards.size() ? cards.get(cardIndex) : null;
            if (p == null || p.pkg == null) return;
            it = HomeApps.app(p.pkg, Recs.serviceName(p), p.link);
            r = cardRects[cardIndex];
        } else {
            if (shelf.isEmpty()) return;
            it = shelf.get(shelfIndex);
            r = tileRects[shelfIndex];
        }
        click.open();
        if (it.kind == HomeApps.RECENTS) {
            openRecents();
            return;
        }
        if (it.kind == HomeApps.HOME_ASSISTANT) {
            pressHome(it);
            return;
        }
        if (it.kind == HomeApps.BLUETOOTH) {
            pressBluetooth(it);
            return;
        }
        if (it.kind == HomeApps.FOLDER) {
            enterFolder(it);
            return;
        }
        if (it.kind == HomeApps.ALL_APPS) {
            openSheet();
            return;
        }
        if (it.kind == HomeApps.INPUTS) {
            openInputs();
            return;
        }
        boolean opened = HomeApps.open(activity, it, this, Math.round(r.left), Math.round(r.top),
                Math.round(r.width()), Math.round(r.height()));
        if (!opened) showToast(Ui.trf("Couldn't open {app}.", "app", it.label));
    }

    // MARK: - Holding OK: All Apps puts the app on the shelf or takes it off (with Folders in All Apps on, a menu
    // with that and the folders); on the shelf, the app is lifted to move; on a Continue Watching card, its menu opens

    private boolean quickFocused(){
        int i=(sheetOpen?sheetNav:zone==Z_TOP?topIndex:-1)-3;
        return continueMode() && i>=0 && i<lightButtons.size() && lightButtons.get(i).kind==HomeApps.SETTINGS
                && NeoPrefs.on(NeoPrefs.QUICK);
    }
    private void hold() {
        if(quickFocused()){
            okDown=holdArmed=false;handler.removeCallbacks(holdStart);
            if(detailDialog==null){
                detailDialog=NeoQuick.panel(activity);
                detailDialog.setOnDismissListener(d->{detailDialog=null;syncTeras();wake();});
                detailDialog.show();
            }
            return;
        }
        if (musicFocused()) {
            okDown = holdArmed = false;
            handler.removeCallbacks(holdStart);
            if (musicOn() && playing.canToggle()) playing.toggle();
            return;
        }
        if (!sheetOpen && zone == Z_TERAS) {
            okDown = holdArmed = false;
            handler.removeCallbacks(holdStart);
            cameraMenu();
            return;
        }
        if (sheetOpen) {
            if (explore != null || sheetNav >= 0) return;
            if (wantsAppMenu(gridIndex)) showAppMenu();
            else toggleShelf();
        } else if (canShelfMenu()) {
            showShelfMenu();
        } else if (canReorder()) {
            startReorder();
        } else if (canHold()) {
            handler.removeCallbacks(holdStart);
            holdArmed = false;
            okDown = false;     // the menu gets keys now: this press's release must not pick an option
            showMenu();
        }
    }

    /** TalkBack's long click on an app in All Apps (once per press, if the remote's hold also arrives). */
    private void a11yHold() {
        if (SystemClock.uptimeMillis() - toggledAt < 1000) return;
        if (okDown) okHeld = true;     // the remote's release must not open the app
        if (wantsAppMenu(gridIndex)) showAppMenu();
        else toggleShelf();
    }

    /**
     * Holding OK in All Apps opens a menu with Folders in All Apps on, or on an app with App options on (with only the
     * shelf to offer, showAppMenu toggles it at once instead); off, the shelf at once, as always.
     */
    private boolean wantsAppMenu(int i) {
        if (Prefs.appFolders()) return true;
        return !Prefs.appOptions().equals("off") && i < others.size() && others.get(i).kind == HomeApps.APP;
    }

    // MARK: - Folders in All Apps

    private void enterFolder(HomeApps.Item folder) {
        openFolder = folder;
        showOthers(folder.children);
        gridIndex = 0;
        scroll.snap(0);
        retargetGrid(true);
        gridDirty = true;
    }

    private void leaveFolder() {
        HomeApps.Item folder = openFolder;
        openFolder = null;
        showOthers(rootOthers);
        gridIndex = Math.max(0, rootOthers.indexOf(folder));
        scroll.snap(0);
        retargetGrid(true);
        gridDirty = true;
    }

    /** What holding OK acts on in All Apps: an app, or a folder (there are none while Folders in All Apps is off). */
    private boolean canHold(int i) {
        if (!sheetOpen || i >= others.size()) return false;
        return others.get(i).kind == HomeApps.FOLDER || canToggleShelf(i);
    }

    /** The folder tile: the first six apps as small cards. */
    private void drawFolderFace(Canvas c, HomeApps.Item folder, RectF cellRect, float r) {
        fill.setShader(null);
        fill.setColor(Frames.RAISED);
        c.drawRoundRect(cellRect, r, r, fill);
        float gap = cellRect.width() * 0.04f, mw = (cellRect.width() - 4 * gap) / 3, mh = mw * 9 / 16;
        float top = cellRect.top + (cellRect.height() - (2 * mh + gap)) / 2;
        int n = Math.min(6, folder.children.size());
        for (int i = 0; i < n; i++) {
            HomeApps.Item child = folder.children.get(i);
            float x = cellRect.left + gap + (i % 3) * (mw + gap), y = top + (i / 3) * (mh + gap);
            folderCell.set(x, y, x + mw, y + mh);
            if (child.tile != null) roundImage(c, child.tile, child.tileShader, folderCell, mw * 0.14f);
        }
    }

    /**
     * Holding OK in All Apps with Folders in All Apps on, or on an app the options below can act on: the shelf, the
     * folders (while they're on), and force stop, clear cache and clear data (AppActions). The folders (new, into, out of; rename and
     * delete on a folder). Android's own dialogs, as in Settings: a name is typed with the TV's keyboard.
     */
    private void showAppMenu() {
        handler.removeCallbacks(holdStart);
        holdArmed = false;
        if (!canHold(gridIndex) || appMenu != null && appMenu.isShowing()) return;
        okHeld = true;
        toggledAt = SystemClock.uptimeMillis();
        final HomeApps.Item it = others.get(gridIndex);
        click.open();
        if (continueMode() && shelfMenuFor(it)) { showNeoApp(it, true); return; }
        if (it.kind == HomeApps.FOLDER) {
            final String folder = it.label;
            List<String> labels = new ArrayList<>();
            List<Runnable> actions = new ArrayList<>();
            labels.add(Ui.tr("Rename folder"));
            actions.add(() -> askFolderName(folder, name -> {
                List<Folders.Folder> folders = Prefs.folders();
                if (!Folders.rename(folders, folder, name)) {
                    showToast(Ui.tr("There is already a folder with that name."));
                    return;
                }
                saveFolders(folders);
            }));
            labels.add(Ui.tr("Delete folder"));
            actions.add(() -> {
                List<Folders.Folder> folders = Prefs.folders();
                Folders.delete(folders, folder);
                saveFolders(folders);
            });
            showAppMenu(folder, labels, actions);
            return;
        }
        final Context c = getContext().getApplicationContext();
        final String pkg = it.pkg;
        final boolean withFolders = Prefs.appFolders();
        LOADER.execute(() -> {
            final boolean onShelf = HomeApps.onShelf(c, pkg);   // asks the package manager: not on the UI thread
            final boolean clearData = AppActions.mayClearData(c, pkg);
            final boolean uninstall = AppActions.mayUninstall(c, pkg);
            final List<Folders.Folder> folders = withFolders ? Prefs.folders() : new ArrayList<>();
            handler.post(() -> {
                if (!focusedIs(it)) return;   // the focus moved on, or All Apps closed, meanwhile
                List<String> labels = new ArrayList<>();
                List<Runnable> actions = new ArrayList<>();
                labels.add(onShelf ? Ui.tr("Take off the shelf") : Ui.tr("Put on the shelf"));
                actions.add(() -> { if (focusedIs(it)) toggleShelf(); });
                if (!withFolders) {
                    addAppActions(it, clearData, uninstall, labels, actions);
                    if (labels.size() == 1) toggleShelf();   // nothing else to offer: on or off the shelf at once
                    else showAppMenu(it.label, labels, actions);
                    return;
                }
                final String in = Folders.folderOf(folders, pkg);
                if (in != null) {
                    labels.add(Ui.tr("Take out of the folder"));
                    actions.add(() -> {
                        List<Folders.Folder> now = Prefs.folders();
                        Folders.take(now, pkg);
                        saveFolders(now);
                    });
                }
                for (Folders.Folder f : folders) {
                    if (f.name.equals(in)) continue;
                    final String name = f.name;
                    labels.add(Ui.trf("Move to {folder}", "folder", name));
                    actions.add(() -> moveToFolder(pkg, name));
                }
                labels.add(Ui.tr("New folder…"));
                actions.add(() -> askFolderName("", name -> moveToFolder(pkg, name)));
                addAppActions(it, clearData, uninstall, labels, actions);
                showAppMenu(it.label, labels, actions);
            });
        });
    }

    // MARK: - The app options (force stop, clear cache, clear data), in All Apps' menu and the shelf's

    /**
     * The options this app may have here (AppActions: through the TV's ADB, but Uninstall, which Android's own screen
     * confirms); clearData and uninstall were read off the UI thread.
     */
    private void addAppActions(HomeApps.Item it, boolean clearData, boolean uninstall, List<String> labels,
            List<Runnable> actions) {
        final Context c = getContext().getApplicationContext();
        final String pkg = it.pkg, label = it.label;
        if (Prefs.appOptions().equals("off")) return;   // Home Settings › App options
        if (!AppActions.mayStop(c, pkg)) {
            addUninstall(pkg, label, uninstall, labels, actions);
            return;
        }
        labels.add(Ui.tr("Force stop"));
        actions.add(() -> runAppAction(() -> AppActions.forceStop(c, pkg, label)));
        if (AppActions.mayClearCache(c, pkg)) {
            labels.add(Ui.tr("Clear cache"));
            actions.add(() -> runAppAction(() -> AppActions.clearCache(c, pkg, label)));
        }
        if (clearData) {
            labels.add(Ui.tr("Clear data…"));
            actions.add(() -> confirmClearData(pkg, label));
        }
        addUninstall(pkg, label, uninstall, labels, actions);
    }

    private void addUninstall(String pkg, String label, boolean uninstall, List<String> labels, List<Runnable> actions) {
        if (!uninstall) return;
        labels.add(Ui.tr("Uninstall…"));
        actions.add(() -> uninstallApp(pkg, label));
    }

    private void uninstallApp(String pkg, String label) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + pkg)));
        } catch (RuntimeException e) {
            AppLog.w("uninstall: " + e);
            showToast(Ui.trf("Couldn't uninstall {app}.", "app", label));
        }
    }

    /** Asks first, with Cancel focused: the app's sign-ins and settings go, and nothing brings them back. */
    private void confirmClearData(String pkg, String label) {
        final Context c = getContext().getApplicationContext();
        AlertDialog dialog = ThemeDialogs.builder(activity, R.style.SeiramaTV_Dialog)
                .setTitle(Ui.trf("Clear the data of {app}?", "app", label))
                .setMessage(Ui.tr("This signs you out of it and deletes its settings and downloads, as if it was just installed. This can't be undone."))
                .setPositiveButton(Ui.tr("Clear data"), (d, which) -> runAppAction(() -> AppActions.clearData(c, pkg, label)))
                .setNegativeButton(Ui.tr("Cancel"), null)
                .create();
        showDialog(dialog);
        if (appMenu == dialog) {
            android.widget.Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (cancel != null) cancel.requestFocus();
        }
    }

    /** On a thread of its own (an ADB call can take seconds); its answer is a toast. Nothing may escape (the watchdog counts it). */
    private void runAppAction(java.util.function.Supplier<String> action) {
        new Thread(() -> {
            String text;
            try {
                text = action.get();
            } catch (RuntimeException e) {
                AppLog.w("app action: " + e);
                text = null;
            }
            final String shown = text;
            if (shown != null) handler.post(() -> showToast(shown));
        }, "app-action").start();
    }

    /** Holding OK on the shelf opens the app's menu (Home Settings › App options: in All Apps and on the shelf) instead of lifting it. */
    private boolean canShelfMenu() {
        return Prefs.appOptions().equals("all") && !sheetOpen && !menuOpen && !reordering && !drawerOpen && zone == Z_SHELF
                && shelfIndex < shelf.size() && shelfMenuFor(shelf.get(shelfIndex));
    }

    /** An app has a menu on the shelf; an input or Live TV still lifts to move. */
    private static boolean shelfMenuFor(HomeApps.Item it) {
        return it.kind == HomeApps.APP && it.pkg != null;
    }

    private boolean shelfFocusedIs(HomeApps.Item it) {
        return !sheetOpen && zone == Z_SHELF && shelfIndex < shelf.size() && shelf.get(shelfIndex) == it;
    }

    private void showShelfMenu() {
        handler.removeCallbacks(holdStart);
        holdArmed = false;
        if (!canShelfMenu() || appMenu != null && appMenu.isShowing()) return;
        okHeld = true;
        final HomeApps.Item it = shelf.get(shelfIndex);
        if (continueMode()) { click.open(); showNeoApp(it, false); return; }
        final boolean move = canReorder();
        final Context c = getContext().getApplicationContext();
        click.open();
        LOADER.execute(() -> {
            final boolean clearData = AppActions.mayClearData(c, it.pkg);   // asks the package manager
            final boolean uninstall = AppActions.mayUninstall(c, it.pkg);
            handler.post(() -> {
                if (!shelfFocusedIs(it)) return;   // the focus moved on meanwhile
                List<String> labels = new ArrayList<>();
                List<Runnable> actions = new ArrayList<>();
                if (move) {
                    labels.add(Ui.tr("Move"));
                    actions.add(() -> { if (shelfFocusedIs(it)) startReorder(); });
                }
                if (!Prefs.shelfRecent()) {   // "Last opened first" fills the shelf itself
                    labels.add(Ui.tr("Take off the shelf"));
                    actions.add(() -> takeOffShelf(it));
                }
                addAppActions(it, clearData, uninstall, labels, actions);
                if (labels.isEmpty()) return;
                showAppMenu(it.label, labels, actions);
            });
        });
    }

    private boolean neoSelected(String pkg, boolean grid) {
        if (!running || !continueMode() || drawerOpen || menuOpen || reordering || gridOrigin != null) return false;
        return grid ? sheetOpen && explore == null && sheetNav < 0 && gridIndex < others.size()
                && pkg.equals(others.get(gridIndex).pkg)
                : !sheetOpen && zone == Z_SHELF && shelfIndex < shelf.size() && pkg.equals(shelf.get(shelfIndex).pkg);
    }

    private void showNeoApp(HomeApps.Item it, boolean grid) {
        okDown = false;
        final Context c = getContext().getApplicationContext();
        final String pkg = it.pkg;
        LOADER.execute(() -> {
            boolean pinned = !grid || HomeApps.onShelf(c, pkg);
            boolean uninstall = AppActions.mayUninstall(c, pkg);
            boolean stop = AppActions.mayStop(c, pkg);
            boolean clear = AppActions.mayClearCache(c, pkg);
            int tint = it.gridAccent;
            if (tint == 0) {
                try { tint = NeoHome.tileAccent(it.tile != null ? it.tile : it.logo); }
                catch (RuntimeException ignored) { tint = NeoHome.SUN; }
            }
            final int accent = tint;
            handler.post(() -> {
                if (!neoSelected(pkg, grid) || !hasWindowFocus()) return;
                RectF anchor = new RectF(grid ? focusedCell : tileRects[shelfIndex]);
                NeoAppMenu dialog = new NeoAppMenu(activity, anchor, it.label, accent);
                dialog.add(Ui.tr("Open app"), () -> { if (neoSelected(pkg, grid)) activate(); });
                if (grid ? others.size() > 2 : canReorder()) {
                    dialog.add(Ui.tr("Move"), () -> {
                        if (!neoSelected(pkg, grid)) return;
                        if (grid) startGridMove();
                        else startReorder();
                    });
                }
                dialog.add(pinned ? Ui.tr("Remove from Home") : Ui.tr("Pin to Home"), () -> {
                    if (!neoSelected(pkg, grid)) return;
                    if (grid) toggleShelf();
                    else takeOffShelf(it);
                });
                dialog.add(Ui.tr("Hide"), () -> hideNeoApp(it));
                dialog.add(Ui.tr("App info"), () -> {
                    try {
                        HomeMode.holdHome(activity, 6000);
                        activity.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:" + pkg)));
                    } catch (RuntimeException unavailable) { showToast(Ui.tr("App info is unavailable on this TV.")); }
                });
                if (clear) dialog.extra(Ui.tr("launcher|Clear cache"), () -> confirmNeoAction(Ui.tr("launcher|Clear cache"), it.label,
                        () -> AppActions.clearCache(c, pkg, it.label)));
                if (stop) dialog.extra(Ui.tr("Force stop"), () -> confirmNeoAction(Ui.tr("Force stop"), it.label,
                        () -> AppActions.forceStop(c, pkg, it.label)));
                if (uninstall) dialog.extra(Ui.tr("launcher|Uninstall…"), () -> uninstallApp(pkg, it.label));
                showDialog(dialog);
            });
        });
    }

    private void confirmNeoAction(String action, String label, java.util.function.Supplier<String> run) {
        AlertDialog dialog = ThemeDialogs.builder(activity, R.style.SeiramaTV_Dialog)
                .setTitle(action + " • " + label + "?")
                .setPositiveButton(action, (d, which) -> runAppAction(run))
                .setNegativeButton(Ui.tr("Cancel"), null).create();
        showDialog(dialog);
        if (appMenu == dialog) dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private void hideNeoApp(HomeApps.Item it) {
        List<String> hidden = Prefs.hiddenApps();
        if (hidden.contains(it.pkg)) return;
        hidden.add(it.pkg);
        Prefs.setHiddenApps(hidden);
        orderRevision++;
        List<HomeApps.Item> remaining = new ArrayList<>(rootOthers);
        if (remaining.removeIf(app -> it.pkg.equals(app.pkg))) setOthers(remaining);
        List<HomeApps.Item> pins = new ArrayList<>(shelf);
        if (pins.removeIf(app -> it.pkg.equals(app.pkg))) setShelf(pins);
        appsStale = true;
        reload();
        wake();
        showToast(it.label + Ui.tr(" hidden · Restore in Settings › Apps"));
    }

    private void takeOffShelf(HomeApps.Item it) {
        final Context c = getContext().getApplicationContext();
        LOADER.execute(() -> {
            List<String> list = new ArrayList<>(HomeApps.shelfPackages(c));
            if (!list.remove(it.pkg)) return;
            Prefs.setShelf(list);
            handler.post(() -> {
                shelfEdited = true;
                showToast(Ui.trf("Removed from the shelf: {app}", "app", it.label));
                reload();
            });
        });
    }

    private void showAppMenu(String title, List<String> labels, List<Runnable> actions) {
        showDialog(ThemeDialogs.builder(activity, R.style.SeiramaTV_Dialog)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .setNegativeButton(Ui.tr("Cancel"), null)
                .create());
    }

    /** The name typed with the TV's keyboard (its Done key saves, as OK does); an empty one changes nothing. */
    private void askFolderName(String initial, Consumer<String> done) {
        final EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(Folders.NAME_MAX)});
        field.setText(initial);
        field.setSelectAllOnFocus(true);
        field.setHint(Ui.tr("Folder name"));
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        final Runnable save = () -> {
            String name = field.getText().toString().trim();
            if (!name.isEmpty()) done.accept(name);
        };
        final AlertDialog dialog = ThemeDialogs.builder(activity, R.style.SeiramaTV_Dialog)
                .setTitle(Ui.tr("Folder name"))
                .setView(field)
                .setPositiveButton(Ui.tr("Save"), (d, which) -> save.run())
                .setNegativeButton(Ui.tr("Cancel"), null)
                .create();
        field.setOnEditorActionListener((v, action, event) -> {
            dialog.dismiss();
            save.run();
            return true;
        });
        showDialog(dialog);
    }

    /** One dialog at a time, and only over the home screen while it shows (pause closes it). */
    private void showDialog(android.app.Dialog dialog) {
        closeAppMenu();
        if (!running || activity.isFinishing() || activity.isDestroyed()) return;
        try {
            dialog.show();
            appMenu = dialog;
        } catch (RuntimeException e) {   // no window to show it over: nothing may escape here (the watchdog counts it)
            AppLog.w("All Apps menu: " + e);
        }
    }

    private void closeAppMenu() {
        android.app.Dialog dialog = appMenu;
        appMenu = null;
        if (dialog == null) return;
        try {
            if (dialog.isShowing()) dialog.dismiss();
        } catch (RuntimeException ignored) {   // its window went with the activity
        }
    }

    /** All Apps still shows this item under the focus (a menu's choice acts on what it was opened for). */
    private boolean focusedIs(HomeApps.Item it) {
        return sheetOpen && gridIndex < others.size() && others.get(gridIndex) == it;
    }

    private void moveToFolder(String pkg, String name) {
        List<Folders.Folder> folders = Prefs.folders();
        Folders.put(folders, pkg, name);
        saveFolders(folders);
    }

    /** The folders changed: saved, and All Apps is read again at once (also while it is open). */
    private void saveFolders(List<Folders.Folder> folders) {
        Prefs.setFolders(folders);
        final Context c = getContext().getApplicationContext();
        LOADER.execute(() -> {
            final List<HomeApps.Item> o = HomeApps.groupFolders(HomeApps.others(c));
            handler.post(() -> setOthers(o));
        });
    }

    private boolean canToggleShelf(int i) {
        if (!sheetOpen || i >= others.size()) return false;
        HomeApps.Item it = others.get(i);
        return it.kind == HomeApps.APP && it.pkg != null;
    }

    /** Puts the focused app at the end of the shelf, or takes it off if it's there; a toast says which. */
    private void toggleShelf() {
        handler.removeCallbacks(holdStart);
        holdArmed = false;
        if (!canToggleShelf(gridIndex)) return;
        okHeld = true;
        toggledAt = SystemClock.uptimeMillis();
        final HomeApps.Item it = others.get(gridIndex);
        final Context c = getContext().getApplicationContext();
        click.open();
        LOADER.execute(() -> {
            // On the shelf means shown there: an app that launches or an input the TV lists, within the limit, as
            // in Settings > Shelf (see ShelfKeys).
            List<String> list = new ArrayList<>(HomeApps.shelfPackages(c));
            PackageManager pm = c.getPackageManager();
            Set<String> launchable = new HashSet<>();
            for (String p : list) if (HomeApps.launchIntent(pm, p) != null) launchable.add(p);
            int max = HomeApps.maxShelf(c);
            List<String> visible = new ArrayList<>(list);
            if (Prefs.TOP_CONTINUE.equals(Prefs.topContent())) visible.removeAll(Prefs.hiddenApps());
            List<String> shown = ShelfKeys.resolve(visible, launchable, HomeApps.inputKeys(c), max);
            boolean on = shown.contains(it.pkg);
            final String text;
            list.remove(it.pkg);
            if (on) {
                text = Ui.trf("Removed from the shelf: {app}", "app", it.label);
            } else {
                if (shown.size() >= max) {
                    handler.post(() -> showToast(Ui.tr("The shelf is full. Make room in Seirama TV › Shelf.")));
                    return;
                }
                list.add(it.pkg);
                text = Ui.trf("Added to the shelf: {app}", "app", it.label);
            }
            Prefs.setShelf(list);   // here, so the next hold reads the new list
            handler.post(() -> {
                shelfEdited = true;
                showToast(text);
                reload();
            });
        });
    }

    // MARK: - Moving shelf apps and top buttons

    /** What a person can move on the shelf: an app or an input (both save their place by key, see ShelfKeys). */
    private static boolean movable(HomeApps.Item it) {
        return it.pkg != null || it.kind == HomeApps.INPUT || it.kind == HomeApps.LIVE_TV;
    }

    private boolean canReorder() {
        if (sheetOpen || menuOpen) return false;
        if (zone == Z_TOP) return topIndex >= 3 && topIndex < 3 + lightButtons.size() && lightButtons.size() > 1;
        // "Last opened first" places the shelf's apps itself
        if (zone != Z_SHELF || shelfIndex >= shelf.size() || shelf.size() < 2 || Prefs.shelfRecent()) return false;
        return movable(shelf.get(shelfIndex));
    }

    private void startReorder() {
        handler.removeCallbacks(holdStart);
        holdArmed = false;
        if (reordering || !canReorder()) return;
        cancelReorder(true);   // settle an earlier drop before lifting another row
        wake();
        reorderTop = zone == Z_TOP;
        orderRevision++;
        reordering = reorderAnim = okHeld = true;
        reorderOrigin = new ArrayList<>(reorderTop ? lightButtons : shelf);
        liftIndex = reorderTop ? topIndex - 3 : shelfIndex;
        reorderAt = SystemClock.uptimeMillis();
        moveLift.target = 1;
        click.open();
        showToast(Ui.tr("← → to move · OK to drop · Back to cancel"));
        retarget(false);    // TalkBack reads "Moving <app>, position i of n"
    }

    /** Keys while moving an app: nothing else on the home screen gets them (system keys still go to the system). */
    private void startGridMove() {
        gridOrigin = others;
        gridFromIndex = gridIndex;
        others = new ArrayList<>(others);
        orderRevision++;
        gridDirty = true;
        wake();
        showToast(moveHint());
    }

    private boolean gridMoveKey(KeyEvent e, boolean down) {
        int dx = 0, dy = 0;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: dx = -1; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dx = 1; break;
            case KeyEvent.KEYCODE_DPAD_UP: dy = -1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dy = 1; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                okDown = okHeld = holdArmed = false;
                if (down && e.getRepeatCount() == 0) finishGridMove(true);
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (down) backDown = true;
                else {
                    if (backDown && !e.isCanceled()) finishGridMove(false);
                    backDown = false;
                }
                return true;
            default: return false;
        }
        if (down) {
            // Seirama TV settings always occupies the last cell.
            int next = AppGrid.next(gridIndex, others.size()-1, COLUMNS, dx, dy);
            if (next != gridIndex) {
                others.add(next, others.remove(gridIndex));
                gridIndex = next;
                gridLabels = null;
                retargetGrid(false);
                gridDirty = true;
                click.move();
                wake();
            }
        }
        return true;
    }

    private void finishGridMove(boolean save) {
        if (gridOrigin == null) return;
        if (save && gridIndex != gridFromIndex) {
            List<String> keys = new ArrayList<>();
            for (HomeApps.Item app : others) if (shelfMenuFor(app)) keys.add(app.pkg);
            Prefs.setGridOrder(VisibleOrder.replace(Prefs.gridOrder(), keys));
            rootOthers = others;
            click.open();
        } else {
            others = gridOrigin;
            gridIndex = gridFromIndex;
        }
        gridOrigin = null;
        gridLabels = null;
        gridDirty = true;
        retargetGrid(true);
        wake();
    }

    private boolean reorderKey(KeyEvent e, boolean down) {
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) shiftReorder(e.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                // The press that lifted the app is still held: its repeats and release do nothing; a new press drops it.
                if (down && e.getRepeatCount() == 0) {
                    okDown = okHeld = false;
                    dropReorder();
                } else if (!down) {
                    okDown = okHeld = false;
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (down) {
                    if (e.getRepeatCount() == 0) backDown = true;
                } else {
                    if (backDown && !e.isCanceled()) {
                        cancelReorder(false);
                        click.move();
                    }
                    backDown = false;
                }
                return true;
            default:
                return false;
        }
    }

    /** Swaps the lifted app with its neighbor; both slide from where they are to their new slots. */
    private void shiftReorder(int dx) {
        if (reorderTop) {
            int i = topIndex - 3, j = i + dx;
            if (j < 0 || j >= lightButtons.size()) return;
            java.util.Collections.swap(lightButtons, i, j);
            if (continueMode()) neo.layout(topRects, lightButtons, k);
            Spring focus = topFocus[3 + i];
            topFocus[3 + i] = topFocus[3 + j];
            topFocus[3 + j] = focus;
            Spring slide = topSlide[i];
            topSlide[i] = topSlide[j];
            topSlide[j] = slide;
            float d = topRects[3 + i].left - topRects[3 + j].left;
            topSlide[j].value += d;
            topSlide[i].value -= d;
            topIndex = 3 + j;
            liftIndex = j;
            reorderAnim = statusDirty = true;
            wake();
            retarget(false);
            click.move();
            return;
        }
        int i = shelfIndex, j = i + dx;
        if (j < 0 || j >= shelf.size()) return;
        HomeApps.Item it = shelf.get(i);
        shelf.set(i, shelf.get(j));
        shelf.set(j, it);
        Spring f = tileFocus[i];
        tileFocus[i] = tileFocus[j];
        tileFocus[j] = f;
        Spring s = tileSlide[i];
        tileSlide[i] = tileSlide[j];
        tileSlide[j] = s;
        float d = tileRects[i].left - tileRects[j].left;
        tileSlide[j].value += d;
        tileSlide[i].value -= d;
        shelfIndex = liftIndex = j;
        reorderAnim = true;
        wake();
        retarget(false);
        click.move();
    }

    /** OK: drops the item where it is and saves that row's new order. */
    private void dropReorder() {
        if (!reordering) return;
        reordering = false;
        orderRevision++;
        moveLift.target = 0;
        List<HomeApps.Item> items = reorderTop ? lightButtons : shelf;
        boolean changed = false;
        for (int i = 0; i < items.size() && !changed; i++) changed = items.get(i) != reorderOrigin.get(i);
        reorderOrigin = null;
        click.open();
        retarget(false);
        if (!changed) { if (appsStale && running) reloadSoon(); return; }
        final List<String> order = new ArrayList<>();
        if (reorderTop) {
            for (HomeApps.Item it : lightButtons) order.add(it.key);
            // Unavailable buttons (for example a missing store) keep their saved slots.
            List<String> saved = Prefs.topButtons();
            Prefs.setTopButtons(VisibleOrder.replace(saved == null ? HomeApps.TOP_DEFAULT : saved, order));
            if (appsStale && running) reloadSoon();
            return;
        }
        for (HomeApps.Item it : shelf) order.add(ShelfKeys.stored(it.pkg, it.key));
        final Context c = getContext().getApplicationContext();
        pendingOrderSaves++;
        LOADER.execute(() -> {
            // The saved list may hold more than the shelf shows (apps not installed, past the limit): the shown ones
            // take their new order in the same slots, the others stay where they were.
            List<String> all = HomeApps.shelfPackages(c), out = new ArrayList<>(all);
            int next = 0;
            for (int s = 0; s < out.size() && next < order.size(); s++) {
                if (order.contains(out.get(s))) out.set(s, order.get(next++));
            }
            if (next < order.size()) {
                out = new ArrayList<>(order);
                for (String p : all) if (!order.contains(p)) out.add(p);
            }
            final List<String> save = out;
            handler.post(() -> {
                Prefs.setShelf(save);
                pendingOrderSaves--;
                if (appsStale && running) reloadSoon();
            });
        });
    }

    /** Back, or leaving the home screen: the original order comes back (sliding, unless `snap`). */
    private void cancelReorder(boolean snap) {
        if (!reordering && !reorderAnim) return;
        if (reordering) {
            reordering = false;
            orderRevision++;
            moveLift.target = 0;
            int n = reorderTop ? lightButtons.size() : shelf.size();
            if (reorderTop && reorderOrigin != null && reorderOrigin.size() == n) {
                HomeApps.Item lifted = lightButtons.get(topIndex - 3);
                Spring[] focus = new Spring[n], slide = new Spring[n];
                for (int a = 0; a < n; a++) {
                    int b = lightButtons.indexOf(reorderOrigin.get(a));
                    focus[a] = topFocus[3 + b];
                    slide[a] = topSlide[b];
                    slide[a].value += topRects[3 + b].left - topRects[3 + a].left;
                }
                lightButtons.clear();
                lightButtons.addAll(reorderOrigin);
                if (continueMode()) neo.layout(topRects, lightButtons, k);
                for (int a = 0; a < n; a++) {
                    topFocus[3 + a] = focus[a];
                    topSlide[a] = slide[a];
                }
                liftIndex = lightButtons.indexOf(lifted);
                topIndex = liftIndex + 3;
                statusDirty = true;
            } else if (!reorderTop && reorderOrigin != null && reorderOrigin.size() == n) {
                HomeApps.Item lifted = shelf.get(shelfIndex);
                Spring[] focus = new Spring[n], slide = new Spring[n];
                for (int a = 0; a < n; a++) {
                    int b = shelf.indexOf(reorderOrigin.get(a));
                    focus[a] = tileFocus[b];
                    slide[a] = tileSlide[b];
                    slide[a].value += tileRects[b].left - tileRects[a].left;
                }
                shelf = reorderOrigin;
                tileFocus = focus;
                tileSlide = slide;
                shelfIndex = liftIndex = shelf.indexOf(lifted);
            }
            reorderOrigin = null;
            retarget(snap);
            if (appsStale && running) reloadSoon();
        }
        if (snap) {
            moveLift.snap(0);
            for (Spring s : tileSlide) s.snap(0);
            for (Spring s : topSlide) s.snap(0);
            wiggle = 0;
            liftIndex = -1;
            reorderAnim = false;
            reorderTop = false;
            statusDirty = true;
            tilesDirty = true;
        } else {
            wake();
        }
    }

    /** One frame of the move: the slides, the lift and the wiggle. Returns true while any of them moves. */
    private boolean stepReorder(float dt, long up) {
        boolean moving = step(tileSlide, dt) | step(topSlide, dt) | moveLift.step(dt);
        if (reordering || moveLift.value > 0.001f) {
            wiggle = WIGGLE_DEG * (float) Math.sin((up - reorderAt) * (2 * Math.PI / WIGGLE_MS));
            moving = true;
        } else {
            wiggle = 0;
        }
        reorderAnim = moving;
        if (!moving) { reorderTop = false; liftIndex = -1; }
        return moving;
    }

    // MARK: - TalkBack: every reachable item as a virtual node (Spoken). Id = group * 1000 + index + 1.

    /** The drawer's weather (0) and quotes (1) cards: read by TalkBack, never focused by the remote. */
    private static final int GRID = 9, WIDGETS = 8, MENU_ITEMS = 10, RECENT_CARDS = 11, WATCH_NOTE = 12, FEED = 13;

    private boolean recentsOpen() {
        return recents != null && recents.isOpen();   // not while it fades out: TalkBack reads the home screen again
    }

    private static int a11yId(int group, int index) {
        return group * 1000 + index + 1;
    }

    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return spoken;
    }

    private void a11yItems(List<Integer> out) {
        if (recentsOpen()) {   // it covers the screen: only its cards are read (or, with none, its message)
            for (int i = 0; i < Math.max(1, recents.count()); i++) out.add(a11yId(RECENT_CARDS, i));
            return;
        }
        if (menuOpen) {
            for (int i = 0; i < menuOptions.length; i++) out.add(a11yId(MENU_ITEMS, i));
            return;
        }
        if (sheetOpen) {
            if (continueMode()) {
                for (int i = HOME_TAB; i < 3 + lightButtons.size(); i++) out.add(a11yId(Z_TOP, i));
            }
            if (explore != null) {
                for (int i = 0; i < explore.rows.size(); i++) {
                    for (int j = 0; j < explore.rows.get(i).cards.size(); j++) out.add(a11yId(FEED, i * Explore.LIMIT + j));
                }
            } else for (int i = 0; i < others.size(); i++) out.add(a11yId(GRID, i));
            return;
        }
        for (int i = continueMode() ? HOME_TAB : picksMode() ? 0 : 3; i < 3 + lightButtons.size(); i++) out.add(a11yId(Z_TOP, i));
        for (int i = 0; i < Math.min(Recs.MAX_CARDS, cards.size()); i++) out.add(a11yId(Z_CARDS, i));
        if (continueMode()) {
            for(int page=0;page<pageCount();page++){
                int group=pageZone(page);
                int index=group==Z_TOP?MEDIA:group==Z_WATCH?page-firstWatchPage():group==Z_WIDGET?widgetAt(page):0;
                out.add(a11yId(group,index));
            }
        }
        if (continueMode() && showWatch && spokenWatchNote() != null) out.add(a11yId(WATCH_NOTE, 0));
        for (int i = shelfFirst; i < Math.min(shelf.size(), shelfFirst + shelfVisible); i++) out.add(a11yId(Z_SHELF, i));
        for (int i = 0; i < drawerItems.size(); i++) out.add(a11yId(Z_DRAWER, i));
        if (drawerOpen && !continueMode() && Prefs.weather()) out.add(a11yId(WIDGETS, 0));
        if (drawerOpen && !continueMode() && Prefs.quotes() && HomeData.active().length > 0) out.add(a11yId(WIDGETS, 1));
    }

    private String a11yText(int id) {
        int group = (id - 1) / 1000, i = (id - 1) % 1000;
        switch (group) {
            case RECENT_CARDS:
                if (!recentsOpen()) return "";
                return recents.count() == 0 ? Ui.tr("Recent Apps") + ". " + recents.emptyText() : recents.spoken(i);
            case MENU_ITEMS:
                if (!menuOpen || i >= menuOptions.length) return "";
                return (i == 0 && menuItem != null ? menuItem.title + ". " : "") + menuOptions[i] + ", "
                        + Ui.trf("{i} of {n}", "i", i + 1, "n", menuOptions.length);
            case FEED:
                if (explore == null || explore.get(i) == null) return "";
                return explore.rows.get(i / Explore.LIMIT).title + ", " + explore.get(i).title;
            case GRID:
                if (i >= others.size()) return "";
                return label(others, i) + ", " + Ui.trf("{i} of {n}", "i", i + 1, "n", others.size());
            case Z_TOP:
                if (reordering && reorderTop && i == topIndex) {
                    return Ui.trf("Moving {app}, position {n} of {total}",
                            "app", label(lightButtons, i - 3), "n", i - 2, "total", lightButtons.size());
                }
                if (i >= 3 && i != MEDIA) return label(lightButtons, i - 3);
                if (continueMode()) {
                    if (i != MEDIA) return NeoHome.tab(i);
                    return playing.mediaTitle + (playing.paused ? Ui.tr(". Paused.") : ".") + Ui.tr(" Press OK for lyrics.")
                            + (playing.canToggle() ? playing.paused ? Ui.tr(" Hold OK to play.") : Ui.tr(" Hold OK to pause.") : "");
                }
                return Ui.trf("{name}, tab {i} of {n}", "name", tabs()[i], "i", i + 1, "n", 3);
            case Z_CARDS: return i < cards.size() ? pickText(cards.get(i)) : "";
            case Z_TERAS: return teras==null?"":Ui.tr("Camera ")+teras.entry().name+". "+(teras.book.size()>1?Ui.tr("Up or down to change camera. "):"")+Ui.tr("OK to open, hold OK for menu.");
            case Z_WEATHER: return weatherText();
            case Z_WIDGET: return i < WidgetData.COUNT ? WidgetData.NAMES[i] : "";
            case Z_WATCH:
                if (i >= watching.size()) return "";
                WatchNext.Item it = watching.get(i);
                String left = it.timeLeft();
                return it.title + (it.episode != null ? ", " + it.episode : "") + (left != null ? ", " + left : "")
                        + (it.app != null && !it.app.isEmpty() ? ". " + Ui.trf("App: {app}", "app", it.app) : "");
            case Z_SHELF:
                if (reordering && !reorderTop && i == shelfIndex) {
                    return Ui.trf("Moving {app}, position {n} of {total}",
                            "app", label(shelf, i), "n", i + 1, "total", shelf.size());
                }
                return label(shelf, i);
            case Z_DRAWER: return label(drawerItems, i);
            case WIDGETS: return i == 0 ? weatherText() : quotesText();
            case WATCH_NOTE: {
                String note = continueMode() ? spokenWatchNote() : null;
                return note == null ? "" : note;
            }
            default: return "";
        }
    }

    /**
     * Where the item is now. Items off screen (the closed drawer, the sheet's hidden rows, the top while the drawer is
     * open) get a thin strip at that edge, so TalkBack's arrows can still reach them; going there brings them in.
     */
    private boolean a11yBounds(int id, Rect out) {
        int group = (id - 1) / 1000, i = (id - 1) % 1000;
        float dy;
        switch (group) {
            case RECENT_CARDS:
                if (!recentsOpen()) return false;
                if (recents.count() == 0) recents.emptyBounds(a11yRect);
                else if (!recents.bounds(i, a11yRect)) return false;
                dy = 0;
                break;
            case MENU_ITEMS:
                if (!menuOpen || i >= menuOptions.length) return false;
                menuRow(i, a11yRect);
                dy = 0;
                break;
            case FEED:
                if (!sheetOpen || explore == null || explore.get(i) == null) return false;
                explore.bounds(a11yRect, i, k, true);
                if (i / Explore.LIMIT < explore.vertical.target) a11yRect.offsetTo(a11yRect.left, -a11yRect.height());
                if (a11yRect.right <= 0) a11yRect.offsetTo(-a11yRect.width() + 16 * k, a11yRect.top);
                if (a11yRect.left >= w) a11yRect.offsetTo(w - 16 * k, a11yRect.top);
                dy = 0;
                break;
            case GRID: {
                if (!sheetOpen || i >= others.size()) return false;
                gridBounds(a11yRect, i, scroll.target);
                if (continueMode() && i / COLUMNS < scroll.target) a11yRect.offsetTo(a11yRect.left, -a11yRect.height());
                dy = 0;
                break;
            }
            case Z_TOP:
                if (i >= 3 + lightButtons.size() && i != MEDIA) return false;
                a11yRect.set(topRects[i]);
                dy = sheetOpen ? 0 : (i < 3 ? heroLayer : status).getTranslationY();
                break;
            case Z_CARDS:
                if (i >= Math.min(Recs.MAX_CARDS, cards.size())) return false;
                a11yRect.set(cardRects[i]);
                dy = heroLayer.getTranslationY();
                break;
            case Z_WIDGET:
            case Z_WEATHER:
            case Z_TERAS:
                if (!continueMode() || group == Z_TERAS && teras == null || group == Z_WEATHER && !Prefs.weather()
                        || group == Z_WIDGET && i >= WidgetData.COUNT) return false;
                a11yRect.set(topRects[MEDIA]);
                dy = heroLayer.getTranslationY();
                break;
            case Z_WATCH:
                if (i >= watching.size()) return false;
                a11yRect.set(topRects[MEDIA]);
                dy = heroLayer.getTranslationY();
                break;
            case WATCH_NOTE: {
                if (!continueMode() || spokenWatchNote() == null) return false;
                a11yRect.set(topRects[MEDIA]);
                dy = heroLayer.getTranslationY();
                break;
            }
            case Z_SHELF:
                if (i >= tileRects.length) return false;
                a11yRect.set(tileRects[i]);
                dy = tiles.getTranslationY();
                break;
            case Z_DRAWER:
                if (i >= drawerRects.length) return false;
                a11yRect.set(drawerRects[i]);
                dy = drawerOpen ? drawerLayer.getTranslationY() : h;
                break;
            case WIDGETS:
                if (!drawerOpen || continueMode()) return false;
                a11yRect.set(i == 0 ? weatherCard : quotesCard);
                dy = 0;
                break;
            default:
                return false;
        }
        a11yRect.offset(0, dy);
        float edge = 24 * k;
        if (a11yRect.top >= h - edge) a11yRect.set(a11yRect.left, h - edge, a11yRect.right, h);
        else if (a11yRect.bottom <= edge) a11yRect.set(a11yRect.left, 0, a11yRect.right, edge);
        a11yRect.round(out);
        return out.width() > 0 && out.height() > 0;
    }

    /** What holding OK does on an item, TalkBack offers as a long click. */
    private boolean a11yHolds(int id) {
        int group = (id - 1) / 1000, i = (id - 1) % 1000;
        if (group == RECENT_CARDS) return recentsOpen() && recents.stoppable(i);   // TalkBack's long click closes it, as ▲ does
        if (group == GRID) return canHold(i);
        if (group == Z_TOP) {
            if (i == MEDIA) return !sheetOpen && continueMode() && musicOn() && playing.canToggle();
            return !reordering && !menuOpen && !sheetOpen && lightButtons.size() > 1
                    && i >= 3 && i < 3 + lightButtons.size();
        }
        if (group == Z_SHELF) {   // TalkBack's long click lifts the app or opens its menu, as holding OK does
            if (Prefs.appOptions().equals("all") && !reordering && !menuOpen && !sheetOpen && i < shelf.size() && shelfMenuFor(shelf.get(i))) return true;
            return !reordering && !menuOpen && !sheetOpen && shelf.size() > 1 && i < shelf.size()
                    && movable(shelf.get(i));
        }
        if (group == Z_TERAS) return teras != null && !sheetOpen && continueMode();
        return group == Z_WATCH && !menuOpen && continueMode() && i < watching.size();
    }

    private int a11yFocused() {
        if (recentsOpen()) return a11yId(RECENT_CARDS, recents.count() == 0 ? 0 : recents.focus());
        if (menuOpen) return a11yId(MENU_ITEMS, menuIndex);
        if (sheetOpen && sheetNav >= 0) return a11yId(Z_TOP, sheetNav);
        if (sheetOpen && explore != null) return explore.id() < 0 ? -1 : a11yId(FEED, explore.id());
        if (sheetOpen) return others.isEmpty() ? -1 : a11yId(GRID, gridIndex);
        switch (zone) {
            case Z_TOP: return a11yId(Z_TOP, topIndex);
            case Z_CARDS: return cardIndex < cards.size() ? a11yId(Z_CARDS, cardIndex) : -1;
            case Z_WATCH: return watchIndex < watching.size() ? a11yId(Z_WATCH, watchIndex) : -1;
            case Z_TERAS: return a11yId(Z_TERAS, 0);
            case Z_WEATHER: return a11yId(Z_WEATHER, 0);
            case Z_WIDGET: return a11yId(Z_WIDGET, extraIndex);
            case Z_SHELF: return shelf.isEmpty() ? -1 : a11yId(Z_SHELF, shelfIndex);
            case Z_DRAWER: return drawerItems.isEmpty() ? -1 : a11yId(Z_DRAWER, drawerIndex);
            case WIDGETS: return a11yId(WIDGETS, widgetIndex);
            default: return -1;
        }
    }

    /** The drawer's widgets that are on (0 weather, 1 quotes), with the drawer open. */
    private List<Integer> widgets() {
        List<Integer> out = new ArrayList<>();
        if (!drawerOpen || continueMode()) return out;
        if (Prefs.weather()) out.add(0);
        if (Prefs.quotes() && HomeData.active().length > 0) out.add(1);
        return out;
    }

    /**
     * The background is the focused pick's, as on Netflix and Prime Video: once the focus has rested on it BG_FOLLOW_MS,
     * so a quick run along the row fades once. Its backdrop is already in memory (this tab's picks all are).
     */
    private final Runnable bgFollow = new Runnable() {
        @Override public void run() {
            if (!running || !picksMode() || cards.isEmpty()) return;
            Backdrop b = pickBackdrop(cards.get(Math.min(cardIndex, cards.size() - 1)));
            // Not built yet (updateCards shows it when it is), or already there: nothing to fade, no frame to draw
            if (b == null || b == bgTo) return;
            showBackdrop(b);
            wake();
        }
    };

    /** A spoken-feedback service (TalkBack) is on. */
    private boolean talkBack() {
        AccessibilityManager am = (AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        return am != null && am.isEnabled()
                && !am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN).isEmpty();
    }

    /** TalkBack moved to an item: the remote's focus goes there (opening or closing the drawer on the way). */
    private void a11yFocus(int id) {
        wake();
        int group = (id - 1) / 1000, i = (id - 1) % 1000;
        if (recentsOpen()) {
            if (group == RECENT_CARDS) recents.setFocus(i);
            recentLayer.invalidate();
            return;
        }
        if (menuOpen) {
            if (group == MENU_ITEMS && i < menuOptions.length && i != menuIndex) moveMenu(i - menuIndex);
            return;
        }
        if (group == FEED) {
            if (sheetOpen && explore != null) focusFeed(i);
            return;
        }
        if (group == GRID) {
            if (!sheetOpen || explore != null || i >= others.size()) return;
            sheetNav = -1;
            gridIndex = i;
            retargetGrid(false);
            gridDirty = true;
            click.move();
            return;
        }
        if (sheetOpen && continueMode() && group == Z_TOP && i >= HOME_TAB && i < 3 + lightButtons.size()) {
            focusSheetNav(i);
            return;
        }
        if (sheetOpen || reordering) return;
        switch (group) {
            case Z_DRAWER:
                if (i >= drawerItems.size()) return;
                if (!drawerOpen) openDrawer();
                drawerIndex = i;
                break;
            case WIDGETS:
                if (!widgets().contains(i)) return;
                widgetIndex = i;
                break;
            case Z_TOP:
                if (i == MEDIA && !continueMode()) return;
                if (i != MEDIA && i >= 3 + lightButtons.size() || (i < 3 && !picksMode() && !continueMode())) return;
                if (continueMode() && i == MEDIA && !musicOn()) return;
                if (drawerOpen) closeDrawer();
                topIndex = i;
                if (i < 3 && picksMode()) selectTab(i);
                break;
            case Z_CARDS:
                if (i >= cards.size()) return;
                if (drawerOpen) closeDrawer();
                cardIndex = i;
                break;
            case Z_WIDGET:
                if (!continueMode() || i>=WidgetData.COUNT) return;
                if (drawerOpen) closeDrawer();
                extraIndex=i;
                break;
            case Z_WEATHER:
            case Z_TERAS:
                if (!continueMode() || (group == Z_TERAS ? teras == null : !Prefs.weather())) return;
                if (drawerOpen) closeDrawer();
                break;
            case Z_WATCH:
                if (i >= watching.size()) return;
                if (drawerOpen) closeDrawer();
                watchIndex = i;
                break;
            case Z_SHELF:
                if (i >= shelf.size()) return;
                if (drawerOpen) closeDrawer();
                shelfIndex = i;
                break;
            default:
                return;
        }
        zone = group;
        retarget(false);
        click.move();
    }

    private static String label(List<HomeApps.Item> list, int i) {
        if (i < 0 || i >= list.size() || list.get(i).label == null) return "";
        HomeApps.Item it = list.get(i);
        if (it.kind == HomeApps.BLUETOOTH) {
            return Ui.trf("{name}, {state}", "name", it.label, "state", it.connected ? Ui.tr("Connected") : Ui.tr("Not connected"));
        }
        if (it.kind == HomeApps.HOME_ASSISTANT && it.control != null && it.control.hasOnOff()) {
            return Ui.trf("{name}, {state}", "name", it.label, "state", it.control.on() ? Ui.tr("On") : Ui.tr("Off"));
        }
        return it.label;
    }

    /** A recommendation: title, details and the app that plays it. */
    private static String pickText(Recs.Pick p) {
        if (p == null) return "";
        StringBuilder s = new StringBuilder(p.title == null ? "" : p.title);
        if (p.meta != null && !p.meta.isEmpty()) s.append(", ").append(p.meta);
        String app = Recs.serviceName(p);
        if (app != null && !app.isEmpty()) s.append(". App: ").append(app);
        return s.toString();
    }

    /** The weather card as TalkBack reads it: what it shows, in the same words and units. */
    private String weatherText() {
        StringBuilder s = new StringBuilder(Prefs.city().isEmpty() ? Ui.tr("Weather") : Prefs.city());
        HomeData.Weather wx = data.weather;
        if (Double.isNaN(wx.temp)) return s.append(". ").append(Ui.tr("No weather data right now.")).toString();
        s.append(". ").append(HomeData.degrees(wx.temp)).append(", ").append(wx.summary()).append(". ")
                .append(Ui.trf("High {max}, low {min}.", "max", HomeData.degrees(wx.max), "min", HomeData.degrees(wx.min)));
        if (Prefs.forecast().equals("days") && !wx.days.isEmpty()) {   // as the card: the hours until there are days
            StringBuilder list = new StringBuilder();
            for (int i = 0; i < wx.days.size() && i < 5; i++) {
                // "Monday: High 25°, low 18°; Tuesday: …": the whole day ("Sun" and "Sat" are words of their own), and
                // which number is the high (the sentence's own end dropped).
                String range = Ui.trf("High {max}, low {min}.", "max", HomeData.degrees(wx.dayMax.get(i)),
                        "min", HomeData.degrees(wx.dayMin.get(i))).replaceAll("[.。।]$", "");
                if (i > 0) list.append("; ");
                list.append(HomeData.weekdayName(wx.days.get(i))).append(": ").append(range);
            }
            s.append(' ').append(Ui.trf("Next days: {list}.", "list", list));
        } else if (!wx.hours.isEmpty()) {
            StringBuilder list = new StringBuilder();
            for (int i = 0; i < wx.hours.size() && i < 6; i++) {
                if (i > 0) list.append(", ");
                list.append(HomeData.hour(wx.hours.get(i))).append(' ').append(HomeData.degrees(wx.hourTemp.get(i)));
            }
            s.append(' ').append(Ui.trf("Next hours: {list}.", "list", list));
        }
        if (wx.sunrise != 0) s.append(' ').append(Ui.trf("talkback|Sunrise {time}", "time", Ui.time(wx.sunrise))).append('.');
        if (wx.sunset != 0) s.append(' ').append(Ui.trf("Sunset {time}", "time", Ui.time(wx.sunset))).append('.');
        return s.toString();
    }

    /** The quotes card as TalkBack reads it: each coin with its price and 24 h change. */
    private String quotesText() {
        StringBuilder s = new StringBuilder(Ui.tr("Crypto"));
        String stale = HomeData.staleness(data.pricesAt, 5 * 60_000L);
        s.append(", ").append(stale.isEmpty() ? Ui.tr("24h change") : Ui.trf("quotes|{ago}", "ago", stale)).append('.');
        for (int i : HomeData.active()) {
            s.append(' ').append(HomeData.coinName(i)).append(' ').append(HomeData.coinPrice(i, data.prices[i]));
            if (!Double.isNaN(data.changes[i])) s.append(", ").append(HomeData.change(data.changes[i]));
            s.append('.');
        }
        return s.toString();
    }

    // MARK: - Light design: title, tabs, cards and icon-only buttons

    private void layoutLight() {
        if (lTab == null) return;
        // Text tabs; the focus frame extends 26 px past the text (the first tab's text starts at the margin).
        float pad = 26 * k, tabTop = L_TABBAR_TOP * k, tabBottom = (L_TABBAR_TOP + L_TABBAR_H) * k;
        float x = MARGIN * k - pad;
        for (int i = 0; i < 3; i++) {
            float tw = Math.max(lTabOn.measureText(tabs()[i]), lTab.measureText(tabs()[i]));
            topRects[i].set(x, tabTop, x + tw + 2 * pad, tabBottom);
            snap(topRects[i]);
            x = topRects[i].right + 10 * k;
        }
        float b = L_BUTTON * k, right = CONTENT_R * k, cy = L_BUTTON_CY * k;
        smallClockW = smallClockWidth();
        if (smallClockW > 0) right -= smallClockW + 16 * k;   // the small clock takes the far right
        for (int i = lightButtons.size() - 1; i >= 0; i--) {
            topRects[3 + i].set(right - b, cy - b / 2, right, cy + b / 2);
            right -= b + L_BUTTON_GAP * k;
        }
        if (continueMode()) neo.layout(topRects, lightButtons, k);
        for (HomeApps.Item it : lightButtons) {
            Symbols.warm(getContext(), it.symbol, 27 * k);
            Symbols.warm(getContext(), it.symbol, 27 * k * 1.1f);
        }
        if (Prefs.statusIcons()) {   // at the sizes drawStatusIcon uses: drawing never scales a 150 px PNG down to 25
            for (String name : STATUS_SYMBOLS) {
                Symbols.warm(getContext(), name, Symbols.pointSizeForHeight(getContext(), name, L_STATUS * k * statusScale(name)));
            }
        }
        Symbols.warmWeather(getContext(), 40 * k);
        heroDirty = statusDirty = true;
        layoutCards();
    }

    /** The cards side by side: the one at cardIndex wide, the others tall, sliding as `cardOpen` moves. */
    private void layoutCards() {
        float top = L_CARDS_TOP * k, ch = L_CARD_H * k, g = L_CARD_GAP * k, tall = L_TALL_W * k;
        float wide = (CONTENT_R - MARGIN) * k - 2 * tall - 2 * g, x = MARGIN * k - cardScroll.value * (tall + g);
        for (int i = 0; i < Recs.MAX_CARDS; i++) {
            float w = Math.max(tall * 0.5f, tall + (wide - tall) * cardOpen[i].value);
            cardRects[i].set(x, top, x + w, top + ch);
            snap(cardRects[i]);
            x += w + g;
        }
    }

    /** The three cards of the current tab (Explore, Movies, Shows) and the background taken from the focused one. */
    private void updateCards() {
        cardSlots = Prefs.cards();
        if (!picksMode()) {
            // No picks on screen: no cards, and the plain background behind, or with the clock your photo if there is one.
            if (!cards.isEmpty()) cards = new ArrayList<>();
            boolean own = clockMode() && Photos.homeOn(getContext());
            Backdrop b = own ? Photos.backdrop(getContext(), ownReady) : null;
            if (b != null || !own) showBackdrop(b);
            heroDirty = true;
            return;
        }
        List<Recs.Pick> list = recs.now(TAB_KIND[tab]);
        if (!samePicks(list, cards)) {
            cards = list;
            cardIndex = Math.min(cardIndex, Math.max(0, list.size() - 1));
            if (zone == Z_CARDS && list.isEmpty()) zone = Z_SHELF;
            retarget(false);   // the wide card and the scroll follow the clamped index, whatever has the focus
        }
        // This tab's cards, then the first three of the others (what shows at first): switching tabs is quick, and
        // the images stay under Recs's cap in memory.
        for (Recs.Pick p : list) recs.backdrop(p);
        for (int t = 0; t < TAB_KIND.length; t++) {
            if (t == tab) continue;
            List<Recs.Pick> other = recs.now(TAB_KIND[t]);
            for (int i = 0; i < Math.min(3, other.size()); i++) recs.backdrop(other.get(i));
        }
        // Picks bring their own background; without them (no TMDB key), your photo if there is one.
        boolean own = !picksOn() && Photos.homeOn(getContext());
        Backdrop b = own ? Photos.backdrop(getContext(), ownReady)
                : cards.isEmpty() ? null : pickBackdrop(cards.get(Math.min(cardIndex, cards.size() - 1)));
        if (b != null || (cards.isEmpty() && !own)) showBackdrop(b);
        heroDirty = true;
        spoken.focusMoved();    // new picks under the focused card
    }

    /** Your photo's background is ready (or new photos came in): draw it. */
    private final Runnable ownReady = () -> {
        if (running) updatePicks();
    };

    // MARK: - Continue watching (Settings > Top of the screen)

    /** Picks need a TMDB key: without one, "picks" shows the clock, like "nothing". */
    private boolean picksMode() {
        return topMode.equals(Prefs.TOP_PICKS) && picksOn();
    }

    /** The clock, the date and the weather: nothing at the top, or picks without a TMDB key. */
    private boolean clockMode() {
        return !picksMode() && !continueMode();
    }

    /** The small clock at the top right: only where the big clock isn't (Top of the screen on Clock already reads the time there). */
    private boolean smallClockShowing() {
        return Prefs.cornerClock() && picksMode();
    }

    /** Its width now; 0 while it doesn't show. Measured at layout and on the minute, never while drawing. */
    private float smallClockWidth() {
        if (!smallClockShowing()) return 0;
        float w = lSmallClock.measureText(clockText);
        HomeData.Weather wx = data.weather;
        if (!Prefs.cornerWeather() || !Prefs.weather() || Double.isNaN(wx.temp)) {
            smallTemp = "";
            return w;
        }
        float size = smallSymbolSize();
        smallSymbol = Symbols.weather(wx.code, wx.isDay);
        smallTemp = HomeData.degrees(wx.temp);
        Symbols.warm(getContext(), smallSymbol, size);
        smallSymbolW = Symbols.width(getContext(), smallSymbol, size);
        smallTempW = lSmallClock.measureText(smallTemp);
        return w + smallSymbolW + SMALL_WX_GAP * k + smallTempW + SMALL_WX_SEP * k;
    }

    /** Between the weather symbol and its degrees, and between the degrees and the time. */
    private static final float SMALL_WX_GAP = 8, SMALL_WX_SEP = 22;

    private float smallSymbolSize() {
        return lSmallClock.getTextSize() * 0.95f;
    }

    /** The small clock, with the weather before it when there is some ("☾ 19°  23:55"). */
    private void drawSmallClock(Canvas c, float cy) {
        float x = CONTENT_R * k - smallClockW, base = cy + smallClockCap / 2;
        if (!smallTemp.isEmpty()) {
            Symbols.draw(getContext(), c, smallSymbol, x + smallSymbolW / 2, cy, smallSymbolSize(), lSmallClock.getColor());
            x += smallSymbolW + SMALL_WX_GAP * k;
            c.drawText(smallTemp, x, base, lSmallClock);
            x += smallTempW + SMALL_WX_SEP * k;
        }
        c.drawText(clockText, x, base, lSmallClock);
    }

    private boolean continueMode() {
        return topMode.equals(Prefs.TOP_CONTINUE);
    }

    /** What the top shows now (from reload, off the main thread) and, for Continue Watching, its list. */
    private void setTopContent(String mode, List<WatchNext.Item> list, boolean allowed) {
        if (!hiddenNow.isEmpty()) {
            List<WatchNext.Item> shown = new ArrayList<>(list.size());
            for (WatchNext.Item it : list) if (!hiddenNow.contains(WatchNext.hideKey(it))) shown.add(it);
            list = shown;
        }
        boolean modeChanged = !mode.equals(topMode);
        boolean listChanged = !sameWatching(list, watching);
        // The permission (granted or taken back) and the first read change what an empty row says: redraw for those.
        boolean textChanged = allowed != watchAllowed || !watchLoaded && mode.equals(Prefs.TOP_CONTINUE);
        watchAllowed = allowed;
        if (mode.equals(Prefs.TOP_CONTINUE)) watchLoaded = true;
        if (!modeChanged && !listChanged) {
            if (textChanged) heroDirty = true;
            return;
        }
        topMode = mode;
        if (modeChanged) closeMenu(false);
        watching = list;
        if (modeChanged) {
            layoutLight();
            motionDirty = true;
        }
        watchIndex = Math.min(watchIndex, Math.max(0, list.size() - 1));
        boolean lost = zone == Z_WATCH && list.isEmpty() || !picksMode() && zone == Z_CARDS;
        if (modeChanged || lost) zone = Z_SHELF;
        if (modeChanged) {
            updateCards();
            sky.invalidate();   // the background colour depends on the mode
        }
        retarget(modeChanged);
        heroDirty = true;
    }

    private static boolean sameWatching(List<WatchNext.Item> a, List<WatchNext.Item> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            WatchNext.Item x = a.get(i), y = b.get(i);
            // The episode and the link too: "S2 E6" becoming "S2 E7" keeps the title, often the picture and a 0 position.
            if (!x.pkg.equals(y.pkg) || !x.title.equals(y.title) || !java.util.Objects.equals(x.app,y.app)
                    || x.position != y.position || x.duration != y.duration
                    || !java.util.Objects.equals(x.episode, y.episode) || !java.util.Objects.equals(x.intent, y.intent)
                    || !java.util.Objects.equals(x.picture(), y.picture())) return false;
        }
        return true;
    }

    // Keep focus on the same kind of card when a session starts or Watch Next changes.
    // Pausing does not remove or renumber the music card. Only closing the session does.
    private boolean musicOn() { return showMusic && playing.visible(); }

    private boolean musicFocused() {
        return continueMode() && !sheetOpen && zone == Z_TOP && topIndex == MEDIA;
    }

    private boolean inCarousel() {
        return zone == Z_TERAS || zone == Z_WATCH || zone == Z_WEATHER || zone == Z_WIDGET || zone == Z_TOP && topIndex == MEDIA;
    }

    private NeoPages pages() {
        pagesByCard.update(musicOn(), watching.size());
        return pagesByCard;
    }
    private int firstWatchPage() { return pages().start(NeoPrefs.WATCH); }
    private int widgetAt(int page) { return pages().card(page)-NeoPrefs.EXTRA; }
    private int pageCount() { return pages().count(); }

    private int currentPage() {
        if (!inCarousel()) return 0;
        int id=zone==Z_TERAS?NeoPrefs.CAMERA:zone==Z_WATCH?NeoPrefs.WATCH:zone==Z_WEATHER?NeoPrefs.WEATHER
                :zone==Z_WIDGET?NeoPrefs.EXTRA+extraIndex:NeoPrefs.MUSIC;
        int start=pages().start(id);
        return start<0?0:start+(zone==Z_WATCH?watchIndex:0);
    }

    private int pageZone(int page) {
        switch(pages().card(page)){
            case -1: return -1;
            case NeoPrefs.MUSIC: return Z_TOP;
            case NeoPrefs.CAMERA: return Z_TERAS;
            case NeoPrefs.WATCH: return Z_WATCH;
            case NeoPrefs.WEATHER: return Z_WEATHER;
            default: return Z_WIDGET;
        }
    }

    private void selectPage(int page) {
        zone = pageZone(page);
        if (zone == Z_TOP) topIndex = MEDIA;
        if (zone == Z_WATCH) watchIndex = page - firstWatchPage();
        if (zone == Z_WIDGET) extraIndex = widgetAt(page);
    }

    private String pageName(int page) {
        switch (pageZone(page)) {
            case Z_TOP: return Ui.tr("Music");
            case Z_TERAS: return teras==null?"CCTV":teras.book.size()>1?"CCTV":teras.entry().name;
            case Z_WEATHER: return Ui.tr("Weather");
            case Z_WIDGET: return WidgetData.SHORT[widgetAt(page)];
            default: return WatchCardLayout.shortName(Ui.language,Ui.tr("Continue Watching"));
        }
    }

    private String neoWeather() {
        HomeData.Weather wx = data.weather;
        if (!Prefs.weather() || Double.isNaN(wx.temp)) return null;
        String city = Prefs.city();
        return (city.isEmpty() ? "" : city + "   /   ") + HomeData.degrees(wx.temp) + "  " + wx.summary();
    }

    private void galleryHeader(Canvas c,float visible){
        HomeData.Weather wx=data.weather;
        neo.gallery.header(c,k,clockText,dateText,showTemp && Prefs.weather() && !Double.isNaN(wx.temp)?wx:null,visible);
    }
    private void drawNeoHome(Canvas c) {
        titleRight = 460 * k;
        if(gallery!=null){
            if(!gallery.cinema || controls>0)galleryHeader(c,gallery.cinema?1:controls);
            if(controls<=0)return;
            if(extras.spaceWarning!=null)neo.warning(c,k,extras.spaceWarning);
            int mark=c.save();
            c.translate(GalleryMode.DX*k,GalleryMode.DY*k);
            c.scale(GalleryMode.SCALE,GalleryMode.SCALE);
            if(controls<1)c.saveLayerAlpha(900*k,270*k,1910*k,750*k,Math.round(255*controls));
            drawCarousel(c,data.weather);
            c.restoreToCount(mark);
            return;
        }
        neo.weatherVisual.banner(c,k,data.local,false);
        HomeApps.Item selected = shelfIndex < shelf.size() ? shelf.get(shelfIndex) : null;
        String label = selected == null ? Ui.tr("Apps") : selected.label;
        HomeData.Weather wx = data.weather;
        neo.left(c, k, clockText, dateText, label, tone(NeoHome.INK, NeoHome.PAPER),
                showTemp && Prefs.weather() && !Double.isNaN(wx.temp) ? wx : null);
        if(extras.spaceWarning!=null)neo.warning(c,k,extras.spaceWarning);
        drawCarousel(c,wx);
    }
    private void drawCarousel(Canvas c,HomeData.Weather wx){
        int page = currentPage(), pages = pageCount();
        boolean focused = inCarousel();
        if (pages == 0) {
            if (watchLoaded && showWatch) neo.watch(c,k,null,null,emptyWatchText(),false,0,0);
            return;
        }
        int shown = pageZone(page);
        if (shown == Z_TERAS) {
            neo.teras(c, k, teras, page, pages, focused);
            if(teras.live && teras.overlay.animated() && !runtime.calm() && hasWindowFocus())heroPulse.request(120);
        } else if (shown == Z_TOP) {
            neo.media(c, k, playing.paused ? Ui.tr("Paused") : Ui.tr("Now Playing"), playing.mediaTitle, playing.source, playing.artwork,
                    playing.progress(), focused, true, true, page, pages);
        } else if (shown == Z_WIDGET) {
            neo.widget(c, k, extras, widgetAt(page), page, pages, focused);
        } else if (shown == Z_WEATHER) {
            boolean motion=running && !runtime.calm() && !sheetOpen && !drawerOpen && detailDialog==null
                    && hasWindowFocus() && !MaterialStyle.nothing() && WeatherVisual.moving(wx);
            neo.weather(c,k,wx,page,pages,focused,motion,data.local);
            if(motion)heroPulse.request(NeoPrefs.performance()==NeoPerformance.SAVE?250:125);
        } else {
            WatchNext.Item it = watching.get(page - firstWatchPage());
            Bitmap art = watchArt.get(it.pictureUri, it.pictureKey, it.bannerKey, it.pkg);
            neo.watch(c,k,it,art,null,focused,page,pages);
        }
        if (focused && pages > 1) {
            String action = shown == Z_TOP ? (playing.canToggle() ? (playing.paused ? Ui.tr("OK · Lyrics    Hold · Play") : Ui.tr("OK · Lyrics    Hold · Pause")) : Ui.tr("OK · Lyrics"))
                    : shown == Z_WATCH ? Ui.tr("OK  Resume")
                    : shown == Z_TERAS && teras.failed() ? Ui.tr("OK · Retry")
                    : shown == Z_TERAS && teras.book.size()>1 ? Ui.tr("↑ ↓ Camera    OK Full screen")
                    : shown == Z_TERAS && teras.live ? Ui.tr("OK · Full screen")
                    : shown == Z_WEATHER || shown == Z_WIDGET ? "OK · Detail" : null;
            neo.neighbours(c, k, pageName((page + pages - 1) % pages), pageName((page + 1) % pages),
                    action);
        }
    }

    /** Row order: three tabs and shortcuts, one media carousel, then the favourites. */
    private boolean moveNeo(int dx, int dy) {
        int pages = pageCount();
        if (inCarousel()) {
            if (dy < 0) {
                zone = Z_TOP;
                topIndex = HOME_TAB;
            } else if (dy > 0 || pages == 0) {
                zone = Z_SHELF;
            } else {
                selectPage((currentPage() + pages + dx) % pages);
            }
        } else if (zone == Z_TOP && dx != 0) {
            int next = Math.max(HOME_TAB, Math.min(2 + lightButtons.size(), topIndex + dx));
            if (next == topIndex) return true;
            topIndex = next;
        } else if (zone == Z_TOP && dy < 0) {
            return true;
        } else if (pages > 0) {
            selectPage(0);
        } else if (zone == Z_TOP) {
            zone = Z_SHELF;
        } else {
            zone = Z_TOP;
            topIndex = HOME_TAB;
        }
        retarget(false);
        click.move();
        return true;
    }

    /** A static loading mark. No timer or continuous invalidation while waiting on artwork. */
    private void placeholder(Canvas c, RectF bounds) {
        float x = bounds.centerX(), y = bounds.centerY();
        fill.setColor(tone(Frames.GREY, Frames.MUTED));
        for (int i = -1; i <= 1; i++) {
            float left = x + (i * 24 - 6) * k;
            c.drawRect(left, y - 6 * k, left + 12 * k, y + 6 * k, fill);
        }
    }

    /** Resumes it where you left it (the app's own link); if that link can't be used, the app itself. */
    private void openWatching(WatchNext.Item it) {
        Intent link = it.intent == null ? null : linkIntent(it.intent, it.pkg);
        if (link != null && link.resolveActivity(activity.getPackageManager()) != null) {
            try {
                activity.startActivity(link.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Recent.note(activity, it.pkg);   // the shelf's "Last opened first" counts it too
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                AppLog.w("continue watching link: " + e.getMessage());
            }
        }
        if (!openApp(it)) showToast(Ui.trf("Couldn't open {app}.", "app", appName(it)));
    }

    /**
     * Another app wrote this link (#94's linkIntent, by @GizmoH2o): it only ever opens that app, never ours or a third
     * one, with no selector and no permissions handed along. Null if it can't be used.
     */
    private static Intent linkIntent(String uri, String pkg) {
        if (HomeMode.PKG.equals(pkg)) return null;
        Intent intent;
        try {
            intent = uri.startsWith("intent:") ? Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri));
        } catch (java.net.URISyntaxException | RuntimeException e) {   // a bad launchFlags= throws NumberFormatException
            AppLog.w("continue watching link: " + e.getMessage());
            return null;
        }
        if (intent.getComponent() != null && !intent.getComponent().getPackageName().equals(pkg)) return null;
        intent.setSelector(null);
        intent.setPackage(pkg);
        intent.setFlags(intent.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
        return intent;
    }

    /** The item's app by name, for a toast (its package if the name is unknown). */
    private static String appName(WatchNext.Item it) {
        return it.app != null && !it.app.isEmpty() ? it.app : it.pkg;
    }

    /** The item's app, from its start (guarded like HomeApps.open: a missing or refusing app shows a toast). */
    private boolean openApp(WatchNext.Item it) {
        Intent launch = HomeApps.launchIntent(activity.getPackageManager(), it.pkg);
        if (launch == null) return false;
        try {
            activity.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Recent.note(activity, it.pkg);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            AppLog.w("couldn't open " + it.pkg + ": " + e.getMessage());
            return false;
        }
    }

    // MARK: - Continue Watching: the menu of a held card

    private boolean canHold() {
        return zone == Z_WATCH && !sheetOpen && !drawerOpen && continueMode() && watchIndex < watching.size();
    }

    /** The focused card's menu (held OK, or TalkBack's long click). */
    private void showMenu() {
        if (menuOpen || !canHold() || menuTitlePaint == null) return;
        menuItem = watching.get(watchIndex);
        float width = (MENU_W - 2 * MENU_PAD) * k;
        String title = menuItem.title + (menuItem.episode != null ? " · " + menuItem.episode : "");
        menuTitle = TextUtils.ellipsize(title, new TextPaint(menuTitlePaint), width, TextUtils.TruncateAt.END).toString();
        menuSub = menuItem.app == null ? "" : TextUtils.ellipsize(menuItem.app, new TextPaint(menuSubPaint), width,
                TextUtils.TruncateAt.END).toString();
        menuOptions[0] = Ui.tr("Hide from Continue Watching");
        menuOptions[1] = Ui.tr("Open the app");
        menuOptions[2] = Ui.tr("Cancel");
        layoutMenu();
        menuOpen = true;
        menuIndex = 0;
        menuPick.snap(0);
        menu.target = 1;
        menuLayer.setVisibility(VISIBLE);
        menuLayer.invalidate();
        wake();
        click.open();
        spoken.focusMoved();
    }

    /** The panel, centered on the screen: title, the app's name (if known) and the three options. */
    private void layoutMenu() {
        float rows = (MENU_PAD + 34 + (menuSub.isEmpty() ? 0 : 38) + 32 + 2 * MENU_STEP + MENU_ROW + MENU_INSET) * k;
        float left = (w - MENU_W * k) / 2, top = (h - rows) / 2;
        menuPanel.set(left, top, left + MENU_W * k, top + rows);
        menuOptionsTop = top + (MENU_PAD + 34 + (menuSub.isEmpty() ? 0 : 38) + 32) * k;
    }

    private void menuRow(int i, RectF out) {
        float y = menuOptionsTop + i * MENU_STEP * k;
        out.set(menuPanel.left + MENU_INSET * k, y, menuPanel.right - MENU_INSET * k, y + MENU_ROW * k);
    }

    private void closeMenu(boolean snap) {
        if (!menuOpen && !snap) return;
        boolean was = menuOpen;
        menuOpen = false;
        menu.target = 0;
        if (snap) {
            menu.snap(0);
            menuLayer.setVisibility(INVISIBLE);
        }
        menuLayer.invalidate();
        wake();
        if (was) spoken.focusMoved();
    }

    private boolean menuKey(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) moveMenu(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) moveMenu(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down) {
                    if (e.getRepeatCount() == 0) okDown = true;
                } else {
                    if (okDown && !e.isCanceled() && spoken.keyClick()) pickMenu();
                    okDown = false;
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (down) {
                    if (e.getRepeatCount() == 0) backDown = true;
                } else {
                    if (backDown && !e.isCanceled()) {
                        closeMenu(false);
                        click.move();
                    }
                    backDown = false;
                }
                return true;
            default:
                return false;
        }
    }

    private void moveMenu(int d) {
        int next = Math.max(0, Math.min(menuOptions.length - 1, menuIndex + d));
        if (next == menuIndex) return;
        menuIndex = next;
        menuPick.target = next;
        menuLayer.invalidate();
        wake();
        click.move();
        spoken.focusMoved();
    }

    private void pickMenu() {
        WatchNext.Item it = menuItem;
        int choice = menuIndex;
        closeMenu(false);
        if (it == null) return;
        if (choice == 0) {
            click.open();
            hideWatching(it);
        } else if (choice == 1) {
            click.open();
            if (openApp(it)) return;
            showToast(Ui.trf("Couldn't open {app}.", "app", appName(it)));
        } else {
            click.move();
        }
    }

    /** Remembered (Settings > Home Settings shows it again) and taken off the row now; the focus stays in place. */
    private void hideWatching(WatchNext.Item it) {
        String key = WatchNext.hideKey(it);
        Set<String> hidden = Prefs.watchHidden();
        hidden.add(key);
        Prefs.setWatchHidden(hidden);
        hiddenNow.add(key);
        List<WatchNext.Item> list = new ArrayList<>(watching.size());
        for (WatchNext.Item x : watching) if (!key.equals(WatchNext.hideKey(x))) list.add(x);
        watching = list;
        watchIndex = Math.min(watchIndex, Math.max(0, list.size() - 1));
        if (list.isEmpty() && zone == Z_WATCH) zone = Z_SHELF;
        retarget(false);
        heroDirty = true;
        showToast(Ui.tr("Hidden. Settings > Home Settings shows them again."));
    }

    /** Only while it shows (its layer is invisible otherwise); texts were cut to size when it opened. */
    private void drawMenu(Canvas c) {
        float v = menu.value, a = Ui.clamp(v);
        if (a <= 0.004f) return;
        fill.setShader(null);
        fill.setColor(Ui.alpha(tone(0x38000000, 0x80000000), a));
        c.drawRect(screen, fill);
        float s = 0.92f + 0.08f * v;
        c.save();
        c.scale(s, s, menuPanel.centerX(), menuPanel.centerY());
        frames.panel(c, menuPanel, k, Ui.alpha(surface(), a), Ui.alpha(tone(INK, WHITE), a), Ui.alpha(Frames.BLUE, a));
        float x = menuPanel.left + MENU_PAD * k, y = menuPanel.top + (MENU_PAD + 34) * k;
        menuTitlePaint.setColor(Ui.alpha(tone(L_INK, WHITE), a));
        Frames.line(c, menuTitle, x, y, menuPanel.width() - 2 * MENU_PAD * k, menuTitlePaint);
        if (!menuSub.isEmpty()) {
            menuSubPaint.setColor(Ui.alpha(tone(L_DIM, Frames.MUTED), a));
            Frames.line(c, menuSub, x, y + 38 * k, menuPanel.width() - 2 * MENU_PAD * k, menuSubPaint);
        }
        float pick = menuPick.value;
        menuRow(0, tmp);
        tmp.offset(0, pick * MENU_STEP * k);
        frames.panel(c, tmp, k, Ui.alpha(Frames.YELLOW, a), Ui.alpha(INK, a), Ui.alpha(Frames.BLUE, a));
        int ink = tone(L_INK, WHITE), onFocus = INK;
        for (int i = 0; i < menuOptions.length; i++) {
            menuRow(i, tmp);
            float f = Ui.clamp(1 - Math.abs(pick - i));
            int base = i == 0 ? tone(0xFFD70015, Frames.RED) : ink;   // hiding is the destructive one: red
            menuOptionPaint.setColor(Ui.alpha(blend(base, onFocus, f), a));
            Frames.line(c, menuOptions[i], tmp.left + 28 * k, tmp.centerY() + Ui.halfCap(menuOptionPaint),
                    tmp.width() - 56 * k, menuOptionPaint);
        }
        c.restore();
    }

    private void selectTab(int index) {
        if (index == tab) return;
        tab = index;
        // A tab opens at its first pick, its row at the start: at once, as sliding back would first show the new
        // tab's cards scrolled to where the last tab was.
        cardIndex = 0;
        aim(cardOpen, 0, true);
        cardScroll.snap(0);
        updateCards();
        heroDirty = true;
    }

    /** Keep the selected photo, blur preference and cross-fade. No photo means a solid canvas. */
    private void drawLightSky(Canvas c) {
        long up = SystemClock.uptimeMillis();
        float e = bgFadeAt == 0 ? 1 : fadeEase(bgFadeAt, up);
        boolean fading = bgFadeAt != 0;
        // Drawer open: the background lightens (by day) or darkens (at night), as a filter on the drawing itself.
        android.graphics.ColorFilter v = veil(tone(0.32f, 0.42f) * Ui.clamp(drawer.value), blend(0xFFFFFFFF, 0xFF000000, night));
        if (bgTo == null || (fading && bgFrom == null)) {
            fill.setColorFilter(v);
            fill.setColor(Frames.PAPER);
            if (night == 1) fill.setShader(nightSky);
            c.drawRect(screen, fill);
            if (night > 0 && night < 1) {
                fill.setShader(nightSky);
                fill.setAlpha(Math.round(night * 255));
                c.drawRect(screen, fill);
                fill.setAlpha(255);
            }
            fill.setShader(null);
            fill.setColorFilter(null);
        }
        imagePaint.setColorFilter(v);
        if (fading && bgFrom != null) drawLightImage(c, bgFrom, bgTo == null ? 1 - e : 1);
        if (bgTo != null) drawLightImage(c, bgTo, fading ? e : 1);
        imagePaint.setColorFilter(null);
    }

    private final Paint sharpVeil = new Paint(Paint.DITHER_FLAG);
    private Shader ownDay, ownNight;   // your photo's veils: less toward the right (built with the size)

    /**
     * Background blur off: the photo itself, then white (by day) or near-black (at night) over it, as much as the soft
     * background has mixed in, so the text over it keeps its contrast. The drawer's filter applies to both alike.
     */
    private void drawSharp(Canvas c, Bitmap sharp, boolean own, float alpha) {
        drawImage(c, sharp, alpha);
        sharpVeil.setColorFilter(imagePaint.getColorFilter());
        if (own && ownDay == null) {
            ownDay = ownVeil(0xFFFFFF, Backdrop.DAY, Backdrop.OWN_DAY);
            ownNight = ownVeil(0x0B0B0D, Backdrop.NIGHT, Backdrop.OWN_NIGHT);
        }
        if (night < 0.999f) drawVeil(c, own ? ownDay : null, 0xFFFFFF, own ? 1 : Backdrop.DAY, alpha * (1 - night));
        if (night > 0.001f) drawVeil(c, own ? ownNight : null, 0x0B0B0D, own ? 1 : Backdrop.NIGHT, alpha * night);
        sharpVeil.setColorFilter(null);
        sharpVeil.setShader(null);
    }

    private void drawVeil(Canvas c, Shader shader, int rgb, float amount, float alpha) {
        sharpVeil.setShader(shader);
        sharpVeil.setColor(rgb | Math.round(255 * Ui.clamp(amount * alpha)) << 24);
        c.drawRect(screen, sharpVeil);
    }

    private Shader ownVeil(int rgb, float left, float right) {
        int n = 9;
        int[] colors = new int[n];
        float[] at = new float[n];
        for (int i = 0; i < n; i++) {
            at[i] = Backdrop.EASE_FROM + (Backdrop.EASE_TO - Backdrop.EASE_FROM) * i / (n - 1);
            colors[i] = rgb | Math.round(255 * Backdrop.ease(at[i], left, right)) << 24;
        }
        return new LinearGradient(0, 0, w, 0, colors, at, Shader.TileMode.CLAMP);
    }

    private void drawLightImage(Canvas c, Backdrop b, float alpha) {
        Bitmap sharp = b.sharp;
        if (sharp != null) {
            drawSharp(c, sharp, b.own, alpha);
            return;
        }
        if (night < 0.999f || b.nightImage == null) drawImage(c, b.lightImage, alpha);
        if (night > 0.001f) drawImage(c, b.nightImage, alpha * night);
    }

    private void drawLightTop(Canvas c) {
        applyTone();
        if (continueMode()) {
            drawNeoHome(c);
            return;
        }
        if (clockMode()) {
            titleRight = 0;
            drawClock(c);
            if (HomeData.coinCount() > 0 || playingTab != null) drawQuotes(c);
            return;
        }
        String hello = Ui.tr("For You");
        float width = headerWidth(hello);
        Frames.line(c, hello, MARGIN * k - Ui.leftBearing(lTitle, hello), L_TITLE_BASE * k, width, lTitle);
        titleRight = MARGIN * k + width;
        // The selected category stays underlined when focus moves down to a card.
        float focus = Ui.clamp(topFocus[tab].value);
        for (int i = 0; i < 3; i++) {
            RectF r = topRects[i];
            Paint p = i == tab ? lTabOn : lTab;
            if (i == tab) {
                if (focus > 0.4f) {
                    cell.set(r);
                    cell.offset(0, -3 * k * focus);
                    control(c, cell, focus);
                    p.setColor(INK);
                } else {
                    fill.setColor(tone(Frames.BLUE, Frames.YELLOW));
                    c.drawRect(r.left + 24 * k, r.bottom - 6 * k, r.right - 24 * k, r.bottom, fill);
                }
            }
            c.drawText(tabs()[i], r.centerX() - p.measureText(tabs()[i]) / 2, r.centerY() + Ui.halfCap(p), p);
        }
        layoutCards();
        int top = -1;
        int slots = cardSlots;   // the others aren't drawn: at 3, no card peeks in at the right edge
        for (int i = 0; i < slots; i++) if (cardFocus[i].value > 0.02f && (top < 0 || cardFocus[i].value > cardFocus[top].value)) top = i;
        for (int i = 0; i < slots; i++) if (i != top) drawLightCard(c, i);
        if (top >= 0) drawLightCard(c, top);
        if (HomeData.coinCount() > 0 || playingTab != null) drawQuotes(c);
    }

    private boolean picksOn() {
        return Recs.hasKey(getContext());
    }

    /** Leave room for all six shortcuts, the optional small clock, timer and status icons. */
    private float headerWidth(String title) {
        float right = lightButtons.isEmpty() ? CONTENT_R * k - smallClockW : topRects[3].left;
        if (Prefs.statusIcons()) right -= 175 * k;
        if (!sleepText.isEmpty()) right -= lQuote.measureText(sleepText) + 65 * k;
        return Math.min(lTitle.measureText(title), Math.max(120 * k, right - (MARGIN + 30) * k));
    }

    private void drawClock(Canvas c) {
        float x = MARGIN * k;
        // Keep the user's own photo unobstructed. Otherwise balance the clock with a TV test pattern.
        boolean plain = bgTo == null && bgFrom == null;
        if (plain) frames.testCard(c, k, tone(INK, WHITE));
        float room = (plain ? 1020 : CONTENT_R - MARGIN) * k;
        float dateW = Math.min(room - 48 * k, lDate.measureText(dateText));
        tmp.set(x, (L_DATE_BASE - 46) * k, x + dateW + 48 * k, (L_DATE_BASE + 20) * k);
        frames.panel(c, tmp, k, Frames.PAPER, INK, Frames.BLUE);
        lDate.setColor(INK);
        Frames.line(c, dateText, x + 24 * k, L_DATE_BASE * k, dateW, lDate);
        Frames.line(c, clockText, x - Ui.leftBearing(lClock, clockText), L_CLOCK_BASE * k, room, lClock);
        HomeData.Weather wx = data.weather;
        if (!Prefs.weather() || Double.isNaN(wx.temp)) return;
        if (data.weatherRevision != weatherLineAt || Prefs.version != weatherLinePrefs || !Ui.language.equals(weatherLineLanguage)) {
            weatherLineAt = data.weatherRevision;
            weatherLinePrefs = Prefs.version;
            weatherLineLanguage = Ui.language;
            weatherLine = HomeData.degrees(wx.temp) + "  " + wx.summary() + "   "
                    + HomeData.highLow(wx, "  ");
        }
        float size = 40 * k, base = L_WEATHER_BASE * k;
        String symbol = Symbols.weather(wx.code, wx.isDay);
        float sw = Symbols.width(getContext(), symbol, size);
        Symbols.draw(getContext(), c, symbol, x + sw / 2, base - Ui.halfCap(lWeather), size, lWeather.getColor());
        Frames.line(c, weatherLine, x + sw + 16 * k, base, room - sw - 16 * k, lWeather);
    }

    /** Only the image grows. Titles and the metadata below it keep their baselines. */
    private void drawLightCard(Canvas c, int i) {
        RectF base = cardRects[i];
        if (base.right < -bleed || base.left > getWidth() + bleed) return;   // slid off screen
        Recs.Pick p = i < cards.size() ? cards.get(i) : null;
        float v = cardFocus[i].value, f = Ui.clamp(v), s = 1 + 0.032f * v;
        float bw = base.width(), bh = base.height(), r0 = Frames.RADIUS * k;
        float cx = base.centerX(), cy = base.centerY() - 6 * k * v;
        cell.set(cx - bw * s / 2, cy - bh * s / 2, cx + bw * s / 2, cy + bh * s / 2);
        float r = r0 * s;
        frames.media(c, cell, k, f, false, edge(), 1);
        Backdrop b = p == null ? null : recs.backdrop(p);
        Bitmap img = b == null ? null : b.wide;
        Recs.Poster poster = recs.poster(p);
        float open = Ui.clamp(cardOpen[i].value);
        if (poster != null) {   // narrow: the poster; as the card widens the backdrop fades in over it
            float back = img == null ? 0 : Ui.clamp((open - 0.1f) / 0.6f);
            if (back < 0.999f) coverImage(c, poster.bitmap, poster.shader, cell, r, 1);   // not once the backdrop covers it
            if (back > 0.001f) coverImage(c, img, b.wideShader, cell, r, back);
        } else if (img != null) {
            coverImage(c, img, b.wideShader, cell, r, 1);
        } else {
            fill.setShader(null);
            fill.setColor(tone(Frames.STONE, Frames.RAISED));
            c.drawRoundRect(cell, r, r, fill);
            placeholder(c, cell);
        }
        frames.outline(c, cell, k, f > 0.08f ? INK : edge());
        // The cards peeking in at the sides show only their image: their text would start off screen.
        if (p == null || base.left < 0 || base.left > (CONTENT_R - 100) * k) return;
        fitPaint.set(lCardTitle);
        c.drawText(TextUtils.ellipsize(p.title, fitPaint, bw, TextUtils.TruncateAt.END).toString(), base.left, base.bottom + 46 * k, lCardTitle);
        if (open > 0.02f && p.meta != null && !p.meta.isEmpty()) {
            fitPaint.set(lCardMeta);
            int a = lCardMeta.getAlpha();
            lCardMeta.setAlpha(Math.round(a * open));
            c.drawText(TextUtils.ellipsize(p.meta, fitPaint, bw, TextUtils.TruncateAt.END).toString(), base.left, base.bottom + 80 * k, lCardMeta);
            lCardMeta.setAlpha(a);
        }
        // A narrow card shows only its title: why it's there (Trakt's "Up next: S2 E5") goes under it, fading into the
        // whole meta (which starts with it) as the card widens.
        if (open < 0.98f && p.tag != null) {
            fitPaint.set(lCardMeta);
            int a = lCardMeta.getAlpha();
            lCardMeta.setAlpha(Math.round(a * (1 - open)));
            c.drawText(TextUtils.ellipsize(p.tag, fitPaint, bw, TextUtils.TruncateAt.END).toString(), base.left, base.bottom + 80 * k, lCardMeta);
            lCardMeta.setAlpha(a);
        }
    }

    /** Icon buttons reveal their names on focus. */
    private void drawNeoButtons(Canvas c, boolean apps) {
        int focus = apps ? sheetNav : zone == Z_TOP && topIndex != MEDIA ? topIndex : -1;
        int active = apps ? (explore == null ? APPS_TAB : EXPLORE_TAB) : HOME_TAB;
        for (int i = HOME_TAB; i < 3 + lightButtons.size(); i++) {
            HomeApps.Item item = i < 3 ? null : lightButtons.get(i - 3);
            c.save();
            if (i >= 3) c.translate(topSlide[i - 3].value, 0);
            neo.button(c, k, topRects[i], i, item, focus < 0 && i == active, focus == i);
            c.restore();
        }
        if(gallery!=null){
            drawStatusIcons(c,topRects[HOME_TAB].left-28*k,Color.WHITE);
            if(!sleepText.isEmpty())c.drawText(sleepText,780*k,199*k,lQuote);
            return;
        }
        float right = Math.min(774 * k, topRects[HOME_TAB].left - 30 * k);
        drawStatusIcons(c, right, MaterialStyle.enabled()?neo.ink():apps ? neo.palette().text : tone(L_INK, 0xEBFFFFFF));
        if (!sleepText.isEmpty()) c.drawText(sleepText, 540 * k, 206 * k, lQuote);
    }

    private void drawLightButtons(Canvas c) {
        applyTone();
        if (continueMode()) {
            drawNeoButtons(c, false);
            return;
        }
        for (int slot = 0; slot < lightButtons.size(); slot++) {
            int i = slot;
            // The lifted button passes over its neighbors while they exchange places.
            if (reorderTop && liftIndex >= 0 && liftIndex < lightButtons.size()) {
                if (slot == lightButtons.size() - 1) i = liftIndex;
                else if (slot >= liftIndex) i = slot + 1;
            }
            HomeApps.Item it = lightButtons.get(i);
            RectF r = topRects[3 + i];
            float lift = reorderTop && i == liftIndex ? Math.max(0, moveLift.value) : 0;
            float dx = topSlide[i].value;
            boolean transform = dx != 0 || lift > 0.001f;
            if (transform) {
                c.save();
                c.translate(dx, -6 * k * lift);
                if (lift > 0.001f) c.rotate(wiggle * lift, r.centerX(), r.centerY());
            }
            float f = Ui.clamp(topFocus[3 + i].value), s = 1 + 0.065f * f + LIFT_GROW * lift, rad = r.width() / 2 * s;
            cell.set(r.centerX() - rad, r.centerY() - rad, r.centerX() + rad, r.centerY() + rad);
            control(c, cell, f);
            Symbols.draw(getContext(), c, it.symbol, cell.centerX(), cell.centerY(), 27 * k * s,
                    f > 0.4f ? INK : tone(L_INK, WHITE));
            if (f > 0.01f) {
                String label = it.label;
                float half = lTip.measureText(label) / 2;
                float x = Math.min(r.centerX(), CONTENT_R * k - half);
                lTip.setAlpha(Math.round(255 * f));
                c.drawText(label, x, r.bottom + (40 + 4 * f) * k, lTip);
            }
            if (transform) c.restore();
        }
        float cy = L_BUTTON_CY * k;
        if (smallClockW > 0) drawSmallClock(c, cy);
        // From right to left: clock, buttons, optional countdown, then device status.
        float right = (lightButtons.isEmpty() ? CONTENT_R * k - smallClockW : topRects[3].left) - 28 * k;
        if (!sleepText.isEmpty()) {
            float tw = lQuote.measureText(sleepText), size = lQuote.getTextSize();
            c.drawText(sleepText, right - tw, cy + Ui.halfCap(lQuote), lQuote);
            Symbols.draw(getContext(), c, "bedtime", right - tw - size * 0.9f, cy, size, lQuote.getColor());
            right -= tw + 65 * k;
        }
        drawStatusIcons(c, right);
    }

    private void drawStatusIcons(Canvas c, float x) {
        drawStatusIcons(c, x, tone(L_INK, 0xEBFFFFFF));
    }

    private void drawStatusIcons(Canvas c, float x, int ink) {
        if (!Prefs.statusIcons()) return;
        float height = L_STATUS * k, gap = L_STATUS_GAP * k;
        int color = Ui.alpha(ink, 0.85f);
        if (network != 0) x = drawStatusIcon(c, network == 2 ? "ethernet" : "wifi", x, height, gap, color);
        if (bluetoothConnected) x = drawStatusIcon(c, "bluetooth", x, height, gap, color);
        if (usbConnected) drawStatusIcon(c, "usb", x, height, gap, color);
    }

    /** Narrow symbols need a little more height to look as big as wide ones. */
    private static float statusScale(String name) {
        if ("bluetooth".equals(name)) return 1.18f;
        if ("usb".equals(name)) return 1.3f;
        return 1;
    }

    /** Pack icons toward the left, leaving the network indicator closest to the buttons. */
    private float drawStatusIcon(Canvas c, String name, float right, float height, float gap, int color) {
        float size = Symbols.pointSizeForHeight(getContext(), name, height * statusScale(name));
        float width = Symbols.width(getContext(), name, size);
        Symbols.draw(getContext(), c, name, right - width / 2, L_BUTTON_CY * k, size, color);
        return right - width - gap;
    }

    private boolean moveLight(int dx, int dy) {
        if (continueMode() && (zone == Z_TOP || inCarousel() || zone == Z_SHELF && dy < 0)) {
            return moveNeo(dx, dy);
        }
        switch (zone) {
            case Z_SHELF:
                // Up from an empty shelf too: move()'s older zones (the hero, the corner capsule) aren't drawn any more.
                if (dy >= 0) return false;
                if (!picksMode()) {
                    if (!lightButtons.isEmpty()) {
                        zone = Z_TOP;
                        topIndex = 3;
                    } else {
                        return true;
                    }
                    break;
                }
                if (cards.isEmpty()) {
                    if (!picksOn() && lightButtons.isEmpty()) return true;   // no tabs and no buttons above
                    zone = Z_TOP;
                    topIndex = picksMode() ? tab : 3;
                } else {
                    zone = Z_CARDS;
                    cardIndex = nearest(cardRects, cards.size(), shelf.isEmpty() ? w / 2f : tileRects[shelfIndex].centerX());
                }
                break;
            case Z_CARDS:
                if (dx != 0) {
                    int next = Math.max(0, Math.min(cards.size() - 1, cardIndex + dx));
                    if (next == cardIndex) return true;
                    cardIndex = next;
                } else if (dy < 0) {
                    zone = Z_TOP;
                    topIndex = tab;     // as on Apple TV: moving up to the tabs focuses the selected tab
                } else {
                    zone = Z_SHELF;
                    if (!shelf.isEmpty()) shelfIndex = nearest(tileRects, tileRects.length, cardRects[cardIndex].centerX());
                }
                break;
            case Z_TOP:
                if (dx != 0 && !picksMode() && topIndex + dx < 3) return true;   // no tabs to the left
                if (dy > 0 && !picksMode()) {
                    zone = Z_SHELF;
                    break;
                }
                if (dx != 0) {
                    int next = Math.max(picksMode() ? 0 : 3, Math.min(2 + lightButtons.size(), topIndex + dx));
                    if (next == topIndex) return true;
                    topIndex = next;
                    if (topIndex < 3) selectTab(topIndex);   // like Apple TV tabs: focusing a tab selects it
                } else if (dy > 0) {
                    if (cards.isEmpty()) {
                        zone = Z_SHELF;
                    } else {
                        zone = Z_CARDS;
                        cardIndex = nearest(cardRects, cards.size(), topRects[topIndex].centerX());
                    }
                } else if (topIndex < 3 && !lightButtons.isEmpty()) {
                    topIndex = 3;   // up from the tabs reaches the corner buttons without walking the row
                } else {
                    return true;
                }
                break;
            default:
                return false;
        }
        retarget(false);
        click.move();
        return true;
    }

    private static int nearest(RectF[] rects, int count, float x) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < Math.min(count, rects.length); i++) {
            float d = Math.abs(rects[i].centerX() - x);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }

    // MARK: - Helpers

    /** Rounds a shape's edges to whole pixels (crisp at rest; a scale animation moves them again). */
    private static void snap(RectF r) {
        r.set(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom));
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Ui.clamp((x - e0) / (e1 - e0));
        return t * t * (3 - 2 * t);
    }

    private static int blend(int a, int b, float f) {
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (Math.round(aa + (ba - aa) * f) << 24) | (Math.round(ar + (br - ar) * f) << 16)
                | (Math.round(ag + (bg - ag) * f) << 8) | Math.round(ab + (bb - ab) * f);
    }
}
