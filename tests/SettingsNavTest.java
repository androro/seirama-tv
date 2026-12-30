package app.seirama.tv;

public final class SettingsNavTest {
    private static void equal(int expected,int actual){
        if(expected!=actual)throw new AssertionError("expected "+expected+" got "+actual);
    }
    public static void main(String[] args){
        int bottom=252;
        for(int i=0;i<7;i++){
            int top=SettingsNav.advancedTop(i);
            assert top-bottom>=(i%3==0?40:10);
            bottom=top+62;
        }
        assert bottom<=900;
        int[] previous={67,63};
        equal(0,SettingsNav.restore(-1,null,0));
        equal(0,SettingsNav.restore(-1,null,4));
        equal(67,SettingsNav.restore(-1,previous,110));
        equal(4,SettingsNav.offset(67,previous));
        equal(2,SettingsNav.restore(2,previous,110));
        equal(2,SettingsNav.offset(2,previous));
        equal(3,SettingsNav.restore(-1,previous,4));
        equal(6,SettingsNav.offset(99,new int[]{99,50}));
        equal(0,SettingsNav.offset(2,new int[]{2,5}));
        for(int count=1;count<=20;count++){
            equal(count-1,SettingsNav.step(0,-1,count));
            equal(0,SettingsNav.step(count-1,1,count));
            for(int i=0;i<count;i++)equal(i,SettingsNav.step(SettingsNav.step(i,-1,count),1,count));
        }
        equal(0,SettingsNav.step(0,-1,0));
        equal(250,SettingsNav.timing(0,1));
        equal(-250,SettingsNav.timing(0,-1));
        equal(-5000,SettingsNav.timing(-5000,-1));
        equal(5000,SettingsNav.timing(5000,1));
        System.out.println("Settings navigation OK");
    }
}
