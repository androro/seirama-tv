package app.seirama.tv;

public final class RecoveryTest {
    public static void main(String[] args) {
        Recovery.LyricRetries retries=new Recovery.LyricRetries();
        assert retries.initial() && retries.begin()==0;
        retries.failed(LyricProvider.LOCAL);
        assert retries.delay(false)==0;
        retries.failed(LyricProvider.LRCLIB);
        retries.failed(LyricProvider.LRCLIB);
        retries.failed(LyricProvider.YOUTUBE);
        assert retries.delay(true)==0 && retries.delay(false)==8000;
        assert retries.begin()==((1<<LyricProvider.LRCLIB)|(1<<LyricProvider.YOUTUBE));
        assert !retries.initial() && !retries.incomplete(false);
        retries.failed(LyricProvider.YOUTUBE);
        assert retries.delay(false)==25000;
        assert retries.begin()==1<<LyricProvider.YOUTUBE;
        retries.failed(LyricProvider.YOUTUBE);
        assert retries.incomplete(false) && retries.delay(false)==0 && retries.begin()==0;
        for(int code:new int[]{400,401,403,404,429,501})assert !Recovery.temporary(code);
        for(int code:new int[]{408,500,502,503,504})assert Recovery.temporary(code);
        assert Recovery.cameraDelay(0)>0 && Recovery.cameraDelay(1)>Recovery.cameraDelay(0);
        assert Recovery.cameraDelay(2)>Recovery.cameraDelay(1) && Recovery.cameraDelay(3)==0;
        int play=Recovery.priority(true,false,false,false,false);
        int buffering=Recovery.priority(false,true,false,false,false);
        int paused=Recovery.priority(false,false,true,true,false);
        int other=Recovery.priority(false,false,true,false,true);
        assert play>buffering && buffering>paused && paused>other && other>0;
        assert Recovery.priority(false,false,true,false,false)==0;
        assert Recovery.priority(false,false,false,true,true)==0;
        assert !Recovery.trackKey("A","B",122).equals(Recovery.trackKey("A","B",124));
        assert !Recovery.trackKey("A","B",122).equals(Recovery.trackKey("A","D",122));
        assert Recovery.lyricStatus(false,true,true,true,true,true).equals("Lirik mati");
        assert Recovery.lyricStatus(true,true,false,true,true,true).equals("Mati");
        assert Recovery.lyricStatus(true,true,true,false,true,true).equals("Mode musik mati");
        assert Recovery.lyricStatus(true,true,true,true,false,true).equals("Perlu akses media");
        assert Recovery.lyricStatus(true,false,false,false,true,false).equals("Hanya file lokal");
        assert Recovery.lyricStatus(true,true,true,true,true,true).equals("Siap");
        System.out.println("Playback selection, retry budgets and readiness OK");
    }
}
