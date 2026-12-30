package app.seirama.tv;

import java.util.*;
import java.time.Instant;
import static app.seirama.tv.WeatherModel.*;

public class WeatherModelTest {
    static void check(boolean result){if(!result)throw new AssertionError();}
    static Air air(int n)throws Exception{
        return new Air("{\"current\":{\"time\":1798444800,\"us_aqi\":"+n+",\"pm2_5\":16.8,\"pm10\":17.2}}");
    }
    public static void main(String[] args)throws Exception{
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+07:00"));
        long now=Instant.parse("2026-12-28T05:00:00Z").toEpochMilli();
        WeatherModel open=new WeatherModel();
        open.temp=26;open.humidity=80;open.wind=1;open.feels=29;open.code=1;
        open.sunrise=now-6*HOUR;open.sunset=now+6*HOUR;
        open.min=20;open.max=34;
        for(int i=1;i<=6;i++){
            open.hours.add(now+i*HOUR);open.hourCode.add(2);open.hourTemp.add(27.0);
            open.hourDay.add(true);open.probability.add(i*10);
        }
        List<Bmkg.Slot> slots=new ArrayList<>();
        slots.add(new Bmkg.Slot(now,30,75,"Hujan Ringan",11.9));
        slots.add(new Bmkg.Slot(now+3*HOUR,28,-1,"Hujan Petir",-1));
        check(covering(slots,now-1)==null && covering(slots,now+3*HOUR-1)==slots.get(0));
        check(covering(slots,now+3*HOUR)==slots.get(1) && covering(slots,now+6*HOUR)==null);
        WeatherModel w=new WeatherModel();
        w.combine(open,slots,true,air(133),now);
        check(w.bmkg && w.temp==30 && w.humidity==75 && w.wind==11.9 && w.code==61 && w.isDay);
        check(w.feels==29 && w.sunrise==open.sunrise && w.min==20 && w.max==34);
        check(w.hourCode.equals(Arrays.asList(61,61,95,95,95,2)) && w.rainChance(1).equals("20%"));
        check(open.temp==26 && open.hourCode.get(0)==2 && w.air.index==133);
        WeatherModel alt=new WeatherModel();alt.combine(open,slots,false,null,now);
        check(!alt.bmkg && alt.temp==26 && alt.air==null && alt.hourCode.equals(open.hourCode));
        WeatherModel missing=new WeatherModel();missing.combine(open,slots,true,null,now+3*HOUR);
        check(missing.bmkg && missing.wind==1 && missing.humidity==80 && missing.temp==28);
        WeatherModel stale=new WeatherModel();stale.combine(open,slots,true,null,now+6*HOUR);
        check(!stale.bmkg && stale.temp==26);
        for(int j=0;j<8;j++)slots.add(new Bmkg.Slot(now+(12+j*3)*HOUR,24+j,72,"Cerah Berawan",0));
        WeatherModel solo=new WeatherModel();solo.combine(new WeatherModel(),slots,false,null,now);
        check(solo.bmkg && solo.rainChance(0).equals("—") && solo.dayMin.get(0)==24 && solo.dayMax.get(0)==31);
        Air a=air(133);
        check(a.at==1798444800000L && a.fresh(a.at+2*HOUR) && !a.fresh(a.at+3*HOUR) && !a.fresh(a.at-HOUR));
        check(a.particles().contains("PM2.5 17") && a.category().contains("sensitif"));
        check(a.summary().equals("Kualitas Udara 133 · Kurang Baik"));
        check(air(50).summary().endsWith("· Baik") && air(51).summary().endsWith("· Sedang"));
        check(air(100).summary().endsWith("· Sedang") && air(101).summary().endsWith("· Kurang Baik"));
        check(air(150).summary().endsWith("· Kurang Baik") && air(151).summary().endsWith("· Tidak Sehat"));
        check(air(200).summary().endsWith("· Tidak Sehat") && air(201).summary().endsWith("· Sangat Tidak Sehat"));
        check(air(300).summary().endsWith("· Sangat Tidak Sehat") && air(301).summary().endsWith("· Berbahaya"));
        check(air(50).category().equals("Baik") && air(51).category().equals("Sedang"));
        check(air(150).category().contains("sensitif") && air(151).category().equals("Tidak sehat"));
        check(air(201).category().equals("Sangat tidak sehat") && air(301).category().equals("Berbahaya"));
        for(int n:new int[]{-1,501})try{air(n);throw new AssertionError();}catch(IllegalArgumentException ok){}
        try{new Air("{\"current\":{\"time\":1,\"us_aqi\":null}}");throw new AssertionError();}catch(Exception ok){}
        System.out.println("WeatherModel OK");
    }
}
