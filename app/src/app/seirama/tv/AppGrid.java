package app.seirama.tv;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Package names are stable across updates, label changes and locale changes. */
final class AppGrid {
    private AppGrid() {}

    // All Apps uses the same grid for every theme, in 1920 x 1080 layout units.
    static final int COLUMNS = 5, TAB_ROWS = 2, CLIP_TOP = 466;
    static final int WIDTH = 288, HEIGHT = 162, GAP = 56, TOP = 505, STRIDE = 280;
    static final int LABEL_SIZE = 27;

    static float scrollTarget(int count, int index, int maxRows, float previous) {
        int rows = Math.max(1, (count + COLUMNS - 1) / COLUMNS);
        int visible = Math.min(rows, maxRows);
        int row = index / COLUMNS;
        float target = Math.max(row - visible + 1, Math.min(row, previous));
        return Math.max(0, Math.min(rows - visible, target));
    }

    // Normal navigation stops at row edges. Reordering may cross them.
    static int focus(int at, int count, int dx, int dy) {
        if (at < 0 || at >= count) return at;
        if (dx != 0) {
            int to = at + dx;
            return to >= 0 && to < count && to / COLUMNS == at / COLUMNS ? to : at;
        }
        return next(at, count, COLUMNS, 0, dy);
    }

    static List<String> decode(String csv) {
        Set<String> keys = new LinkedHashSet<>();
        for (String key : csv.split(",")) {
            if (key.matches("[a-zA-Z0-9_]+([.][a-zA-Z0-9_]+)*")) keys.add(key);
        }
        return new ArrayList<>(keys);
    }

    /** A horizontal move can cross a row. Down can land on a short last row. */
    static int next(int at, int count, int columns, int dx, int dy) {
        if (at < 0 || at >= count || columns < 1) return at;
        if (dy > 0 && at / columns == (count - 1) / columns) return at;
        int to = at + dx + dy * columns;
        return to < 0 ? at : Math.min(count - 1, to);
    }
}
