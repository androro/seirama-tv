package app.seirama.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.xml.parsers.DocumentBuilderFactory;

/** Local ONVIF account. Never store or log the camera's URI with credentials. */
final class TerasCamera {
    private static final String ALIAS = "app.seirama.tv.teras";
    private static final String DEVICE = "http://www.onvif.org/ver10/device/wsdl";
    private static final String MEDIA = "http://www.onvif.org/ver10/media/wsdl";
    private static final String POLICY = "http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-";
    private static final SecureRandom RNG = new SecureRandom();
    static final class Denied extends IOException {}
    final String user, password;
    final CameraBook.Entry camera;
    private long offset;
    java.time.ZoneId reportedZone;

    TerasCamera(CameraBook.Entry camera,String user, String password) {
        this.camera=camera;
        this.user = user;
        this.password = password;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("teras_local", Context.MODE_PRIVATE);
    }

    static int zoneMode(Context c){
        int mode=prefs(c).getInt("zoneMode",TerasClock.DEVICE);
        return mode>=0 && mode<TerasClock.MODES.length?mode:TerasClock.DEVICE;
    }
    static String manualZone(Context c,String id){
        return prefs(c).getString("zone."+id,"");
    }
    static void setZone(Context c,int mode,String id,String zone){
        SharedPreferences.Editor edit=prefs(c).edit().putInt("zoneMode",mode);
        if(mode==TerasClock.MANUAL && id!=null && TerasClock.named(zone)!=null)
            edit.putString("zone."+id,zone);
        edit.apply();
        Prefs.changed();
    }

    static synchronized CameraBook book(Context c){
        SharedPreferences sp=prefs(c);
        try{return CameraBook.read(sp.getString("cameras",null),Config.TERAS,sp.contains("account"));}
        catch(Exception e){
            CameraBook unavailable=new CameraBook();
            unavailable.unreadable=true;
            return unavailable;
        }
    }
    static synchronized void update(Context c,CameraBook b){
        if(b.unreadable)return;
        prefs(c).edit().putString("cameras",b.write()).apply();
        Prefs.changed();
    }
    static synchronized void forget(Context c,String id){
        CameraBook b=book(c);
        if(b.index(id)<0)return;
        b.remove(id);
        prefs(c).edit().remove(id).remove("zone."+id).putString("cameras",b.write()).apply();
        Prefs.changed();
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null || !create) return existing;
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return gen.generateKey();
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }

    void save(Context c) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        cipher.updateAAD(bytes(camera.aad()));
        String value = b64(cipher.getIV()) + "." + b64(cipher.doFinal(bytes(user + "\n" + password)));
        synchronized(TerasCamera.class){
            CameraBook b=book(c);
            if(b.unreadable)throw new IOException();
            boolean first=b.size()==0;
            b.put(camera);
            if (!prefs(c).edit().putString(camera.id,value).putString("cameras",b.write()).commit())throw new IOException();
            if(first)Prefs.store().edit().putBoolean("neoCard"+NeoPrefs.CAMERA,true).apply();
            Prefs.changed();
        }
    }

    static TerasCamera load(Context c,CameraBook.Entry entry) throws Exception {
        String value = prefs(c).getString(entry.id, "");
        int sep = value.indexOf('.');
        if (sep <= 0) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Base64.decode(value.substring(0, sep), Base64.NO_WRAP)));
        cipher.updateAAD(bytes(entry.aad()));
        String pair = new String(cipher.doFinal(Base64.decode(value.substring(sep + 1), Base64.NO_WRAP)), StandardCharsets.UTF_8);
        int nl = pair.indexOf('\n');
        return new TerasCamera(entry,pair.substring(0, nl), pair.substring(nl + 1));
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String token() throws Exception {
        byte[] nonce = new byte[20];
        RNG.nextBytes(nonce);
        String created = Instant.ofEpochMilli(System.currentTimeMillis() + offset).truncatedTo(ChronoUnit.SECONDS).toString();
        // The ONVIF UsernameToken profile defines PasswordDigest as SHA-1(nonce + created + password).
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        md.update(nonce);
        md.update(bytes(created));
        String digest = b64(md.digest(bytes(password)));
        return "<s:Header><w:Security s:mustUnderstand=\"1\" xmlns:w=\"" + POLICY + "wssecurity-secext-1.0.xsd\""
                + " xmlns:u=\"" + POLICY + "wssecurity-utility-1.0.xsd\"><w:UsernameToken><w:Username>" + escape(user)
                + "</w:Username><w:Password Type=\"" + POLICY + "username-token-profile-1.0#PasswordDigest\">" + digest
                + "</w:Password><w:Nonce EncodingType=\"" + POLICY + "soap-message-security-1.0#Base64Binary\">" + b64(nonce)
                + "</w:Nonce><u:Created>" + created + "</u:Created></w:UsernameToken></w:Security></s:Header>";
    }

    private static Element first(Element e, String name) {
        return e == null ? null : (Element) e.getElementsByTagNameNS("*", name).item(0);
    }
    private static String text(Element e, String name) {
        Element node = first(e, name);
        return node == null ? "" : node.getTextContent().trim();
    }

    // Pin the socket to the same Wi-Fi or Ethernet network whose link address we checked.
    private static String localSoap(URI url,String type,byte[] payload)throws Exception{
        java.net.InetAddress ip=OnvifHttp.target(url);
        android.net.ConnectivityManager cm=Prefs.context().getSystemService(android.net.ConnectivityManager.class);
        android.net.Network net=cm.getActiveNetwork();
        if(net==null)throw new IOException();
        android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(net);
        android.net.LinkProperties links=cm.getLinkProperties(net);
        if(caps==null || links==null || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)
                || !(caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)))throw new IOException();
        boolean reachable=false;
        for(android.net.LinkAddress addr:links.getLinkAddresses()){
            if(addr.getAddress().equals(ip))throw new IOException();
            reachable|=OnvifHttp.direct(addr.getAddress().getAddress(),addr.getPrefixLength(),ip.getAddress());
        }
        if(!reachable)throw new IOException();
        try(java.net.Socket socket=net.getSocketFactory().createSocket()){
            socket.connect(new java.net.InetSocketAddress(ip,url.getPort()),3500);
            socket.setSoTimeout(4500);
            return OnvifHttp.post(socket,url,type,payload);
        }catch(OnvifHttp.Denied denied){throw new Denied();}
    }

    private Element call(URI url, String ns, String action, String body, boolean auth) throws Exception {
        if (Thread.currentThread().isInterrupted()) throw new IOException();
        String envelope = "<s:Envelope xmlns:s=\"http://www.w3.org/2003/05/soap-envelope\" xmlns:m=\"" + ns
                + "\" xmlns:t=\"http://www.onvif.org/ver10/schema\">" + (auth ? token() : "")
                + "<s:Body><m:" + action + ">" + body + "</m:" + action + "></s:Body></s:Envelope>";
        String type="application/soap+xml; charset=utf-8; action=\""+ns+"/"+action+"\"";
        byte[] payload=bytes(envelope);
        String raw;
        if("http".equals(url.getScheme()))raw=localSoap(url,type,payload);
        else if("https".equals(url.getScheme()))raw=https(url,type,payload);
        else throw new IOException();
        return parse(raw,action);
    }

    private static String https(URI url,String type,byte[] payload)throws Exception{
        HttpURLConnection conn = (HttpURLConnection) url.toURL().openConnection(Proxy.NO_PROXY);
        conn.setConnectTimeout(3500);
        conn.setReadTimeout(4500);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type",type);
        conn.setFixedLengthStreamingMode(payload.length);
        try {
            try (java.io.OutputStream out = conn.getOutputStream()) { out.write(payload); }
            int status = conn.getResponseCode();
            if (status == 401 || status == 403) throw new Denied();
            if (status != 200 && status != 500) throw new IOException();
            ByteArrayOutputStream xml = new ByteArrayOutputStream();
            try (InputStream in = status == 200 ? conn.getInputStream() : conn.getErrorStream()) {
                if (in == null) throw new IOException();
                byte[] chunk = new byte[4096];
                for (int n; (n = in.read(chunk)) != -1;) {
                    if (xml.size() + n > 512 * 1024) throw new IOException();
                    xml.write(chunk, 0, n);
                }
            }
            return xml.toString("UTF-8");
        } finally { conn.disconnect(); }
    }

    private static Element parse(String raw,String action)throws Exception{
            if (raw.contains("<!DOCTYPE") || raw.contains("<!ENTITY") || raw.indexOf(0) >= 0) throw new IOException();
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setExpandEntityReferences(false);
            Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes(raw)));
            Element root = doc.getDocumentElement();
            Element fault = first(root, "Fault");
            if (fault != null) {
                String reason = fault.getTextContent().toLowerCase(Locale.ROOT);
                if (reason.contains("authoriz") || reason.contains("security") || reason.contains("authenticat")) throw new Denied();
                throw new IOException();
            }
            Element result = first(root, action + "Response");
            if (result == null) throw new IOException();
            return result;
    }

    // Some cameras advertise the previous DHCP lease. Only use paths on the configured camera.
    private static URI local(URI device, String target, String scheme) throws Exception {
        URI u = new URI(target);
        if (!scheme.equalsIgnoreCase(u.getScheme()) || u.getHost() == null || u.getPort() > 65535
                || u.getRawPath() == null || u.getRawPath().contains("\\")) throw new IOException();
        int port = u.getPort() > 0 ? u.getPort() : ("rtsp".equals(scheme) ? 554 : device.getPort());
        String path = u.getRawPath() + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
        return new URI(scheme + "://" + device.getHost() + ":" + port + path);
    }

    private static java.time.LocalDateTime reading(Element e){
        if(e==null)return null;
        try{
            return java.time.LocalDateTime.of(Integer.parseInt(text(e,"Year")),Integer.parseInt(text(e,"Month")),
                    Integer.parseInt(text(e,"Day")),Integer.parseInt(text(e,"Hour")),
                    Integer.parseInt(text(e,"Minute")),Integer.parseInt(text(e,"Second")));
        }catch(java.time.DateTimeException | NumberFormatException invalid){return null;}
    }
    String stream(boolean low) throws Exception {
        URI device = new URI(camera.url);
        if(!camera.url.equals(CameraBook.cameraUrl(device.getScheme(),device.getHost(),String.valueOf(device.getPort()))))
            throw new IOException();
        try {
            Element info=call(device,DEVICE,"GetSystemDateAndTime","",false);
            java.time.LocalDateTime utc=reading(first(info,"UTCDateTime"));
            if(utc!=null)offset=utc.toInstant(java.time.ZoneOffset.UTC).toEpochMilli()-System.currentTimeMillis();
            reportedZone=TerasClock.reported(text(info,"TZ"),utc,reading(first(info,"LocalDateTime")));
        } catch (Exception ignored) { /* use the TV clock */ }
        Element caps = call(device, DEVICE, "GetCapabilities", "<m:Category>Media</m:Category>", true);
        URI media = local(device, text(first(caps, "Media"), "XAddr"), device.getScheme());
        NodeList profiles = call(media, MEDIA, "GetProfiles", "", true).getElementsByTagNameNS("*", "Profiles");
        String selected = "", alternate = "";
        int best = -1, other = -1;
        for (int i = 0; i < profiles.getLength(); i++) {
            Element profile = (Element) profiles.item(i);
            String token = profile.getAttribute("token");
            if (token.isEmpty()) continue;
            Element video = first(profile, "VideoEncoderConfiguration");
            int score = video == null ? 0 : 1, fallback = score;
            try {
                int width = Integer.parseInt(text(video,"Width"));
                score = CameraBook.score(width,low);
                fallback = CameraBook.score(width,!low);
            } catch (NumberFormatException ignored) {}
            if (score > best) { selected = token; best = score; }
            if (fallback > other) { alternate = token; other = fallback; }
        }
        if (selected.isEmpty()) throw new IOException();
        try { return streamUri(device,media,selected); }
        catch (Denied denied) { throw denied; }
        catch (IOException failure) {
            if (alternate.isEmpty() || selected.equals(alternate) || failure instanceof java.io.InterruptedIOException)
                throw failure;
            return streamUri(device,media,alternate);
        }
    }
    private String streamUri(URI device, URI media, String selected) throws Exception {
        String request = "<m:StreamSetup><t:Stream>RTP-Unicast</t:Stream><t:Transport><t:Protocol>RTSP</t:Protocol>"
                + "</t:Transport></m:StreamSetup><m:ProfileToken>" + escape(selected) + "</m:ProfileToken>";
        Element response = call(media, MEDIA, "GetStreamUri", request, true);
        return local(device, text(response, "Uri"), "rtsp").toASCIIString();
    }
}
