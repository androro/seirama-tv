package app.seirama.tv;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static app.seirama.tv.BrainzQueue.*;

public class BrainzQueueTest {
    public static void main(String[] args)throws Exception{
        Pending slot=new Pending();
        slot.change("first",100,true);
        assert slot.schedule("first",0);
        assert !slot.take("first",1299,true);
        slot.change("second",2000,true);
        assert !slot.schedule("first",6000);
        assert slot.schedule("second",0);
        assert !slot.take("second",3199,true) && !slot.take("second",3200,false);
        assert slot.take("second",3200,true) && !slot.take("second",3201,true);
        slot.schedule("second",130000);
        slot.change("third",50000,false);
        assert !slot.take("second",130000,true);
        assert slot.schedule("third",130000) && !slot.take("third",129999,true);
        assert slot.take("third",130000,true);
        Path path=Files.createTempDirectory("brainz-queue");
        try{
            BrainzQueue a=new BrainzQueue(path.toFile(),true),b=new BrainzQueue(path.toFile(),true);
            long now=1000000;
            assert a.reserve(now).code==0 && b.reserve(now+1000).code==LOCAL;
            assert b.reserve(now+1100).code==0;
            now+=2000;
            State s=a.failed(503,now,0);
            assert s.countdown(now).equals("02:00") && s.countdown(now+18001).equals("01:42");
            assert b.reserve(now+10000).code==503;
            b.success(now+15000);
            assert a.state().until==now+120000;
            now=s.until;
            assert b.reserve(now).code==0;
            s=b.failed(429,now,0);
            assert s.until==now+300000 && a.state().code==429;
            now=s.until;
            s=a.failed(503,now,0);assert s.until==now+600000;
            now=s.until;
            s=b.failed(503,now,now+720000);assert s.until==now+720000;
            a.success(s.until);now=s.until;
            assert b.state().failures==0 && b.failed(429,now,0).until==now+120000;
            String key=ArtistMatch.scope("Artist","Track","Album");
            String other=ArtistMatch.scope("Artist","Track","Live");
            a.remember(key,ArtistIdentityTest.SOLO,now);
            a.remember(other,ArtistMatch.UNKNOWN,now);
            assert b.recording(other,now).isEmpty();
            assert b.recording(key,now+TTL-1).equals(ArtistIdentityTest.SOLO);
            assert new BrainzQueue(path.toFile(),false).recording(key,now).isEmpty();
            b.remember(new ArtistIdentity(ArtistIdentityTest.SOLO,ArtistIdentityTest.profile()),true,now);
            assert a.count(now)==1;
            assert a.profile(ArtistIdentityTest.SOLO,true,now).subject.equals(ArtistIdentityTest.Q);
            assert a.profile(ArtistIdentityTest.SOLO,true,now).aliases.length==1;
            assert a.profile(ArtistIdentityTest.SOLO,true,now+TTL)==null;
            assert a.recording(key,now+TTL).isEmpty() && a.count(now+TTL)==0;
            a.remember(key,ArtistMatch.KR,now);
            assert b.clear() && a.count(now)==0 && b.state().code==429;
            Files.write(path.resolve("brainz-ids.dat"),new byte[]{0});
            assert a.recording(key,now).isEmpty();
        }finally{
            try(DirectoryStream<Path> items=Files.newDirectoryStream(path)){for(Path f:items)Files.deleteIfExists(f);}
            Files.deleteIfExists(path);
        }
        System.out.println("Latest track, shared 429/503 cooldown, 30-day identities, expiry and clear OK");
    }
}
