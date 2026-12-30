package app.seirama.tv;

import java.io.*;
import java.nio.file.Files;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;

public class CoverVideoTest {
    static byte[] box(String type,byte[]... fields)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(b);
        int n=8;
        for(byte[] p:fields)n+=p.length;
        out.writeInt(n);out.writeBytes(type);
        for(byte[] p:fields)out.write(p);
        return b.toByteArray();
    }
    static byte[] track(String handler,String codec,int w,int h)throws IOException{
        byte[] entry=new byte[78];
        entry[24]=(byte)(w>>8);entry[25]=(byte)w;entry[26]=(byte)(h>>8);entry[27]=(byte)h;
        byte[] sample=box("stsd",new byte[]{0,0,0,0,0,0,0,1},box(codec,entry));
        return box("trak",box("mdia",box("hdlr",new byte[8],handler.getBytes(StandardCharsets.US_ASCII)),
                box("minf",box("stbl",sample))));
    }
    static int checks;
    static void check(File path,byte[] bytes,boolean good)throws IOException{
        Files.write(path.toPath(),bytes);
        if(CoverVideo.valid(path)!=good)throw new AssertionError("test "+checks);
        checks++;
    }
    public static void main(String[] args)throws Exception{
        File f=File.createTempFile("cover-test",".mp4");
        try{
            byte[] video=track("vide","avc1",486,486),audio=track("soun","mp4a",0,0);
            byte[] head=box("moov",video,box("mvex"));
            ByteArrayOutputStream stream=new ByteArrayOutputStream();
            stream.write(box("ftyp",new byte[24]));stream.write(head);
            for(int i=0;i<6;i++){stream.write(box("moof"));stream.write(box("mdat",new byte[100]));}
            check(f,stream.toByteArray(),true);
            check(f,box("moov",track("vide","avc1",768,768)),true);
            check(f,box("moov",video,audio),false);
            check(f,box("moov",audio),false);
            check(f,box("moov",track("vide","avc1",486,768)),false);
            check(f,box("moov",track("vide","avc1",2160,2160)),false);
            check(f,box("moov",track("vide","hvc1",486,486)),false);
            check(f,box("moov",track("soun","avc1",486,486)),false);
            for(int n=0;n<head.length;n+=7)check(f,Arrays.copyOf(head,n),false);
            check(f,new byte[]{0,0,0,1,0,0,0,0},false);
            if(args.length>0 && !CoverVideo.valid(new File(args[0])))throw new AssertionError("Real cover");
            System.out.println("CoverVideo: "+checks+" checks passed"+(args.length>0?" plus Apple cover metadata":""));
        }finally{Files.deleteIfExists(f.toPath());}
    }
}
