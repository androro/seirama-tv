package app.seirama.tv;

import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
import java.io.StringReader;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;

/** Optional BMKG forecasts keyed by the ADM4 code selected on this device. */
final class Bmkg {
    static final String ROOT="https://www.bmkg.go.id/";
    static final String RSS=ROOT+"alerts/nowcast/id";
    static boolean valid(String code){return code.matches("[0-9]{2}[.][0-9]{2}[.][0-9]{2}[.][0-9]{4}");}
    static String url(String code){
        if(!valid(code))throw new IllegalArgumentException("ADM4");
        return ROOT+"publik/cuaca/"+code;
    }
    static final class Slot {
        final long at;
        final int celsius,humidity,wmo;
        final double wind;
        final String condition;
        Slot(long at,int t,int h,String desc,double ws){
            this.at=at;celsius=t;humidity=h>=0 && h<=100?h:-1;condition=desc;
            wind=ws>=0 && ws<=500?ws:Double.NaN;
            String s=desc.toLowerCase(Locale.ROOT);
            wmo=s.contains("petir") || s.contains("kilat")?95:s.contains("lebat")?65:
                    s.contains("hujan")?(s.contains("ringan")?61:63):s.contains("gerimis")?51:
                    s.contains("kabut") || s.contains("asap") || s.contains("udara kabur")?45:
                    s.contains("cerah berawan")?2:s.contains("cerah")?0:3;
        }
    }
    static List<Slot> forecast(String body,String village)throws Exception{
        JSONObject root=new JSONObject(body);
        if(!village.equals(root.getJSONObject("lokasi").getString("adm4")))throw new IllegalArgumentException("lokasi");
        JSONArray days=root.getJSONArray("data").getJSONObject(0).getJSONArray("cuaca");
        TreeMap<Long,Slot> out=new TreeMap<>();
        for(int d=0;d<days.length();d++){
            JSONArray slots=days.getJSONArray(d);
            for(int i=0;i<slots.length();i++){
                JSONObject obj=slots.getJSONObject(i);
                String iso=obj.optString("datetime","");
                if(iso.isEmpty())iso=obj.getString("utc_datetime").replace(' ','T')+"Z";
                long at=Instant.parse(iso).toEpochMilli();
                int t=obj.optInt("t",-100),h=obj.optInt("hu",-1);
                String desc=obj.isNull("weather_desc")?"":obj.getString("weather_desc").trim();
                if(desc.length()>0 && desc.length()<100 && t>=-40 && t<=60)
                    out.put(at,new Slot(at,t,h,desc,obj.optDouble("ws",Double.NaN)));
            }
        }
        if(out.isEmpty())throw new IllegalArgumentException("prakiraan kosong");
        return new ArrayList<>(out.values());
    }

    private static Element xml(String text,String expected)throws Exception{
        if(text.contains("<!DOCTYPE") || text.contains("<!ENTITY"))throw new IllegalArgumentException("DTD");
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setExpandEntityReferences(false);
        Element root=factory.newDocumentBuilder().parse(new InputSource(new StringReader(text))).getDocumentElement();
        if(!expected.equals(root.getLocalName()))throw new IllegalArgumentException("format");
        return root;
    }
    private static NodeList tags(Element el,String name){return el.getElementsByTagNameNS("*",name);}
    private static String text(Element el,String name){
        Node first=tags(el,name).item(0);
        return first==null?"":first.getTextContent().trim();
    }
    static Set<String> links(String feed,String province)throws Exception{
        Element root=xml(feed,"rss");
        if(tags(root,"channel").getLength()==0 || !text(root,"title").contains("BMKG"))
            throw new IllegalArgumentException("RSS");
        LinkedHashSet<String> links=new LinkedHashSet<>();
        NodeList items=tags(root,"item");
        for(int i=0;i<items.getLength();i++){
            Element item=(Element)items.item(i);
            if(province.isEmpty() || !text(item,"title").toLowerCase(Locale.ROOT).contains(province.toLowerCase(Locale.ROOT)))continue;
            String href=text(item,"link");
            if(!href.startsWith(RSS+"/") || !href.substring(RSS.length()+1).matches("[a-zA-Z0-9_-]{1,96}_alert[.]xml")
                    || links.size()>=10)throw new IllegalArgumentException("tautan CAP");
            links.add(href);
        }
        return links;
    }
    static final class Warning {
        final String event;
        final long from,until;
        Warning(String event,long from,long until){this.event=event;this.from=from;this.until=until;}
        boolean active(long now){return now>=from && now<until;}
    }
    // CAP coordinates are latitude,longitude. Only a point in the published area qualifies.
    static boolean contains(String polygon,double lat,double lon){
        String[] points=polygon.trim().split("\\s+");
        if(points.length<3)throw new IllegalArgumentException("poligon");
        double y0=0,x0=0;
        boolean inside=false;
        for(int i=0;i<=points.length;i++){
            String pair=points[i%points.length];
            int comma=pair.indexOf(',');
            double y=Double.parseDouble(pair.substring(0,comma)),x=Double.parseDouble(pair.substring(comma+1));
            if(!(Math.abs(y)<=90 && Math.abs(x)<=180))throw new IllegalArgumentException("koordinat");
            if(i>0 && (y>lat)!=(y0>lat) && lon<(x0-x)*(lat-y)/(y0-y)+x)inside=!inside;
            x0=x;y0=y;
        }
        return inside;
    }
    static List<Warning> warnings(String body,String village,double lat,double lon,String province)throws Exception{
        if(!valid(village))throw new IllegalArgumentException("ADM4");
        Element root=xml(body,"alert");
        List<Warning> out=new ArrayList<>();
        String type=text(root,"msgType");
        if(!"Actual".equals(text(root,"status")) || !("Alert".equals(type)||"Update".equals(type))
                || !"Public".equals(text(root,"scope")))return out;
        NodeList infos=tags(root,"info");
        if(infos.getLength()==0)throw new IllegalArgumentException("CAP");
        for(int j=0;j<infos.getLength();j++){
            Element info=(Element)infos.item(j);
            boolean hit=false;
            NodeList areas=tags(info,"area");
            if(areas.getLength()==0)throw new IllegalArgumentException("wilayah");
            for(int a=0;a<areas.getLength() && !hit;a++){
                Element area=(Element)areas.item(a);
                NodeList polygons=tags(area,"polygon");
                for(int p=0;p<polygons.getLength() && !hit;p++)
                    hit=contains(polygons.item(p).getTextContent(),lat,lon);
                if(polygons.getLength()==0){
                    String region=text(area,"areaDesc");
                    NodeList codes=tags(area,"geocode");
                    for(int c=0;c<codes.getLength();c++){
                        String code=text((Element)codes.item(c),"value");
                        hit|=code.equals(village.substring(0,8)) || code.equals(village);
                    }
                    if(!hit && codes.getLength()==0 && region.equalsIgnoreCase(province))
                        throw new IllegalArgumentException("wilayah tidak rinci");
                }
            }
            if(!hit)continue;
            String event=text(info,"event").replaceAll("\\s+"," ");
            long begin=OffsetDateTime.parse(text(info,"effective")).toInstant().toEpochMilli();
            if(!text(info,"onset").isEmpty())begin=Math.max(begin,OffsetDateTime.parse(text(info,"onset")).toInstant().toEpochMilli());
            long end=OffsetDateTime.parse(text(info,"expires")).toInstant().toEpochMilli();
            if(event.isEmpty() || event.length()>150 || end<=begin)throw new IllegalArgumentException("waktu CAP");
            out.add(new Warning(event,begin,end));
        }
        return out;
    }
}
