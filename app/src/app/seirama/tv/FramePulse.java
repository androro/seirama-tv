package app.seirama.tv;

import android.os.SystemClock;
import android.view.View;

/** Main thread only. Multiple animations on one view share its next redraw.
 * An earlier deadline wins. A video frame or key event cannot start another timer chain. */
final class FramePulse implements Runnable {
    private final View view;
    private long due=Long.MAX_VALUE;

    FramePulse(View view){this.view=view;}

    void request(long delayMs){
        if(!view.isAttachedToWindow() || view.getWindowVisibility()!=View.VISIBLE)return;
        long when=SystemClock.uptimeMillis()+delayMs;
        if(when>=due)return;
        cancel();
        due=when;
        if(delayMs==0)view.postOnAnimation(this);
        else if(!view.postDelayed(this,delayMs))due=Long.MAX_VALUE;
    }
    void cancel(){
        if(due==Long.MAX_VALUE)return;
        view.removeCallbacks(this);
        due=Long.MAX_VALUE;
    }
    @Override public void run(){
        due=Long.MAX_VALUE;
        if(view.isShown() && view.getWindowVisibility()==View.VISIBLE)view.invalidate();
    }
}
