#!/usr/bin/env bash
# Exercise the real redraw scheduler against a deterministic View queue, without a TV.
set -eu
cd "$(dirname "$0")/.."
work=out/frame-pulse-test
mkdir -p "$work"
cat > "$work/SystemClock.java" <<'JAVA'
package android.os;
public final class SystemClock {
    public static long now;
    public static long uptimeMillis(){return now;}
}
JAVA
cat > "$work/View.java" <<'JAVA'
package android.view;
import android.os.SystemClock;
public class View {
    public static final int VISIBLE=0;
    public boolean attached=true,shown=true,reject;
    public int visibility,frames;
    public Runnable next;
    public long deadline;
    public boolean isAttachedToWindow(){return attached;}
    public int getWindowVisibility(){return visibility;}
    public boolean isShown(){return attached && shown;}
    public boolean postDelayed(Runnable r,long ms){
        if(reject)return false;
        if(next!=null)throw new AssertionError("duplicate callback");
        next=r;deadline=SystemClock.now+ms;
        return true;
    }
    public void postOnAnimation(Runnable r){postDelayed(r,0);}
    public boolean removeCallbacks(Runnable r){
        if(next==r)next=null;
        return true;
    }
    public void invalidate(){frames++;}
    public void fire(){
        Runnable r=next;next=null;
        SystemClock.now=deadline;
        r.run();
    }
}
JAVA
cat > "$work/FramePulseTest.java" <<'JAVA'
package app.seirama.tv;
import android.os.SystemClock;
import android.view.View;
public final class FramePulseTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        View view=new View();
        FramePulse pulse=new FramePulse(view);
        for(int i=0;i<1000;i++){
            long start=SystemClock.now;
            pulse.request(67);pulse.request(50);pulse.request(33);
            SystemClock.now+=10;
            pulse.request(33);pulse.request(125);
            check(view.deadline==start+33);
            view.fire();
            check(view.frames==i+1 && view.next==null);
        }
        pulse.request(50);pulse.request(0);check(view.deadline==SystemClock.now);
        pulse.cancel();check(view.next==null);
        view.attached=false;pulse.request(50);check(view.next==null);
        view.attached=true;view.visibility=8;pulse.request(50);check(view.next==null);
        view.visibility=0;view.reject=true;pulse.request(50);check(view.next==null);
        view.reject=false;pulse.request(90);view.shown=false;view.fire();check(view.frames==1000);
        view.shown=true;pulse.request(100);view.fire();check(view.frames==1001);
        System.out.println("FramePulse OK: 5000 overlapping requests, 1000 redraws, cancellation and resumption");
    }
}
JAVA
javac -encoding UTF-8 -d "$work" "$work/View.java" "$work/SystemClock.java" "$work/FramePulseTest.java" app/src/app/seirama/tv/FramePulse.java
java -ea -cp "$work" app.seirama.tv.FramePulseTest
