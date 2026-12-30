package app.seirama.tv;

public class ArtistTransitionTest {
    public static void main(String[] args){
        assert ArtistTransition.WAIT_SECONDS[1]==8;
        assert ArtistTransition.FADE_SECONDS[1]==2;
        for(int seconds:ArtistTransition.WAIT_SECONDS){
            ArtistTransition wait=new ArtistTransition(seconds);
            long t=20000,d=seconds*1000L;
            assert !wait.expired(t);
            wait.begin("B",t);
            wait.begin("b",t+500);
            assert !wait.expired(t+d-1) && wait.expired(t+d);
            wait.begin("C",t+d);
            assert !wait.expired(t+d+1000);
            wait.finish();
            assert !wait.expired(t+3*d);
            wait.begin("C",t+3*d);
            assert wait.expired(t+4*d);
        }
        assert ArtistTransition.same("BTS",AmbientSource.artist("방탄소년단"));
        assert !ArtistTransition.same("BTS","Hearts2Hearts");
        assert !ArtistTransition.same("","");
        for(int seconds:ArtistTransition.FADE_SECONDS){
            int duration=seconds*1000;
            assert ArtistTransition.opacity(-1,duration)==0;
            assert ArtistTransition.opacity(duration+20,duration)==1;
            assert ArtistTransition.opacity(duration/2,duration)==.5f;
            float last=0;
            for(int t=0;t<=duration;t++){
                float alpha=ArtistTransition.opacity(t,duration);
                assert alpha>=last && alpha<=1;
                assert ArtistTransition.incoming(t,duration)==(alpha>=.5f);
                last=alpha;
            }
        }
        System.out.println("Artist transitions, deadline, identity and credit timing OK");
    }
}
