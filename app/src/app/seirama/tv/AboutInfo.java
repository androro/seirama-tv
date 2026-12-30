// SPDX-License-Identifier: GPL-3.0-only
package app.seirama.tv;

/** The QR contains only an HTTPS project URL. Never include identifiers from the TV. */
final class AboutInfo {
    static final String UPSTREAM="simbasjungles/free-my-tv";
    static final String CREATOR="androro";
    // Only set public project links here. Omit unavailable actions entirely.
    static final String DISCORD="", TELEGRAM="";
    static final String SOCIABUZZ="https://sociabuzz.com/androro/tribe";
    static final String QR_RECIPIENT="LuminVer", POSTER_RECIPIENT="LuminVer - Art";
    static String profile(String handle){
        return handle!=null && handle.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}")?"https://github.com/"+handle:"";
    }
    static String issues(String repo){
        String root=url(repo);
        return root.isEmpty()?"":root+"/issues/new";
    }
    static boolean publicLink(String url){
        return url!=null && url.length()<=200 && url.matches("https://[a-zA-Z0-9.-]+/[a-zA-Z0-9_./~-]+");
    }
    static String build(String version,boolean signed){
        if(!signed)return "Debug";
        return version.toLowerCase(java.util.Locale.ROOT).contains("beta")?"Beta":"Release";
    }
    static String architecture(String[] abis,boolean wide){
        for(String abi:abis)if(abi.contains("64")==wide)return abi.toUpperCase(java.util.Locale.ROOT);
        return wide?"64-bit":"32-bit";
    }
    private AboutInfo(){}
    static String url(String repo){
        return repo!=null && repo.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}")
            ?"https://github.com/"+repo:"";
    }
    // Keep long license texts readable on low-memory TVs, without dropping text.
    static String[] pages(String value){
        java.util.List<String> pages=new java.util.ArrayList<>();
        for(int start=0;start<value.length();){
            int end=Math.min(start+6000,value.length());
            if(end<value.length()){
                int newline=value.lastIndexOf('\n',end-1);
                if(newline>start+3000)end=newline+1;
                if(Character.isHighSurrogate(value.charAt(end-1)))end--;
            }
            pages.add(value.substring(start,end));
            start=end;
        }
        return pages.toArray(new String[0]);
    }
    static final class Taps {
        private long last;
        private int count;
        boolean press(long now){
            if(now-last>2000)count=0;
            last=now;
            if(++count<7)return false;
            count=0;
            return true;
        }
        void reset(){count=0;}
    }
}
