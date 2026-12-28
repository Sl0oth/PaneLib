package dev.pane.demo;

import dev.pane.ui.*;
import java.awt.Font;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * F3, redrawn as a live instrument panel from real game state: a sweeping frame-time scope, a
 * heading gauge, an altitude odometer, system meters and a rangefinder on the block you look at.
 * Five small HUDs, so each one repaints only when its own readings change; their static chrome is
 * painted once into cached layers. It claims {@link UiHud#DEBUG_OVERLAY}, so vanilla's F3 text is
 * skipped while the panel shows.
 *
 * <p>Time comes from {@link #clock} (milliseconds) when a capture sets it, so a film can step it one
 * fixed frame at a time; otherwise the real clock.</p>
 */
final class F3InstrumentPanel {
    static final int PLATE = 0xF2080A09, SCREEN = 0xFF020604, PHOS = 0xFF6BFF9E, AMBER = 0xFFFFB445,
        DIM = 0xFF3E8F5E, RULE = 0x5566FF99, GRID = 0x2466FF99, OFF = 0x1A66FF99;
    private static final String MONO = UiCanvas.MONO;
    private static final UiTextEffect GLOW = UiTextEffect.outline(0x306BFF9E, 1.6F), AMBER_GLOW = UiTextEffect.outline(0x30FFB445, 1.6F);
    /** Drawn a quarter larger than its design size; rasters go up to 3x so it stays sharp on high-density screens. */
    private static final float SCALE = 1.25F, RANGE = 160;
    /** Library-driven motion (meters easing, the show/hide fade) repaints at most 60 times a second. */
    private static final UiRenderSettings RASTER = new UiRenderSettings(4096, 2304, 3, 60);
    /** One trace sample per 50 ms; 100 of them fill one five-second sweep. */
    private static final int SAMPLES = 100, GAP = 4, BANDS = 6, SEGMENTS = 30;
    private static final double SAMPLE_MS = 50;
    static final int SCOPE_W = 420, SCOPE_H = 176, GAUGE_W = 200, POS_W = 210, NAV_H = 196, SYS_W = 320, SYS_H = 214, TARGET_H = 104;

    /** Set by a capture to step time; NaN runs on the real clock. */
    static volatile double clock = Double.NaN;
    /** The clock of the last frame whose readings were handed to the HUDs. */
    static volatile double paintedClock = Double.NaN;
    private static F3InstrumentPanel instance;

    private final float[] frame = new float[SAMPLES], low = new float[SAMPLES], high = new float[SAMPLES], tick = new float[SAMPLES];
    private long sampleIndex = Long.MIN_VALUE, lastFrame, frames;
    private int filled, bucketFrames, ticks;
    private float bucketSum, bucketMin = Float.MAX_VALUE, bucketMax, lastFrameMs;
    private final UiLayer scopeChrome = new UiLayer(), gaugeChrome = new UiLayer(), posChrome = new UiLayer(),
        drumShade = new UiLayer(), sysChrome = new UiLayer(), targetChrome = new UiLayer();
    private final UiHud scope, gauge, position, system, target;
    private final List<UiHud> huds;
    private Item targetItem = Items.AIR;
    private ItemStack targetStack = ItemStack.EMPTY;

    private F3InstrumentPanel() {
        var theme = UiTheme.dark().withAccent(PHOS);
        scope = hud("scope", SCOPE_W, SCOPE_H, theme, this::scope, NativeOverlayRenderer.NONE, UiHudPlacement.Anchor.TOP_LEFT, 16, 16);
        float below = 16 + (SCOPE_H + 10) * SCALE;
        gauge = hud("heading", GAUGE_W, NAV_H, theme, this::gauge, NativeOverlayRenderer.NONE, UiHudPlacement.Anchor.TOP_LEFT, 16, below);
        position = hud("position", POS_W, NAV_H, theme, this::position, NativeOverlayRenderer.NONE,
            UiHudPlacement.Anchor.TOP_LEFT, 16 + (GAUGE_W + 10) * SCALE, below);
        system = hud("system", SYS_W, SYS_H, theme, this::system, NativeOverlayRenderer.NONE, UiHudPlacement.Anchor.TOP_RIGHT, 16, 16);
        target = hud("target", SYS_W, TARGET_H, theme, this::target, overlay -> overlay.item("icon", targetStack),
            UiHudPlacement.Anchor.TOP_RIGHT, 16, 16 + (SYS_H + 10) * SCALE);
        huds = List.of(scope, gauge, position, system, target);
        scope.replaceVanilla(UiHud.DEBUG_OVERLAY);
        // Readings that follow the camera are taken once per frame, before the HUDs draw.
        HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS,
            Identifier.fromNamespaceAndPath("pane_demo", "f3_sampler"), (graphics, delta) -> frame(delta));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    /** Installs the panel once; F3 then shows it in place of vanilla's debug text. */
    static F3InstrumentPanel install() { return instance == null ? instance = new F3InstrumentPanel() : instance; }
    static F3InstrumentPanel instance() { return instance; }
    List<UiHud> huds() { return huds; }
    /** Frames the sampler has seen, for frame-rate measurements. */
    long frames() { return frames; }
    /** Off restores vanilla's F3 immediately; on resumes the panel. */
    void setEnabled(boolean value) { for (var hud : huds) hud.setEnabled(value); }
    boolean hasTarget() { return !targetStack.isEmpty(); }

    private static UiHud hud(String id, int w, int h, UiTheme theme, UiPainter painter, NativeOverlayRenderer overlay,
                             UiHudPlacement.Anchor anchor, float x, float y) {
        var hud = new UiHud(w, h, theme, painter, overlay);
        hud.setVisible(false);
        hud.setPlacement(new UiHudPlacement(anchor, x, y, SCALE));
        hud.setRenderSettings(RASTER);
        return hud.attach(Identifier.fromNamespaceAndPath("pane_demo", "f3_" + id));
    }

    private static double now() { double c = clock; return Double.isNaN(c) ? System.nanoTime() / 1e6 : c; }
    private static double round(double value, double step) { return Math.round(value / step) * step; }

    private void frame(DeltaTracker delta) {
        long t = System.nanoTime();
        if (lastFrame != 0) {
            float ms = (t - lastFrame) / 1e6F;
            bucketFrames++; bucketSum += ms; bucketMin = Math.min(bucketMin, ms); bucketMax = Math.max(bucketMax, ms);
        }
        lastFrame = t; frames++;
        var c = Minecraft.getInstance();
        if (!scope.visible() || !scope.enabled() || c.player == null) return;
        double now = now();
        long index = (long) Math.floor(now / SAMPLE_MS);
        if (sampleIndex == Long.MIN_VALUE || index < sampleIndex || index - sampleIndex > SAMPLES) sampleIndex = index - 1;
        if (index != sampleIndex) {
            float avg = bucketFrames == 0 ? lastFrameMs : bucketSum / bucketFrames;
            float lo = bucketFrames == 0 ? avg : bucketMin, hi = bucketFrames == 0 ? avg : bucketMax;
            var server = c.getSingleplayerServer();
            float mspt = server == null ? 0 : server.getTickTimesNanos()[Math.floorMod(server.getTickCount() - 1, 100)] / 1e6F;
            while (sampleIndex < index) {
                int i = (int) Math.floorMod(++sampleIndex, SAMPLES);
                frame[i] = avg; low[i] = lo; high[i] = hi; tick[i] = mspt;
            }
            filled = Math.min(SAMPLES, filled + 1);
            lastFrameMs = avg; bucketFrames = 0; bucketSum = 0; bucketMin = Float.MAX_VALUE; bucketMax = 0;
            scope.setValue("sample", index);
        }
        float partial = delta.getGameTimeDeltaPartialTick(false);
        var p = c.player;
        var at = p.getPosition(partial);
        gauge.setValue("yaw", round(p.getViewYRot(partial), .05));
        gauge.setValue("pitch", round(p.getViewXRot(partial), .1));
        position.setValue("x", round(at.x, .01));
        position.setValue("y", round(at.y, .005));
        position.setValue("z", round(at.z, .01));
        paintedClock = now;
    }

    private void tick(Minecraft c) {
        boolean open = c.player != null && c.level != null && c.debugEntries.isOverlayVisible();
        for (var hud : huds) hud.setVisible(open);
        if (!open) return;
        scope.setValue("fps", c.getFps());
        // The rangefinder reads further than the hand reaches, so it finds terrain across a valley.
        var camera = c.getCameraEntity();
        HitResult hit = camera == null ? null : camera.pick(RANGE, 1, false);
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            var state = c.level.getBlockState(block.getBlockPos());
            Item item = state.getBlock().asItem();
            if (item != targetItem) { targetItem = item; targetStack = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item); }
            var pos = block.getBlockPos();
            target.setValue("name", state.getBlock().getName().getString().toUpperCase(Locale.ROOT));
            target.setValue("at", pos.getX() + "  " + pos.getY() + "  " + pos.getZ());
            target.setValue("range", round(camera.getEyePosition(1).distanceTo(hit.getLocation()), .1));
        } else if (targetItem != null) {
            targetItem = null; targetStack = ItemStack.EMPTY;
            target.setValue("name", null);
        }
        // Counters change every tick; four readings a second keeps them legible and the meter cheap.
        if (ticks++ % 5 != 0) return;
        var rt = Runtime.getRuntime();
        system.setValue("chunks", c.levelExtractor.countRenderedSections());
        system.setValue("sections", (int) c.levelExtractor.totalSections());
        system.setValue("entities", c.level.getEntityCount());
        system.setValue("memory", (int) ((rt.totalMemory() - rt.freeMemory()) >> 20));
        system.setValue("maxMemory", (int) (rt.maxMemory() >> 20));
        var feet = camera.blockPosition();
        system.setValue("biome", c.level.getBiome(feet).unwrapKey().map(k -> k.identifier().getPath().replace('_', ' ')).orElse("unknown"));
        system.setValue("light", c.level.getChunkSource().getLightEngine().getRawBrightness(feet, 0));
        system.setValue("sky", c.level.getBrightness(LightLayer.SKY, feet));
        system.setValue("block", c.level.getBrightness(LightLayer.BLOCK, feet));
        long time = c.level.getOverworldClockTime();
        system.setValue("time", time);
    }

    // ---- Shared chrome ----

    private static void label(UiCanvas g, String s, float x, float y, int color) { g.trackedText(s, x, y, 8, color, Font.BOLD, MONO, 1.4F); }
    private static void text(UiCanvas g, String s, float x, float y, float size, int color) { g.text(s, x, y, size, color, Font.BOLD, MONO); }
    /** Large readouts bloom like phosphor; small text stays crisp. */
    private static void glowText(UiCanvas g, String s, float x, float y, float size, int color) {
        if (size < 15 || color == DIM) { text(g, s, x, y, size, color); return; }
        g.text(s, x, y, size, color, Font.BOLD, MONO, color == AMBER ? AMBER_GLOW : GLOW);
    }
    private static void rightText(UiCanvas g, String s, float right, float y, float size, int color) {
        text(g, s, right - g.textWidth(s, size, Font.BOLD, MONO), y, size, color);
    }

    /** A matte plate with two cut corners, a hairline rule, its index and title. */
    private static void plate(UiCanvas g, float w, float h, String index, String title, String note) {
        g.chamferRect(PLATE, 0, 0, w, h, 0, 10, 0, 10);
        g.chamferPath(.5F, .5F, w - 1, h - 1, 0, 10, 0, 10).stroke(RULE, 1);
        g.fill(0x0E6BFF9E, 1, 1, w - 12, 21);
        text(g, index, 10, 6, 9, AMBER);
        g.trackedText(title, 30, 6, 9, PHOS, Font.BOLD, MONO, 1.8F);
        if (note != null) rightText(g, note, w - 16, 7, 8, DIM);
        g.line(RULE, 1, 8, 22.5F, w - 8, 22.5F);
        // Registration ticks in the two square corners.
        g.line(AMBER, 1.2F, 3, 3, 9, 3); g.line(AMBER, 1.2F, 3, 3, 3, 9);
        g.line(AMBER, 1.2F, w - 9, h - 3, w - 3, h - 3); g.line(AMBER, 1.2F, w - 3, h - 9, w - 3, h - 3);
    }

    /** A recessed CRT face: near-black glass, a faint phosphor bloom and scanlines. */
    private static void screen(UiCanvas g, float x, float y, float w, float h) {
        g.fill(SCREEN, x, y, w, h);
        g.radialRect(0x206BFF9E, 0x006BFF9E, x + w / 2, y + h / 2, Math.max(w, h) * .65F, x, y, w, h, 0);
        g.scanlines(0x30000000, 1, 2, x, y, w, h);
        g.fill(0x40000000, x, y, w, 1); g.fill(0x18FFFFFF, x, y + h - 1, w, 1);
        g.strokeRoundRect(0x306BFF9E, 1, x - .5F, y - .5F, w + 1, h + 1, 0);
    }

    // ---- 01 Frame scope ----

    private static final float SX = 12, SY = 30, SW = 292, SH = 134;
    private static final float[] REFERENCE_MS = {1000 / 120F, 1000 / 60F, 1000 / 30F};
    private static final String[] REFERENCE_FPS = {"120", "60", "30"};

    private float fullScale() {
        float peak = 0;
        for (int i = 0; i < SAMPLES; i++) peak = Math.max(peak, Math.max(frame[i], tick[i]));
        for (float scale : new float[] {10, 20, 40, 80, 160}) if (peak * 1.15F <= scale) return scale;
        return 320;
    }
    private static float traceY(float ms, float scale) { return SY + SH - 4 - Math.min(1, ms / scale) * (SH - 10); }

    private void scope(UiContext ui) {
        var g = ui.canvas();
        float scale = fullScale();
        g.cachedLayer(scopeChrome, scale, new UiRect(0, 0, SCOPE_W, SCOPE_H), c -> {
            plate(c, SCOPE_W, SCOPE_H, "01", "FRAME SCOPE", "SWEEP 5 S");
            screen(c, SX, SY, SW, SH);
            for (int i = 1; i < 10; i++) c.dashedLine(GRID, 1, 2, SX + SW * i / 10, SY + 2, SX + SW * i / 10, SY + SH - 2);
            for (int i = 1; i < 4; i++) c.dashedLine(GRID, 1, 2, SX + 2, SY + SH * i / 4, SX + SW - 2, SY + SH * i / 4);
            for (int i = 0; i < REFERENCE_MS.length; i++) {
                if (REFERENCE_MS[i] * 1.05F > scale) continue;
                float y = traceY(REFERENCE_MS[i], scale);
                c.dashedLine(0x70FFB445, 1, 5, SX + 2, y, SX + SW - 26, y);
                text(c, REFERENCE_FPS[i], SX + SW - 22, y - 5, 8, 0xC0FFB445);
            }
            text(c, (int) scale + " MS", SX + 5, SY + 4, 8, DIM);
            text(c, "0", SX + 5, SY + SH - 13, 8, DIM);
            label(c, "FPS", 316, 32, DIM);
            c.fill(PHOS, 316, 99, 8, 2); label(c, "FRAME", 328, 95, DIM);
            c.fill(AMBER, 316, 133, 8, 2); label(c, "TICK", 328, 129, 0xC0FFB445);
        });
        float dx = SW / (SAMPLES - 1F);
        int head = (int) Math.floorMod(sampleIndex, SAMPLES);
        // Oldest to newest, in phosphor bands that fade with age; the beam erases a gap ahead of itself.
        int oldest = Math.min(filled, SAMPLES - GAP) - 1;
        if (oldest > 0) g.withClip(SX, SY, SW, SH, () -> {
            UiPath trace = null, ticks = null, glow = g.path(), spread = g.path(); int band = -1; float px = 0, py = 0, pt = 0;
            for (int age = oldest; age >= 0; age--) {
                int i = Math.floorMod(head - age, SAMPLES);
                float x = SX + i * dx, y = traceY(frame[i], scale), ty = traceY(tick[i], scale);
                int b = (oldest - age) * BANDS / (oldest + 1);
                boolean wrap = i == 0 && age != oldest;
                if (wrap || age == oldest) glow.moveTo(x, y); else glow.lineTo(x, y);
                if (b != band || wrap) {
                    if (trace != null) strokeBand(trace, ticks, band);
                    band = b;
                    trace = g.path(); ticks = g.path();
                    if (wrap || age == oldest) { trace.moveTo(x, y); ticks.moveTo(x, ty); }
                    else { trace.moveTo(px, py).lineTo(x, y); ticks.moveTo(px, pt).lineTo(x, ty); }
                } else { trace.lineTo(x, y); ticks.lineTo(x, ty); }
                spread.moveTo(x, traceY(low[i], scale)).lineTo(x, traceY(high[i], scale) - .5F);
                px = x; py = y; pt = ty;
            }
            strokeBand(trace, ticks, band);
            spread.stroke(0x226BFF9E, 2.2F);
            glow.stroke(0x1C6BFF9E, 4.5F);
            g.circle(0x306BFF9E, px, py, 7); g.circle(0x806BFF9E, px, py, 3.5F); g.circle(0xFFE8FFF0, px, py, 1.8F);
        });
        int fps = (int) ui.numberValue("fps", 0);
        glowText(g, Integer.toString(fps), 316, 44, 32, fps < 30 ? AMBER : PHOS);
        glowText(g, String.format(Locale.ROOT, "%.1f MS", lastFrameMs), 316, 107, 14, PHOS);
        var server = Minecraft.getInstance().getSingleplayerServer();
        glowText(g, server == null ? "REMOTE" : String.format(Locale.ROOT, "%.1f MS", server.getCurrentSmoothedTickTime()), 316, 141, 14, AMBER);
    }

    private static final float[] BAND_ALPHA = {.18F, .28F, .4F, .55F, .75F, 1};
    private static void strokeBand(UiPath trace, UiPath ticks, int band) {
        float a = BAND_ALPHA[Math.max(0, Math.min(BANDS - 1, band))];
        ticks.stroke(UiCanvas.alpha(AMBER, Math.round(200 * a)), 1.1F);
        trace.stroke(UiCanvas.alpha(PHOS, Math.round(255 * a)), 1.4F);
    }

    // ---- 02 Heading gauge ----

    private static final float GX = GAUGE_W / 2F, GY = 118, GR = 66;
    private static final String[] COMPASS = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};

    private void gauge(UiContext ui) {
        var g = ui.canvas();
        g.cachedLayer(gaugeChrome, 1, new UiRect(0, 0, GAUGE_W, NAV_H), c -> {
            plate(c, GAUGE_W, NAV_H, "02", "HEADING", null);
            c.circle(0xFF0E1411, GX, GY, GR + 5);
            c.withCircleClip(GX, GY, GR, () -> screen(c, GX - GR, GY - GR, GR * 2, GR * 2));
            c.strokeCircle(RULE, 1, GX, GY, GR + 5);
            c.strokeCircle(GRID, 1, GX, GY, GR - 24);
            for (int d = 0; d < 360; d += 5) {
                double a = Math.toRadians(d);
                float s = (float) Math.sin(a), k = (float) -Math.cos(a), in = d % 30 == 0 ? 11 : d % 15 == 0 ? 7 : 4;
                c.line(d % 30 == 0 ? PHOS : DIM, d % 30 == 0 ? 1.4F : .8F, GX + s * (GR - in), GY + k * (GR - in), GX + s * (GR - 1), GY + k * (GR - 1));
                if (d % 30 != 0) continue;
                String name = switch (d) { case 0 -> "N"; case 90 -> "E"; case 180 -> "S"; case 270 -> "W"; default -> Integer.toString(d / 10); };
                c.centeredText(name, GX + s * (GR - 20), GY + k * (GR - 20), d % 90 == 0 ? 11 : 8, d == 0 ? AMBER : d % 90 == 0 ? PHOS : DIM, Font.BOLD, MONO);
            }
            label(c, "PITCH", 10, 30, DIM);
            label(c, "YAW", GAUGE_W - 32, 30, DIM);
        });
        float yaw = (float) ui.numberValue("yaw", 0), pitch = (float) ui.numberValue("pitch", 0);
        float bearing = (float) Math.floorMod(Math.round((yaw + 180) * 10), 3600) / 10;
        text(g, String.format(Locale.ROOT, "%+.1f", -pitch), 10, 41, 10, PHOS);
        rightText(g, String.format(Locale.ROOT, "%.1f", (float) Math.floorMod(Math.round(yaw * 10), 3600) / 10), GAUGE_W - 10, 41, 10, PHOS);
        g.withRotation(bearing, GX, GY, () -> {
            var needle = g.path().moveTo(GX, GY - GR + 6).lineTo(GX + 4.5F, GY).lineTo(GX - 4.5F, GY).close();
            needle.stroke(0x386BFF9E, 5);
            needle.fill(PHOS);
            g.path().moveTo(GX + 4.5F, GY).lineTo(GX, GY + 18).lineTo(GX - 4.5F, GY).close().fill(AMBER);
        });
        g.circle(PLATE, GX, GY, 5); g.strokeCircle(PHOS, 1.2F, GX, GY, 5);
        // The bearing sits in its own window above the needle, so the needle never hides it.
        g.fill(SCREEN, GX - 25, GY + 10, 50, 28);
        g.strokeRoundRect(RULE, 1, GX - 25.5F, GY + 9.5F, 51, 29, 0);
        String deg = String.format(Locale.ROOT, "%03d", Math.round(bearing) % 360);
        glowText(g, deg, GX - g.textWidth(deg, 15, Font.BOLD, MONO) / 2, GY + 10, 15, PHOS);
        g.centeredText(COMPASS[Math.round(bearing / 22.5F) % 16], GX, GY + 32, 7, AMBER, Font.BOLD, MONO);
    }

    // ---- 03 Position odometer ----

    private static final float DX = 14, DY = 46, DW = 26, DH = 38, DSTEP = 30;

    private void position(UiContext ui) {
        var g = ui.canvas();
        var bounds = new UiRect(0, 0, POS_W, NAV_H);
        g.cachedLayer(posChrome, 1, bounds, c -> {
            plate(c, POS_W, NAV_H, "03", "POSITION", null);
            label(c, "ALTITUDE  Y", DX, 30, DIM);
            for (int k = 0; k < 5; k++) screen(c, drumX(k), DY, DW, DH);
            c.circle(PHOS, drumX(4) - 2.5F, DY + DH - 6, 1.6F);
            String[] rows = {"X", "Z", "BLOCK", "CHUNK"};
            for (int r = 0; r < rows.length; r++) label(c, rows[r], DX, 102 + r * 22, DIM);
            c.line(GRID, 1, DX, 96, POS_W - DX, 96);
        });
        double x = ui.numberValue("x", 0), y = ui.numberValue("y", 0), z = ui.numberValue("z", 0);
        // A mechanical counter in tenths of a block: each drum turns only while the ones below it roll over.
        double v = Math.abs(y) * 10;
        text(g, y < 0 ? "-" : "+", drumX(0) + 8, DY + 10, 18, DIM);
        for (int k = 0; k < 4; k++) {
            double unit = Math.pow(10, k);
            drum(g, drumX(4 - k), k == 0 ? v : Math.floor(v / unit) + Math.max(0, v % unit - (unit - 1)), k == 0 ? AMBER : PHOS);
        }
        g.cachedLayer(drumShade, 1, bounds, c -> {
            for (int k = 0; k < 5; k++) {
                c.gradientRect(0xE0020604, 0x00020604, 90, drumX(k), DY, DW, DH * .38F, 0);
                c.gradientRect(0x00020604, 0xE0020604, 90, drumX(k), DY + DH * .62F, DW, DH * .38F, 0);
            }
        });
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        float vx = 70;
        glowText(g, String.format(Locale.ROOT, "%.2f", x), vx, 100, 11, PHOS);
        glowText(g, String.format(Locale.ROOT, "%.2f", z), vx, 122, 11, PHOS);
        text(g, bx + " " + by + " " + bz, vx, 144, 11, PHOS);
        text(g, (bx >> 4) + " " + (bz >> 4), vx, 166, 11, PHOS);
        rightText(g, "+" + (bx & 15) + " +" + (bz & 15), POS_W - DX, 166, 9, AMBER);
    }
    private static float drumX(int k) { return DX + 8 + k * DSTEP + (k == 4 ? 8 : 0); }

    /** One counter wheel at position {@code p}: the whole part is the digit showing, the fraction how far it has rolled to the next. */
    private static void drum(UiCanvas g, float x, double p, int color) {
        int digit = (int) Math.floorMod((long) Math.floor(p), 10L);
        float roll = (float) (p - Math.floor(p)) * DH;
        g.withClip(x, DY, DW, DH, () -> {
            g.centeredText(Integer.toString(digit), x + DW / 2, DY + DH / 2 - roll, 22, color, Font.BOLD, MONO);
            g.centeredText(Integer.toString((digit + 1) % 10), x + DW / 2, DY + DH / 2 + DH - roll, 22, color, Font.BOLD, MONO);
        });
    }

    // ---- 04 System meters ----

    private void system(UiContext ui) {
        var g = ui.canvas();
        g.cachedLayer(sysChrome, 1, new UiRect(0, 0, SYS_W, SYS_H), c -> {
            plate(c, SYS_W, SYS_H, "04", "SYSTEM", "4 HZ");
            String[] names = {"CHUNKS RENDERED", "ENTITIES", "MEMORY"};
            for (int r = 0; r < 3; r++) {
                label(c, names[r], 12, 31 + r * 36, DIM);
                for (int s = 0; s < SEGMENTS; s++) c.fill(OFF, segmentX(s), 45 + r * 36, 7.6F, 9);
            }
            c.line(GRID, 1, 12, 142, SYS_W - 12, 142);
            label(c, "BIOME", 12, 149, DIM);
            label(c, "LIGHT", 12, 181, DIM);
            label(c, "TIME", 176, 181, DIM);
            c.line(GRID, 1, 166, 180, 166, 206);
        });
        int chunks = (int) ui.numberValue("chunks", 0), sections = Math.max(1, (int) ui.numberValue("sections", 1));
        int entities = (int) ui.numberValue("entities", 0), memory = (int) ui.numberValue("memory", 0);
        int maxMemory = Math.max(1, (int) ui.numberValue("maxMemory", 1));
        int entityScale = Math.max(100, (entities + 99) / 100 * 100);
        meter(ui, g, 0, "chunks", chunks / (float) sections, chunks + " / " + sections);
        ui.repaintScope("sections", new UiRect(0, 29, SYS_W, 28));
        meter(ui, g, 1, "entities", entities / (float) entityScale, entities + " / " + entityScale);
        meter(ui, g, 2, "memory", memory / (float) maxMemory, memory + " / " + maxMemory + " MB");
        String biome = ui.stringValue("biome", "").toUpperCase(Locale.ROOT);
        glowText(g, g.ellipsize(biome, SYS_W - 80, 13, Font.BOLD, MONO), 70, 146, 13, PHOS);
        int light = (int) ui.numberValue("light", 0);
        glowText(g, String.format(Locale.ROOT, "%02d", light), 64, 180, 15, light < 8 ? AMBER : PHOS);
        text(g, "SKY " + (int) ui.numberValue("sky", 0) + "  BLK " + (int) ui.numberValue("block", 0), 96, 184, 8, DIM);
        long time = (long) ui.numberValue("time", 0), tod = Math.floorMod(time, 24000L);
        glowText(g, String.format(Locale.ROOT, "%02d:%02d", (tod / 1000 + 6) % 24, tod % 1000 * 60 / 1000), 216, 180, 15, PHOS);
        rightText(g, "DAY " + (time / 24000 + 1), SYS_W - 12, 184, 8, DIM);
    }
    private static float segmentX(int s) { return 12 + s * (SYS_W - 24 + 2.4F) / SEGMENTS; }

    /** A segmented LED bar that eases toward its reading; the top fifth lights amber. */
    private static void meter(UiContext ui, UiCanvas g, int row, String key, float fraction, String value) {
        var area = new UiRect(0, 29 + row * 36, SYS_W, 28);
        ui.repaintScope(key, area);
        // Eases only when a whole segment changes; a reading that moves within one doesn't restart it.
        float shown = ui.animate("meter:" + key, Math.round(Math.max(0, Math.min(1, fraction)) * SEGMENTS) / (float) SEGMENTS, 450, UiEasing.EASE_OUT, area);
        int lit = Math.round(shown * SEGMENTS);
        for (int s = 0; s < lit; s++) {
            float x = segmentX(s), y = 45 + row * 36;
            int color = s >= SEGMENTS * .8F ? AMBER : PHOS;
            g.fill(UiCanvas.alpha(color, 0x40), x - 1, y - 1, 9.6F, 11);
            g.fill(color, x, y, 7.6F, 9);
        }
        rightText(g, value, SYS_W - 12, 30 + row * 36, 9, PHOS);
    }

    // ---- 05 Rangefinder ----

    private void target(UiContext ui) {
        var g = ui.canvas();
        g.cachedLayer(targetChrome, 1, new UiRect(0, 0, SYS_W, TARGET_H), c -> {
            plate(c, SYS_W, TARGET_H, "05", "RANGEFINDER", (int) RANGE + " M");
            screen(c, 12, 32, 60, 60);
            for (int corner = 0; corner < 4; corner++) {
                float x = corner % 2 == 0 ? 15 : 69, y = corner < 2 ? 35 : 89, sx = corner % 2 == 0 ? 1 : -1, sy = corner < 2 ? 1 : -1;
                c.line(AMBER, 1.2F, x, y, x + sx * 8, y); c.line(AMBER, 1.2F, x, y, x, y + sy * 8);
            }
        });
        String name = ui.stringValue("name", null);
        if (name == null) {
            text(g, "NO RETURN", 86, 50, 13, DIM);
            text(g, "NOTHING WITHIN " + (int) RANGE + " M", 86, 70, 8, DIM);
            return;
        }
        ui.nativeSlot("icon", 22, 42, 40, 40);
        glowText(g, g.ellipsize(name, SYS_W - 98, 13, Font.BOLD, MONO), 86, 31, 13, PHOS);
        text(g, ui.stringValue("at", ""), 86, 50, 9, DIM);
        label(g, "RANGE", 86, 72, 0xC0FFB445);
        glowText(g, String.format(Locale.ROOT, "%.1f M", ui.numberValue("range", 0)), 138, 67, 17, AMBER);
    }
}
