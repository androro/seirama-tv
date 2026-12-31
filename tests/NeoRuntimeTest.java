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
        NeoLoad.MusicUsage half=new NeoLoad.MusicUsage(4*MB,2*MB,12*MB);
        check(half.total==18*MB && half.filled(600)==300,"cache breakdown and proportional width");
        check(half.filled(0)==0 && half.filled(-1)==0,"unmeasured progress track");
        check(new NeoLoad.MusicUsage(0,0,0).filled(900)==0,"empty music cache");
        check(new NeoLoad.MusicUsage(1,0,0).filled(900)==1,"nonempty cache below a pixel");
        check(new NeoLoad.MusicUsage(8*MB,4*MB,24*MB).filled(741)==741,"full cache");
        NeoLoad.MusicUsage over=new NeoLoad.MusicUsage(9*MB,5*MB,25*MB);
        check(over.total==39*MB && over.filled(741)==741,"show actual size, constrain track");
        check(NeoLoad.directTabs(false,true,true,true),"instant on compact TVs");
        check(!NeoLoad.directTabs(false,true,false,true),"respect transition preference");
        check(!NeoLoad.directTabs(false,false,true,true),"regular TVs keep fades");
        check(NeoLoad.directTabs(true,false,false,true) && NeoLoad.directTabs(false,false,false,false),"pressure and disabled animations");
        check(NeoLoad.homeDelay(true,false,59999)==1 && NeoLoad.homeDelay(true,false,60000)==15000,"minute rollover");
        check(NeoLoad.homeDelay(true,true,5000)==1000 && NeoLoad.homeDelay(false,false,5000)==1000,"media progress and opt-out");
        check(NeoLoad.gridDelay(false,false)<NeoLoad.gridDelay(true,true) && NeoLoad.gridDelay(true,true)<NeoLoad.gridDelay(true,false),"background and pressure");
        check(NeoLoad.previewDelay(true,true)>NeoLoad.previewDelay(true,false) && NeoLoad.previewDelay(true,false)>NeoLoad.previewDelay(false,false),"preview debounce");
        check(NeoLoad.ambientInterval(90,true,true,true)==90 && NeoLoad.ambientInterval(90,false,true,false)==90,"no stutter in fades or zoom");
        check(NeoLoad.ambientInterval(90,false,true,true)==400000000 && NeoLoad.ambientInterval(90,false,false,true)==90,"idle landscape");
        check(NeoLoad.cardWidth(520,true)==320 && NeoLoad.cardWidth(300,true)==300 && NeoLoad.cardWidth(520,false)==520,"card cap");
        NeoLoad.Usage usage=new NeoLoad.Usage();
        check(usage.add(81920,"8192") && usage.add(10240,"0"),"two processes");
        check(usage.pss==92160 && usage.graphics==8192 && usage.processes==2 && usage.graphicKnown,"graphics included once");
        check(!usage.add(0,"0") && usage.pss==92160,"vanished process");
        check(usage.add(5120,null) && !usage.graphicKnown && usage.pss==97280,"missing graphics");
        check(NeoLoad.compact(true,2*total),"Android low RAM flag");
        check(NeoLoad.compact(false,1024*MB) && NeoLoad.compact(false,1536*MB),"small TV");
        check(!NeoLoad.compact(false,0) && !NeoLoad.compact(false,2048*MB),"normal and unknown");
        check(NeoLoad.tileWidth(true,1280)==240 && NeoLoad.tileWidth(false,1280)==384,"720p tile");
        check(NeoLoad.tileWidth(true,1920)==336 && NeoLoad.tileWidth(true,3840)==384,"large screens");
        check(NeoLoad.watchLimit(true,true,true)>=15,"keep visible Explore cards");
        check(NeoLoad.watchLimit(true,false,false)==4 && NeoLoad.watchLimit(true,false,true)==2,"home cache");
        check(NeoLoad.watchLimit(false,false,false)==16,"normal cache unchanged");
        check(NeoLoad.imageDensity(1280,720,1,1280)==0 && NeoLoad.imageDensity(640,360,1,1280)==0,"no upscaling");
        check(NeoLoad.imageDensity(1920,1080,1,1280)==6666,"1080p image on 720p");
        check(NeoLoad.imageDensity(2160,3840,2,1280)==6666,"sampled portrait");
        check(NeoLoad.imageDensity(3840,2160,2,1920)==0,"full size at max quality");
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
