package app.seirama.tv;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

/** An in-activity settings panel. The system keyboard and permission prompts remain native. */
final class SettingsPage extends FrameLayout implements DialogInterface {
    private final Activity owner;
    private final NeoSettings chrome;
    private final boolean material=MaterialStyle.enabled(), dark=MaterialStyle.dark();
    private final int seed=MaterialStyle.accent();
    private final int ink=NeoHome.INK,focus=material?seed:NeoHome.SUN;
    private final int fg=material?MaterialPalette.text(seed,dark):ink;
    private final int surface=material?MaterialPalette.surface(seed,dark):MaterialStyle.neoPalette().card;
    private final int idle=material?MaterialPalette.mix(surface,MaterialPalette.base(seed,dark),.49f):surface;
    private final int accent=material?MaterialPalette.primary(seed,dark):ink;
    private final float k;
    private String title="",message="",parent;
    private String[] items;
    private int current=-1;
    private int[] palette;
    private boolean[] checked;
    private DialogInterface.OnClickListener item;
    private DialogInterface.OnMultiChoiceClickListener multi;
    private DialogInterface.OnCancelListener cancel;
    private DialogInterface.OnDismissListener closed;
    private final Map<Integer,Button> buttons=new LinkedHashMap<>();
    private final Map<Integer,DialogInterface.OnClickListener> callbacks=new HashMap<>();
    private EditText input;
    private ListView list;
    private View panel, illustration;
    private boolean retain, reading, dashboard;
    SettingsPage inSection(String name){parent+="  ›  "+name;return this;}
    SettingsPage submenu(String[] labels,DialogInterface.OnClickListener listener){
        retain=true;return setItems(labels,listener);
    }
    SettingsPage panel(View view){panel=view;return this;}
    SettingsPage dashboard(View view){dashboard=true;return panel(view);}
    SettingsPage illustration(View view){illustration=view;return this;}
    SettingsPage article(String text){reading=true;return setMessage(text);}
    int foreground(){return fg;}
    int pixels(int size){return px(size);}
    private TextView body,description;
    private View oldFocus,under;
    private int oldAccess;
    private boolean shown,secure;
    private static final WeakHashMap<Activity,LinkedHashMap<String,int[]>> positions=new WeakHashMap<>();

    static SettingsPage builder(Context c){return new SettingsPage((Activity)c);}
    static boolean active(Activity a){
        ViewGroup root=a.findViewById(android.R.id.content);
        return root!=null && root.getChildCount()>0 && root.getChildAt(root.getChildCount()-1) instanceof SettingsPage;
    }
    private SettingsPage(Activity a){
        super(a);owner=a;
        android.util.DisplayMetrics dm=a.getResources().getDisplayMetrics();
        k=Math.min(dm.widthPixels/1920f,dm.heightPixels/1080f);
        NeoSettings root=a instanceof SettingsActivity?((SettingsActivity)a).pageRoot():null;
        int section=root!=null?root.category:a instanceof SetupActivity?((SetupActivity)a).pageSection():NeoSettings.CAMERA;
        chrome=new NeoSettings(a,section);
        parent=root!=null?root.path():a instanceof SetupActivity?((SetupActivity)a).pagePath():chrome.path();
        setClickable(true);setWillNotDraw(false);setFocusable(true);
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        setBackgroundColor(material?MaterialPalette.base(seed,dark):MaterialStyle.neoPalette().background);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private int px(int n){return Math.round(k*n);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        chrome.drawPage(c,k,parent,title);
    }
    SettingsPage setTitle(CharSequence value){title=value.toString();setContentDescription(title);invalidate();return this;}
    SettingsPage setMessage(CharSequence value){message=value.toString();if(body!=null){body.setText(message);((ScrollView)body.getParent()).scrollTo(0,0);}return this;}
    SettingsPage setView(EditText field){input=field;return this;}
    SettingsPage colors(int[] values){palette=values;return this;}
    SettingsPage setItems(String[] labels,DialogInterface.OnClickListener listener){items=labels;item=listener;return this;}
    SettingsPage setSingleChoiceItems(String[] labels,int selected,DialogInterface.OnClickListener listener){
        current=selected;return setItems(labels,listener);
    }
    SettingsPage setMultiChoiceItems(String[] labels,boolean[] selected,DialogInterface.OnMultiChoiceClickListener listener){
        checked=selected;items=labels;multi=listener;return this;
    }
    SettingsPage setOnCancelListener(DialogInterface.OnCancelListener listener){cancel=listener;return this;}
    SettingsPage setOnDismissListener(DialogInterface.OnDismissListener listener){closed=listener;return this;}
    SettingsPage setPositiveButton(int id,DialogInterface.OnClickListener listener){return setPositiveButton(owner.getString(id),listener);}
    SettingsPage setPositiveButton(CharSequence name,DialogInterface.OnClickListener listener){return button(-1,name,listener);}
    SettingsPage setNegativeButton(CharSequence name,DialogInterface.OnClickListener listener){return button(-2,name,listener);}
    SettingsPage setNeutralButton(CharSequence name,DialogInterface.OnClickListener listener){return button(-3,name,listener);}
    private SettingsPage button(int id,CharSequence label,DialogInterface.OnClickListener listener){
        Button b=new Button(owner);b.setAllCaps(false);b.setText(label);b.setTypeface(Ui.medium);
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(28));b.setPadding(px(10),0,px(10),0);
        b.setMaxLines(2);b.setEllipsize(TextUtils.TruncateAt.END);
        b.setOnFocusChangeListener((v,on)->paint(b,on));paint(b,false);
        b.setOnClickListener(v->accept(listener,id));
        buttons.put(id,b);callbacks.put(id,listener);return this;
    }
    private void accept(DialogInterface.OnClickListener listener,int which){
        if(!shown)return;
        dismiss();
        if(listener!=null)listener.onClick(this,which);
    }
    Button getButton(int id){return buttons.get(id);}
    ListView getListView(){return list;}
    boolean isShowing(){return shown && isAttachedToWindow() && !owner.isFinishing() && !owner.isDestroyed();}
    private void paint(TextView v,boolean selected){
        v.setTextColor(selected?ink:fg);
        GradientDrawable d=MaterialStyle.rounded(selected?focus:idle,material?MaterialStyle.design().control*k:0);
        if(!material && selected)d.setStroke(Math.max(1,px(4)),ink);
        v.setBackground(d);
    }
    private TextView text(int size){
        TextView v=new TextView(owner);v.setTypeface(Ui.medium);v.setTextColor(fg);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));v.setIncludeFontPadding(false);
        return v;
    }
    private void place(View child,int x,int y,int w,int h){
        LayoutParams lp=new LayoutParams(px(w),px(h));lp.leftMargin=px(x);lp.topMargin=px(y);addView(child,lp);
    }
    private String positionKey(){return parent+"\n"+title;}
    private void select(int at){
        if(at<0 || at>=items.length)return;
        description.setText((at+1)+" / "+items.length+"     "+items[at]);
    }
    private void makeList(){
        list=new ListView(owner);
        list.setDivider(null);list.setDividerHeight(px(14));list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setCacheColorHint(Color.TRANSPARENT);list.setVerticalScrollBarEnabled(true);
        list.setChoiceMode(multi!=null?ListView.CHOICE_MODE_MULTIPLE:ListView.CHOICE_MODE_NONE);
        description=text(25);description.setMaxLines(1);description.setEllipsize(TextUtils.TruncateAt.END);
        place(description,737,878,1040,46);
        class Cell extends TextView {
            Cell(){super(owner);setSingleLine();setGravity(Gravity.CENTER_VERTICAL);setTypeface(Ui.medium);
                setEllipsize(TextUtils.TruncateAt.END);setPadding(px(30),0,px(30),0);
                setTextSize(TypedValue.COMPLEX_UNIT_PX,px(32));setLayoutParams(new AbsListView.LayoutParams(-1,px(73)));
            }
            @Override public void setSelected(boolean s){if(s!=isSelected() || getBackground()==null){super.setSelected(s);paint(this,s);}}
        }
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return items.length;}
            public String getItem(int i){return items[i];}
            public long getItemId(int i){return i;}
            public View getView(int i,View convert,ViewGroup group){
                Cell cell=convert instanceof Cell?(Cell)convert:new Cell();
                boolean mark=checked!=null?checked[i]:i==current;
                cell.setText((mark?"✓    ":checked!=null?"○    ":"")+items[i]);
                cell.setSelected(list.hasFocus() && list.getSelectedItemPosition()==i);
                if(palette!=null && i<palette.length){
                    GradientDrawable chip=MaterialStyle.rounded(palette[i]==0?seed:palette[i],px(20));
                    chip.setBounds(0,0,px(38),px(38));chip.setStroke(Math.max(1,px(2)),ink);
                    cell.setCompoundDrawablePadding(px(22));cell.setCompoundDrawables(chip,null,null,null);
                }
                return cell;
            }
        });
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> v,View row,int pos,long id){select(pos);}
        });
        list.setOnItemClickListener((v,row,i,id)->{
            if(retain){if(shown)item.onClick(this,i);return;}
            if(multi==null){accept(item,i);return;}
            checked[i]=!checked[i];multi.onClick(this,i,checked[i]);list.invalidateViews();
        });
        place(list,717,267,1090,600);
    }
    SettingsPage show(){
        if(shown || owner.isDestroyed() || owner.isFinishing())return this;
        ViewGroup root=owner.findViewById(android.R.id.content);
        oldFocus=owner.getCurrentFocus();
        if(root.getChildCount()>0){
            under=root.getChildAt(root.getChildCount()-1);
            oldAccess=under.getImportantForAccessibility();
            under.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        if(dashboard)place(panel,735,278,1054,614);
        else if(panel!=null)place(panel,717,267,1090,635);
        if(illustration!=null)place(illustration,747,345,470,470);
        if(items!=null)makeList();
        ScrollView scroll=null;
        if(!message.isEmpty()){
            body=text(31);body.setLineSpacing(px(6),1);body.setText(message);
            scroll=new ScrollView(owner);scroll.addView(body);
            scroll.setFocusable(input==null);scroll.setVerticalScrollBarEnabled(true);
            if(illustration!=null)place(scroll,1270,380,510,450);
            else place(scroll,738,286,1050,input==null?600:247);
        }
        if(input!=null){
            input.setSaveEnabled(false);input.setTextColor(fg);input.setHintTextColor(MaterialPalette.mix(fg,surface,.36f));
            input.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(34));input.setPadding(px(25),0,px(25),0);
            GradientDrawable line=MaterialStyle.rounded(idle,material?px(20):0);
            line.setStroke(Math.max(2,px(3)),accent);input.setBackground(line);
            place(input,737,message.isEmpty()?352:555,1045,94);
        }
        LinearLayout bar=new LinearLayout(owner);bar.setGravity(Gravity.CENTER_VERTICAL);
        for(int id:new int[]{-2,-3,-1})if(buttons.containsKey(id)){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,px(dashboard?62:68),1);
            if(!dashboard)lp.setMargins(px(6),0,px(6),0);
            bar.addView(buttons.get(id),lp);
        }
        if(dashboard)place(bar,1563,908,226,62);
        else if(panel!=null)place(bar,720,916,1084,73);
        else place(bar,712,input==null?916:699,1100,73);
        shown=true;
        owner.addContentView(this,new ViewGroup.LayoutParams(-1,-1));
        if(panel!=null)panel.requestFocus();
        else if(reading && scroll!=null)scroll.requestFocus();
        else if(input!=null)input.requestFocus();
        else if(list!=null && items.length>0){
            int[] saved=positions.computeIfAbsent(owner,x->new LinkedHashMap<>()).get(positionKey());
            int pos=SettingsNav.restore(current,saved,items.length);
            list.requestFocus();list.setSelectionFromTop(pos,px(SettingsNav.offset(pos,saved)*87));select(pos);
        }else if(buttons.containsKey(-2))buttons.get(-2).requestFocus();
        else if(!buttons.isEmpty())buttons.values().iterator().next().requestFocus();
        else requestFocus();
        return this;
    }
    void protect(){
        Window window=owner.getWindow();
        secure=(window.getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)==0;
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    @Override public View focusSearch(View focused,int direction){
        View next=FocusFinder.getInstance().findNextFocus(this,focused,direction);
        return next==null?focused:next;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getKeyCode()==KeyEvent.KEYCODE_BACK){
            if(e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled())cancel();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void cancel(){
        if(!shown)return;
        dismiss();
        if(cancel!=null)cancel.onCancel(this);
        else if(callbacks.get(-2)!=null)callbacks.get(-2).onClick(this,-2);
    }
    @Override public void dismiss(){
        if(!shown)return;
        shown=false;
        if(list!=null && list.getSelectedItemPosition()>=0){
            LinkedHashMap<String,int[]> history=positions.computeIfAbsent(owner,x->new LinkedHashMap<>());
            if(history.size()>=40)history.remove(history.keySet().iterator().next());
            history.put(positionKey(),new int[]{list.getSelectedItemPosition(),list.getFirstVisiblePosition()});
        }
        if(input!=null){
            InputMethodManager ime=owner.getSystemService(InputMethodManager.class);
            if(ime!=null)ime.hideSoftInputFromWindow(getWindowToken(),0);
        }
        if(getParent() instanceof ViewGroup)((ViewGroup)getParent()).removeView(this);
        if(secure)owner.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(under!=null)under.setImportantForAccessibility(oldAccess);
        if(oldFocus!=null && oldFocus.isAttachedToWindow())oldFocus.requestFocus();
        if(closed!=null)closed.onDismiss(this);
    }
}
