package app.seirama.tv;

import java.io.*;
import java.util.*;
import java.nio.file.Files;

public class ArtSourceTest {
    static int count;
    static void check(boolean value,String name){
        if(!value)throw new AssertionError(name);
        count++;
    }
    static String root="https://mvod.itunes.apple.com/itunes-assets/HLSMusic125/v4/ab/";
    static String file(int width){return "C10_Anull_video_gr210_sdr_"+width+"x"+width;}
    static String row(int width,String codec){
        return "#EXT-X-STREAM-INF:BANDWIDTH=450000,VIDEO-RANGE=SDR,CODECS=\""+codec+".123\",RESOLUTION="
                +width+"x"+width+"\n"+file(width)+".m3u8\n";
    }
    public static void main(String[] args)throws Exception{
        String base=root+"master.m3u8",full=root+file(2160)+"-.mp4";
        String manifest="#EXTM3U\n"+row(360,"avc1")+row(768,"avc1")+row(960,"avc1")+row(2160,"hvc1");
        check(ArtSource.query("a&b","東京",180).contains("s=a%26b&a=%E6%9D%B1%E4%BA%AC&al=&d=180"),"encoded parameters");
        check(ArtSource.matches("Anti-Hero","Anti Hero") && !ArtSource.matches("Different","Artist"),"identity");
        for(String bad:new String[]{base.replace("https:","http:"),base.replace(".com/",".com.bad/"),
                base.replace(".com/",".com@invalid/"),base+"?q=1",base.replace("v4/","../"),"file:///tmp/t.mp4"})
            check(!ArtSource.trusted(bad),"reject foreign origin");
        for(int cap:new int[]{486,768,960}){
            List<String> sizes=ArtSource.select(manifest,base,full,cap);
            check(sizes.get(0).equals(root+file(cap==486?360:cap)+"-.mp4"),"quality");
        }
        String videoBase=base.replace("HLSMusic125","HLSVideo116");
        String videoRoot=root.replace("HLSMusic125","HLSVideo126");
        String videoFull=videoRoot+file(2160)+"-.mp4";
        String videoList=manifest.replace("C10_",videoRoot+"C10_");
        check(ArtSource.select(videoList,videoBase,videoFull,768).get(0).equals(videoRoot+file(768)+"-.mp4"),"HLSVideo across folders");
        check(ArtSource.select(manifest.replace(".m3u8","_-.m3u8"),base,full.replace("-.mp4","_-.mp4"),768)
                .get(0).equals(root+file(768)+"_-.mp4"),"older playlist suffix");
        check(ArtSource.select(videoList,videoBase,full.replace("C10","Other"),768).isEmpty(),"wrong video identity");
        check(ArtSource.select(videoList.replace("Anull","audio"),videoBase,videoFull,768).isEmpty(),"video audio excluded");
        for(String bad:new String[]{"HLSVideo","HLSMovie123","HLSVideo1extra","HLSVideo%2f12","HLSvideo123"})
            check(!ArtSource.trusted(videoBase.replace("HLSVideo116",bad)),"reject folder "+bad);
        check(ArtSource.select(manifest,base,full.replace("C10","Other"),768).isEmpty(),"other album");
        check(ArtSource.select(manifest.replace("SDR","PQ"),base,full,768).isEmpty(),"HDR");
        check(ArtSource.select(manifest.replace("avc1","mp4a"),base,full,768).isEmpty(),"audio");
        check(ArtSource.select(manifest.replace("Anull","audio"),base,full,768).isEmpty(),"no mixed media");
        check(ArtSource.select(manifest.replace("C10_Anull","https://invalid/C10_Anull"),base,full,768).isEmpty(),"no foreign files");
        File dir=Files.createTempDirectory("motion-test").toFile();
        try{
            ArtSource src=new ArtSource(dir);
            ArtSource.Trace trace=new ArtSource.Trace();
            check(src.load("test","artist",3,1,false,()->true,f->true,trace)==null && trace.detail.contains("statis"),"mode report");
            check(src.load("test","",3,0,false,()->true,f->true,trace)==null && trace.detail.contains("artis"),"artist report");
            check(src.load("test","artist",3,0,true,()->true,f->true,trace)==null && trace.detail.contains("kuota"),"metered report");
            trace.stage="Unduhan Apple";
            trace.error(new java.net.SocketTimeoutException("hidden"));
            check(trace.detail.contains("Unduhan Apple") && trace.detail.contains("waktu tunggu") && !trace.detail.contains("hidden"),"timeout report");
            long now=System.currentTimeMillis();
            for(int i=0;i<5;i++){
                File f=new File(dir,i+".mp4");
                try(RandomAccessFile out=new RandomAccessFile(f,"rw")){out.setLength(7*ArtSource.MB);}
                f.setLastModified(i==0?now-ArtSource.WEEK-1:now-i*1000);
            }
            src.trim(now,ArtSource.MAX);
            check(dir.list().length==3 && !new File(dir,"0.mp4").exists() && !new File(dir,"4.mp4").exists(),"cache size and expiry");
            check(src.load("test","artist",3,1,false,()->true,f->true)==null,"static");
            check(src.load("test","artist",3,0,true,()->true,f->true)==null,"metered");
            check(src.load("test","artist",3,2,false,()->false,f->true)==null,"cancel");
            String key=UUID.nameUUIDFromBytes("test\nartist\n3".getBytes("UTF-8")).toString();
            File hit=new File(dir,key+".mp4");
            Files.write(hit.toPath(),new byte[64]);
            check(hit.equals(src.load("test","artist",3,0,true,()->true,f->true)),"cached offline");
            check(hit.equals(src.load("test","artist",3,0,true,()->true,f->true,trace)) && trace.detail.equals("Cache TV"),"cache report");
        }finally{for(File f:dir.listFiles())f.delete();dir.delete();}
        SleeveFrame a=new SleeveFrame(),b=new SleeveFrame();
        for(boolean vinyl:new boolean[]{false,true})for(boolean lyrics:new boolean[]{false,true})for(float focus:new float[]{0,.5f,1}){
            a.update(true,vinyl,false,lyrics,focus);b.update(true,vinyl,true,lyrics,focus);
            check(Math.abs(a.left()+a.edge()+b.left()-1920)<.001f,"mirrored");
            check(a.left()>40 && a.left()+a.edge()<(lyrics?816:968),"sleeve clear");
            check(!vinyl || a.center+(114+310)*a.scale<(lyrics?816:968),"record clear");
            check(Math.abs(a.left()-(a.center+a.offset*a.scale-318*a.scale*a.inner))<.001f,"motion aligned");
        }
        a.update(true,true,false,true,1);b.update(false,true,false,true,1);
        check(a.edge()>b.edge()*1.44 && a.edge()<b.edge()*1.46,"immersive size gain");
        System.out.println("ArtSource: "+count+" checks passed, cover "+b.edge()+" to "+a.edge());
    }
}
