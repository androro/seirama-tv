package app.seirama.tv;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.TimeZone;
import java.util.Locale;

public final class TerasClockTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"));
        Locale.setDefault(Locale.US);
        TerasClock clock=new TerasClock();
        long t=Instant.parse("2026-12-28T16:59:59.999Z").toEpochMilli();
        clock.update(t);
        check(clock.date.equals("Senin, 28 Desember 2026"));
        check(clock.time.equals("23:59:59 WIB"));
        check(TerasClock.delay(t)==1);
        clock.update(t+1);
        check(clock.date.equals("Selasa, 29 Desember 2026"));
        check(clock.time.equals("00:00:00 WIB"));
        check(TerasClock.delay(t+1)==1000);
        String date=clock.date,time=clock.time;
        clock.update(t+465);
        check(clock.time==time && clock.date==date);
        clock.update(t+1001);
        check(clock.time.equals("00:00:01 WIB") && clock.date==date);
        clock.update(t);
        check(clock.time.equals("23:59:59 WIB"));
        clock.update(Instant.parse("2026-12-31T17:00:00Z").toEpochMilli());
        check(clock.date.equals("Jumat, 1 Januari 2027") && clock.time.equals("00:00:00 WIB"));
        // The TV moves to Tokyo while the stream is visible, even within the same second.
        clock.update(t);
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
        clock.update(t);
        check(clock.time.equals("01:59:59 JST") && clock.date.equals("Selasa, 29 Desember 2026"));
        clock.configure(TerasClock.CAMERA,ZoneId.of("Asia/Jakarta"),"Asia/Makassar");
        clock.update(t);
        check(clock.time.equals("23:59:59 WIB") && clock.date.equals("Senin, 28 Desember 2026"));
        clock.configure(TerasClock.CAMERA,null,"Asia/Seoul");
        clock.update(t);
        check(clock.time.equals("01:59:59 JST · TV"));
        clock.configure(TerasClock.DEVICE,ZoneId.of("Asia/Jakarta"),"Asia/Makassar");
        clock.update(t);
        check(clock.time.equals("01:59:59 JST"));
        TerasClock other=new TerasClock();
        other.configure(TerasClock.MANUAL,null,"Asia/Seoul");
        other.update(t);
        check(other.time.equals("01:59:59 KST") && clock.time.equals("01:59:59 JST"));
        for(String[] pair:new String[][]{{"Asia/Makassar","00:59:59 WITA"},{"Asia/Jayapura","01:59:59 WIT"},
                {"Asia/Pontianak","23:59:59 WIB"},{"Asia/Tokyo","01:59:59 JST"},{"Bad/Zone","01:59:59 JST · TV"}}){
            clock.configure(TerasClock.MANUAL,ZoneId.of("Asia/Jakarta"),pair[0]);
            clock.update(t);
            check(clock.time.equals(pair[1]));
        }
        clock.configure(TerasClock.MANUAL,null,"America/New_York");
        clock.update(Instant.parse("2026-03-08T06:59:59Z").toEpochMilli());
        check(clock.time.equals("01:59:59 EST"));
        clock.update(Instant.parse("2026-03-08T07:00:00Z").toEpochMilli());
        check(clock.time.equals("03:00:00 EDT"));
        LocalDateTime utc=LocalDateTime.parse("2026-12-31T21:30:00");
        check(TerasClock.reported("Asia/Tokyo",null,null).equals(ZoneId.of("Asia/Tokyo")));
        check(TerasClock.reported("JST-9",null,null).equals(ZoneId.of("Asia/Tokyo")));
        check(TerasClock.reported("WITA-8:00",null,null).equals(ZoneId.of("Asia/Makassar")));
        check(TerasClock.reported("CST-8",utc,utc.plusHours(8)).equals(ZoneOffset.ofHours(8)));
        check(TerasClock.reported("",utc,utc.minusMinutes(210)).equals(ZoneOffset.ofHoursMinutes(-3,-30)));
        check(TerasClock.reported("",utc,utc.plusMinutes(345)).equals(ZoneOffset.ofHoursMinutes(5,45)));
        check(TerasClock.reported("",utc,utc.plusDays(1))==null);
        check(TerasClock.reported("",utc,utc.plusSeconds(501))==null);
        check(TerasClock.reported(null,null,null)==null);
        check(TerasClock.reported("Invalid/Timezone",utc,null)==null);
        clock.configure(TerasClock.CAMERA,TerasClock.reported("",utc,utc.plusHours(7)),null);
        clock.update(t);
        check(clock.time.equals("23:59:59 UTC+07:00"));
        check(TerasClock.fresh(100,100) && TerasClock.fresh(2599,100));
        check(!TerasClock.fresh(2600,100) && !TerasClock.fresh(99,100));
        check(TerasClock.fresh(2601,2601));
        for(int n=0;n<1000;n++)check(TerasClock.delay(t+1+n)==1000-n);
        System.out.println("TerasClock OK: device switch, per-camera zones, DST, ONVIF, fallback, dates and freshness");
    }
}
