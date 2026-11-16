package dev.pane.ui;

import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

/**
 * The outline of a control or panel, fitted to whatever bounds it is given: rounded, pill, circle,
 * cut-corner, slanted, a regular polygon, or any outline of your own.
 * <p>
 * Give one to a {@link UiButtonStyle} and that button, icon button, menu trigger, dropdown or tab
 * takes the shape, and so do its border, shadow, focus ring and pointer target. Give one to
 * {@link UiDocument.Builder#controlShape} or {@link UiContext#withControlShape} and every built-in
 * control drawn without a style of its own uses it in place of its rounded corners. Draw one
 * yourself with {@link UiCanvas#shape} and {@link UiCanvas#strokeShape}.
 * <p>
 * A custom shape is a lambda that builds a closed path inside the bounds:
 * {@code (canvas, x, y, w, h) -> canvas.path().moveTo(x, y).lineTo(x + w, y + h / 2).lineTo(x, y + h).close()}.
 */
@FunctionalInterface
public interface UiShape {
    /** The closed outline of this shape filling {@code x, y, width, height}, built with {@code canvas.path()}. */
    UiPath outline(UiCanvas canvas, float x, float y, float width, float height);

    /** Square corners. */
    static UiShape rect() {
        return (canvas, x, y, width, height) -> canvas.path(new Rectangle2D.Float(x, y, Math.max(0, width), Math.max(0, height)));
    }

    /** Every corner rounded by {@code radius}, limited to half the shorter side. */
    static UiShape rounded(float radius) {
        return rounded(radius, radius, radius, radius);
    }

    /**
     * Each corner rounded by its own radius, clockwise from the top left; zero keeps a corner
     * square. {@code rounded(8, 8, 0, 0)} is a tab rounded only along its top.
     */
    static UiShape rounded(float topLeft, float topRight, float bottomRight, float bottomLeft) {
        return (canvas, x, y, width, height) -> canvas.path(UiCanvas.cornerShape(x, y, Math.max(0, width), Math.max(0, height),
            topLeft, topRight, bottomRight, bottomLeft));
    }

    /** Fully rounded ends, whatever the size: a capsule. */
    static UiShape pill() {
        return (canvas, x, y, width, height) -> {
            float r = Math.max(0, Math.min(width, height) / 2);
            return canvas.path(UiCanvas.cornerShape(x, y, Math.max(0, width), Math.max(0, height), r, r, r, r));
        };
    }

    /** The ellipse filling the bounds: a circle in square bounds, for round icon buttons and avatars. */
    static UiShape circle() {
        return (canvas, x, y, width, height) -> canvas.path(new Ellipse2D.Float(x, y, Math.max(0, width), Math.max(0, height)));
    }

    /** Every corner cut off diagonally by {@code cut}, limited to half the shorter side. */
    static UiShape chamfer(float cut) {
        return chamfer(cut, cut, cut, cut);
    }

    /** Each corner cut by its own amount, clockwise from the top left; zero keeps a corner square. */
    static UiShape chamfer(float topLeft, float topRight, float bottomRight, float bottomLeft) {
        return (canvas, x, y, width, height) -> canvas.chamferPath(x, y, width, height, topLeft, topRight, bottomRight, bottomLeft);
    }

    /**
     * A parallelogram inside the bounds. A positive {@code slant} moves the top edge that many
     * units right, leaning like italic type; see {@link UiCanvas#slantPath}.
     */
    static UiShape slant(float slant) {
        return (canvas, x, y, width, height) -> canvas.slantPath(x, y, width, height, slant);
    }

    /**
     * A regular polygon with {@code sides} corners inscribed in the ellipse filling the bounds, with
     * one corner pointing straight up: 6 is a hexagon, 4 a diamond, 3 a triangle.
     */
    static UiShape polygon(int sides) {
        return polygon(sides, 0);
    }

    /** {@link #polygon(int)} turned clockwise by {@code degrees}; {@code polygon(6, 30)} puts a flat edge on top. */
    static UiShape polygon(int sides, float degrees) {
        if (sides < 3) throw new IllegalArgumentException("A polygon needs at least three sides");
        return (canvas, x, y, width, height) -> {
            UiPath path = canvas.path();
            float cx = x + width / 2, cy = y + height / 2, rx = width / 2, ry = height / 2;
            for (int i = 0; i < sides; i++) {
                double a = Math.toRadians(degrees - 90 + 360.0 * i / sides);
                path.lineTo(cx + (float) Math.cos(a) * rx, cy + (float) Math.sin(a) * ry);
            }
            return path.close();
        };
    }

    /**
     * A squircle: sides that stay straight longer than a rounded rectangle's and curve into the
     * corners without a visible join, like a modern app icon. {@code amount} from 0 (square) to 1
     * (as round as fits) sets how far the curve reaches along each side.
     */
    static UiShape squircle(float amount) {
        float reach = Math.max(0, Math.min(1, amount));
        return (canvas, x, y, width, height) -> {
            float w = Math.max(0, width), h = Math.max(0, height);
            float r = Math.min(w, h) / 2 * reach;
            // Each corner is one cubic whose controls sit close to the corner: a continuous-curvature look.
            float k = r * .1F;
            return canvas.path().moveTo(x + r, y).lineTo(x + w - r, y)
                .curveTo(x + w - k, y, x + w, y + k, x + w, y + r).lineTo(x + w, y + h - r)
                .curveTo(x + w, y + h - k, x + w - k, y + h, x + w - r, y + h).lineTo(x + r, y + h)
                .curveTo(x + k, y + h, x, y + h - k, x, y + h - r).lineTo(x, y + r)
                .curveTo(x, y + k, x + k, y, x + r, y).close();
        };
    }
}
