package dev.pane.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a retained HUD still has to repaint: nothing, one area or everything. It learns from each
 * paint which area a state key, a running animation or a timed refresh can change.
 */
final class UiRepaintArea {
    /** Room for antialiasing around a declared area. */
    private static final float PADDING = 2;
    private boolean pending = true;
    /** The area waiting, or null for everything; meaningful while {@link #pending}. */
    private UiRect area;
    private Map<String, UiRect> scopes = Map.of(), animations = Map.of();
    private Set<String> animating = Set.of();
    private List<UiInteractionState.Refresh> refreshes = List.of();

    boolean pending() { return pending; }

    void all() { pending = true; area = null; }

    /** Adds an area; null means everything. */
    void add(UiRect region) {
        if (region == null) { all(); return; }
        if (pending && area == null) return;
        area = area == null ? region : area.union(region);
        pending = true;
    }

    /** Adds what a state key changes: its declared scope, or everything. */
    void key(String key) { add(scope(scopes, key)); }

    /** The area of the longest declared prefix of {@code key}, or null when none covers it. */
    static UiRect scope(Map<String, UiRect> scopes, String key) {
        UiRect found = null;
        int longest = -1;
        if (key != null) for (var entry : scopes.entrySet())
            if (key.startsWith(entry.getKey()) && entry.getKey().length() > longest) {
                found = entry.getValue();
                longest = entry.getKey().length();
            }
        return found;
    }

    /** Adds the animations and timed refreshes that are due. */
    void advance(long now, long lastPaint, long frameNanos) {
        boolean frame = now - lastPaint >= frameNanos;
        if (frame) addAnimations();
        for (var refresh : refreshes)
            if (refresh.atNanos() == UiInteractionState.Refresh.NEXT_FRAME ? frame : now >= refresh.atNanos()) add(refresh.bounds());
    }

    private void addAnimations() { for (String id : animating) add(animations.get(id)); }

    /** Takes what is waiting: the area to repaint, padded and clamped, or null for everything. */
    UiRect take(int width, int height) {
        // An animation may end before this paint. Its area joins in, so its last frame is never skipped.
        if (pending) addAnimations();
        UiRect taken = area == null ? null : area.expandAndClamp(width, height, PADDING);
        pending = false;
        area = null;
        return taken;
    }

    /** Records what a finished paint declared; {@code region} is what it repainted, null for everything. */
    void painted(long now, UiRect region, UiInteractionState.Live live, Map<String, UiRect> animationBounds, Set<String> activeAnimations) {
        scopes = Map.copyOf(live.scopes);
        animations = Map.copyOf(animationBounds);
        animating = activeAnimations;
        refreshes = keepEarlier(refreshes, live.refreshes, region, now);
    }

    /**
     * The refreshes a paint asked for. The painter runs in full even when only {@code region} is
     * repainted, so a timed refresh elsewhere is asked for again each time. It keeps the time it
     * already had while that is still ahead of {@code now}, or a loop beside a clock would push the clock's next tick back forever.
     */
    static List<UiInteractionState.Refresh> keepEarlier(List<UiInteractionState.Refresh> before,
                                                        List<UiInteractionState.Refresh> asked, UiRect region, long now) {
        if (region == null || before.isEmpty()) return List.copyOf(asked);
        var kept = new ArrayList<UiInteractionState.Refresh>(asked.size());
        for (var refresh : asked) {
            long at = refresh.atNanos();
            if (at != UiInteractionState.Refresh.NEXT_FRAME && (refresh.bounds() == null || !region.contains(refresh.bounds())))
                for (var earlier : before)
                    if (earlier.atNanos() > now && java.util.Objects.equals(earlier.bounds(), refresh.bounds()))
                        at = Math.min(at, earlier.atNanos());
            kept.add(at == refresh.atNanos() ? refresh : new UiInteractionState.Refresh(at, refresh.bounds()));
        }
        return List.copyOf(kept);
    }
}
