package app.seirama.tv;

import java.io.File;
import java.nio.file.Files;
import static app.seirama.tv.NeoLoad.MB;

public final class NeoRuntimeTest {
    private static int checks;
    private static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
        checks++;
    }
    private static File entry(File dir,String name,long time)throws Exception{
        File f=new File(dir,name);
        Files.write(f.toPath(),new byte[100]);
        if(!f.setLastModified(time))throw new AssertionError("mtime");
        return f;
    }
    public static void main(String[] args)throws Exception{
        NeoLoad load=new NeoLoad();
        long total=1024*MB,threshold=90*MB;
        check(!load.sample(total,147*MB,threshold,false),"normal start");
        check(load.sample(total,120*MB,threshold,false),"below reserve");
        check(load.sample(total,180*MB,threshold,false),"first recovery");
        check(load.sample(total,200*MB,threshold,false),"second recovery");
        check(load.sample(total,150*MB,threshold,false),"still uncertain");
        for(int i=0;i<3;i++)check(load.sample(total,200*MB,threshold,false)==(i<2),"stable recovery");
        check(load.sample(total,220*MB,threshold,true),"Android lowMemory");
        check(new NeoLoad().sample(total,145*MB,140*MB,false),"manufacturer reserve");
        NeoLoad.Frames frames=new NeoLoad.Frames();
        for(int i=0;i<=12;i++)frames.frame(1000+Math.round(i*1000f/60));
        check(frames.fps==60,"active animation");
        frames.frame(6000);frames.frame(9000);
        check(frames.fps==60 && frames.sampled==1200,"idle is excluded");
        frames.reset();
        for(int i=0;i<=6;i++)frames.frame(10000+Math.round(i*1000f/30));
        check(frames.fps==30,"next animation");
        for(int rate:new int[]{15,30,50,60}){
            Spring s=new Spring(.22f,1f,0);
            s.target=1;
            for(int i=0;i<rate;i++){
                s.step(1f/rate);
                check(s.value>=0 && s.value<=1,"no overshoot");
                if(i==rate/3)s.target=0;
            }
            check(s.settled(),"quick reversal");
        }
        File dir=Files.createTempDirectory("neo-smart").toFile();
        try{
            long now=System.currentTimeMillis(),hour=3600000L;
            File favorite=entry(dir,"favorite",now-8*hour),recent=entry(dir,"recent",now-hour);
            long stamp=favorite.lastModified();
            SmartCache.hit(favorite);SmartCache.hit(favorite);
            File old=entry(dir,"expired",now-48*hour);
            SmartCache.hit(old);
            SmartCache.trim(dir.listFiles(),now,100,2,24*hour,1,100,true);
            check(!old.exists(),"favorite cannot bypass expiry");
            check(!recent.exists() && favorite.exists(),"popular ahead of recent");
            check(favorite.lastModified()==stamp,"no freshness extension");
            recent=entry(dir,"recent",now-hour);
            SmartCache.trim(dir.listFiles(),now,500,1,24*hour,1,100,false);
            check(recent.exists() && !favorite.exists(),"normal retention when disabled");
            SmartCache.trim(dir.listFiles(),now,99,5,24*hour,1,100,true);
            check(dir.list().length==0,"strict byte limit");
        }finally{
            for(File f:dir.listFiles())f.delete();
            dir.delete();
        }
        System.out.println("NeoRuntimeTest: "+checks+" checks passed");
    }
}
