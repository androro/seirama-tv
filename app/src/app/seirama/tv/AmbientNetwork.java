package app.seirama.tv;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;

/** One in-memory snapshot. No network scans, address lookup, logging or persistent network names. */
final class AmbientNetwork {
    static final int REQUEST=63;
    final String device,network;
    final int icon;
    private AmbientNetwork(String device,String network,int icon){
        this.device=device;this.network=network;this.icon=icon;
    }
    static boolean allowed(Context ctx){
        return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    @SuppressWarnings("deprecation")
    static AmbientNetwork read(Context ctx,boolean showSsid){
        String name=null;
        try{name=Settings.Global.getString(ctx.getContentResolver(),"device_name");}catch(RuntimeException ignored){}
        name=AmbientBanner.device(name,Build.MODEL);
        try{
            ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
            if(caps!=null){
                if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                    String ssid=null;
                    if(showSsid && allowed(ctx))try{
                        // Android 11 on the TV Stick exposes its active SSID via WifiManager.
                        WifiManager wifi=ctx.getApplicationContext().getSystemService(WifiManager.class);
                        WifiInfo info=wifi==null?null:wifi.getConnectionInfo();
                        if(info!=null)ssid=info.getSSID();
                    }catch(RuntimeException restricted){}
                    return new AmbientNetwork(name,AmbientBanner.network(ssid),R.drawable.widget_network);
                }
                if(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                    return new AmbientNetwork(name,"Ethernet",R.drawable.ambient_lan);
                if(caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                    return new AmbientNetwork(name,"VPN",R.drawable.ambient_lan);
                return new AmbientNetwork(name,Ui.tr("Network connected"),R.drawable.ambient_lan);
            }
        }catch(RuntimeException ignored){
            return new AmbientNetwork(name,Ui.tr("Network unavailable"),R.drawable.ambient_offline);
        }
        return new AmbientNetwork(name,Ui.tr("Disconnected"),R.drawable.ambient_offline);
    }
}
