// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.function.BiConsumer;

/** Scrollable About page with grouped remote navigation. No remote assets, playback or timers while idle. */
final class AboutPanel extends LinearLayout {
    private final Activity a;
    private final SettingsPage page;
    private final ThemeDesign theme=MaterialStyle.design();
    private final boolean neo=theme==ThemeDesign.NEO, nothing=theme==ThemeDesign.NOTHING;
    private final boolean dark=MaterialStyle.dark();
    private final ScrollView scroll;
    private final Paint shadow=new Paint();
    private final int fg,sub,accent,idle,surface,focus,ink=NeoHome.INK;
    private final int radius;
    private final LinearLayout actions,people;
    private View firstResource;
    private static final int GAP=18;
    private int px(int n){return page.pixels(n);}
    private LayoutParams size(int w,int h){return new LayoutParams(w<0?w:px(w),h<0?h:px(h));}
    private LinearLayout row(int height,int gap){
        LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams lp=size(-1,height);lp.topMargin=px(gap);addView(r,lp);return r;
    }
    private TextView label(String text,int point,int color,Typeface font){
        TextView v=new TextView(a);v.setText(text);v.setTypeface(font);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(point));v.setTextColor(color);
        v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);return v;
    }
    private ImageView image(int id){
        ImageView v=new ImageView(a);v.setImageResource(id);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return v;
    }
    private void focusable(View v,String description,Runnable click,java.util.function.Consumer<Boolean> paint){
        v.setContentDescription(description);v.setFocusable(true);v.setClickable(true);
        v.setOnClickListener(ignored->click.run());
        paint.accept(false);
        v.setOnFocusChangeListener((item,on)->{
            paint.accept(on);
            if(on)post(()->{
                if(!item.isFocused() || !isAttachedToWindow())return;
                // One stop for identity and one for all four resources, including after a QR page closes.
                int y=firstResource!=null && item.getParent()==this && item.getTop()>=firstResource.getTop()
                        ?Math.max(0,getHeight()-scroll.getHeight()):0;
                if(MaterialStyle.motion()==1)scroll.scrollTo(0,y);
                else scroll.smoothScrollTo(0,y);
            });
        });
    }
    View viewport(){return scroll;}
    void focusBrand(){getChildAt(0).requestFocus();}
    private GradientDrawable shell(boolean on,int fill){
        GradientDrawable d=MaterialStyle.rounded(fill,neo?0:radius);
        if(neo || on)d.setStroke(Math.max(1,px(neo?4:3)),neo?ink:accent);
        return d;
    }
    private void shade(Canvas c,View card,int dx,int dy){
        if(card.getVisibility()!=VISIBLE)return;
        int offset=px(6);
        c.drawRect(dx+card.getLeft()+offset,dy+card.getTop()+offset,
                dx+card.getRight()+offset,dy+card.getBottom()+offset,shadow);
    }
    @Override protected void dispatchDraw(Canvas c){
        if(neo){
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);
                if(child==actions || child==people){
                    LinearLayout strip=(LinearLayout)child;
                    if(strip.getVisibility()==VISIBLE)for(int j=0;j<strip.getChildCount();j++)
                        shade(c,strip.getChildAt(j),strip.getLeft(),strip.getTop());
                }else if(child.isFocusable())shade(c,child,0,0);
            }
        }
        super.dispatchDraw(c);
    }
    private void column(LinearLayout strip,View tile){
        LayoutParams slot=size(0,-1);slot.weight=1;
        if(strip.getChildCount()>0)slot.leftMargin=px(GAP);
        strip.addView(tile,slot);
    }
    AboutPanel(Activity owner,SettingsPage parent,String version,String build){
        super(owner);a=owner;page=parent;setOrientation(VERTICAL);
        int seed=MaterialStyle.accent();
        scroll=new ScrollView(a);
        scroll.setFocusable(false);scroll.setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);scroll.setVerticalScrollBarEnabled(false);
        scroll.setSmoothScrollingEnabled(MaterialStyle.motion()!=1);
        scroll.addView(this,new FrameLayout.LayoutParams(-1,-2));
        setPadding(px(9),px(6),px(9),px(9));
        shadow.setColor(ink);
        fg=page.foreground();focus=neo?NeoHome.SUN:seed;
        surface=neo?MaterialStyle.neoPalette().card:MaterialPalette.surface(seed,dark);
        accent=neo?ink:MaterialPalette.primary(seed,dark);
        sub=MaterialPalette.mix(fg,surface,.21f);
        idle=neo?surface:MaterialPalette.mix(surface,fg,.07f);
        radius=px(nothing?16:theme==ThemeDesign.GALLERY?22:(int)MaterialStyle.radius());
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        hero(version,build);
        actions=row(94,GAP);
        people=row(112,GAP);
    }
    private void hero(String version,String build){
        LinearLayout brand=new LinearLayout(a){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                super.onDraw(c);
                if(nothing){
                    NothingUi.grid(c,0,0,getWidth(),getHeight(),radius,dark);
                    NothingUi.marker(c,getWidth()-px(30),px(30),px(7),dark);
                    return;
                }
                paint.setColor(neo?ink:accent);paint.setAlpha(neo?32:25);paint.setStrokeWidth(px(4));paint.setStrokeCap(Paint.Cap.ROUND);
                for(int j=0;j<4;j++)for(int i=0;i<10;i++){
                    float x=px(42+i*105+(j%2)*36),y=px(39+j*54);
                    if(Math.abs(x-getWidth()/2f)<px(j<2?110:284))continue;
                    for(int bar=-2;bar<=2;bar++){
                        int h=px(11-4*Math.abs(bar));
                        c.drawLine(x+bar*px(6),y-h,x+bar*px(6),y+h,paint);
                    }
                }
            }
        };
        brand.setWillNotDraw(false);brand.setOrientation(VERTICAL);brand.setGravity(Gravity.CENTER);
        addView(brand,size(-1,240));
        ImageView logo=image(R.drawable.icon);brand.addView(logo,size(108,108));
        TextView name=label("Seirama TV",40,fg,MaterialStyle.heading());brand.addView(name,size(-1,56));
        LinearLayout meta=new LinearLayout(a);meta.setGravity(Gravity.CENTER);brand.addView(meta,size(-1,36));
        String cpu=AboutInfo.architecture(Build.SUPPORTED_ABIS,android.os.Process.is64Bit());
        meta.addView(label("v"+version+"    ·    "+cpu+"    ",25,sub,nothing?Typeface.MONOSPACE:Ui.medium));
        TextView badge=label(build,23,neo?ink:fg,Ui.semibold);
        badge.setPadding(px(17),0,px(17),0);
        GradientDrawable chip=MaterialStyle.rounded(neo?focus:MaterialPalette.mix(surface,focus,.25f),neo?0:px(18));
        if(neo)chip.setStroke(px(2),ink);
        badge.setBackground(chip);
        meta.addView(badge,size(-2,36));
        AboutInfo.Taps taps=new AboutInfo.Taps();
        Runnable reset=()->name.setText("Seirama TV");
        focusable(brand,"Seirama TV, "+version+", "+cpu+", "+build,()->{
            if(!taps.press(SystemClock.elapsedRealtime()))return;
            String surprise=Ui.tr("Made with ♥ in Indonesia");
            name.setText(surprise);brand.announceForAccessibility(surprise);
            if(MaterialStyle.motion()!=1)logo.animate().scaleX(.78f).scaleY(.78f).rotation(-12).setDuration(150)
                .withEndAction(()->logo.animate().scaleX(1).scaleY(1).rotation(0).setDuration(280).start()).start();
            brand.removeCallbacks(reset);brand.postDelayed(reset,4500);
        },on->{
            taps.reset();
            brand.setBackground(shell(on,neo?(on?focus:0xFFFFF2B9):MaterialPalette.mix(surface,focus,on?.14f:.04f)));
        });
    }
    private void tile(LinearLayout row,int icon,String text,Runnable run){
        LinearLayout v=new LinearLayout(a);v.setOrientation(VERTICAL);v.setGravity(Gravity.CENTER);
        ImageView pic=image(icon);v.addView(pic,size(34,34));
        TextView title=label(text,24,fg,Ui.semibold);v.addView(title,size(-1,34));
        int background=neo?(row.getChildCount()%2==0?0xFF94D9FF:0xFFFFAECD)
                :nothing?idle:MaterialPalette.mix(surface,focus,theme==ThemeDesign.EXPRESSIVE?.24f:.16f);
        column(row,v);
        focusable(v,text,run,on->{
            v.setBackground(shell(on,on?focus:background));
            pic.setColorFilter(icon==R.drawable.github?theme.githubTint(on,ink,fg,accent):(on?ink:accent));
            title.setTextColor(on?ink:fg);
        });
    }
    void links(BiConsumer<String,String> open){
        link(R.drawable.github,"GitHub",AboutInfo.url(Config.RELEASE_REPO),open);
        link(R.drawable.about_bug,Ui.tr("Report a bug"),AboutInfo.issues(Config.RELEASE_REPO),open);
        link(R.drawable.about_chat,"Discord",AboutInfo.DISCORD,open);
        link(R.drawable.about_send,"Telegram",AboutInfo.TELEGRAM,open);
        if(actions.getChildCount()==0)actions.setVisibility(GONE);
    }
    private void link(int icon,String text,String url,BiConsumer<String,String> open){
        if(AboutInfo.publicLink(url))tile(actions,icon,text,()->open.accept(text,url));
    }
    void person(int icon,String name,String role,Runnable go){
        LinearLayout card=new LinearLayout(a);card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(px(22),0,px(22),0);column(people,card);
        ImageView avatar=image(icon);
        // Keep the supplied image in its original colors. Only the silhouette follows the theme.
        avatar.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View v,Outline outline){
                int w=v.getWidth(),h=v.getHeight();
                if(icon==R.drawable.androro && !neo)outline.setOval(0,0,w,h);
                else outline.setRoundRect(0,0,w,h,neo?0:px(19));
            }
        });
        avatar.setClipToOutline(true);
        card.addView(avatar,size(74,74));
        LinearLayout copy=new LinearLayout(a);copy.setOrientation(VERTICAL);copy.setPadding(px(20),0,px(8),0);
        TextView top=label(name,30,fg,Ui.bold),bottom=label(role,24,sub,Ui.medium);
        top.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);bottom.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        copy.addView(top,size(-1,38));copy.addView(bottom,size(-1,32));
        card.addView(copy,new LayoutParams(0,-2,1));
        ImageView arrow=image(R.drawable.dpad_direction);card.addView(arrow,size(32,32));
        focusable(card,name+", "+role,go,on->{
            card.setBackground(shell(on,on?focus:idle));top.setTextColor(on?ink:fg);bottom.setTextColor(on?ink:sub);
            arrow.setColorFilter(on?ink:accent);
        });
    }
    private void resource(int icon,String text,Runnable run){
        LinearLayout line=row(76,firstResource==null?0:12);
        if(firstResource==null)firstResource=line;
        line.setPadding(px(26),0,px(26),0);
        ImageView symbol=image(icon),arrow=image(R.drawable.dpad_direction);
        line.addView(symbol,size(34,34));
        TextView title=label(text,29,fg,Ui.semibold);
        title.setPadding(px(23),0,px(12),0);title.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        line.addView(title,new LayoutParams(0,-1,1));
        line.addView(arrow,size(32,32));
        focusable(line,text,run,on->{
            line.setBackground(shell(on,on?focus:idle));
            symbol.setColorFilter(on?ink:accent);title.setTextColor(on?ink:fg);arrow.setColorFilter(on?ink:sub);
        });
    }
    void resources(Runnable license,Runnable libraries,Runnable credits,Runnable sources){
        TextView group=label(Ui.tr("Open source"),27,accent,nothing?Typeface.MONOSPACE:Ui.semibold);
        group.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);group.setPadding(px(15),px(6),0,0);
        LinearLayout header=row(62,0);
        header.addView(group,new LayoutParams(0,-1,1));
        ImageView more=image(R.drawable.dpad_direction);more.setRotation(90);more.setColorFilter(accent);
        header.addView(more,size(27,27));
        header.setPadding(0,0,px(28),0);
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->more.setVisibility(
                y+scroll.getHeight()>=getHeight()-px(2)?INVISIBLE:VISIBLE));
        resource(R.drawable.about_license,"GPL-3.0-only",license);
        resource(R.drawable.about_book,Ui.tr("Licenses"),libraries);
        resource(R.drawable.about_people,Ui.tr("Credits"),credits);
        resource(R.drawable.about_code,Ui.tr("Source code"),sources);
    }
}
