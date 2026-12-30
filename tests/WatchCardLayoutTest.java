package app.seirama.tv;

import static app.seirama.tv.WatchCardLayout.*;

public final class WatchCardLayoutTest {
    private static int total;
    private static void check(boolean ok,String message){
        total++;
        if(!ok)throw new AssertionError(message);
    }
    public static void main(String[] args){
        check(ART_WIDTH*9==ART_HEIGHT*16,"Full widescreen frame");
        check(ART_WIDTH>228 && ART_RIGHT<TEXT_X && TEXT_WIDTH>395,"Room for video and title");
        check(TITLE_SIZE>38 && TITLE_HEIGHT>=TITLE_SIZE*2,"Two larger title lines");
        check(LEFT-980==1810-RIGHT,"Aligned side margins");
        check(artTop(true)>330 && artTop(true)+ART_HEIGHT<560,"Video leaves room for progress");
        check(Math.abs(2*artTop(false)+ART_HEIGHT-(330+608))<=1,"Centered without progress");
        for(long[] input:new long[][]{{0,0},{-1,1500},{65000,-1},{65000,999},{60000,60000},{60000,61000}}){
            check(progress(input[0],input[1])<0 && minutesLeft(input[0],input[1])<0,"No invented position");
        }
        check(progress(120000,30000)==.25f,"Quarter watched");
        check(minutesLeft(7200000,1800000)==90,"One hour and 30 minutes");
        check(minutesLeft(90000,89999)==1,"Final minute");
        check("Lanjut Nonton".equals(shortName("id","Lanjutkan Menonton")),"Indonesian navigation");
        check("Continue Watching".equals(shortName("en","Continue Watching")),"Other locales keep their name");
        for(float app:new float[]{0,40,100,190,300,500,999}){
            for(float episode:new float[]{0,50,150,250,650,900}){
                float available=TEXT_WIDTH-30;
                float a=appRoom(app,episode,available);
                check(a>=0 && a<=app && a<=available,"App allocation");
                if(app+episode<=available)check(a==app,"No unnecessary shortening");
                if(app>0 && episode>0)check(a>0 && available-a>0,"Both fields readable");
                for(float action:new float[]{0,172,215,350}){
                    float room=677-action-74;
                    float l=neighbourRoom(app,episode,room),r=neighbourRoom(episode,app,room);
                    check(l+r<=room && l<=app && r<=episode,"Hints stay within card");
                    if(app+episode<=room)check(l==app && r==episode,"Unused space shared");
                }
            }
        }
        System.out.println("WatchCardLayoutTest: "+total+" checks passed");
    }
}
