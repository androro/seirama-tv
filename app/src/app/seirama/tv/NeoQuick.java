package app.seirama.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static app.seirama.tv.NeoHome.*;

/** A remote-friendly sheet. Opens settings pages without changing the TV's radios. */
final class NeoQuick {
    private static GradientDrawable face(int fill,int line,int u){
        GradientDrawable d=new GradientDrawable();
        if(MaterialStyle.enabled()){
            int a=MaterialStyle.accent();
            boolean dark=MaterialStyle.dark();
            d.setColor(fill==INK?MaterialPalette.surface(a,dark):fill==SUN?a:MaterialStyle.design().raised(a,dark));
            d.setCornerRadius((fill==INK?MaterialStyle.radius()+16:MaterialStyle.design().control)*u);return d;
        }
        boolean light=MaterialStyle.neoLight();
        d.setColor(light?(fill==INK?NeoPalette.LIGHT.background:NeoPalette.LIGHT.face(fill)):fill);
        d.setStroke(Math.max(2,3*u),light?INK:line);d.setCornerRadius(10*u);return d;
    }
    static Dialog panel(Activity a){
        Dialog dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        Window window=dialog.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.56f);
        dialog.setTitle(Ui.tr("Quick settings"));
        FrameLayout root=new FrameLayout(a);
        int width=a.getResources().getDisplayMetrics().widthPixels;
        float k=Math.min(width/1920f,a.getResources().getDisplayMetrics().heightPixels/1080f);
        int u=Math.max(1,Math.round(k)),pad=(int)(38*k);
        LinearLayout menu=new LinearLayout(a);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(pad,pad,pad,pad);
        menu.setBackground(face(INK,PAPER,u));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams((int)(630*k),-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        lp.rightMargin=pad*2;root.addView(menu,lp);
        TextView title=new TextView(a);
        boolean mat=MaterialStyle.enabled();
        int fg=mat?MaterialPalette.text(MaterialStyle.accent(),MaterialStyle.dark()):MaterialStyle.neoPalette().text;
        title.setText(Ui.tr("Quick settings"));title.setTypeface(MaterialStyle.heading());title.setTextColor(fg);
        title.setTextSize(0,50*k);menu.addView(title,-1,(int)(106*k));
        String[] labels={"Wi-Fi","Bluetooth","Screensaver",Ui.tr("Music & lyrics")};
        for(int i=0;i<4;i++){
            final int item=i;
            TextView tile=new TextView(a);
            tile.setFocusable(true);tile.setClickable(true);tile.setText(labels[i]);
            tile.setTextSize(0,36*k);tile.setTypeface(MaterialStyle.heading());tile.setTextColor(mat?fg:INK);
            if(mat)tile.setDefaultFocusHighlightEnabled(false);
            tile.setGravity(Gravity.CENTER_VERTICAL);tile.setPadding(pad,0,pad,0);
            tile.setBackground(face(PAPER,INK,u));
            tile.setOnFocusChangeListener((v,focused)->{
                v.setBackground(face(focused?SUN:PAPER,INK,u));
                tile.setTextColor(mat && !focused?fg:INK);
                v.setTranslationX(!mat && focused?-12*k:0);
            });
            tile.setOnClickListener(v->{
                Intent intent;
                if(item>=2)intent=new Intent(a,SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETTINGS,true)
                        .putExtra("neoSection",item==2?NeoSettings.SAVER:NeoSettings.MUSIC);
                else{
                    HomeMode.holdHome(a,6000);
                    intent=item==1?HomeApps.bluetoothScreen(a):new Intent(Settings.ACTION_WIFI_SETTINGS);
                    if(intent==null)intent=new Intent(Settings.ACTION_SETTINGS);
                }
                dialog.dismiss();
                try{a.startActivity(intent);}
                catch(RuntimeException missing){
                    try{a.startActivity(new Intent(Settings.ACTION_SETTINGS));}
                    catch(RuntimeException ignored){Toast.makeText(a,Ui.tr("Settings unavailable"),Toast.LENGTH_SHORT).show();}
                }
            });
            LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,(int)(112*k));
            row.bottomMargin=(int)(15*k);menu.addView(tile,row);
        }
        root.setOnClickListener(v->dialog.dismiss());
        menu.setClickable(true);
        dialog.setContentView(root);
        window.setLayout(-1,-1);
        menu.getChildAt(1).requestFocus();
        return dialog;
    }
}
