package app.seirama.tv;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;

/** Private, local setup. Neither credentials nor stream addresses are passed in intents. */
public final class TerasActivity extends Activity {
    private static final int INK = NeoHome.INK, PAPER = NeoHome.PAPER, SUN = NeoHome.SUN;
    private float k;
    private boolean http;
    private EditText title,address,port,user,password;
    private TextView status,action;
    private CameraBook.Entry old;
    private int icon;
    private volatile boolean gone;
    private boolean busy;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Ui.init(this);
        k = getResources().getDisplayMetrics().widthPixels / 1920f;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        boolean light=MaterialStyle.neoLight();
        scroll.setBackgroundColor(MaterialStyle.enabled()?MaterialPalette.base(MaterialStyle.accent(),!light):light?NeoPalette.LIGHT.background:0xFF19191F);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(px(80),px(55),px(80),px(55));
        scroll.addView(row);
        LinearLayout left = column(), right = column();
        row.addView(left, px(720), -2);
        row.addView(right, px(820), -2);
        TextView badge = text("  CCTV   /   ONVIF  ", 30, INK);
        if(MaterialStyle.enabled())badge.setBackground(MaterialStyle.rounded(MaterialStyle.accent(),px(30)));
        else badge.setBackgroundColor(SUN);
        badge.setPadding(px(11),px(11),px(11),px(11));
        if(!MaterialStyle.enabled())badge.setRotation(-2);
        add(left, badge, -2, 0);
        CameraBook book=TerasCamera.book(this);
        if(book.unreadable){finish();return;}
        int pos=book.index(getIntent().getStringExtra("id"));
        old=pos>=0?book.get(pos):null;
        icon=old==null?0:old.icon;
        URI endpoint=URI.create(old==null?"":old.url);
        http="http".equals(endpoint.getScheme());
        add(left,text(old==null?Ui.tr("Add camera"):Ui.tr("Edit camera"),66,light?INK:PAPER),-1,28);
        add(left,text(Ui.tr("Local ONVIF  ·  Muted"),34,light?INK:PAPER),-1,12);
        add(left,text(Ui.tr("HTTPS requires a trusted certificate. HTTP is limited to cameras on this local network. Accounts are stored on this TV."),29,light?INK:PAPER),-1,32);
        TextView protocol=button(http?Ui.tr("ONVIF   ·   Local HTTP"):"ONVIF   ·   HTTPS",v->{
            if(busy)return;
            if(http){
                http=false;((TextView)v).setText("ONVIF   ·   HTTPS");
                if("80".contentEquals(port.getText()))port.setText("443");
                return;
            }
            ThemeDialogs.builder(this).setTitle(Ui.tr("Use local HTTP?"))
                .setMessage(Ui.tr("HTTP traffic is unencrypted. Use a trusted network. RTSP video may also be unencrypted."))
                .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Use HTTP"),(d,i)->{
                    http=true;((TextView)v).setText(Ui.tr("ONVIF   ·   Local HTTP"));
                    if("443".contentEquals(port.getText()))port.setText("80");
                }).show();
        });
        add(left,protocol,-1,24);
        if(old!=null)add(left,text(Ui.tr("Leave both account fields empty to keep the account at the same address."),28,light?INK:PAPER),-1,24);
        right.setBackground(box(PAPER, INK));
        right.setPadding(px(48),px(32),px(48),px(34));
        title=field(Ui.tr("Camera name"),false);
        title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        address=field(Ui.tr("Local camera IP"),false);
        port=field(Ui.tr("ONVIF port"),false);
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        if(old!=null){title.setText(old.name);address.setText(endpoint.getHost());}
        port.setText(String.valueOf(endpoint.getPort()<0?443:endpoint.getPort()));
        user=field(Ui.tr("ONVIF username"),false);
        password=field(Ui.tr("ONVIF password"),true);
        add(right,title,-1,0);
        TextView iconButton=button(Ui.tr("Icon   ·   ")+CameraBook.ICON_NAMES[icon],v->{
            if(busy)return;
            SettingsPage.builder(this).setTitle(Ui.tr("Camera icon")).setSingleChoiceItems(CameraBook.ICON_NAMES,icon,(d,i)->{
                icon=i;((TextView)v).setText(Ui.tr("Icon   ·   ")+CameraBook.ICON_NAMES[i]);d.dismiss();
            }).setNegativeButton(Ui.tr("Cancel"),null).show();
        });
        add(right,iconButton,-1,12);
        add(right,text(Ui.tr("IP address"),24,INK),-1,14);
        add(right,address,-1,6);
        add(right,text(Ui.tr("ONVIF port"),24,INK),-1,14);
        add(right,port,-1,6);
        add(right,user,-1,14);
        add(right,password,-1,14);
        action=button(old==null?Ui.tr("Connect and save"):Ui.tr("Save"),v->connect());
        add(right,action,-1,18);
        status=text(Ui.tr("New credentials are checked before saving."),25,0xFF494954);
        add(right,status,-1,18);
        TextView guide=button(CameraGuide.label(),v->{if(!busy)CameraGuide.show(this);});
        guide.setId(View.generateViewId());
        action.setId(View.generateViewId());
        action.setNextFocusDownId(guide.getId());
        guide.setNextFocusUpId(action.getId());
        add(right,guide,-1,18);
        setContentView(scroll);
        title.requestFocus();
        password.setOnEditorActionListener((v, id, e) -> {
            if (id != EditorInfo.IME_ACTION_DONE) return false;
            action.requestFocus();
            return true;
        });
    }

    private void connect() {
        if(busy)return;
        String name=title.getText().toString().trim(),login=user.getText().toString().trim(),pass=password.getText().toString();
        if(name.isEmpty()){status.setText(Ui.tr("Enter a camera name."));title.requestFocus();return;}
        String url;
        try{url=CameraBook.cameraUrl(http?"http":"https",address.getText().toString().trim(),port.getText().toString().trim());}
        catch(IllegalArgumentException e){status.setText(e.getMessage());return;}
        String id=old==null?"cam_"+java.util.UUID.randomUUID():old.id;
        CameraBook.Entry entry=new CameraBook.Entry(id,name,url,icon);
        CameraBook book=TerasCamera.book(this);
        for(CameraBook.Entry other:book.items)if(!id.equals(other.id) && other.url.equals(url)){
            status.setText(Ui.tr("This camera address is already used by ")+other.name+".");return;
        }
        if(old!=null && old.url.equals(url) && login.isEmpty() && pass.isEmpty()){
            book.put(entry);TerasCamera.update(this,book);finish();return;
        }
        if(login.isEmpty() || pass.isEmpty() || login.contains("\n")){
            status.setText(Ui.tr("Enter the ONVIF username and password for this address."));
            (login.isEmpty()?user:password).requestFocus();return;
        }
        busy=true;
        action.setText(Ui.tr("Checking camera…"));
        status.setText(Ui.tr("Connecting over the local network."));
        TerasCamera account=new TerasCamera(entry,login,pass);
        TerasView.IO.execute(()->{
            boolean verified=false;
            try{
                account.stream(true);verified=true;
                if(gone)return;
                account.save(this);
                runOnUiThread(()->{if(!gone){CameraMenu.status.put(id,Ui.tr("ONVIF OK · Video untested"));
                    if(old==null){
                        Prefs.store().edit().remove("setupNoCamera").putBoolean("neoCard"+NeoPrefs.CAMERA,true).apply();Prefs.changed();
                        SettingsPage.builder(this).setTitle(Ui.tr("ONVIF connected"))
                            .setMessage(Ui.tr("Account saved. Open a muted preview to test the video?"))
                            .setNegativeButton(Ui.tr("Done"),(d,i)->finish())
                            .setPositiveButton(Ui.tr("launcher|Preview"),(d,i)->{CameraWallActivity.open(this,id,CameraWallActivity.SINGLE);finish();})
                            .setOnCancelListener(d->finish()).show();
                    }else finish();}});
            }catch(Exception ex){
                String msg=verified?Ui.tr("The TV could not save the account."):ex instanceof TerasCamera.Denied?Ui.tr("Account rejected. Check the ONVIF account."):
                        Ui.tr("Camera unreachable. Check the IP and ONVIF port.");
                runOnUiThread(()->{if(!gone){busy=false;action.setText(Ui.tr("Try again"));status.setText(msg);}});
            }
        });
    }

    @Override public void onBackPressed(){
        gone=true;
        super.onBackPressed();
    }
    @Override protected void onDestroy() {
        gone = true;
        if (password != null) password.setText("");
        super.onDestroy();
    }

    private int px(float v) { return Math.round(v * k); }
    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    private void add(LinearLayout parent, TextView child, int w, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
        lp.topMargin = px(top);
        parent.addView(child, lp);
    }
    private GradientDrawable box(int color, int border) {
        ThemeDesign style=MaterialStyle.design();
        if(style.material){
            int a=MaterialStyle.accent();
            int f=color==INK?style.emphasis(a):color==0xFFFFED9D?a:
                    color==0xFFFFFFFF?color:style.panel(color,a);
            return MaterialStyle.rounded(f,px((int)(color==PAPER?MaterialStyle.radius():style.control)));
        }
        GradientDrawable d = new GradientDrawable();
        d.setColor(MaterialStyle.neoPalette().face(color));
        d.setStroke(px(6), border);
        d.setCornerRadius(px(14));
        return d;
    }
    private TextView text(String s, int size, int color) {
        TextView v = new TextView(this);
        v.setText(s.startsWith("OK ")?ArrowIcons.spans(s):s);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        v.setTypeface(size < 30 ? Ui.medium : MaterialStyle.heading());
        return v;
    }
    private TextView button(String s, View.OnClickListener listener) {
        TextView v = text(s, 32, PAPER);
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        if(MaterialStyle.enabled())v.setDefaultFocusHighlightEnabled(false);
        v.setPadding(px(12),px(20),px(12),px(20));
        v.setBackground(box(INK, INK));
        v.setOnFocusChangeListener((b, f) -> {
            v.setTextColor(f ? INK : PAPER);
            b.setBackground(box(f ? SUN : INK, INK));
        });
        v.setOnClickListener(listener);
        return v;
    }
    private EditText field(String hint, boolean secret) {
        EditText v = new EditText(this);
        v.setSingleLine();
        v.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_VARIATION_NORMAL));
        v.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | (secret ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT));
        v.setSaveEnabled(false);
        v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        v.setHint(hint);
        v.setTextColor(INK);
        v.setHintTextColor(0xFF585865);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(32));
        v.setPadding(px(24),px(20),px(24),px(20));
        v.setBackground(box(0xFFFFFFFF, INK));
        v.setOnFocusChangeListener((b, f) -> b.setBackground(box(f ? 0xFFFFED9D : 0xFFFFFFFF, f ? 0xFF5944C8 : INK)));
        return v;
    }
}
