package dev.pane.demo;

import dev.pane.ui.*;
import java.util.SplittableRandom;
import java.util.function.Consumer;

/**
 * Breaks a panel into small cubes that tumble and fall under gravity, or plays that backwards so the
 * cubes fly up and lock into place. The panel is painted once into a cached layer; every cube then
 * draws only its own cell of those pixels as its front face, mapped through the cube's rotation,
 * with flat, darker side faces so the pieces read as voxels.
 */
final class VoxelShatter {
    static final int MILLIS = 1750;
    private static final float CELL = 40, CRACK = 140, WAVE = 420, GRAVITY = 2600;
    /** The colour behind a cell, used for its side faces. */
    interface Tone { int at(float x, float y); }
    private record Cube(float x, float y, float delay, float vx, float vy, float ax, float ay, float az, float spin, int tone) { }

    private final UiLayer layer = new UiLayer();
    private Cube[] cubes;
    private Object key;
    private float cw, ch;

    /**
     * Paints the panel {@code millis} into the break (or, with {@code reverse}, into the rebuild),
     * splitting outward from {@code originX, originY}. {@code painter} draws the panel at rest.
     */
    void paint(UiCanvas g, UiRect panel, float radius, Object revision, Consumer<UiCanvas> painter,
               float originX, float originY, double millis, boolean reverse, Tone tone) {
        UiRect bounds = panel.inset(-2);
        // Fill the cache at the page's own scale first, so cubes at rest match the panel pixel for pixel.
        g.withClip(bounds.x(), bounds.y(), 0, 0, () -> g.cachedLayer(layer, revision, bounds, painter));
        if (!java.util.Objects.equals(key, java.util.List.of(panel, revision))) build(panel, originX, originY, tone, revision);
        float t = (float) (reverse ? MILLIS - millis : millis);
        int cols = Math.round(panel.width() / cw), rows = Math.round(panel.height() / ch);
        for (int i = 0; i < cubes.length; i++) {
            Cube c = cubes[i];
            float s = Math.max(0, (t - c.delay) / 1000F);
            float alpha = 1 - smooth((s - .4F) / .5F), scale = (1 - .025F * smooth(t / CRACK)) * (1 - .4F * smooth(s / .9F));
            if (alpha <= 0) continue;
            float x = c.x + c.vx * s, y = c.y + c.vy * s + GRAVITY * s * s / 2;
            boolean corner = (i % cols == 0 || i % cols == cols - 1) && (i / cols == 0 || i / cols == rows - 1);
            g.withOpacity(alpha, () -> cube(g, c, x, y, scale, s * c.spin, corner ? panel : null, radius, bounds, revision, painter));
        }
    }

    /** Milliseconds into the break before any cube over {@code area} moves, so live content there can stay until then. */
    float launch(UiRect area) {
        float first = MILLIS;
        if (cubes != null) for (Cube c : cubes)
            if (Math.abs(c.x - area.centerX()) < (cw + area.width()) / 2 && Math.abs(c.y - area.centerY()) < (ch + area.height()) / 2)
                first = Math.min(first, c.delay);
        return first;
    }

    private void cube(UiCanvas g, Cube c, float x, float y, float scale, float angle, UiRect rounded, float radius,
                      UiRect bounds, Object revision, Consumer<UiCanvas> painter) {
        // Rotation about the cube's own axis (Rodrigues); columns are where the cube's x, y and z axes point.
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle), k = 1 - cos;
        float[][] r = {
            {cos + c.ax * c.ax * k, c.ay * c.ax * k + c.az * sin, c.az * c.ax * k - c.ay * sin},
            {c.ax * c.ay * k - c.az * sin, cos + c.ay * c.ay * k, c.az * c.ay * k + c.ax * sin},
            {c.ax * c.az * k + c.ay * sin, c.ay * c.az * k - c.ax * sin, cos + c.az * c.az * k}};
        float[] half = {cw / 2 * scale, ch / 2 * scale, Math.min(cw, ch) / 2 * scale};
        for (int axis = 0; axis < 3; axis++) for (int sign = -1; sign <= 1; sign += 2) {
            float[] n = r[axis];
            if (n[2] * sign <= .02F) continue;
            float[] e1 = r[(axis + 1) % 3], e2 = r[(axis + 2) % 3];
            float h0 = half[axis] * sign, h1 = half[(axis + 1) % 3], h2 = half[(axis + 2) % 3];
            float fx = x + n[0] * h0, fy = y + n[1] * h0;
            if (axis == 2 && sign > 0) { front(g, c, fx, fy, r, scale, rounded, radius, bounds, revision, painter); continue; }
            // Faces turned up catch a little more light; all stay darker than the glass front.
            // Slightly see-through, like the glass they came from.
            int color = UiCanvas.alpha(UiCanvas.darken(c.tone, axis == 2 ? .45F : .3F - .2F * Math.max(0, -n[1] * sign)), 0xD8);
            float ax = e1[0] * h1, ay = e1[1] * h1, bx = e2[0] * h2, by = e2[1] * h2;
            g.polygon(color, fx - ax - bx, fy - ay - by, fx + ax - bx, fy + ay - by, fx + ax + bx, fy + ay + by, fx - ax + bx, fy - ay + by);
            g.path().moveTo(fx - ax - bx, fy - ay - by).lineTo(fx + ax - bx, fy + ay - by).lineTo(fx + ax + bx, fy + ay + by)
                .lineTo(fx - ax + bx, fy - ay + by).close().stroke(0x30FFFFFF, .7F);
        }
    }

    /** The cell's own panel pixels, mapped onto the front face as rotation, lean and scale. */
    private void front(UiCanvas g, Cube c, float fx, float fy, float[][] r, float scale, UiRect rounded, float radius,
                       UiRect bounds, Object revision, Consumer<UiCanvas> painter) {
        float ux = r[0][0] * scale, uy = r[0][1] * scale, vx = r[1][0] * scale, vy = r[1][1] * scale;
        double a = Math.hypot(ux, uy), turn = Math.atan2(uy, ux);
        double lean = Math.cos(turn) * vx + Math.sin(turn) * vy, tall = -Math.sin(turn) * vx + Math.cos(turn) * vy;
        if (a < .02 || tall < .04) return;
        float skew = (float) Math.toDegrees(Math.atan(-lean / tall));
        if (Math.abs(skew) > 80) return;
        float left = c.x - cw / 2, top = c.y - ch / 2;
        Runnable cell = () -> g.withClip(left, top, cw, ch, () -> g.cachedLayer(layer, revision, bounds, painter));
        g.withTranslation(fx, fy, () -> g.withRotation((float) Math.toDegrees(turn), 0, 0, () -> g.withSkew(skew, 0, 0,
            () -> g.withScale((float) a, (float) tall, 0, 0, () -> g.withTranslation(-c.x, -c.y, rounded == null ? cell
                : () -> g.withRoundedClip(rounded.x(), rounded.y(), rounded.width(), rounded.height(), radius, cell))))));
    }

    private void build(UiRect panel, float originX, float originY, Tone tone, Object revision) {
        int cols = Math.max(1, Math.round(panel.width() / CELL)), rows = Math.max(1, Math.round(panel.height() / CELL));
        cw = panel.width() / cols; ch = panel.height() / rows;
        cubes = new Cube[cols * rows];
        double reach = Math.hypot(panel.width(), panel.height());
        for (int i = 0; i < cubes.length; i++) {
            var random = new SplittableRandom(i * 7919L + 17);
            float x = panel.x() + (i % cols + .5F) * cw, y = panel.y() + (i / cols + .5F) * ch;
            float dx = x - originX, dy = y - originY, d = (float) Math.max(1, Math.hypot(dx, dy));
            float speed = 120 + (float) random.nextDouble() * 220;
            float ax = (float) random.nextDouble() - .5F, ay = (float) random.nextDouble() - .5F, az = ((float) random.nextDouble() - .5F) * .6F;
            float len = (float) Math.max(.01, Math.sqrt(ax * ax + ay * ay + az * az));
            cubes[i] = new Cube(x, y, CRACK + (float) (d / reach) * WAVE + (float) random.nextDouble() * 110,
                dx / d * speed + ((float) random.nextDouble() - .5F) * 240, dy / d * speed * .6F - 80 - (float) random.nextDouble() * 230,
                ax / len, ay / len, az / len, 5 + (float) random.nextDouble() * 9, tone.at(x, y));
        }
        key = java.util.List.of(panel, revision);
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}
