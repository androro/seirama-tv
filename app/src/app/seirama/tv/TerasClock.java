package app.seirama.tv;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The display uses the TV's instant. Only the zone comes from the selected source. */
final class TerasClock {
    static final String KEY="nothingCctv";
    static final int DEVICE=0, CAMERA=1, MANUAL=2;
    static final String[] MODES=Labels.options(new String[]{Labels.key("Follow device"),Labels.key("Follow camera location"),"Manual"});
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy",new Locale("id","ID"));
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT);
    private static final DateTimeFormatter SHORT=DateTimeFormatter.ofPattern("z",Locale.ENGLISH);
    private long second=Long.MIN_VALUE,day=Long.MIN_VALUE;
    private ZoneId selected,lastZone;
    private ZoneOffset lastOffset;
    private boolean fallback;
    String date="",time="",label="";
    static boolean fresh(long now,long received){return now>=received && now-received<2500;}
    static long delay(long now){return 1000-Math.floorMod(now,1000L);}

    static ZoneId named(String id){
        if(id==null || id.isEmpty())return null;
        try{return ZoneId.of(id);}
        catch(DateTimeException bad){return null;}
    }

    // A camera can send an IANA zone or just two wall-clock readings. A POSIX TZ
    // string may reverse the sign of an offset, so prefer comparing the readings.
    static ZoneId reported(String tz,LocalDateTime utc,LocalDateTime local){
        if(tz!=null && tz.contains("/")){
            ZoneId region=named(tz);
            if(region!=null)return region;
        }
        if(utc!=null && local!=null){
            long seconds=Duration.between(utc,local).getSeconds();
            long minutes=Math.round(seconds/60.0);
            if(Math.abs(seconds-60*minutes)<=2 && minutes>=-720 && minutes<=840 && minutes%15==0)
                return ZoneOffset.ofTotalSeconds((int)minutes*60);
        }
        if("UTC".equals(tz) || "GMT".equals(tz) || "Z".equals(tz))return ZoneOffset.UTC;
        // Some ONVIF devices supply only a fixed POSIX zone, for example JST-9.
        // Do not guess when an ambiguous abbreviation, GMT sign or DST rule is all we have.
        if(tz!=null && tz.matches("(WIB-7|WITA-8|WIT-9|JST-9|KST-9)(:00(:00)?)?")){
            if(tz.startsWith("WIB"))return named("Asia/Jakarta");
            if(tz.startsWith("WITA"))return named("Asia/Makassar");
            if(tz.startsWith("WIT"))return named("Asia/Jayapura");
            return named(tz.startsWith("JST")?"Asia/Tokyo":"Asia/Seoul");
        }
        return null;
    }

    void configure(int mode,ZoneId reported,String manual){
        selected=mode==CAMERA?reported:mode==MANUAL?named(manual):null;
        fallback=mode!=DEVICE && selected==null;
        second=Long.MIN_VALUE;
        lastZone=null;
    }

    static String shortName(ZonedDateTime local){
        switch(local.getZone().getId()){
            case "Asia/Jakarta":case "Asia/Pontianak":return "WIB";
            case "Asia/Makassar":case "Asia/Ujung_Pandang":return "WITA";
            case "Asia/Jayapura":return "WIT";
            case "Asia/Tokyo":case "Japan":return "JST";
            case "Asia/Seoul":case "ROK":return "KST";
        }
        if(local.getZone() instanceof ZoneOffset)
            return local.getOffset().equals(ZoneOffset.UTC)?"UTC":"UTC"+local.getOffset().getId();
        return SHORT.format(local);
    }

    void update(long now){
        ZoneId zone=selected==null?ZoneId.systemDefault():selected;
        long tick=Math.floorDiv(now,1000L);
        boolean changed=!zone.equals(lastZone);
        if(!changed && tick==second)return;
        second=tick;
        ZonedDateTime local=Instant.ofEpochSecond(tick).atZone(zone);
        long today=local.toLocalDate().toEpochDay();
        if(today!=day || changed){date=DATE.withLocale(Labels.locale).format(local);day=today;}
        if(changed || !local.getOffset().equals(lastOffset)){
            label=shortName(local)+(fallback?" · TV":"");
            lastOffset=local.getOffset();
            lastZone=zone;
        }
        time=TIME.format(local)+" "+label;
    }
}
