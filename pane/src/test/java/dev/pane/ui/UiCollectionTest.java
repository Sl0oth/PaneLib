package dev.pane.ui;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class UiCollectionTest {
    @Test void alignmentAndAspectFitRespectTheParentOrigin() {
        var box = new UiRect(30, 60, 300, 180);
        assertEquals(new UiRect(230, 190, 100, 50), box.align(UiHudPlacement.Anchor.BOTTOM_RIGHT, 100, 50));
        assertEquals(new UiRect(130, 125, 100, 50), box.centered(100, 50));
        assertEquals(new UiRect(30, 75, 300, 150), box.fitAspect(2));
        assertEquals(new UiRect(90, 60, 180, 180), box.fitAspect(1));
        assertThrows(IllegalArgumentException.class, () -> box.fitAspect(0));
        for (var anchor : UiHudPlacement.Anchor.values()) {
            assertEquals(box, box.align(anchor, 800, 700));
            assertTrue(box.contains(box.align(anchor, 90, 60)));
        }
        assertFalse(box.intersects(new UiRect(45, 80, 0, 0)));
        assertFalse(box.intersects(box.translate(300, 0)));
    }

    @Test void partialRowsAndLargeCountsDoNotOverflow() {
        UiGrid grid = UiGrid.columns(new UiRect(0, 0, 200, 200), 3, 10, 5);
        assertEquals(0, grid.rows(0));
        assertEquals(1, grid.rows(3));
        assertEquals(2, grid.rows(4));
        assertEquals(25, grid.contentHeight(4));
        assertEquals(715827883, grid.rows(Integer.MAX_VALUE));
        assertEquals(-1, grid.rowOf(-1));
        assertEquals(1, grid.rowOf(3));
    }

    @Test void spatialFocusRespectsEligibilityLaneAndDirection() {
        var here = new UiHitRegion("here", "", 0, 0, 20, 20);
        var above = new UiHitRegion("above", "", 0, -30, 20, 20);
        var below = new UiHitRegion("below", "", 0, 30, 20, 20);
        var right = new UiHitRegion("right", "", 30, 2, 20, 20);
        var distant = new UiHitRegion("distant", "", 0, 70, 20, 20);
        var all = List.of(here, right, distant, above, below);
        assertSame(above, UiDirection.UP.nearest(here, all, id -> true));
        assertSame(right, UiDirection.RIGHT.nearest(here, all, id -> true));
        assertSame(below, UiDirection.DOWN.nearest(here, all, id -> true));
        assertSame(distant, UiDirection.DOWN.nearest(here, all, Set.of("distant", "right")::contains));
        assertNull(UiDirection.LEFT.nearest(here, all, id -> true));
        assertNull(UiDirection.DOWN.nearest(here, all, id -> false));
    }

    @Test void oneRasterAndUploadBufferCanServeEveryRowAndReleaseOnClose() {
        var scratch = new UiVirtualLists.Scratch();
        assertTrue(scratch.ensure(40, 100));
        var image = scratch.image;
        var bytes = scratch.uploadBuffer(40 * 102 * 4);
        bytes.putInt(0xFFEEDDCC);
        for (int i = 0; i < 100; i++) {
            assertFalse(scratch.ensure(40, 100));
            assertSame(image, scratch.image);
            assertSame(bytes, scratch.uploadBuffer(40 * 102 * 4));
            assertEquals(0, bytes.position());
        }
        assertTrue(scratch.ensure(64, 32));
        assertNotSame(image, scratch.image);
        scratch.close();
        assertNull(scratch.pixels);
        assertNull(scratch.image);
        assertNull(scratch.uploadBuffer);
    }
}
