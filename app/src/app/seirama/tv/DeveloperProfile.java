// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.io.InputStream;

/** Profile and optional support. The TV renders local assets and never handles a transaction. */
final class DeveloperProfile extends LinearLayout {
    private final Activity owner;
    private final SettingsPage page;
    private final ThemeDesign theme=MaterialStyle.design();
    private final boolean neo=theme==ThemeDesign.NEO,nothing=theme==ThemeDesign.NOTHING,dark=MaterialStyle.dark();
    private final int fg,sub,primary,focus,surface,base,radius;
    private final Paint shadow=new Paint();
    private View first;

    private DeveloperProfile(Activity a,String title,String parent){
        super(a);owner=a;
        page=SettingsPage.builder(a).inSection(parent).setTitle(title).setNegativeButton(Ui.tr("Back"),null);
        setOrientation(VERTICAL);setGravity(Gravity.CENTER);setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        setPadding(px(9),px(9),px(9),px(9));
        int seed=MaterialStyle.accent();
        fg=page.foreground();focus=neo?NeoHome.SUN:seed;
        base=neo?MaterialStyle.neoPalette().card:MaterialPalette.surface(seed,dark);
        primary=neo?NeoHome.INK:MaterialPalette.primary(seed,dark);
        sub=MaterialPalette.mix(fg,base,.2f);
        surface=neo?base:MaterialPalette.mix(base,fg,.07f);
        radius=px(neo?0:nothing?16:MaterialStyle.gallery()?22:(int)MaterialStyle.radius());
        shadow.setColor(NeoHome.INK);
    }
    private int px(int value){return page.pixels(value);}
    private LayoutParams size(int w,int h){return new LayoutParams(w<0?w:px(w),h<0?h:px(h));}
    private void attach(){
        page.panel(this).show();
        if(first!=null)first.requestFocus();
        else page.getButton(-2).requestFocus();
    }
    private GradientDrawable bg(int fill,boolean selected){
        GradientDrawable d=MaterialStyle.rounded(fill,radius);
        if(neo || selected)d.setStroke(Math.max(1,px(neo?4:3)),primary);
        return d;
    }
    @Override protected void dispatchDraw(Canvas c){
        if(neo && first!=null){
            int n=px(6);
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);
                c.drawRect(v.getLeft()+n,v.getTop()+n,v.getRight()+n,v.getBottom()+n,shadow);
            }
        }
        super.dispatchDraw(c);
    }
    private TextView text(String value,int point,int color,Typeface font){
        TextView t=new TextView(owner);
        t.setText(value);t.setTextColor(color);t.setTypeface(font);t.setIncludeFontPadding(false);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(point));t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        return t;
    }
    private ImageView image(int id){
        ImageView view=new ImageView(owner);view.setImageResource(id);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }
    private void intro(boolean profile){
        LinearLayout header=new LinearLayout(owner){
            @Override protected void onDraw(Canvas c){
                super.onDraw(c);
                if(nothing){
                    NothingUi.grid(c,0,0,getWidth(),getHeight(),radius,dark);
                    NothingUi.marker(c,getWidth()-px(32),px(32),px(7),dark);
                }
            }
        };
        header.setWillNotDraw(false);header.setOrientation(VERTICAL);header.setGravity(Gravity.CENTER);
        header.setBackground(bg(neo?(profile?0xFF9EE4FF:0xFFFFBFD7):MaterialPalette.mix(base,focus,.1f),false));
        header.setPadding(px(40),0,px(40),0);
        ImageView icon=image(profile?R.drawable.androro:R.drawable.about_heart);
        if(!profile)icon.setColorFilter(primary);
        else if(!neo){
            icon.setOutlineProvider(new ViewOutlineProvider(){
                @Override public void getOutline(View v,Outline out){out.setOval(0,0,v.getWidth(),v.getHeight());}
            });
            icon.setClipToOutline(true);
        }
        int edge=profile?132:68;
        header.addView(icon,size(edge,edge));
        TextView heading=text(profile?AboutInfo.CREATOR:Ui.tr("Support the developer"),40,fg,MaterialStyle.heading());
        heading.setGravity(Gravity.CENTER);header.addView(heading,size(-1,64));
        TextView caption=text(profile?Ui.tr("Creator & developer of Seirama TV"):
                Ui.tr("Your support helps keep Seirama TV free and ad-free."),29,sub,Ui.medium);
        caption.setGravity(Gravity.CENTER);header.addView(caption,size(-1,profile?42:76));
        if(!profile){
            TextView note=text(Ui.tr("Support is optional. All features remain free."),25,sub,Ui.medium);
            note.setGravity(Gravity.CENTER);header.addView(note,size(-1,42));
        }
        addView(header,size(-1,302));
    }
    private void choice(int icon,String name,String detail,Runnable open){
        LinearLayout card=new LinearLayout(owner);card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(px(34),0,px(28),0);
        LayoutParams lp=size(-1,130);lp.topMargin=px(22);addView(card,lp);
        if(first==null)first=card;
        boolean brand=icon==R.raw.support_qris || icon==R.drawable.sociabuzz;
        ImageView symbol=new ImageView(owner);
        symbol.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        symbol.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if(icon==R.raw.support_qris)symbol.setImageBitmap(region(true));
        else symbol.setImageResource(icon);
        if(brand){
            symbol.setBackground(MaterialStyle.rounded(Color.WHITE,neo?0:px(15)));
            symbol.setPadding(px(9),px(9),px(9),px(9));
        }
        card.addView(symbol,size(brand?134:66,brand?80:66));
        LinearLayout lines=new LinearLayout(owner);lines.setOrientation(VERTICAL);
        lines.setPadding(px(28),0,px(18),0);
        TextView top=text(name,33,fg,Ui.semibold),bottom=text(detail,26,sub,Ui.medium);
        lines.addView(top,size(-1,46));lines.addView(bottom,size(-1,38));
        card.addView(lines,new LayoutParams(0,-2,1));
        ImageView arrow=image(R.drawable.dpad_direction);card.addView(arrow,size(38,38));
        card.setFocusable(true);card.setClickable(true);card.setContentDescription(name+", "+detail);
        card.setOnClickListener(v->open.run());
        View.OnFocusChangeListener paint=(v,on)->{
            v.setBackground(bg(on?focus:surface,on));
            top.setTextColor(on?NeoHome.INK:fg);bottom.setTextColor(on?NeoHome.INK:sub);
            arrow.setColorFilter(on?NeoHome.INK:primary);
            if(icon==R.drawable.github)symbol.setColorFilter(theme.githubTint(on,NeoHome.INK,fg,primary));
            else if(!brand)symbol.setColorFilter(on?NeoHome.INK:primary);
        };
        paint.onFocusChange(card,false);card.setOnFocusChangeListener(paint);
    }
    static void show(Activity a){
        DeveloperProfile p=new DeveloperProfile(a,Ui.tr("Developer profile"),Ui.tr("About Seirama TV"));
        p.intro(true);
        String github=AboutInfo.profile(AboutInfo.CREATOR);
        p.choice(R.drawable.github,"GitHub",github,()->p.details("GitHub",github));
        p.choice(R.drawable.about_heart,Ui.tr("Support the developer"),"QRIS   ·   SociaBuzz",p::support);
        p.attach();
    }
    private void support(){
        DeveloperProfile p=new DeveloperProfile(owner,Ui.tr("Support the developer"),AboutInfo.CREATOR);
        p.intro(false);
        p.choice(R.raw.support_qris,"QRIS","Indonesia",()->p.details("QRIS",null));
        p.choice(R.drawable.sociabuzz,"SociaBuzz",Ui.tr("Worldwide"),()->p.details("SociaBuzz",AboutInfo.SOCIABUZZ));
        p.attach();
    }
    // Decode only the logo or symbol from the original merchant poster. Never recreate the payment payload.
    @SuppressWarnings("deprecation")
    private Bitmap region(boolean logo){
        try(InputStream stream=getResources().openRawResource(R.raw.support_qris)){
            BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(stream,false);
            if(decoder==null)return null;
            try{
                if(decoder.getWidth()!=1080 || decoder.getHeight()!=1522)return null;
                return decoder.decodeRegion(logo?new Rect(108,96,316,182):new Rect(231,480,850,1099),null);
            }finally{decoder.recycle();}
        }catch(IOException | IllegalArgumentException e){return null;}
    }
    private View paymentCode(){
        Bitmap source=region(false);
        if(source==null)return null;
        View v=new View(owner){
            final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            final Rect bounds=new Rect();
            @Override protected void onDraw(Canvas c){
                c.drawColor(Color.WHITE);
                // Leave at least four modules of white space around the 57-module original.
                int unit=Math.min(getWidth(),getHeight())/65,edge=57*unit;
                int x=(getWidth()-edge)/2,y=(getHeight()-edge)/2;
                bounds.set(x,y,x+edge,y+edge);
                c.drawBitmap(source,null,bounds,paint);
            }
        };
        v.setContentDescription("QRIS  ·  "+AboutInfo.QR_RECIPIENT);return v;
    }
    private void details(String title,String url){
        boolean qris=url==null,github=AboutInfo.profile(AboutInfo.CREATOR).equals(url);
        DeveloperProfile p=new DeveloperProfile(owner,title,github?AboutInfo.CREATOR:Ui.tr("Support the developer"));
        View qr=qris?p.paymentCode():AboutScreen.urlCode(owner,url);
        if(qr==null){p.page.setMessage(Ui.tr("This document could not be opened.")).show();return;}
        p.setOrientation(HORIZONTAL);
        p.addView(qr,p.size(600,600));
        LinearLayout details=new LinearLayout(owner);details.setOrientation(VERTICAL);details.setGravity(Gravity.CENTER_VERTICAL);
        details.setPadding(px(30),px(20),px(22),px(20));
        details.setBackground(p.bg(surface,false));
        LayoutParams box=p.size(0,600);box.weight=1;box.leftMargin=px(28);
        p.addView(details,box);
        String recipient=github?AboutInfo.CREATOR:qris?AboutInfo.QR_RECIPIENT:"Luminver (androro)";
        details.addView(text(github?"GitHub":qris?Ui.tr("Name in QRIS"):Ui.tr("SociaBuzz profile"),26,primary,Ui.semibold));
        details.addView(text(recipient,37,fg,Ui.bold),size(-1,69));
        if(qris){
            details.addView(text(Ui.tr("Name on poster"),26,primary,Ui.semibold));
            details.addView(text(AboutInfo.POSTER_RECIPIENT,34,fg,Ui.semibold),size(-1,68));
        }else{
            TextView address=text(url,25,sub,Ui.medium);address.setTextIsSelectable(false);
            details.addView(address);
        }
        String msg=github?Ui.tr("Scan with your phone to open this link."):qris?
            Ui.tr("Scan with a QRIS app. Check the recipient and amount on your phone before confirming."):
            Ui.tr("Scan to open SociaBuzz. Check the profile and amount before confirming.");
        TextView guide=text(msg,28,fg,Ui.medium);guide.setLineSpacing(px(6),1f);
        guide.setPadding(0,px(25),0,0);details.addView(guide);
        p.attach();
    }
}
