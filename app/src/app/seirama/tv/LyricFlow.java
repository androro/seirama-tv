package app.seirama.tv;

import java.util.function.IntUnaryOperator;

/** Positions in the same 1920 x 1080 coordinate space as the rest of the detail screen. */
final class LyricFlow {
    static final float TOP = 202, BOTTOM = 920, PAD = 21;
    static final int DURATION = 290;
    private static final float MARGIN = PAD + 6, GAP = 42, SMALL = .82f;
    private final float[] y;
    final int first, last, active;

    LyricFlow(int count, int active, IntUnaryOperator measure) {
        this(count,active,9,measure);
    }
    LyricFlow(int count,int active,int radius,IntUnaryOperator measure) {
        this.active = active;
        int anchor = Math.max(active, 0);
        first = Math.max(0, anchor - radius);
        last = Math.min(count - 1, anchor + radius);
        y = new float[last-first+1];
        float height = 0;
        for (int i = first; i <= last; i++) {
            float h = measure.applyAsInt(i) * scale(i);
            y[i - first] = height + h / 2;
            height += h;
            if (i < last) height += GAP + (i == active || i + 1 == active ? PAD : 0);
        }
        // Pin the first and last lines inside the viewport, centring the active line elsewhere.
        float middle = (TOP + BOTTOM) / 2;
        float start = height < BOTTOM - TOP - 2 * MARGIN
                ? middle - height / 2
                : Math.max(BOTTOM - MARGIN - height, Math.min(TOP + MARGIN, middle - center(anchor)));
        for (int i = first; i <= last; i++) y[i - first] += start;
    }

    float center(int i) { return y[i - first]; }
    float scale(int i) { return i == active ? 1 : SMALL; }

    int opacity(int i) {
        int distance = Math.abs(i - active);
        return distance <= 1 ? 229 : distance == 2 ? 183 : distance == 3 ? 144 : 114;
    }

    static float ease(long elapsed) {
        float t = Math.min(1, Math.max(0, elapsed / (float) DURATION));
        return t * t * (3 - 2 * t);
    }

    // Start at the active line's opacity even when the countdown inserts a new row.
    static int pastAlpha(float opacity,long elapsed) {
        return Math.round(mix(255,opacity*.62f,ease(elapsed)));
    }

    static float mix(float from, float to, float t) { return from + (to - from) * t; }

    static String clock(long ms) {
        if (ms < 0) return "–:––";
        long sec = ms / 1000;
        return (sec >= 3600 ? sec / 3600 + ":" : "")
                + (sec >= 3600 && sec / 60 % 60 < 10 ? "0" : "") + sec / 60 % 60
                + (sec % 60 < 10 ? ":0" : ":") + sec % 60;
    }
}
