package dev.pane.ui;

import java.util.List;
import java.util.function.Predicate;
import org.lwjgl.glfw.GLFW;

/** Spatial focus direction for arrow keys and mod-provided controller input. */
public enum UiDirection {
    /** Towards the left edge. */
    LEFT,
    /** Towards the right edge. */
    RIGHT,
    /** Towards the top. */
    UP,
    /** Towards the bottom. */
    DOWN;

    static UiDirection arrow(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT -> LEFT;
            case GLFW.GLFW_KEY_RIGHT -> RIGHT;
            case GLFW.GLFW_KEY_UP -> UP;
            case GLFW.GLFW_KEY_DOWN -> DOWN;
            default -> null;
        };
    }

    boolean vertical() { return this == UP || this == DOWN; }

    /** Prefer a nearby control in the same lane. Equal scores keep paint order. */
    UiHitRegion nearest(UiHitRegion origin, List<UiHitRegion> candidates, Predicate<String> allowed) {
        UiHitRegion best = null;
        double score = Double.POSITIVE_INFINITY;
        for (var hit : candidates) {
            if (hit.id().equals(origin.id()) || !allowed.test(hit.id())) continue;
            float dx = hit.x() - origin.x() + (hit.width() - origin.width()) / 2;
            float dy = hit.y() - origin.y() + (hit.height() - origin.height()) / 2;
            float forward = switch (this) {
                case LEFT -> -dx;
                case RIGHT -> dx;
                case UP -> -dy;
                case DOWN -> dy;
            };
            if (forward <= .01F) continue;
            float across = Math.abs(vertical() ? dx : dy);
            float reach = (vertical() ? hit.width() + origin.width() : hit.height() + origin.height()) / 2;
            float separation = Math.max(0, across - reach);
            // Do not jump to a different column because of a tiny vertical misalignment.
            if (separation > forward) continue;
            double distance = forward + 3 * separation + .25 * across;
            if (distance < score) { best = hit; score = distance; }
        }
        return best;
    }
}
