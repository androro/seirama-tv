package app.seirama.tv;

import android.app.Activity;
import java.time.ZoneId;
import java.util.*;

/** Only the display mode is shared. Manual choices follow the camera ID across renames and moves. */
final class CameraZones {
    private static final String[] QUICK={"Asia/Jakarta","Asia/Makassar","Asia/Jayapura","Asia/Tokyo","Asia/Seoul","UTC"};
    private static final String[] LABELS={"Jakarta · WIB","Makassar · WITA","Jayapura · WIT","Tokyo · JST","Seoul · KST","UTC"};
    private static String name(String zone){
        if(zone.isEmpty())return Ui.tr("Follow device");
        int i=Arrays.asList(QUICK).indexOf(zone);
        return i<0?zone.replace('_',' '):LABELS[i];
    }
    static String value(Activity a,CameraBook b){
        int mode=TerasCamera.zoneMode(a);
        if(mode==TerasClock.MANUAL && b.size()==1)
            return "Manual · "+name(TerasCamera.manualZone(a,b.get(0).id));
        return TerasClock.MODES[mode];
    }
    static String help(Activity a){
        switch(TerasCamera.zoneMode(a)){
            case TerasClock.CAMERA:return Ui.tr("Use the ONVIF time zone. If unavailable, device time is marked TV.");
            case TerasClock.MANUAL:return Ui.tr("Choose each camera’s zone. Unconfigured cameras use device time marked TV.");
            default:return Ui.tr("Uses the TV time zone. Press OK to choose the time source.");
        }
    }
    static void show(Activity a,CameraBook book,Runnable refresh){
        SettingsPage.builder(a).setTitle(Ui.tr("CCTV time zone"))
                .setSingleChoiceItems(TerasClock.MODES,TerasCamera.zoneMode(a),(d,i)->{
                    d.dismiss();
                    if(i!=TerasClock.MANUAL){
                        TerasCamera.setZone(a,i,null,null);
                        refresh.run();
                    }else if(book.size()==1)pick(a,book.get(0),refresh,()->show(a,book,refresh));
                    else cameras(a,book,refresh);
                }).setNegativeButton(Ui.tr("Cancel"),null).show();
    }
    private static void cameras(Activity a,CameraBook book,Runnable refresh){
        String[] labels=new String[book.size()];
        for(int i=0;i<labels.length;i++){
            CameraBook.Entry e=book.get(i);
            labels[i]=e.name+"    ·    "+name(TerasCamera.manualZone(a,e.id));
        }
        SettingsPage.builder(a).setTitle(Ui.tr("Time zone per camera")).setItems(labels,(d,i)->
                pick(a,book.get(i),()->{
                    refresh.run();
                    cameras(a,book,refresh);
                },()->cameras(a,book,refresh))).setNegativeButton(Ui.tr("Done"),null)
                .setOnCancelListener(d->show(a,book,refresh)).show();
    }
    private static void save(Activity a,CameraBook.Entry e,String id,Runnable refresh){
        TerasCamera.setZone(a,TerasClock.MANUAL,e.id,id);
        refresh.run();
    }
    static void pick(Activity a,CameraBook.Entry e,Runnable refresh){
        pick(a,e,refresh,()->{});
    }
    private static void pick(Activity a,CameraBook.Entry e,Runnable refresh,Runnable back){
        String current=TerasCamera.manualZone(a,e.id);
        List<String> ids=new ArrayList<>(Arrays.asList(QUICK));
        if(!current.isEmpty() && !ids.contains(current))ids.add(current);
        String[] labels=new String[ids.size()+1];
        for(int i=0;i<ids.size();i++)labels[i]=name(ids.get(i));
        labels[ids.size()]=Ui.tr("Other time zones…");
        SettingsPage.builder(a).setTitle(Ui.tr("Time zone · ")+e.name)
                .setSingleChoiceItems(labels,ids.indexOf(current),(d,i)->{
                    d.dismiss();
                    if(i==ids.size())regions(a,e,refresh,back);
                    else save(a,e,ids.get(i),refresh);
                }).setNegativeButton(Ui.tr("Back"),(d,i)->back.run()).show();
    }
    private static void regions(Activity a,CameraBook.Entry e,Runnable refresh,Runnable back){
        TreeMap<String,List<String>> groups=new TreeMap<>();
        for(String id:new TreeSet<>(ZoneId.getAvailableZoneIds())){
            int slash=id.indexOf('/');
            String region=slash<0?Ui.tr("More"):id.substring(0,slash);
            groups.computeIfAbsent(region,k->new ArrayList<>()).add(id);
        }
        String[] regions=groups.keySet().toArray(new String[0]);
        SettingsPage.builder(a).setTitle(Ui.tr("Choose region")).setItems(regions,(d,i)->{
            List<String> ids=groups.get(regions[i]);
            String[] labels=new String[ids.size()];
            for(int j=0;j<labels.length;j++)labels[j]=name(ids.get(j));
            SettingsPage.builder(a).setTitle(Ui.tr("Time zone · ")+e.name)
                    .setItems(labels,(list,j)->save(a,e,ids.get(j),refresh))
                    .setNegativeButton(Ui.tr("Back"),(q,j)->regions(a,e,refresh,back)).show();
        }).setNegativeButton(Ui.tr("Back"),(d,i)->pick(a,e,refresh,back)).show();
    }
}
