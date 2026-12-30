package app.seirama.tv;

import java.net.URI;
import java.util.*;
import org.json.JSONArray;

/** Ordered local camera metadata. Passwords are stored separately in Android Keystore-backed records. */
final class CameraBook {
    static final String[] ICONS={"home","blinds","tv","bedtime","lightbulb","apps"};
    static final String[] ICON_NAMES=Labels.options(new String[]{Labels.key("House"),Labels.key("Gate"),Labels.key("TV room"),Labels.key("Bedroom"),Labels.key("launcher|Light"),Labels.key("More")});
    static final String[] QUALITY=Labels.options(new String[]{Labels.key("Automatic"),Labels.key("Low"),Labels.key("High")});
    static final int[] INTERVAL={10,15,30,60};
    static final String LEGACY="account";
    static final class Entry {
        final String id,name,url;
        final int icon;
        Entry(String id,String name,String url,int icon){
            this.id=id;this.name=name;this.url=url;this.icon=icon;
        }
        String address(){return URI.create(url).getAuthority();}
        String aad(){return LEGACY.equals(id)?url:id+"\n"+url;}
    }
    final ArrayList<Entry> items=new ArrayList<>();
    boolean unreadable;
    String primary="";
    int quality,period=1;
    int size(){return items.size();}
    int index(String id){
        for(int i=0;i<size();i++)if(items.get(i).id.equals(id))return i;
        return -1;
    }
    int start(){return Math.max(0,index(primary));}
    Entry get(int pos){return items.get(pos);}
    void put(Entry entry){
        int i=index(entry.id);
        if(i<0)items.add(entry);else items.set(i,entry);
    }
    void remove(String id){
        int i=index(id);
        if(i>=0)items.remove(i);
        if(primary.equals(id))primary="";
    }
    void move(int i,int delta){
        if(i>=0 && i<size() && i+delta>=0 && i+delta<size())Collections.swap(items,i,i+delta);
    }
    boolean low(boolean grid,boolean fullscreen){
        return grid || quality==1 || quality==0 && !fullscreen;
    }
    int pages(){return (size()+3)/4;}
    int step(int at,int delta){return size()==0?-1:Math.floorMod(at+delta,size());}
    int gridStep(int at,int dx,int dy){
        if(size()==0)return -1;
        if(dx!=0)return step(at,dx);
        int next=at+2*dy;
        if(next>=0 && next<size())return next;
        if(next==size() && dy>0 && at+1<size())return size()-1;
        return at;
    }
    static String endpoint(String base,String address,String port){
        String home=base.isEmpty()?null:URI.create(base).getHost();
        if(!base.isEmpty() && (home==null || address==null || !address.startsWith(home.substring(0,home.lastIndexOf('.')+1))))
            throw new IllegalArgumentException(Labels.tr("Use the selected camera network"));
        return cameraUrl(base.isEmpty()?"https":"http",address,port);
    }
    static String cameraUrl(String scheme,String address,String port){
        if(!"http".equals(scheme) && !"https".equals(scheme))throw new IllegalArgumentException(Labels.tr("Invalid protocol"));
        if(address==null || port==null || !address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}") || !port.matches("[0-9]{1,5}")
                || !(address.startsWith("10.") || address.startsWith("192.168.") || address.matches("172\\.(1[6-9]|2[0-9]|3[01])\\..+")))
            throw new IllegalArgumentException(Labels.tr("Use a private IPv4 address and ONVIF port"));
        for(String part:address.split("[.]")){
            int value=Integer.parseInt(part);
            if(value>255 || !part.equals(Integer.toString(value)))throw new IllegalArgumentException(Labels.tr("Invalid IP"));
        }
        String prefix=address.substring(0,address.lastIndexOf('.')+1);
        int n=Integer.parseInt(address.substring(prefix.length())),p=Integer.parseInt(port);
        if(n<1 || n>254 || !(prefix+n).equals(address) || p<1 || p>65535)
            throw new IllegalArgumentException(Labels.tr("Check the IP and ONVIF port"));
        return scheme+"://"+address+":"+p+"/onvif/device_service";
    }
    static CameraBook read(String saved,String url,boolean legacy)throws Exception{
        CameraBook b=new CameraBook();
        if(saved==null){
            if(legacy && !url.isEmpty())b.items.add(new Entry(LEGACY,Labels.tr("Camera 1"),url,0));
            return b;
        }
        JSONArray root=new JSONArray(saved);
        b.primary=root.getString(0);
        b.quality=root.getInt(1);b.period=root.getInt(2);
        if(b.quality<0 || b.quality>=QUALITY.length || b.period<0 || b.period>=INTERVAL.length)
            throw new IllegalArgumentException();
        for(int i=3;i<root.length();i++){
            JSONArray row=root.getJSONArray(i);
            String id=row.getString(0),name=row.getString(1),path=row.getString(2);
            int icon=row.getInt(3);
            URI u=URI.create(path);
            if(!(LEGACY.equals(id) || id.matches("cam_[a-f0-9-]{36}")) || b.index(id)>=0 ||
                    !path.equals(cameraUrl(u.getScheme(),u.getHost(),String.valueOf(u.getPort()))) ||
                    name.trim().isEmpty() || icon<0 || icon>=ICONS.length)throw new IllegalArgumentException();
            b.put(new Entry(id,name,path,icon));
        }
        return b;
    }
    String write(){
        JSONArray data=new JSONArray().put(primary).put(quality).put(period);
        for(Entry e:items)data.put(new JSONArray().put(e.id).put(e.name).put(e.url).put(e.icon));
        return data.toString();
    }
    // Prefer a substream for the grid. Avoid unsupported UHD streams if a usable alternative exists.
    static int score(int width,boolean low){
        if(width<=0)return 1;
        if(width>1920)return 2;
        return low?3000-width:width+3;
    }
}
