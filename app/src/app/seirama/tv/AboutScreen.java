// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/** Local information pages. Opening About never requests a permission or initiates a network lookup. */
final class AboutScreen {
    private final Activity a;
    private final Supplier<String> status,notes;
    private final Runnable update;
    private final java.util.function.BooleanSupplier ready;
    private final String title=Ui.tr("About Seirama TV");
    AboutScreen(Activity owner,Supplier<String> status,Runnable update,Supplier<String> notes,java.util.function.BooleanSupplier ready){
        a=owner;this.status=status;this.update=update;this.notes=notes;this.ready=ready;
    }
    private SettingsPage child(String name){
        return SettingsPage.builder(a).inSection(title).setTitle(name).setNegativeButton(Ui.tr("Back"),null);
    }
    private SettingsPage advanced(String name){
        return SettingsPage.builder(a).setTitle(name).setNegativeButton(Ui.tr("Back"),null);
    }
    void showDevice(){advanced(Ui.tr("Device information")).article(device()).show();}
    void showPrivacy(){
        SettingsPage privacyPage=advanced(Ui.tr("Privacy & permissions")).article(privacy());
        if(!(a instanceof SettingsActivity.SetupEditor))
            privacyPage.setPositiveButton(Ui.tr("Setup center"),(d,i)->SetupActivity.open(a,true));
        privacyPage.show();
    }
    void showHistory(){advanced(Ui.tr("What’s new")).article(notes.get()+history()).show();}
    void show(){
        SettingsPage page=SettingsPage.builder(a).setTitle(title);
        String installed=Updates.installedVersion(a);
        AboutPanel panel=new AboutPanel(a,page,installed,AboutInfo.build(installed,Updates.takesReleases(a)));
        panel.links(this::link);
        panel.person(R.drawable.free_my_tv,"Free My TV",Ui.tr("Original project")+"  ·  MIT",
            ()->repository("Free My TV",AboutInfo.UPSTREAM,Ui.tr("Based on Free My TV")+"\n© 2026 Free My TV contributors\nMIT License").show());
        panel.person(R.drawable.androro,AboutInfo.CREATOR,Ui.tr("Creator & developer"),
            ()->DeveloperProfile.show(a));
        panel.resources(()->document("Seirama TV  ·  GPL-3.0-only","GPL-3.0.txt"),
            ()->licenses(Ui.tr("Open source licenses")),this::credits,this::sources);
        page.panel(panel.viewport()).setNegativeButton(Ui.tr("Back"),null).show();
        panel.focusBrand();
    }
    private void credits(){
        String name=Ui.tr("Credits and contributors");
        child(name).submenu(new String[]{Ui.tr("Contributors"),Ui.tr("Credits and attribution"),Ui.tr("Third-party notices")},(d,i)->{
            if(i==0){
                String project=AboutInfo.url(Config.RELEASE_REPO);
                qr(Ui.tr("Contributors"),project.isEmpty()?"":project+"/graphs/contributors",
                    Ui.tr("Developed by Andro")+"\n@"+AboutInfo.CREATOR+"\n\n"+Ui.tr("Based on Free My TV")+"\n© 2026 Free My TV contributors").show();
            }else document(i==1?Ui.tr("Credits and attribution"):Ui.tr("Third-party notices"),i==1?"NOTICE.md":"THIRD_PARTY_NOTICES.md");
        }).show();
    }
    private void sources(){
        child(Ui.tr("Source code")).submenu(new String[]{"GitHub  ·  Seirama TV","GitHub  ·  Free My TV","LibVLC Android"},(d,i)->{
            if(i==2)document("LibVLC Android","SOURCES.md");
            else repository(i==0?"Seirama TV":"Free My TV",i==0?Config.RELEASE_REPO:AboutInfo.UPSTREAM,Ui.tr("Scan to view the project and source code.")).show();
        }).show();
    }
    private void link(String name,String url){
        qr(name,url,Ui.tr("Scan with your phone to open this link.")).show();
    }
    @SuppressWarnings("deprecation")
    private String version(){
        try{
            PackageInfo p=a.getPackageManager().getPackageInfo(a.getPackageName(),0);
            return "v"+p.versionName+"  ("+p.versionCode+")";
        }catch(PackageManager.NameNotFoundException ex){return Updates.installedVersion(a);}
    }
    private SettingsPage repository(String heading,String repo,String text){
        return qr(heading,AboutInfo.url(repo),text);
    }
    private SettingsPage qr(String heading,String url,String text){
        if(!AboutInfo.publicLink(url))return child(heading).setMessage(Ui.tr("The project link has not been configured."));
        return child(heading).illustration(urlCode(a,url)).setMessage(text+"\n\n"+url);
    }
    static View urlCode(Activity a,String url){
        boolean[][] modules=Qr.encode(url);
        View code=new View(a){
            final Paint ink=new Paint();
            @Override protected void onDraw(Canvas c){
                int size=Math.min(getWidth(),getHeight())/(modules.length+8);
                int left=(getWidth()-modules.length*size)/2,top=(getHeight()-modules.length*size)/2;
                c.drawColor(Color.WHITE);
                for(int y=0;y<modules.length;y++)for(int x=0;x<modules.length;x++)if(modules[y][x]){
                    int l=left+x*size,t=top+y*size;c.drawRect(l,t,l+size,t+size,ink);
                }
            }
        };
        code.setContentDescription(url);
        return code;
    }
    void showUpdates(){
        String name=Ui.tr("Check for updates");
        if(!Updates.takesReleases(a)){
            advanced(name).setMessage(version()+"\n\n"+Ui.tr("Update checks require a signed release.")).show();
            return;
        }
        SettingsPage page=advanced(name).setMessage(status.get()).setPositiveButton(Ui.tr("Check for updates"),null).show();
        Button action=page.getButton(-1);
        action.setOnClickListener(v->update.run());
        Runnable refresh=new Runnable(){
            @Override public void run(){
                if(!page.isShowing())return;
                page.setMessage(version()+"\n\n"+status.get());
                action.setText(ready.getAsBoolean()?Ui.tr("Install update"):Ui.tr("Check for updates"));
                page.postDelayed(this,2000);
            }
        };
        page.setOnDismissListener(d->page.removeCallbacks(refresh));
        page.post(refresh);
    }
    private String device(){
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();
        ActivityManager manager=a.getSystemService(ActivityManager.class);
        if(manager!=null)manager.getMemoryInfo(memory);
        Display.Mode mode=a.getWindowManager().getDefaultDisplay().getMode();
        File store=a.getFilesDir();
        return Build.MANUFACTURER+"   ·   "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE+"   ·   API "+Build.VERSION.SDK_INT+
                "\n\n"+Ui.tr("Display resolution")+"    "+mode.getPhysicalWidth()+" × "+mode.getPhysicalHeight()+
                "\nRAM    "+gb(memory.totalMem)+"\n"+Ui.tr("Available storage")+"    "+gb(store.getUsableSpace())+" / "+gb(store.getTotalSpace())+
                "\n\nSeirama TV   "+version()+"\n"+a.getPackageName();
    }
    private String gb(long bytes){return String.format(Ui.locale(),"%.2f GB",bytes/1e9);}
    private void licenses(String name){
        String[] items={"Seirama TV  ·  GPL-3.0-only","Free My TV  ·  MIT",Ui.tr("Third-party notices"),
                "LibVLC Android 3.7.8  ·  GPL / LGPL","Inter  ·  OFL 1.1","Material Symbols  ·  Apache 2.0",
                "Kuromoji  ·  Apache 2.0","Kuromoji / IPADIC","AnyAscii  ·  ISC","franc  ·  MIT","Project Nayuki  ·  MIT"};
        String[] paths={"GPL-3.0.txt","LICENSE.txt","NOTICE.md","LGPL-2.1.txt","fonts/OFL.txt","symbols/LICENSE-material-symbols.txt",
                "readings/LICENSE.md","readings/NOTICE.md","readings/ANYASCII-LICENSE","lyric-lang/LICENSE","Nayuki-MIT.txt"};
        child(name).submenu(items,(d,i)->{
            if(i==3)libvlc(items[i]);
            else document(items[i],paths[i]);
        }).show();
    }
    private void libvlc(String heading){
        String[] menu={Ui.tr("Licenses and credits"),Ui.tr("Component licenses"),
                Ui.tr("Source code and build instructions"),"GNU LGPL 2.1","GitHub  ·  Seirama TV"};
        child(heading).submenu(menu,(d,i)->{
            switch(i){
                case 0:document(menu[i],"THIRD_PARTY_NOTICES.md");break;
                case 1:components(menu[i]);break;
                case 2:document(menu[i],"SOURCES.md");break;
                case 3:document(menu[i],"LGPL-2.1.txt");break;
                case 4:repository(menu[i],Config.RELEASE_REPO,Ui.tr("Scan to view the project and source code.")).show();break;
            }
        }).show();
    }
    private void components(String name){
        java.util.List<String> titles=new java.util.ArrayList<>(),files=new java.util.ArrayList<>();
        for(String row:read("libvlc/catalog.tsv").split("\n")){
            String[] cells=row.split("\t");
            if(cells.length==2 && cells[1].matches("[a-zA-Z0-9_-]+\\.txt")){
                titles.add(cells[0]);files.add(cells[1]);
            }
        }
        if(files.isEmpty()){child(name).article(Ui.tr("This document could not be opened.")).show();return;}
        child(name).submenu(titles.toArray(new String[0]),(d,i)->document(titles.get(i),"libvlc/"+files.get(i))).show();
    }
    private void document(String title,String path){
        String[] parts=AboutInfo.pages(read(path));
        if(parts.length<=1){
            child(title).article(parts.length==0?Ui.tr("This document could not be opened."):parts[0]).show();
            return;
        }
        String[] labels=new String[parts.length];
        for(int i=0;i<parts.length;i++){
            String first=parts[i].trim();
            int end=first.indexOf('\n');
            labels[i]=(i+1)+" / "+parts.length+"     "+first.substring(0,Math.min(72,end<0?first.length():end));
        }
        child(title).submenu(labels,(d,i)->child(title+"  ·  "+(i+1)+" / "+parts.length)
                .article(parts[i]).show()).show();
    }
    private String read(String path){
        try(BufferedReader r=new BufferedReader(new InputStreamReader(a.getAssets().open(path),StandardCharsets.UTF_8))){
            StringBuilder body=new StringBuilder();
            for(String line;(line=r.readLine())!=null;)body.append(line).append('\n');
            return body.toString();
        }catch(IOException e){return Ui.tr("This document could not be opened.");}
    }
    private String history(){
        return "0.6.0   ·   31.12.2026\n"+Ui.tr("Performance & Stability brings lighter navigation, adaptive image caching, idle power saving and a RAM monitor.")+" "+Ui.tr("Ambient offers Gallery and Anime collections. Artist photos can follow playback independently on each Home theme and in Ambient.")+
                "\n\n0.5.9   ·   31.12.2026\n"+Ui.tr("Backup & Migration: save Gallery, Ambient and location preferences. Imports keep settings missing from older files.")+
                "\n\n0.5.8   ·   31.12.2026\n"+Ui.tr("The GitHub logo follows your theme in About and the developer profile. Official Android builds check GitHub Releases weekly. You can also check manually in Advanced settings.")+
                "\n\n0.5.7   ·   30.12.2026\n"+Ui.tr("About and the developer profile now use the GitHub logo.")+
                "\n\n0.5.6   ·   30.12.2026\n"+Ui.tr("Open the creator profile in About for GitHub and optional support via QRIS or SociaBuzz.")+
                "\n\n0.5.5   ·   30.12.2026\n"+Ui.tr("About now uses themed cards and a vertical list of open source resources.")+
                "\n\n0.5.4   ·   30.12.2026\n"+Ui.tr("About now highlights the project and creator. Find device details, privacy and updates in Advanced.")+
                "\n\n0.5.3   ·   30.12.2026\n"+Ui.tr("Every TV starts with the same defaults. Updates keep the settings saved on this TV.")+
                "\n\n0.5.2   ·   30.12.2026\n"+Ui.tr("Browse LibVLC component licenses, credits and source instructions in About.")+
                "\n\n0.5.1   ·   30.12.2026\n"+Ui.tr("About now includes credits, privacy, device details, updates and GitHub links. Seirama TV uses GPL-3.0-only and retains the Free My TV MIT notice.")+
                "\n\n0.5.0   ·   30.12.2026\n"+Ui.tr("Settings now use a shared side panel, remember focus and support quick adjustments with the remote.")+
                "\n\n0.4.5   ·   30.12.2026\n"+Ui.tr("Gallery can look up artist photos online when enabled.");
    }
    private String privacy(){
        return Ui.tr("Weather and location")+"\n"+Ui.tr("Search terms and coordinates may go to Open-Meteo. Wilayah.id and BMKG receive region codes for Indonesian locations.")+
                "\n\n"+Ui.tr("Music & lyrics")+"\n"+Ui.tr("Notification access lets Seirama read playback sessions. Enabled providers can receive the song, artist and duration. Online translation sends lyrics to Google Translate. Romanization runs locally.")+
                "\n\nGallery  ·  Ambient\n"+Ui.tr("Photo services can receive artist names and public music identifiers. Manual matching can include song and album names. Photo caches stay on the TV.")+
                "\n\nCCTV\n"+Ui.tr("Camera accounts stay on the TV. Local HTTP and standard RTSP are unencrypted. Auto-load can connect while the card is visible.")+
                "\n\n"+Ui.tr("Updates")+"\n"+Ui.tr("Configured releases can contact GitHub for updates. Network services see your connection address. Review optional permissions in Setup center.");
    }
}
