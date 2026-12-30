package app.seirama.tv;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.*;

/** Style native dialogs after inflation so Android keeps TalkBack, Back, IME and choice semantics. */
final class ThemeDialogs {
    private static final int[][] STATES={{android.R.attr.state_pressed},{android.R.attr.state_focused},{}};
    static AlertDialog.Builder builder(Context context){
        return builder(context,0);
    }
    static AlertDialog.Builder builder(Context context,int legacy){
        return builder(context,legacy,false);
    }
    static AlertDialog.Builder playback(Context context){
        return builder(context,0,true);
    }
    private static AlertDialog.Builder builder(Context context,int legacy,boolean playback){
        boolean paper=!MaterialStyle.nothing() && MaterialStyle.neoLight(playback);
        if(!paper && !MaterialStyle.enabled())return legacy==0?new AlertDialog.Builder(context):new AlertDialog.Builder(context,legacy);
        boolean dark=playback || !paper && MaterialStyle.dark();
        int style=dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert;
        return new AlertDialog.Builder(context,style){
            @Override public AlertDialog create(){
                AlertDialog dialog=super.create();
                dialog.setOnShowListener(d->decorate(dialog,dark,paper));
                return dialog;
            }
        };
    }
    private static StateListDrawable states(int active,int normal,float radius){
        StateListDrawable bg=new StateListDrawable();
        for(int i=0;i<STATES.length;i++)bg.addState(STATES[i],MaterialStyle.rounded(i==2?normal:active,radius));
        return bg;
    }
    private static void decorate(AlertDialog dialog,boolean dark,boolean paper){
        Window window=dialog.getWindow();
        if(window==null || !dialog.isShowing())return;
        float dp=dialog.getContext().getResources().getDisplayMetrics().density;
        int accent=paper?NeoHome.SUN:MaterialStyle.accent();
        int surface=paper?NeoPalette.LIGHT.card:MaterialPalette.surface(accent,dark);
        int text=paper?NeoHome.INK:MaterialPalette.text(accent,dark);
        int primary=paper?NeoHome.INK:MaterialPalette.primary(accent,dark);
        int raised=paper?NeoPalette.LIGHT.stripe:MaterialStyle.design().raised(accent,dark);
        android.graphics.drawable.GradientDrawable panel=MaterialStyle.rounded(surface,dp*MaterialStyle.radius()*.78f);
        if(paper)panel.setStroke(Math.max(2,Math.round(4*dp)),NeoHome.INK);
        window.setBackgroundDrawable(panel);
        window.setElevation(8*dp);
        window.setDimAmount(.52f);
        ListView list=dialog.getListView();
        if(list!=null){
            list.setDivider(null);
            list.setSelector(MaterialStyle.rounded(paper?accent:raised,dp*MaterialStyle.design().control));
            list.setPadding((int)(10*dp),(int)(5*dp),(int)(10*dp),(int)(5*dp));
            list.setDrawSelectorOnTop(false);
            list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener(){
                public void onChildViewAdded(View parent,View row){styleText(row,text,primary);}
                public void onChildViewRemoved(View parent,View row){}
            });
        }
        styleText(window.getDecorView(),text,primary);
        for(int id:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button button=dialog.getButton(id);
            if(button==null)continue;
            button.setAllCaps(false);
            button.setDefaultFocusHighlightEnabled(false);
            button.setBackground(states(accent,raised,dp*(paper?5:28)));
            button.setTextColor(new ColorStateList(STATES,new int[]{NeoHome.INK,NeoHome.INK,text}));
            button.setPadding((int)(20*dp),0,(int)(20*dp),0);
            button.setTypeface(Ui.semibold);
        }
    }
    private static void styleText(View view,int text,int primary){
        if(view instanceof TextView){
            TextView t=(TextView)view;
            t.setTextColor(text);
            if(t instanceof CheckedTextView){
                ((CheckedTextView)t).setCheckMarkTintList(ColorStateList.valueOf(primary));
            }
            if(t instanceof EditText){
                t.setHintTextColor(Ui.alpha(text,.62f));
                t.setBackgroundTintList(ColorStateList.valueOf(primary));
            }
        }else if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)styleText(group.getChildAt(i),text,primary);
        }
    }
}
