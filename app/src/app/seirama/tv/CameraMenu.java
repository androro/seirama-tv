package app.seirama.tv;

import android.app.Activity;
import android.content.Intent;
import java.util.*;

/** Only an opaque local record id crosses activities. No credentials in menus or intents. */
final class CameraMenu {
    static final Map<String,String> status=new HashMap<>();
    private final Activity host;
    private final List<String> labels=new ArrayList<>();
    private final List<Runnable> actions=new ArrayList<>();
    private CameraMenu(Activity host){this.host=host;}
    private void add(String label,Runnable action){labels.add(label);actions.add(action);}
    private void show(String title){
        SettingsPage.builder(host).setTitle(title)
                .setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run())
                .setNegativeButton(Ui.tr("Cancel"),null).show();
    }
    static void edit(Activity a,String id){
        a.startActivity(new Intent(a,TerasActivity.class).putExtra("id",id));
    }
    static void preview(Activity a,TerasView v){
        CameraBook b=v.book;
        CameraMenu menu=new CameraMenu(a);
        String id=v.entry().id;
        menu.add(Ui.tr("Full screen"),()->CameraWallActivity.open(a,id,CameraWallActivity.SINGLE));
        if(b.size()>1){
            menu.add(Ui.tr("Select camera"),()->{
                String[] names=new String[b.size()];
                for(int i=0;i<names.length;i++)names[i]=b.get(i).name;
                SettingsPage.builder(a).setTitle(Ui.tr("CCTV cameras")).setSingleChoiceItems(names,v.index,(d,i)->{
                    v.choose(i);d.dismiss();
                }).setNegativeButton(Ui.tr("Cancel"),null).show();
            });
            menu.add("Grid 2 × 2",()->CameraWallActivity.open(a,id,CameraWallActivity.GRID));
            menu.add(Ui.tr("Patrol · ")+CameraBook.INTERVAL[b.period]+Ui.tr(" sec"),()->CameraWallActivity.open(a,id,CameraWallActivity.PATROL));
        }
        menu.add(Ui.tr("Edit camera"),()->edit(a,id));
        menu.add(Ui.tr("Add camera"),()->edit(a,null));
        menu.add(Ui.tr("Camera settings"),()->a.startActivity(new Intent(a,SettingsActivity.class).putExtra("neoSection",NeoSettings.CAMERA)));
        menu.show(v.entry().name);
    }
    static void manage(Activity a,CameraBook book,int index,Runnable refresh){
        CameraBook.Entry e=book.get(index);
        CameraMenu menu=new CameraMenu(a);
        menu.add(Ui.tr("View camera"),()->CameraWallActivity.open(a,e.id,CameraWallActivity.SINGLE));
        menu.add(Ui.tr("Edit name, icon, address or account"),()->edit(a,e.id));
        if(TerasCamera.zoneMode(a)==TerasClock.MANUAL)
            menu.add(Ui.tr("Camera time zone"),()->CameraZones.pick(a,e,refresh));
        menu.add(Ui.tr("Check ONVIF connection"),()->{
            if(Ui.tr("Checking…").equals(Ui.savedStatus(status.get(e.id))))return;
            status.put(e.id,Ui.tr("Checking…"));refresh.run();
            TerasView.IO.execute(()->{
                String message;
                try{TerasCamera.load(a,e).stream(true);message=Ui.tr("ONVIF OK · Video untested");}
                catch(TerasCamera.Denied denied){message=Ui.tr("Account rejected");}
                catch(Exception ex){message=Ui.tr("Unreachable");}
                String result=message;
                a.runOnUiThread(()->{
                    if(Ui.tr("Checking…").equals(Ui.savedStatus(status.get(e.id))))status.put(e.id,result);
                    if(!a.isDestroyed() && !a.isFinishing())refresh.run();
                });
            });
        });
        if(book.size()>1){
            boolean favorite=e.id.equals(book.primary);
            menu.add(favorite?Ui.tr("Remove from favorites"):Ui.tr("Set as favorite camera"),()->{
                book.primary=favorite?"":e.id;TerasCamera.update(a,book);refresh.run();
            });
            if(index>0)menu.add(Ui.tr("Move up"),()->{book.move(index,-1);TerasCamera.update(a,book);refresh.run();});
            if(index+1<book.size())menu.add(Ui.tr("Move down"),()->{book.move(index,1);TerasCamera.update(a,book);refresh.run();});
        }
        menu.add(Ui.tr("Remove from TV"),()->ThemeDialogs.builder(a).setTitle(Ui.tr("Remove ")+e.name+"?")
                .setMessage(Ui.tr("This removes the account from the TV. Camera settings stay the same."))
                .setNegativeButton(Ui.tr("Cancel"),null).setPositiveButton(Ui.tr("Delete"),(d,i)->{
                    TerasCamera.forget(a,e.id);status.remove(e.id);refresh.run();
                }).show());
        menu.show(e.name+" · "+CameraBook.ICON_NAMES[e.icon]);
    }
}
