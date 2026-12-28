package dev.pane.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import org.junit.jupiter.api.Test;

/** A virtual list keeps its atlas and rows through appends and paints elsewhere, and keeps native slots inside itself. */
final class UiVirtualListReuseTest {
    private static final UiRect LOG = new UiRect(29, 180, 998, 560);

    private static UiVirtualListRequest log(int items, UiRect viewport, float rowHeight) {
        return new UiVirtualListRequest("log", viewport, items, rowHeight, 0, items * rowHeight, UiTheme.dark(), 1600, 900,
            0xFFFFFFFF, new UiRect(0, 0, 1600, 900), new HashMap<>(), 2, 0, 0, (ui, item) -> { });
    }

    @Test void appendingKeepsTheAtlas() {
        assertTrue(UiVirtualLists.sameGeometry(log(5_000, LOG, 27), log(5_001, LOG, 27)));
        assertTrue(UiVirtualLists.sameGeometry(log(5_000, LOG, 27), log(10, LOG, 27)));
    }

    @Test void geometryChangesStillReallocate() {
        assertFalse(UiVirtualLists.sameGeometry(log(5_000, LOG, 27), log(5_000, LOG, 30)));
        assertFalse(UiVirtualLists.sameGeometry(log(5_000, LOG, 27), log(5_000, LOG.inset(0, 0, 0, 40), 27)));
    }

    @Test void onlyPaintsOverTheListRedrawItsRows() {
        assertTrue(UiVirtualLists.rowsAffected(null, LOG), "a full repaint redraws rows");
        assertTrue(UiVirtualLists.rowsAffected(new UiRect(0, 700, 1600, 100), LOG), "overlapping the list's bottom");
        assertFalse(UiVirtualLists.rowsAffected(new UiRect(29, 742, 998, 32), LOG), "a status line just below the list");
        assertFalse(UiVirtualLists.rowsAffected(new UiRect(29, 130, 998, 50), LOG), "a header ending where the list starts");
    }

    @Test void nativeSlotsOutsideTheListAreHidden() {
        double scale = 2;
        // A 21-unit item icon in rows at the list's top edge, wholly inside, half out at the bottom, and in an overscan row below.
        assertTrue(UiVirtualLists.nativeInside(new NativeBounds(60, 180 * scale, 42, 42), LOG, scale));
        assertTrue(UiVirtualLists.nativeInside(new NativeBounds(60, 400 * scale, 42, 42), LOG, scale));
        assertFalse(UiVirtualLists.nativeInside(new NativeBounds(60, 730 * scale, 42, 42), LOG, scale));
        assertFalse(UiVirtualLists.nativeInside(new NativeBounds(60, 770 * scale, 42, 42), LOG, scale));
        assertFalse(UiVirtualLists.nativeInside(new NativeBounds(60, 150 * scale, 42, 42), LOG, scale));
    }
}
