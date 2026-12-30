package app.seirama.tv;

import java.util.UUID;

public final class CameraBookTest {
    static final String BASE="http://10.77.42.10:8000/onvif/device_service";
    static int checks;
    static void check(boolean ok){
        if(!ok)throw new AssertionError("CameraBook case "+checks);
        checks++;
    }
    static void reject(String base,String address,String port){
        try{CameraBook.endpoint(base,address,port);throw new AssertionError("unexpected address");}
        catch(IllegalArgumentException expected){checks++;}
    }
    public static void main(String[] args)throws Exception{
        check(CameraBook.endpoint("","10.90.0.12","443").equals("https://10.90.0.12:443/onvif/device_service"));
        for(String ip:new String[]{"8.8.8.8","172.15.1.1","172.32.0.2","10.01.1.2","10.0.256.1","localhost","127.0.0.1"})
            reject("",ip,"443");
        CameraBook empty=CameraBook.read(null,BASE,false);
        check(empty.size()==0 && empty.pages()==0 && empty.step(0,1)==-1 && empty.gridStep(0,1,0)==-1);
        CameraBook b=CameraBook.read(null,BASE,true);
        check(b.size()==1 && b.pages()==1 && b.step(0,1)==0 && b.start()==0);
        check(b.get(0).id.equals("account") && b.get(0).name.equals("Kamera 1") && b.get(0).aad().equals(BASE));
        check(b.low(false,false) && !b.low(false,true) && b.low(true,false));
        check(CameraBook.INTERVAL[b.period]==15);
        for(int i=1;i<10;i++){
            String id="cam_"+UUID.randomUUID();
            String url=CameraBook.endpoint(BASE,"10.77.42."+i,"8080");
            b.put(new CameraBook.Entry(id,"Kamar "+i,url,i%6));
            check(b.size()==i+1 && b.step(0,-1)==i && b.step(i,1)==0);
            check(b.pages()==(i+4)/4 && !b.get(i).aad().equals(url));
            for(int n=0;n<=i;n++){
                check(b.gridStep(n,1,0)==(n+1)%(i+1));
                check(b.gridStep(n,-1,0)==(n==0?i:n-1));
                int down=b.gridStep(n,0,1),up=b.gridStep(n,0,-1);
                check(down<=i && down>=n && up>=0 && up<=n);
                if(n+2<=i)check(down==n+2);
            }
        }
        b.primary=b.get(2).id;
        b.move(2,-1);check(b.start()==1);
        b.quality=1;check(b.low(false,true));
        b.quality=2;check(!b.low(false,false) && b.low(true,false));
        b.period=3;
        String data=b.write();
        b=CameraBook.read(data,BASE,true);
        check(b.size()==10 && b.start()==1 && b.write().equals(data) && b.period==3 && b.quality==2);
        check(b.get(0).aad().equals(BASE));
        try{CameraBook.read(data.replace("account","cameras"),BASE,true);throw new AssertionError();}
        catch(IllegalArgumentException good){checks++;}
        b.remove(b.primary);check(b.primary.isEmpty() && b.start()==0);
        while(b.size()>0)b.remove(b.get(0).id);
        check(CameraBook.read(b.write(),BASE,true).size()==0);
        check(CameraBook.score(640,true)>CameraBook.score(1920,true));
        check(CameraBook.score(640,false)<CameraBook.score(1920,false));
        check(CameraBook.score(3840,false)<CameraBook.score(1920,false));
        for(String ip:new String[]{null,"10.77.42.0","10.77.42.255","10.77.42.01","10.77.41.1",
                "10.77.42.1@evil.local","8.8.8.8","localhost","10.77.42.3/other"})reject(BASE,ip,"80");
        for(String port:new String[]{"","0","-1","65536","80/abc"})reject(BASE,"10.77.42.1",port);
        reject("http://8.8.8.8:80/","8.8.8.8","80");
        check(CameraBook.endpoint(BASE,"10.77.42.10","8000").equals(BASE));
        System.out.println("CameraBook OK "+checks+" checks");
    }
}
