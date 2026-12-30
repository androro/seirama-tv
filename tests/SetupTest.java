package app.seirama.tv;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

public class SetupTest {
    private static ByteArrayInputStream data(String s){return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));}
    private static String reply(String s)throws IOException{return new OnvifHttp(data("HTTP/1.1 "+s)).read();}
    private static void rejected(String s)throws Exception{
        try{reply(s);throw new AssertionError();}catch(IOException expected){}
    }
    private static byte[] address(String s){return OnvifHttp.target(URI.create("http://"+s+":80/onvif/device_service")).getAddress();}
    public static void main(String[] args)throws Exception{
        SetupFlow f=new SetupFlow();
        assert f.next(1)==SetupFlow.DEVICE;
        f.mode=SetupFlow.QUICK;
        for(int i:new int[]{1,2,3,5,13,14}){f.page=f.next(1);assert f.page==i;f.mark(i,true);}
        assert f.progress().equals("5 dari 13 langkah");
        f.mode=SetupFlow.REMAINING;f.page=0;
        assert f.next(1)==SetupFlow.WEATHER;
        f.page=SetupFlow.MUSIC;f.noMusic=true;
        assert f.next(1)==SetupFlow.CAMERA;
        assert f.progress().equals("5 dari 12 langkah");
        f.mark(SetupFlow.CAMERA,false);assert f.deferred(SetupFlow.CAMERA);
        f.mark(SetupFlow.CAMERA,true);assert !f.deferred(SetupFlow.CAMERA) && f.complete(SetupFlow.CAMERA);
        f.mode=SetupFlow.FULL;f.page=SetupFlow.CAMERA;
        assert f.next(-1)==SetupFlow.MUSIC;
        assert SetupFlow.stick("Android TV",false) && !SetupFlow.stick("Smart TV",true);
        assert SetupFlow.conserve(false,1024L*1024*1024);
        List<String> all=Arrays.asList("live","inputs","settings");
        List<String> minimal=SetupFlow.buttons(all,true);
        assert minimal.equals(Collections.singletonList("settings"));
        assert SetupFlow.buttons(minimal,false).equals(all);
        for(String key:new String[]{"seiramatv","freemytv"}){
            JSONObject settings=new JSONObject().put("theme","light").put("matStyle",2).put("nowPlaying",true)
                .put("neoAutoCamera",true).put("neoPerformance",999).put("remoteKeys","x").put("setupFinished",true)
                .put("password","x").put("wxVillage","12.34.56.7890").put("topContent","none");
            JSONObject raw=new JSONObject().put(key,1).put("settings",settings);
            Map<String,Object> values=SetupImport.compatible(SetupImport.read(data(raw.toString())),Arrays.asList("id"));
            assert values.size()==2 && values.get("matStyle").equals(2) && values.get("theme").equals("light");
        }
        try{SetupImport.read(data("{}"));throw new AssertionError();}catch(IOException expected){}
        try{SetupImport.read(new ByteArrayInputStream(new byte[65537]));throw new AssertionError();}catch(IOException expected){}
        byte[] local=address("10.8.0.5");
        assert OnvifHttp.direct(local,23,address("10.8.1.6"));
        assert !OnvifHttp.direct(local,24,address("10.8.1.6"));
        assert !OnvifHttp.direct(local,24,local);
        assert !OnvifHttp.direct(local,30,address("10.8.0.7"));
        for(String s:new String[]{"example.invalid","203.0.113.3","127.0.0.1","10.08.0.2","name@10.8.0.6","172.32.0.2"}){
            try{address(s);throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        assert reply("200 OK\r\nContent-Length: 4\r\n\r\ntest").equals("test");
        assert reply("200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nab\r\n1\r\nc\r\n0\r\n\r\n").equals("abc");
        assert reply("500 Error\r\n\r\nfault").equals("fault");
        rejected("302 Found\r\nLocation: https://example.invalid/\r\n\r\n");
        rejected("200 OK\r\nContent-Length: 5\r\n\r\ncut");
        rejected("200 OK\r\nContent-Length: 524289\r\n\r\n");
        rejected("200 OK\r\nContent-Length: 1\r\nTransfer-Encoding: chunked\r\n\r\n");
        try{reply("401 Denied\r\n\r\n");throw new AssertionError();}catch(OnvifHttp.Denied expected){}
        System.out.println("Setup, import and local ONVIF tests passed");
    }
}
