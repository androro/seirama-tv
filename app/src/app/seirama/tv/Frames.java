package app.seirama.tv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** One per drawing view. Dimensions are in the launcher's 1920-wide coordinate space.
 * The inside stroke leaves the original focus and pointer bounds intact. */
final class Frames {
    static final int BLACK = 0xFF111111, PAPER = 0xFFF5F2E9, WHITE = 0xFFFFFFFF;
    static final int SURFACE = 0xFF1E1E1E, RAISED = 0xFF292929, STONE = 0xFFE9E5D9;
    static final int MUTED = 0xFFB8B5AC, GREY = 0xFF555555, EDGE = 0xFF686760;
    static final int YELLOW = 0xFFFFD84D, BLUE = 0xFF6677FF, RED = 0xFFFF6257;
    static final float RADIUS = 6;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    void panel(Canvas c, RectF bounds, float k, int face, int edge, int shadow) {
        ThemeDesign design=MaterialStyle.design();
        if(design.material){
            int tint=MaterialStyle.accent();
            int color=design.panel(face|0xFF000000,tint);
            float radius=Math.min(bounds.height()*.5f,(bounds.height()>145*k?MaterialStyle.radius():design.control)*k);
            solid(c,bounds,radius,(color&0xFFFFFF)|(face&0xFF000000));
            return;
        }
        float r = RADIUS * k;
        if (shadow != 0) {
            box.set(bounds);
            box.offset(6 * k, 6 * k);
            solid(c, box, r, shadow);
        }
        solid(c, bounds, r, face);
        outline(c, bounds, k, edge);
    }

    void solid(Canvas c, RectF bounds, float radius, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawRoundRect(bounds, radius, radius, paint);
    }

    void outline(Canvas c, RectF bounds, float k, int edge) {
        if(MaterialStyle.enabled())return;
        float width = Math.max(1, 3 * k);
        box.set(bounds);
        box.inset(width / 2, width / 2);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(edge);
        float r = Math.max(0, RADIUS * k - width / 2);
        c.drawRoundRect(box, r, r, paint);
    }

    // Artwork stays legible on its own background. The yellow mount expands around it.
    private final RectF mount = new RectF();

    void media(Canvas c, RectF image, float k, float focus, boolean thick, int edge, float alpha) {
        if(MaterialStyle.enabled()){
            MaterialStyle.focus(c,paint,image,MaterialStyle.radius()*k,k,Ui.clamp(focus),Ui.alpha(MaterialStyle.accent(),alpha),thick);
            return;
        }
        float pad = (thick ? 13 : 8) * k * Ui.clamp(focus);
        mount.set(image);
        mount.inset(-pad, -pad);
        boolean active = focus > 0.08f;
        panel(c, mount, k, Ui.alpha(active ? YELLOW : RAISED, alpha),
                Ui.alpha(active ? BLACK : edge, alpha), Ui.alpha(active ? BLUE : 0xFF000000, alpha));
    }

    // A quiet test pattern for the empty clock layout. Kept on the moving content layer for burn-in protection.
    private static final int[] BARS = { PAPER, YELLOW, BLUE, RED, RAISED };

    void testCard(Canvas c, float k, int ink) {
        c.save();
        c.scale(k, k);
        c.translate(1470, 468);
        c.rotate(6);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(ink);
        paint.setStrokeWidth(10);
        c.drawLine(-108, -230, -8, -140, paint);
        c.drawLine(-8, -140, 64, -252, paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(-108, -230, 10, paint);
        c.drawCircle(64, -252, 10, paint);
        paint.setColor(BLUE);
        c.drawRoundRect(-238, -130, 274, 182, 18, 18, paint);
        paint.setColor(BLACK);
        c.drawRoundRect(-256, -148, 256, 164, 18, 18, paint);
        paint.setColor(YELLOW);
        c.drawRoundRect(-248, -140, 248, 156, 12, 12, paint);
        paint.setColor(BLACK);
        c.drawRoundRect(-222, -114, 148, 130, 8, 8, paint);
        for (int i = 0; i < BARS.length; i++) {
            paint.setColor(BARS[i]);
            c.drawRect(-212 + 70 * i, -104, -142 + 70 * i, 78, paint);
        }
        paint.setColor(PAPER);
        c.drawRect(-105, 78, 32, 120, paint);
        paint.setColor(BLACK);
        c.drawCircle(198, -86, 25, paint);
        c.drawCircle(198, -19, 25, paint);
        for (int i = 0; i < 5; i++) c.drawRect(174, 42 + 18 * i, 222, 50 + 18 * i, paint);
        paint.setColor(PAPER);
        paint.setStrokeWidth(6);
        c.drawLine(189, -77, 207, -95, paint);
        c.drawLine(189, -28, 207, -10, paint);
        c.restore();
    }

    /** Fit a single line without allocating a new string or changing the paint used to measure it. */
    static void line(Canvas c, String text, float x, float base, float room, Paint paint) {
        if (room <= 0) return;
        float width = paint.measureText(text);
        if (width <= room) {
            c.drawText(text, x, base, paint);
            return;
        }
        c.save();
        c.scale(room / width, 1, x, base);
        c.drawText(text, x, base, paint);
        c.restore();
    }
}
