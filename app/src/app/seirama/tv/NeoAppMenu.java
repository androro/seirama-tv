package app.seirama.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import static app.seirama.tv.NeoHome.*;

/** Anchored to the selected tile, with a second page for app maintenance. */
final class NeoAppMenu extends Dialog {
    private final FrameLayout root;
    private final RectF anchor;
    private final String title;
    private final int accent;
    private final float scale;
    private final int width, height;
    private final List<String> labels = new ArrayList<>(), moreLabels = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>(), moreActions = new ArrayList<>();
    private boolean more, pressed;
    private final boolean material = MaterialStyle.enabled(), dark = MaterialStyle.dark();
    private final int paper=NeoPalette.forNight(dark).card;

    NeoAppMenu(Activity activity, RectF anchor, String title, int accent) {
        super(activity, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.anchor = anchor;
        this.title = title;
        this.accent = material ? MaterialStyle.accent() : accent;
        DisplayMetrics m = activity.getResources().getDisplayMetrics();
        width = m.widthPixels;
        height = m.heightPixels;
        scale = Math.min(width/1920f, height/1080f);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().setDimAmount(.42f);
        root = new FrameLayout(getContext());
        root.setOnClickListener(v -> dismiss());
        root.setFocusable(false);
        setContentView(root);
        getWindow().setLayout(-1,-1);
    }

    void add(String label, Runnable action) {
        labels.add(label);
        actions.add(action);
    }

    void extra(String label, Runnable action) {
        moreLabels.add(label);
        moreActions.add(action);
    }

    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        if (!moreActions.isEmpty()) add(Ui.tr("More    ›"), null);
        page(false, 0);
    }

    private int px(int n) { return Math.round(n*scale); }

    private TextView line(String value, boolean heading) {
        TextView t = new TextView(getContext());
        t.setText(value);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setPadding(px(24),0,px(24),0);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(heading ? 35 : 31));
        t.setTypeface(heading ? MaterialStyle.heading() : Ui.semibold);
        if(material)t.setDefaultFocusHighlightEnabled(false);
        t.setTextColor(INK);
        return t;
    }

    private GradientDrawable rounded(int color, int rad) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(px(rad));
        return shape;
    }
    private void highlight(View row, boolean selected) {
        if(material){
            row.setBackground(rounded(selected?accent:Color.TRANSPARENT,(int)MaterialStyle.design().control));
            ((TextView)row).setTextColor(selected?INK:MaterialPalette.text(accent,dark));
            return;
        }
        GradientDrawable box = new GradientDrawable();
        box.setColor(selected ? accent : paper);
        if (selected) box.setStroke(px(4), INK);
        row.setBackground(box);
    }

    private void page(boolean second, int select) {
        more = second;
        root.removeAllViews();
        List<String> names = more ? moreLabels : labels;
        List<Runnable> runs = more ? moreActions : actions;
        int w = px(484), edge = px(6), pad = px(10), row = px(72), header = px(88);
        int h = header + edge*3 + pad*2 + names.size()*row;
        int x = anchor.centerX() < width/2f ? Math.round(anchor.right)+px(40) : Math.round(anchor.left)-w-px(40);
        x = Math.max(px(60), Math.min(x, width-w-px(60)));
        int y = Math.max(px(60), Math.min(Math.round(anchor.centerY())-h/2, height-h-px(65)));
        View shadow = new View(getContext());
        shadow.setBackgroundColor(INK);
        if(!material)place(shadow,x+px(13),y+px(13),w,h);
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(INK);
        if(material){
            card.setBackground(rounded(MaterialPalette.surface(accent,dark),(int)MaterialStyle.radius()));
            card.setElevation(px(16));
        }
        card.setPadding(edge,edge,edge,edge);
        card.setClickable(true);
        card.setFocusable(false);
        place(card,x,y,w,h);
        TextView name = line(more ? Ui.tr("More • ") + title : title,true);
        name.setBackgroundColor(accent);
        if(material){
            name.setBackgroundColor(Color.TRANSPARENT);
            name.setPadding(px(34),0,px(24),0);
            name.setTextColor(MaterialPalette.primary(accent,dark));
        }
        card.addView(name,-1,header);
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackgroundColor(material?Color.TRANSPARENT:paper);
        list.setPadding(pad,pad,pad,pad);
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(-1,-2);
        box.topMargin = edge;
        card.addView(list,box);
        for (int i=0;i<names.size();i++) {
            TextView option = line(names.get(i),false);
            if(material)highlight(option,false);
            Runnable run = runs.get(i);
            if(run==null)option.setText(ArrowIcons.spans(names.get(i)));
            option.setFocusable(true);
            option.setOnFocusChangeListener(this::highlight);
            option.setOnClickListener(v -> {
                if (run == null) page(true,0);
                else { dismiss(); run.run(); }
            });
            list.addView(option,-1,row);
        }
        list.getChildAt(select).requestFocus();
    }

    private void place(View view,int x,int y,int w,int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w,h,Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = x;
        lp.topMargin = y;
        root.addView(view,lp);
    }

    @Override public void onBackPressed() {
        if (more) page(false,labels.size()-1);
        else dismiss();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                // The hold that opened this window must never select its first row.
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (event.getRepeatCount() == 0) pressed = true;
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    View target = getCurrentFocus();
                    boolean click = pressed && !event.isCanceled();
                    pressed = false;
                    if (click && target != null) target.performClick();
                }
                return true;
            default:
                pressed = false;
                return super.dispatchKeyEvent(event);
        }
    }
}
