package app.seirama.tv;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AppGridTest {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("App grid check " + (checks + 1));
        checks++;
    }
    public static void main(String[] args) {
        check(AppGrid.decode("").isEmpty());
        check(AppGrid.decode("org.a,org.b,org.a,,#bad,a b,io.test_123").equals(Arrays.asList("org.a","org.b","io.test_123")));
        List<String> saved = AppGrid.decode("a,b,c,d");
        List<String> apps = AppGrid.decode("a,b,c,e");
        check(VisibleOrder.arrange(saved, AppGrid.decode("b"), apps).equals(AppGrid.decode("a,c,e")));
        List<String> afterMove = VisibleOrder.replace(saved, AppGrid.decode("c,e,a"));
        check(afterMove.equals(AppGrid.decode("c,b,e,d,a")));
        check(VisibleOrder.arrange(afterMove,Collections.emptyList(),apps).equals(AppGrid.decode("c,b,e,a")));
        check(VisibleOrder.arrange(Collections.emptyList(),Collections.emptyList(),apps).equals(apps));
        check(AppGrid.next(0,7,5,-1,0)==0);
        check(AppGrid.next(4,7,5,1,0)==5);
        check(AppGrid.next(4,7,5,0,1)==6);
        check(AppGrid.next(5,7,5,0,1)==5);
        check(AppGrid.next(6,7,5,1,0)==6);
        check(AppGrid.next(6,7,5,0,-1)==1);
        check(AppGrid.next(4,7,5,0,-1)==4);
        check(AppGrid.next(0,1,5,0,1)==0);
        check(AppGrid.COLUMNS == 5 && AppGrid.TAB_ROWS == 2);
        check(AppGrid.WIDTH == 288 && AppGrid.HEIGHT == 162 && AppGrid.GAP == 56 && AppGrid.LABEL_SIZE == 27);
        check(AppGrid.TOP - AppGrid.STRIDE + AppGrid.HEIGHT + 53 < AppGrid.CLIP_TOP);
        check(AppGrid.TOP + AppGrid.STRIDE + AppGrid.HEIGHT + 53 < 1033);
        check(AppGrid.TOP + 2 * AppGrid.STRIDE > 1033);
        check(AppGrid.focus(4, 12, 1, 0) == 4);
        check(AppGrid.focus(5, 12, -1, 0) == 5);
        check(AppGrid.focus(9, 12, 0, 1) == 11);
        check(AppGrid.focus(11, 12, 0, -1) == 6);
        check(AppGrid.focus(11, 12, 0, 1) == 11);
        check(AppGrid.scrollTarget(0, 0, 2, 3) == 0);
        check(AppGrid.scrollTarget(12, 9, 2, 0) == 0);
        check(AppGrid.scrollTarget(12, 10, 2, 0) == 1);
        check(AppGrid.scrollTarget(12, 5, 2, 1) == 1);
        check(AppGrid.scrollTarget(12, 4, 2, 1) == 0);
        check(AppGrid.scrollTarget(12, 11, 3, 0) == 0);
        System.out.println("AppGridTest: " + checks + " checks passed");
    }
}
