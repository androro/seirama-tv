package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Only ONVIF over a directly attached private IPv4 network. No DNS, proxies or redirects. */
final class OnvifHttp {
    static final int LIMIT=512*1024;
    static boolean direct(byte[] local,int prefix,byte[] remote){
        if(local.length!=4 || remote.length!=4 || prefix<1 || prefix>31)return false;
        int a=0,b=0;
        for(int i=0;i<4;i++){a=(a<<8)|(local[i]&255); b=(b<<8)|(remote[i]&255);}
        int mask=-1<<(32-prefix);
        return a!=b && (a&mask)==(b&mask) && (prefix==31 || ((b&~mask)!=0 && (b&~mask)!=~mask));
    }
    static InetAddress target(URI url){
        String host=url.getHost();
        if(!"http".equals(url.getScheme()) || host==null || url.getRawUserInfo()!=null || url.getFragment()!=null
                || url.getPort()<1 || url.getPort()>65535 || url.getRawPath().isEmpty())
            throw new IllegalArgumentException();
        CameraBook.cameraUrl("http",host,Integer.toString(url.getPort()));
        String[] parts=host.split("[.]");
        byte[] address=new byte[4];
        for(int i=0;i<4;i++)address[i]=(byte)Integer.parseInt(parts[i]);
        try{return InetAddress.getByAddress(address);}catch(UnknownHostException e){throw new IllegalArgumentException();}
    }
    static String post(Socket socket,URI url,String type,byte[] data)throws IOException{
        String path=url.toASCIIString().substring(("http://"+url.getRawAuthority()).length());
        if(!path.startsWith("/") || path.startsWith("//") || path.contains("\\") || path.length()>4096)throw new IOException();
        String headers="POST "+path+" HTTP/1.1\r\nHost: "+url.getRawAuthority()+
            "\r\nConnection: close\r\nContent-Type: "+type+"\r\nContent-Length: "+data.length+"\r\n\r\n";
        OutputStream out=socket.getOutputStream();
        out.write(headers.getBytes(StandardCharsets.US_ASCII));out.write(data);out.flush();
        return new OnvifHttp(socket.getInputStream()).read();
    }
    static final class Denied extends IOException {}
    private final BufferedInputStream in;
    private final long deadline=System.nanoTime()+9_000_000_000L;
    private int budget=32768;
    OnvifHttp(InputStream stream){in=new BufferedInputStream(stream);}
    private void check()throws IOException{if(System.nanoTime()>deadline)throw new SocketTimeoutException();}
    private String line()throws IOException{
        StringBuilder b=new StringBuilder();
        for(;;){
            check();
            int c=in.read();
            if(c<0 || --budget<0)throw new IOException();
            if(c=='\n')return b.toString().trim();
            b.append((char)c);
        }
    }
    private static int size(String raw,int radix)throws IOException{
        try{
            int n=Integer.parseInt(raw.trim(),radix);
            if(n>=0 && n<=LIMIT)return n;
        }catch(NumberFormatException ignored){}
        throw new IOException();
    }
    private final ByteArrayOutputStream body=new ByteArrayOutputStream();
    private final byte[] buf=new byte[4096];
    private void copy(int count)throws IOException{
        while(count!=0){
            check();
            int n=in.read(buf,0,count<0?buf.length:Math.min(buf.length,count));
            if(n<0){if(count<0)return;throw new EOFException();}
            if(body.size()+n>LIMIT)throw new IOException();
            body.write(buf,0,n);
            if(count>0)count-=n;
        }
    }
    String read()throws IOException{
        String[] status=line().split(" +",3);
        if(status.length<2 || !status[0].matches("HTTP/1[.][01]"))throw new IOException();
        if("401".equals(status[1]) || "403".equals(status[1]))throw new Denied();
        if(!"200".equals(status[1]) && !"500".equals(status[1]))throw new IOException();
        int length=-1;
        boolean chunks=false;
        for(String h=line();!h.isEmpty();h=line()){
            int pos=h.indexOf(':');
            if(pos<1)throw new IOException();
            String name=h.substring(0,pos).trim().toLowerCase(Locale.ROOT),value=h.substring(pos+1).trim();
            if("content-length".equals(name)){
                if(length!=-1)throw new IOException();
                length=size(value,10);
            }else if("transfer-encoding".equals(name)){
                if(!"chunked".equalsIgnoreCase(value))throw new IOException();
                chunks=true;
            }
        }
        if(chunks){
            if(length!=-1)throw new IOException();
            for(;;){
                int n=size(line().split(";",2)[0],16);
                if(n==0)break;
                copy(n);
                if(!line().isEmpty())throw new IOException();
            }
        }else copy(length);
        return body.toString("UTF-8");
    }
}
