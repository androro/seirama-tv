package app.seirama.tv;

import static app.seirama.tv.AmbientBanner.*;

public class AmbientBannerTest {
    public static void main(String[] args){
        assert DURATIONS.length==MODES.length && DURATIONS[1]==10000;
        assert device("  Ruang TV ","Stick").equals("Ruang TV");
        assert device(null,"Stick").equals("Stick");
        assert device(null,null).equals("Android TV");
        assert network("\"Jaringan Keluarga\"").equals("Jaringan Keluarga");
        assert network("\"5G • テスト\"").equals("5G • テスト");
        assert network("Nama\nJaringan").equals("NamaJaringan");
        assert network("Café WiFi").equals("Café WiFi");
        for(String hidden:new String[]{null,"","0x","<unknown ssid>","\"<unknown ssid>\"","\"\""})
            assert network(hidden).equals("Wi-Fi terhubung");
        assert ICON_RIGHT-TEXT_RIGHT>=48;
        assert NETWORK_Y-DEVICE_Y>=40 && CREDIT_Y-NETWORK_Y>=40;
        assert TEXT_RIGHT-600>199+845;
        for(int duration:DURATIONS){
            if(duration<0){
                assert opacity(duration,86400000)==1 && creditY(duration,86400000)==CREDIT_Y;
            }else if(duration==0){
                assert opacity(duration,0)==0 && creditY(duration,0)==DEVICE_Y;
            }else{
                assert opacity(duration,0)==1 && opacity(duration,duration-850)==1;
                assert opacity(duration,duration-425)==.5f && opacity(duration,duration)==0;
                float prev=1,y=CREDIT_Y;
                for(long age=duration-1000;age<=duration+700;age++){
                    float alpha=opacity(duration,age),next=creditY(duration,age);
                    assert alpha<=prev && alpha>=0;
                    assert next<=y && next>=DEVICE_Y;
                    assert alpha==0 || next==CREDIT_Y;
                    prev=alpha;y=next;
                }
                assert y==DEVICE_Y;
                assert opacity(duration,duration+60000)==0;
            }
        }
        System.out.println("Ambient: Cast/Wi-Fi labels, five modes, fade and safe credit position OK");
    }
}
