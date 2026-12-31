// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

import java.io.File;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Fixed SFW selection. Only exact reviewed files can be rendered. See NOTICE.md for provenance. */
final class Wallhaven {
    static final String CATEGORY="animeWallCategory", HIDDEN="animeWallHidden";
    static final long LIMIT=50L*1024*1024, TTL=30L*86400000;
    static final int CATEGORIES=7;
    static final class Art {
        final String id,title,artist,url,hash;
        final int period,size,mask;
        Art(String id,String title,String artist,int period,String ext,int size,String hash,int... categories){
            this.id=id;this.title=title;this.artist=artist;this.period=period;this.hash=hash;this.size=size;
            url="https://w.wallhaven.cc/full/"+id.substring(0,2)+"/wallhaven-"+id+"."+ext;
            int flags=1;
            for(int category:categories)flags|=1<<category;
            mask=flags;
        }
        boolean matches(int category,Set<String> hidden){
            return (mask & (1<<category))!=0 && !hidden.contains(id);
        }
        String label(){return title+"  ·  "+artist;}
        File file(File dir){return new File(dir,hash+".img");}
        boolean fresh(File dir,long now){
            File f=file(dir);
            long age=now-f.lastModified();
            return age>=-60000 && age<=TTL && f.length()==size;
        }
        boolean verified(File dir,long now){
            File f=file(dir);
            if(!fresh(dir,now))return false;
            if(AnimeLibrary.check(f,size,hash))return true;
            f.delete();
            return false;
        }
    }
    // Category 0 includes all. Other IDs: blossoms, cities, night, landscapes, daily life, characters.
    static final Art[] ART={
        new Art("g8yz53", "Petals Fall", "Yuumei", 0, "jpg", 1845078,
                "E640E8F771129F351EC23B2C3C4843A58897E0FBC033E4CFAB53A0D98C48C4A4", 1, 6),
        new Art("gjr663", "Sakura", "@bisonham", 2, "png", 2696316,
                "B922160976F806A90E3C6BD24B23FCA2430E5BFD5092D860E9B5C114BD08F4E7", 1, 6),
        new Art("476z1v", "The Forgotten Valley", "Ming Fan", 1, "jpg", 853175,
                "7A4E84C3073A52E1E05FAA1DBB011F05E8D801AD4F32FF420A14D1D6DE9D87A5", 1, 4),
        new Art("4vv5jl", "Above the Lights", "Yuumei", 3, "jpg", 449431,
                "1C664DB734BCC44E19A059F448D8ACC5F547559B2C78DAD57B96EF8C8DA8B53B", 2, 3),
        new Art("ox19m9", "SP HighRise", "JoeyJazz", 2, "jpg", 1179890,
                "F6EE23011AEA92E3DB4862EA785527DC42436B58E634A1ADE8027FEC26B0B8FD", 2),
        new Art("83981y", "Path Less Traveled", "Yuumei", 1, "jpg", 4402704,
                "4E6597113502C629734106E54E514558718FF5D4AF5432B32D57C88EE411E554", 2, 6),
        new Art("9m5jkd", "LoFi", "Bogdan mB0sco", 3, "jpg", 723852,
                "534EDC91AE935E5EFA6C4423511C39E5D052137EC91C96DFC3A46E93BABE05B6", 2, 3, 5),
        new Art("k98j1d", "Replacement for the Stars", "Yuumei", 3, "png", 2811155,
                "86D0B3496F2A0DE087841A28D459B468219E0390511FD314CB9E1F116917631A", 3, 6),
        new Art("r2g7rm", "Just a Tree and a Breeze", "JoeyJazz", 2, "jpg", 529579,
                "36B112D2D388FCD214A233C1DAB9604BB0D41E8D0038B05401A7FE3F9E7A5F28", 4),
        new Art("q6omvd", "At Autumn’s Door", "JoeyJazz", 0, "jpg", 2103215,
                "8B037BB77D21B91DFB0CEBFEC5E94A8B1D108923DECF4CC19CAAD93D9A96B106", 4),
        new Art("967zyk", "Rice Terraces", "Ferdinand Ladera", 1, "jpg", 1671855,
                "C958DEBD7B72B417E3549A7A3ECB9995DDDEA03335A7AB334C5F789B79182B1E", 4),
        new Art("13mk9v", "Decayed", "BisBiswas", 3, "jpg", 268141,
                "71EC0AE2A682CC9D14727A196F03632830958D1AFD8F130FD5536353A8E19CCE", 4),
        new Art("yjm6rd", "Pixiv #55725854", "Dangerdrop", 2, "png", 1138658,
                "8151AD847D086A0E94AC3CBF3797969CC31946DBC8039CC8BB6B5A4C37EC02D9", 5, 6),
        new Art("wyy36x", "Pixiv #68201242", "Cogecha", 1, "jpg", 575253,
                "90BAB474F3DAE70FBDB28E37E120D3751D060E9D9EF570A4A01490D3E1B303E2", 5),
        new Art("459539", "Connection", "Yuumei", 0, "jpg", 313669,
                "0E01BD02359FE421DC4A357FF262F0112E2512E4B3B6A14C46779F34E9C12EA4", 6),
        new Art("md7qjk", "Black Stars", "Yuumei", 3, "jpg", 728280,
                "430D25C026B6B61AD59D3CDDC1DEAAFCFFCB816759A9FDCE53E682328B0A42C2", 6)
    };
    static Art find(String id){
        for(Art a:ART)if(a.id.equals(id))return a;
        return null;
    }
    static void trim(File dir,long now,long reserve){
        SmartCache.trim(dir.listFiles((parent,name)->name.endsWith(".img")),now,LIMIT-AnimeLibrary.RESERVE-reserve,
                ART.length,TTL,1,6000000,true);
    }
    // Randomize ties. Prefer another file even when only the current one matches the hour.
    static List<Art> order(int category,Set<String> hidden,String previous,int period,boolean adapt){
        List<Art> list=new ArrayList<>();
        for(Art a:ART)if(a.matches(category,hidden))list.add(a);
        Collections.shuffle(list);
        list.sort(Comparator.comparingInt(a->{
            int d=Math.abs(period-a.period);
            int rank=a.id.equals(previous)?8:0;
            return rank+(adapt?Math.min(d,4-d):0);
        }));
        return list;
    }
    // One successful download at a time. Fail closed on a change of file, host or byte count.
    static Art preload(File dir,List<Art> choices,BooleanSupplier live){
        long now=System.currentTimeMillis();
        trim(dir,now,0);
        int attempts=0;
        for(Art a:choices){
            if(!live.getAsBoolean())return null;
            if(a.fresh(dir,now))continue;
            trim(dir,now,a.size);
            if(AnimeLibrary.fetch(a.file(dir),a.url,a.size,a.hash,live))return a;
            if(++attempts==2)break;
        }
        return null;
    }
    static String credits(){
        StringBuilder text=new StringBuilder("Wallhaven");
        for(Art a:ART)text.append("\n\n").append(a.label()).append("\nhttps://wallhaven.cc/w/").append(a.id);
        return text.toString();
    }
    private Wallhaven(){}
}
