// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.function.BooleanSupplier;

/** Shared bounded download and verification for reviewed illustrations. */
final class AnimeLibrary {
    static final String CREDITS="David Revoy · Pepper&Carrot · CC BY 4.0\nhttps://www.peppercarrot.com/en/wallpapers/index.html\nhttps://creativecommons.org/licenses/by/4.0/";
    static final String BASE="https://www.peppercarrot.com/0_sources/0ther/wallpapers/hi-res/";
    static final String[] REMOTE={"2017-04-10_Only-Komona_by-David-Revoy.jpg",
            "2020-09-06_Autumn-Run_by-David-Revoy.jpg",
            "2023-01-09_The-after-rain-smell_by-David-Revoy.jpg",
            "2023-04-26_Episode-38-The-Healer-landscape_by-David-Revoy.jpg"};
    static final String[] HASH={
            "C2A18EF4F9495384EC1825677B489154416F3D5E500FB60F6FC82C8226BE2A06",
            "4B703AB5D5D8EA8AA9918B0B6FE60B612309D63B227FF15209BE206A0A959E5C",
            "1AE67B08013F4E52BB992224BB9BD3EEE674B72F5D77D1ABEE02691565537E31",
            "3BADAEA591ACB4069E07C6C5D3A6F6791CFB3CAD37F038B1D2AC9AEA578505DB"};
    private static final int[] SIZE={742887,3005605,2116815,2181409};
    static final int RESERVE=9*1024*1024; // Four reviewed Pepper&Carrot files, under 9 MiB combined.
    static boolean fresh(File dir,int i,long now){
        File f=file(dir,i);
        long age=now-f.lastModified();
        return age>=-60000 && age<=Wallhaven.TTL && f.length()==SIZE[i];
    }
    static File file(File dir,int i){return new File(dir,HASH[i]+".jpg");}
    static boolean check(File f,int index){
        return check(f,SIZE[index],HASH[index]);
    }
    static boolean check(File f,int size,String hash){
        if(!f.isFile() || f.length()!=size)return false;
        try(InputStream in=new FileInputStream(f)){
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            byte[] b=new byte[32768];int n;
            while((n=in.read(b))!=-1)d.update(b,0,n);
            byte[] actual=d.digest();
            for(int j=0;j<actual.length;j++)
                if((actual[j]&255)!=Integer.parseInt(hash.substring(j*2,j*2+2),16))return false;
            return true;
        }catch(Exception unavailable){return false;}
    }
    static boolean fetch(File dir,int i,BooleanSupplier live){
        if(!live.getAsBoolean())return false;
        File f=file(dir,i);
        if(f.exists() && !fresh(dir,i,System.currentTimeMillis()) && !f.delete())return false;
        return fetch(f,BASE+REMOTE[i],SIZE[i],HASH[i],live);
    }
    static boolean fetch(File target,String url,int size,String hash,BooleanSupplier live){
        File dir=target.getParentFile();
        if(!live.getAsBoolean() || !dir.isDirectory() && !dir.mkdirs())return false;
        File temp=new File(dir,hash+".part");
        if(check(target,size,hash))return true;
        HttpURLConnection connection=null;
        try{
            connection=(HttpURLConnection)new URL(url).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(4500);connection.setReadTimeout(7000);
            connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent","SeiramaTV (+https://github.com/androro/seirama-tv)");
            if(connection.getResponseCode()!=200)return false;
            try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(temp)){
                byte[] b=new byte[32768];int n,bytes=0;
                while(live.getAsBoolean() && (n=in.read(b))!=-1){
                    if((bytes+=n)>size)return false;
                    out.write(b,0,n);
                }
            }
            return live.getAsBoolean() && check(temp,size,hash) && temp.renameTo(target);
        }catch(IOException | RuntimeException failure){return false;}
        finally{
            if(connection!=null)connection.disconnect();
            temp.delete();
        }
    }
}
