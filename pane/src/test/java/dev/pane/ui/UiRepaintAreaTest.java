package dev.pane.ui;

import static org.junit.jupiter.api.Assertions.*;

import dev.pane.ui.UiRetainedTexture.PixelRect;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which part of a HUD a change repaints. */
class UiRepaintAreaTest {
    private static final long MS = 1_000_000, FRAME = 16 * MS;
    private static final UiRect LEFT = new UiRect(10, 10, 20, 20), RIGHT = new UiRect(60, 10, 20, 20);
    private final UiRepaintArea area = new UiRepaintArea();
    private final UiInteractionState.Live live = new UiInteractionState.Live();

    private void paintedAll(long now, Map<String, UiRect> animations, Set<String> active) {
        area.take(100, 50);
        area.painted(now, null, live, animations, active);
    }

    @Test void startsWithEverythingAndSettles() {
        assertTrue(area.pending());
        assertNull(area.take(100, 50));
        assertFalse(area.pending());
    }

    @Test void scopedKeysRepaintTheirAreaAndOthersRepaintEverything() {
        live.scopes.put("hp", LEFT);
        live.scopes.put("hp:max", RIGHT);
        paintedAll(0, Map.of(), Set.of());
        area.key("hp");
        assertEquals(new UiRect(8, 8, 24, 24), area.take(100, 50));
        area.key("hp:max:shown");
        assertEquals(new UiRect(58, 8, 24, 24), area.take(100, 50), "the longest prefix wins");
        area.key("hp"); area.key("hp:max");
        assertEquals(new UiRect(8, 8, 74, 24), area.take(100, 50), "areas combine");
        area.key("hp"); area.key("name"); area.key("hp");
        assertTrue(area.pending());
        assertNull(area.take(100, 50), "a queued full repaint always wins");
    }

    @Test void boundedAnimationsRepaintOnlyTheirAreaOncePerFrame() {
        paintedAll(0, Map.of("a", LEFT), Set.of("a"));
        area.advance(5 * MS, 0, FRAME);
        assertFalse(area.pending());
        area.advance(FRAME, 0, FRAME);
        assertEquals(new UiRect(8, 8, 24, 24), area.take(100, 50));
        area.painted(FRAME, LEFT, live, Map.of(), Set.of("a"));
        area.advance(2 * FRAME, FRAME, FRAME);
        assertTrue(area.pending());
        assertNull(area.take(100, 50), "an animation without bounds repaints everything");
    }

    @Test void anotherRepaintNeverSkipsAnAnimationsLastFrame() {
        live.scopes.put("hp", RIGHT);
        paintedAll(0, Map.of("a", LEFT), Set.of("a"));
        area.key("hp");
        assertTrue(area.take(100, 50).contains(LEFT), "the animation may have ended since the last paint");
    }

    @Test void aLoopBesideAClockDoesNotHoldTheClockBack() {
        long due = 250 * MS;
        live.requestRefresh(due, LEFT);
        paintedAll(0, Map.of(), Set.of());
        for (long now = FRAME; now < due; now += FRAME) {
            live.refreshes.clear();
            live.requestRefresh(now + 250 * MS, LEFT);
            live.requestFrame(RIGHT);
            area.advance(now, now - FRAME, FRAME);
            var region = area.take(100, 50);
            if (region != null) assertFalse(region.contains(LEFT));
            area.painted(now, RIGHT, live, Map.of(), Set.of());
        }
        area.advance(due, due - 1, FRAME);
        var region = area.take(100, 50);
        assertTrue(region.contains(LEFT), "the clock ticks on time");
        area.painted(due, region, live, Map.of(), Set.of());
        area.advance(due + 1, due, FRAME);
        assertFalse(area.pending(), "and then waits for its next tick");
    }

    @Test void aRefreshReachingPastTheEdgeStillWaitsAfterItRuns() {
        var wide = new UiRect(-50, 0, 400, 20);
        live.requestRefresh(100, wide);
        paintedAll(0, Map.of(), Set.of());
        area.advance(100, 0, FRAME);
        var region = area.take(100, 50);
        live.refreshes.clear();
        live.requestRefresh(900, wide);
        area.painted(100, region, live, Map.of(), Set.of());
        area.advance(101, 100, FRAME);
        assertFalse(area.pending());
    }

    @Test void pixelRectanglesCoverEveryTouchedPixelAndStayInside() {
        assertEquals(new PixelRect(1, 3, 4, 4), PixelRect.of(new UiRect(1, 2, 2, 2), 1.5, 1.6, 100, 100));
        assertEquals(new PixelRect(0, 0, 10, 10), PixelRect.of(new UiRect(-5, -5, 90, 90), 2, 2, 10, 10));
        assertEquals(0, PixelRect.of(new UiRect(200, 0, 5, 5), 1, 1, 10, 10).width());
        assertEquals(List.of(), UiRepaintArea.keepEarlier(List.of(), List.of(), LEFT, 0));
    }
}
