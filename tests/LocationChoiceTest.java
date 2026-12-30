package app.seirama.tv;

import java.util.*;
import org.json.*;

public class LocationChoiceTest {
    private static LocationChoice city(int index){
        return new LocationChoice(new String[]{"","City "+index,"35."+index,"139","JP","Tokyo","Asia/Tokyo","",""},"");
    }
    private static void reject(String country,String lat,String code){
        try{
            new LocationChoice(new String[]{"","A",lat,"110",country,"Province","","",""},code);
            throw new AssertionError("Invalid choice");
        }catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args)throws Exception{
        LocationChoice id=new LocationChoice(new String[]{"","Desa A","-6.2","107","ID","Jawa Barat","Asia/Jakarta","Bogor","Contoh"},"32.01.02.2006");
        assert id.label().equals("Desa A, Contoh");
        assert city(1).label().equals("City 1, Tokyo");
        assert city(1).code.isEmpty();
        String history=LocationChoice.remember("",id,city(1));
        assert LocationChoice.recent(history,id).isEmpty();
        assert LocationChoice.recent(history,city(1)).get(0).same(id);
        assert LocationChoice.recent(history,city(1)).get(0).zone.equals("Asia/Jakarta");
        for(int i=1;i<8;i++)history=LocationChoice.remember(history,city(i),city(i+1));
        List<LocationChoice> last=LocationChoice.recent(history,city(8));
        assert last.size()==5 && last.get(0).same(city(7)) && last.get(4).same(city(3));
        history=LocationChoice.remember(history,city(8),city(5));
        last=LocationChoice.recent(history,null);
        assert last.size()==5 && last.get(0).same(city(8));
        assert last.stream().noneMatch(city(5)::same);
        assert LocationChoice.recent("invalid",null).isEmpty();
        JSONArray row=new JSONArray(history).getJSONArray(0);
        assert LocationChoice.recent(new JSONArray().put(5).put(row).put(row).toString(),null).size()==1;
        reject("JP","36","32.01.02.2006");
        reject("ID","90.01","");
        reject("ID","NaN","");
        reject("ID","34&extra=5","");
        reject("id?","34","");
        reject("ID","34","bad");
        assert !BackupRules.managed().contains("locationRecent");
        System.out.println("Location preview candidates and history OK");
    }
}
