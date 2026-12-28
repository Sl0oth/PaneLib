package dev.pane.ui;

/** A rectangle in layout units. */
public record UiRect(float x, float y, float width, float height) {
    /** A negative width or height becomes zero. */
    public UiRect {
        width = Math.max(0, width);
        height = Math.max(0, height);
    }

    /** The right edge. */
    public float right() { return x + width; }
    /** The bottom edge. */
    public float bottom() { return y + height; }
    /** The horizontal centre. */
    public float centerX() { return x + width / 2; }
    /** The vertical centre. */
    public float centerY() { return y + height / 2; }
    /** Whether a point lies inside, including all four edges. */
    public boolean contains(float pointX, float pointY) {
        return pointX >= x && pointX <= right() && pointY >= y && pointY <= bottom();
    }

    /** The same rectangle moved by an offset. */
    public UiRect translate(float offsetX, float offsetY) {
        return new UiRect(x + offsetX, y + offsetY, width, height);
    }

    /** The rectangle shrunk by {@code amount} on every side. */
    public UiRect inset(float amount) { return inset(amount, amount, amount, amount); }

    /** The rectangle shrunk by a separate amount on each side. */
    public UiRect inset(float left, float top, float right, float bottom) {
        return new UiRect(x + left, y + top, width - left - right, height - top - bottom);
    }

    /** Places a panel inside this rectangle, clamping each size to the available space. */
    public UiRect align(UiHudPlacement.Anchor anchor, float panelWidth, float panelHeight) {
        if (!Float.isFinite(panelWidth) || !Float.isFinite(panelHeight))
            throw new IllegalArgumentException("Panel size must be finite");
        float w = Math.clamp(panelWidth, 0, width), h = Math.clamp(panelHeight, 0, height);
        float left = switch (anchor) {
            case TOP_LEFT, CENTER_LEFT, BOTTOM_LEFT -> x;
            case TOP_RIGHT, CENTER_RIGHT, BOTTOM_RIGHT -> right() - w;
            default -> centerX() - w / 2;
        };
        float top = switch (anchor) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> y;
            case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> bottom() - h;
            default -> centerY() - h / 2;
        };
        return new UiRect(left, top, w, h);
    }

    /** Centres a panel, clamping its dimensions to the available space. */
    public UiRect centered(float panelWidth, float panelHeight) {
        return align(UiHudPlacement.Anchor.CENTER, panelWidth, panelHeight);
    }

    /** Largest centred rectangle of the requested width-to-height ratio that fits inside this one. */
    public UiRect fitAspect(float ratio) {
        if (!(ratio > 0) || !Float.isFinite(ratio)) throw new IllegalArgumentException("Invalid aspect ratio");
        return centered(Math.min(width, height * ratio), Math.min(height, width / ratio));
    }

    /** Smallest rectangle containing both. */
    public UiRect union(UiRect other) {
        float left = Math.min(x, other.x), top = Math.min(y, other.y);
        return new UiRect(left, top, Math.max(right(), other.right()) - left, Math.max(bottom(), other.bottom()) - top);
    }

    /** Overlap; zero-sized when the rectangles are disjoint. */
    public UiRect intersection(UiRect other) {
        float left = Math.max(x, other.x), top = Math.max(y, other.y);
        return new UiRect(left, top, Math.min(right(), other.right()) - left, Math.min(bottom(), other.bottom()) - top);
    }

    /** True when both rectangles share positive area. Touching edges do not count. */
    public boolean intersects(UiRect other) {
        return width > 0 && height > 0 && other.width > 0 && other.height > 0
            && x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
    }

    /** Whether the whole of the other rectangle fits inside this one. */
    public boolean contains(UiRect inner) {
        return inner.x >= x && inner.y >= y && inner.right() <= right() && inner.bottom() <= bottom();
    }

    /** Grows by {@code padding} on every side, clamped to a {@code 0..width} by {@code 0..height} surface. */
    UiRect expandAndClamp(int width, int height, float padding) {
        float left = Math.max(0, x - padding), top = Math.max(0, y - padding);
        return new UiRect(left, top, Math.min(width, right() + padding) - left, Math.min(height, bottom() + padding) - top);
    }
}
