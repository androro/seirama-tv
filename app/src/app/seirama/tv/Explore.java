package app.seirama.tv;

import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A row per publisher. Only the two visible rows request artwork. */
final class Explore {
    static final int LIMIT = 24;
    private static final List<String> PRIORITY = Arrays.asList("Netflix", "YouTube", "SmartTube", "WeTV",
            "Spotify", "Prime Video", "Disney+", "Max", "MamsFlix");
    static final class Row {
        final String title;
        final List<WatchNext.Item> cards = new ArrayList<>();
        final Spring offset = new Spring(0.24f, 1, 0);
        int column;
        Row(String title) { this.title = title; }
    }

    final List<Row> rows = new ArrayList<>();
    final Map<String, HomeApps.Item> apps = new LinkedHashMap<>();
    final Spring vertical = new Spring(0.30f, 1, 0);
    final Spring zoom = new Spring(0.18f, 0.86f, 1);
    private final RectF hit = new RectF();
    int row;
    boolean loaded;

    private void collect(List<HomeApps.Item> list) {
        for (HomeApps.Item app : list) {
            if (app.kind == HomeApps.FOLDER) collect(app.children);
            else if (app.kind == HomeApps.APP && app.pkg != null) apps.put(app.pkg, app);
        }
    }

    void populate(List<HomeApps.Item> list, List<WatchNext.Item> programs) {
        collect(list);
        apps.keySet().removeAll(NeoPrefs.excluded());
        boolean shortcuts=NeoPrefs.on(NeoPrefs.LINKS);
        List<HomeApps.Item> order = new ArrayList<>(apps.values());
        order.sort((a, b) -> Integer.compare(priority(a), priority(b)));
        Map<String, Row> byApp = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (WatchNext.Item card : programs) {
            HomeApps.Item app = apps.get(card.pkg);
            if (app == null) continue;
            Row group = byApp.get(card.pkg);
            if (group == null) {
                group = new Row(app.label);
                byApp.put(card.pkg, group);
            }
            if (group.cards.size() >= LIMIT || !seen.add(card.pkg + "|" + card.title)) continue;
            card.app = app.label;
            group.cards.add(card);
        }
        Row links = new Row(Ui.tr("Shortcuts"));
        for (HomeApps.Item app : order) {
            Row group = byApp.get(app.pkg);
            if (group != null) {
                if (rows.size() < 39) rows.add(group);
            } else if (shortcuts && priority(app) < PRIORITY.size() && links.cards.size() < LIMIT) {
                WatchNext.Item link = new WatchNext.Item(app.pkg, null, null);
                link.title = link.app = app.label;
                links.cards.add(link);
            }
        }
        if (!links.cards.isEmpty()) rows.add(links);
        loaded = true;
    }

    static boolean shortcut(String pkg,String label){
        return "com.netflix.ninja".equals(pkg) || "com.google.android.youtube.tv".equals(pkg) || PRIORITY.contains(label);
    }

    private static int priority(HomeApps.Item app) {
        if ("com.netflix.ninja".equals(app.pkg)) return 0;
        if ("com.google.android.youtube.tv".equals(app.pkg)) return 1;
        int index = PRIORITY.indexOf(app.label);
        return index < 0 ? PRIORITY.size() : index;
    }

    int id() { return rows.isEmpty() ? -1 : row * LIMIT + rows.get(row).column; }

    WatchNext.Item get(int id) {
        if (id < 0 || id / LIMIT >= rows.size()) return null;
        List<WatchNext.Item> cards = rows.get(id / LIMIT).cards;
        return id % LIMIT < cards.size() ? cards.get(id % LIMIT) : null;
    }

    int accent() {
        WatchNext.Item it = get(id());
        if (it == null) return NeoHome.SUN;
        int color = apps.get(it.pkg).gridAccent;
        return color == 0 ? NeoHome.SUN : color;
    }

    boolean move(int dx, int dy) {
        int next = row + dy;
        if (next < 0 || next >= rows.size()) return false;
        int col = rows.get(next).column + dx;
        if (col < 0 || col >= rows.get(next).cards.size()) return false;
        return focus(next * LIMIT + col);
    }

    boolean focus(int id) {
        if (id == id() || get(id) == null) return false;
        row = id / LIMIT;
        Row r = rows.get(row);
        r.column = id % LIMIT;
        r.offset.target = Math.max(0, Math.min(r.cards.size() - 4, r.column - 2));
        vertical.target = Math.max(row - 1, Math.min(row, vertical.target));
        zoom.snap(0);
        zoom.target = 1;
        return true;
    }

    boolean step(float dt) {
        boolean moving = vertical.step(dt) | zoom.step(dt);
        for (Row r : rows) moving |= r.offset.step(dt);
        return moving;
    }

    void bounds(RectF box, int id, float k, boolean target) {
        Row r = rows.get(id / LIMIT);
        float x = (110 + 428 * (id % LIMIT - (target ? r.offset.target : r.offset.value))) * k;
        float y = (399 + 355 * (id / LIMIT - (target ? vertical.target : vertical.value))) * k;
        box.set(x, y, x + 380 * k, y + 214 * k);
    }

    int at(float x, float y, float k) {
        if (x < 70 * k || y < 305 * k) return -1;
        for (int i = 0; i < rows.size(); i++) {
            for (int j = 0; j < rows.get(i).cards.size(); j++) {
                int id = i * LIMIT + j;
                bounds(hit, id, k, false);
                if (hit.contains(x, y)) return id;
            }
        }
        return -1;
    }
}
