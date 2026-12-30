package app.seirama.tv;

import java.io.*;

/** Check the local MP4 sample description without asking Android's extractor to open fragments. */
final class CoverVideo {
    private static final int MOOV=0x6d6f6f76, TRAK=0x7472616b, MDIA=0x6d646961, HDLR=0x68646c72,
            VIDE=0x76696465, MINF=0x6d696e66, STBL=0x7374626c, STSD=0x73747364, AVC1=0x61766331;
    private static final class Box {
        final long start,end;
        Box(long start,long end){this.start=start;this.end=end;}
        Box child(RandomAccessFile f,int type)throws IOException{
            Box found=null;
            int steps=0;
            for(long p=start;p<end;){
                if(end-p<8 || ++steps>4096)throw new IOException();
                f.seek(p);
                long size=f.readInt()&0xffffffffL;
                int tag=f.readInt();
                if(size==1)size=f.readLong();
                else if(size==0)size=end-p;
                if(size<f.getFilePointer()-p || size>end-p)throw new IOException();
                if(tag==type){
                    if(found!=null)throw new IOException(); // Includes extra audio or alternate tracks.
                    found=new Box(f.getFilePointer(),p+size);
                }
                p+=size;
            }
            if(found==null)throw new IOException();
            return found;
        }
    }
    static boolean valid(File file){return width(file)>0;}
    static int width(File file){
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            if(f.length()>10*1024*1024)return 0;
            Box media=new Box(0,f.length()).child(f,MOOV).child(f,TRAK).child(f,MDIA);
            Box handler=media.child(f,HDLR);
            if(handler.end-handler.start<12)return 0;
            f.seek(handler.start+8);
            if(f.readInt()!=VIDE)return 0;
            Box samples=media.child(f,MINF).child(f,STBL).child(f,STSD);
            if(samples.end-samples.start<44)return 0;
            f.seek(samples.start+4);
            if(f.readInt()!=1)return 0;
            int length=f.readInt();
            if(length<36 || length>samples.end-samples.start-8 || f.readInt()!=AVC1)return 0;
            f.seek(samples.start+40);
            int width=f.readUnsignedShort(),height=f.readUnsignedShort();
            return width==height && width>=128 && width<=960?width:0;
        }catch(IOException | SecurityException invalid){return 0;}
    }
}
