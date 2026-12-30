package app.seirama.tv;
import java.time.Instant;
import java.util.*;

public final class BmkgTest {
    static int count;
    static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        count++;
    }
    private static final String RSS="<rss><channel><title>Peringatan Dini Cuaca BMKG</title><item><title>Hujan Lebat di Wilayah Uji</title><link>"+
            Bmkg.RSS+"/JBR2026122801_alert.xml</link></item></channel></rss>";
    private static final String CODE="99.11.22.3333", REGION="Wilayah Uji";
    private static final String SHAPE="-1,110 -1,112 1,112 1,110 -1,110";
    private static List<Bmkg.Warning> alerts(String body)throws Exception{
        return Bmkg.warnings(body,CODE,0,111,REGION);
    }
    private static final String ALERT="<alert xmlns=\"urn:oasis:names:tc:emergency:cap:1.2\"><status>Actual</status><msgType>Alert</msgType>"+
            "<scope>Public</scope><info><effective>2026-12-28T12:00:00+07:00</effective><expires>2026-12-28T13:00:00+07:00</expires>"+
            "<event>Hujan dan Petir</event><area><areaDesc>Wilayah Uji</areaDesc><polygon>"+SHAPE+"</polygon></area></info></alert>";
    public static void main(String[] args)throws Exception{
        check(Bmkg.valid(CODE) && Bmkg.url(CODE).endsWith(CODE) && !Bmkg.valid("../example"),"ADM4");
        check(Bmkg.links(RSS,REGION).size()==1,"feed");
        check(Bmkg.links(RSS.replace("Wilayah Uji","Wilayah Lain"),REGION).isEmpty(),"other province");
        for(String bad:new String[]{RSS.replace("www.bmkg.go.id","example.org"),RSS.replace("JBR","../JBR"),"<!DOCTYPE rss>"+RSS,"<html></html>"}){
            boolean rejected=false;
            try{Bmkg.links(bad,REGION);}catch(Exception e){rejected=true;}
            check(rejected,"invalid RSS");
        }
        check(Bmkg.warnings(ALERT,CODE,10,111,REGION).isEmpty(),"outside polygon");
        Bmkg.Warning w=alerts(ALERT).get(0);
        long start=Instant.parse("2026-12-28T05:00:00Z").toEpochMilli();
        check(!w.active(start-1) && w.active(start) && w.active(start+3599999) && !w.active(start+3600000),"active range");
        for(String s:new String[]{"Test","Exercise","Draft"})check(alerts(ALERT.replace("Actual",s)).isEmpty(),"not actual");
        check(alerts(ALERT.replace(">Alert<",">Cancel<")).isEmpty(),"cancel");
        check(alerts(ALERT.replace(">Alert<",">Update<")).size()==1,"update");
        String district=ALERT.replace("<polygon>"+SHAPE+"</polygon>","<geocode><value>99.11.22</value></geocode>");
        check(alerts(district).size()==1 && alerts(district.replace("99.11.22","99.11.23")).isEmpty(),"district");
        String body="{\"lokasi\":{\"adm4\":\""+CODE+"\"},\"data\":[{\"cuaca\":[[{\"datetime\":\"2026-01-01T00:00:00Z\",\"t\":26,\"hu\":73,\"weather_desc\":\"Cerah\"}]]}]}";
        check(Bmkg.forecast(body,CODE).get(0).celsius==26,"forecast");
        try{Bmkg.forecast(body,"99.11.22.4444");throw new AssertionError();}catch(IllegalArgumentException expected){count++;}
        System.out.println("BMKG: "+count+" checks passed");
    }
}
