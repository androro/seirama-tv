package app.seirama.tv;

import java.util.*;
import java.nio.file.*;
import org.json.JSONObject;

/** Exercise both languages, then run the existing Indonesian fixture suite. */
public final class LanguageTest {
    private static Map<String,String> read(String code)throws Exception{
        JSONObject data=new JSONObject(new String(Files.readAllBytes(Paths.get("app/assets/i18n/"+code+".json")),"UTF-8"));
        Map<String,String> result=new HashMap<>();
        for(String key:data.keySet())result.put(key,data.getString(key));
        return result;
    }
    public static void main(String[] args)throws Exception{
        Map<String,String> id=read("id");
        if(args.length!=0){
            Labels.use(id,new Locale("id","ID"));
            Class.forName("app.seirama.tv."+args[0]).getMethod("main",String[].class).invoke(null,(Object)new String[0]);
            return;
        }
        assert Labels.language("auto").equals("en") && Labels.language("fr").equals("en");
        assert Labels.language("in_ID").equals("id") && Labels.language("id-ID").equals("id");
        Map<String,String> en=read("en");
        assert en.keySet().equals(id.keySet());
        assert SetupFlow.TITLE[SetupFlow.WELCOME].equals("Welcome");
        assert CameraBook.QUALITY[1].equals("Low");
        for(int i=0;i<2;i++){
            Labels.use(id,new Locale("id","ID"));
            assert SetupFlow.TITLE[SetupFlow.WELCOME].equals("Selamat datang");
            assert CameraBook.QUALITY[1].equals("Rendah");
            assert MaterialPalette.OPTIONS[0][MaterialPalette.NOTHING].equals("Nothing");
            assert Labels.value("Nothing").equals("Tidak ada");
            assert AmbientBanner.MODES[1].equals("10 detik");
            assert new SetupFlow().progress().equals("0 dari 13 langkah");
            assert Labels.value(NeoPerformance.BALANCED.label).equals("Seimbang");
            Labels.use(Collections.emptyMap(),Locale.US);
            assert CameraBook.QUALITY[1].equals("Low");
            assert AmbientBanner.MODES[1].equals("10 sec");
            assert new SetupFlow().progress().equals("0 of 13 steps");
            assert Labels.value(NeoPerformance.BALANCED.label).equals("Balanced");
            assert SetupFlow.TITLE[SetupFlow.WELCOME].equals("Welcome");
        }
        System.out.println("English and Indonesian catalogs and live switching OK");
    }
}
