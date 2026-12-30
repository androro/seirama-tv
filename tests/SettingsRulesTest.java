package app.seirama.tv;

public final class SettingsRulesTest {
    public static void main(String[] args){
        // Check saved choices while switching modes, including settings from an inactive mode.
        for(int flags=0;flags<512;flags++)for(int picture=0;picture<4;picture++){
            boolean ambient=(flags&1)!=0,music=(flags&2)!=0,slides=(flags&4)!=0,personal=(flags&8)!=0;
            boolean pause=(flags&16)!=0,artists=(flags&32)!=0,fallback=(flags&64)!=0,blur=(flags&128)!=0;
            boolean lyrics=(flags&256)!=0;
            SettingsRules r=new SettingsRules(ambient,music,slides,personal,pause,artists,picture,fallback,blur,lyrics);
            assert r.photos==(ambient?personal:slides);
            assert r.lyrics==(music && lyrics);
            if(ambient){
                assert !r.clock && !r.slides;
                assert r.artists==(music && artists && picture!=1 && picture!=2);
                assert r.blur==(blur && music && (picture==2 || fallback && r.artists));
            }else{
                assert !r.artists && r.slides==slides;
                assert r.clock==(slides?music && pause:true);
                assert r.blur==(blur && music);
            }
        }
        for(String key:new String[]{"live","inputs","settings","recents","store","bluetooth"}){
            assert SetupFlow.available(key,false);
            assert SetupFlow.available(key,true)==!("live".equals(key) || "inputs".equals(key));
        }
        assert SetupFlow.TITLE.length==SetupFlow.CENTER+1;
        assert NeoPerformance.from(-1)==NeoPerformance.BALANCED;
        System.out.println("Settings visibility, TV profiles and balanced fallback passed");
    }
}
