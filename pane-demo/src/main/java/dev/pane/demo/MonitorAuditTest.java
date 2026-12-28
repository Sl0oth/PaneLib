package dev.pane.demo;

import dev.pane.ui.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.User32;

/**
 * Multiple monitors: the looks gallery is opened on one monitor, moved wholly onto another, left
 * straddling both and moved back. After each move the screen must be drawn at the framebuffer's
 * full resolution, every control must stay on screen, and a pointer placed with the real cursor
 * must hover and click the control it was aimed at. A dropdown menu and a toast, which have their
 * own surfaces, are opened after a move. With one monitor, or monitors that all report the same
 * scale, it says so and finishes as skipped, so it is safe to run anywhere.
 */
final class MonitorAuditTest {
    private record Monitor(String name, int x, int y, int width, int height, int refresh, float scale,
                           int workX, int workY, int workWidth, int workHeight) {
        boolean contains(double px, double py) { return px >= x && py >= y && px < x + width && py < y + height; }
        String describe() {
            return String.format(Locale.ROOT, "%s at %d,%d %dx%d %d Hz, content scale %.2f, work area %d,%d %dx%d",
                name, x, y, width, height, refresh, scale, workX, workY, workWidth, workHeight);
        }
    }

    /** What the window and screen looked like after a move. */
    private record Reading(int framebufferWidth, int framebufferHeight, float contentScale, int guiScale,
                           float layoutScale, int pixelWidth, int pixelHeight, float rasterScale) { }

    private final List<Monitor> monitors = new ArrayList<>();
    private Monitor monitorA, monitorB;
    private UiScreen screen;
    private Reading first;
    private int stage, checks, windowWidth, windowHeight, scaleEvents;
    private long deadline, started, paintsBeforeMove, toastPixelsBefore;
    private boolean failed, done, sameScale;
    private Process capture;
    private String captureName;
    private final int[] frame = new int[4];

    void tick(Minecraft c) {
        if (done) return;
        try {
            if (started == 0) started = System.nanoTime();
            if (System.nanoTime() - started > 240_000_000_000L) throw new IllegalStateException("Fixture timeout");
            if (System.nanoTime() < deadline || c.gui.overlay() != null) return;
            if (capture != null) {
                if (capture.isAlive()) return;
                finishCapture();
            }
            long handle = c.getWindow().handle();
            switch (stage) {
                case 0 -> {
                    if (!(c.gui.screen() instanceof TitleScreen)) return;
                    if (!readMonitors()) return;
                    GLFW.glfwSetWindowContentScaleCallback(handle, (window, x, y) -> {
                        scaleEvents++;
                        log(String.format(Locale.ROOT, "the window's content scale changed to %.2fx%.2f", x, y));
                    });
                    c.getWindow().setWindowed(1280, 720);
                    advance(1200);
                }
                case 1 -> {
                    int[] left = {0}, top = {0}, right = {0}, bottom = {0};
                    GLFW.glfwGetWindowFrameSize(handle, left, top, right, bottom);
                    frame[0] = left[0]; frame[1] = top[0]; frame[2] = right[0]; frame[3] = bottom[0];
                    sizeWindow();
                    c.getWindow().setWindowed(windowWidth, windowHeight);
                    screen = LooksShowcase.createScreen(null);
                    c.gui.setScreen(screen);
                    moveOnto(c, monitorA);
                    advance(2500);
                }
                case 2 -> {
                    first = verify(c, "on " + monitorA.name(), monitorA);
                    park(c);
                    advance(600);
                }
                case 3 -> {
                    shoot(c, "monitor-a");
                    paintsBeforeMove = screen.paintCount();
                    advance(300);
                }
                case 4 -> {
                    moveOnto(c, monitorB);
                    advance(2500);
                }
                case 5 -> {
                    Reading moved = verify(c, "moved onto " + monitorB.name(), monitorB);
                    boolean changed = moved.framebufferWidth() != first.framebufferWidth() || moved.framebufferHeight() != first.framebufferHeight()
                        || moved.contentScale() != first.contentScale() || moved.guiScale() != first.guiScale();
                    if (changed) check(screen.paintCount() > paintsBeforeMove, "the move changed the framebuffer or scale and the screen repainted for it ("
                        + (screen.paintCount() - paintsBeforeMove) + " paints)");
                    else log("the move left the framebuffer at " + moved.framebufferWidth() + "x" + moved.framebufferHeight()
                        + " and the GUI scale at " + moved.guiScale() + ", so nothing needed repainting ("
                        + (screen.paintCount() - paintsBeforeMove) + " paints)");
                    park(c);
                    advance(600);
                }
                case 6 -> {
                    shoot(c, "monitor-b");
                    advance(300);
                }
                case 7 -> {
                    hoverStart(c, "soft:play");
                    advance(600);
                }
                case 8 -> {
                    hoverFinish(c, "soft:play", monitorB.name());
                    click(c, "flat:music");
                    advance(450);
                }
                case 9 -> {
                    check(!screen.booleanValue("flat:music", true), "on " + monitorB.name() + ": a real click flips the toggle it was aimed at");
                    click(c, "soft:region");
                    advance(700);
                }
                case 10 -> {
                    check(screen.openMenuId().filter("soft:region"::equals).isPresent(), "on " + monitorB.name() + ": a real click opens the dropdown");
                    var body = screen.regionBounds("menu-body:soft:region");
                    float scale = screen.rasterQuality().actualScale();
                    long needed = body.map(b -> (long) (b.width() * scale) * (long) (b.height() * scale)).orElse(Long.MAX_VALUE);
                    check(body.isPresent() && screen.diagnostics().popupRetainedPixels() >= needed, "on " + monitorB.name()
                        + ": the menu's own surface is drawn at the screen's raster scale (" + screen.diagnostics().popupRetainedPixels()
                        + " pixels for a " + body.map(b -> b.width() + "x" + b.height()).orElse("missing") + " menu at " + scale + "x)");
                    var item = screen.regionBounds("menu:soft:region:option-1");
                    check(item.isPresent() && inside(item.get()), "on " + monitorB.name() + ": the menu's items are on screen");
                    shoot(c, "monitor-b-menu");
                    advance(300);
                }
                case 11 -> {
                    if (screen.regionBounds("menu:soft:region:option-1").isPresent()) click(c, "menu:soft:region:option-1");
                    advance(600);
                }
                case 12 -> {
                    check(screen.stringValue("soft:region", "").equals("na") && screen.openMenuId().isEmpty(),
                        "on " + monitorB.name() + ": a real click on a menu item picks it and closes the menu");
                    toastPixelsBefore = screen.diagnostics().toastUploadPixels();
                    screen.toast(new UiToast("moved", "Moved", "This toast was drawn after the window changed monitor."));
                    park(c);
                    advance(900);
                }
                case 13 -> {
                    var toast = screen.toastBounds("moved");
                    check(toast.isPresent() && inside(toast.get()) && screen.diagnostics().toastUploadPixels() > toastPixelsBefore,
                        "on " + monitorB.name() + ": a toast paints its own surface and sits on screen (" + toast.orElse(null) + ")");
                    shoot(c, "monitor-b-toast");
                    advance(300);
                }
                case 14 -> {
                    if (!straddle(c)) { stage = 18; advance(200); return; }
                    advance(2500);
                }
                case 15 -> {
                    verify(c, "straddling " + monitorA.name() + " and " + monitorB.name(), null);
                    hoverStart(c, "cut:play");
                    advance(600);
                }
                case 16 -> {
                    hoverFinish(c, "cut:play", "both monitors");
                    click(c, "line:music");
                    advance(450);
                }
                case 17 -> {
                    check(!screen.booleanValue("line:music", true), "straddling: a real click flips the toggle it was aimed at");
                    park(c);
                    advance(600);
                }
                case 18 -> {
                    shoot(c, "monitor-straddle");
                    advance(300);
                }
                case 19 -> {
                    moveOnto(c, monitorA);
                    advance(2500);
                }
                case 20 -> {
                    Reading again = verify(c, "back on " + monitorA.name(), monitorA);
                    check(again.equals(first), "back on " + monitorA.name() + ": framebuffer, scale and raster match the first reading ("
                        + again + " vs " + first + ")");
                    click(c, "lean:hints");
                    advance(450);
                }
                case 21 -> {
                    check(!screen.booleanValue("lean:hints", true), "back on " + monitorA.name() + ": a real click flips the checkbox it was aimed at");
                    park(c);
                    advance(600);
                }
                case 22 -> {
                    shoot(c, "monitor-a-again");
                    advance(300);
                }
                default -> finish(c);
            }
        } catch (Throwable error) {
            error.printStackTrace();
            check(false, "unexpected " + error);
            finish(c);
        }
    }

    /** Logs every monitor and picks two with different scales; false finishes the run as skipped. */
    private boolean readMonitors() {
        PointerBuffer all = GLFW.glfwGetMonitors();
        long primary = GLFW.glfwGetPrimaryMonitor();
        if (all != null) for (int i = 0; i < all.limit(); i++) {
            long m = all.get(i);
            int[] x = {0}, y = {0}, wx = {0}, wy = {0}, ww = {0}, wh = {0};
            float[] sx = {0}, sy = {0};
            GLFW.glfwGetMonitorPos(m, x, y);
            GLFW.glfwGetMonitorWorkarea(m, wx, wy, ww, wh);
            GLFW.glfwGetMonitorContentScale(m, sx, sy);
            var mode = GLFW.glfwGetVideoMode(m);
            String name = GLFW.glfwGetMonitorName(m) + (m == primary ? " (primary)" : "") + " #" + i;
            var monitor = new Monitor(name, x[0], y[0], mode == null ? 0 : mode.width(), mode == null ? 0 : mode.height(),
                mode == null ? 0 : mode.refreshRate(), sx[0], wx[0], wy[0], ww[0], wh[0]);
            if (Math.abs(sx[0] - sy[0]) > .001F) log(String.format(Locale.ROOT, "monitor #%d has unequal scales %.2f and %.2f", i, sx[0], sy[0]));
            log("monitor " + monitor.describe());
            if (m == primary) monitors.addFirst(monitor); else monitors.add(monitor);
        }
        if (monitors.size() < 2) {
            log("only " + monitors.size() + " monitor is connected, so there is nothing to move between");
            skip();
            return false;
        }
        monitorA = monitors.getFirst();
        monitorB = monitors.stream().filter(m -> Math.abs(m.scale() - monitorA.scale()) > .01F).findFirst().orElse(null);
        if (monitorB == null) {
            sameScale = true;
            monitorB = monitors.get(1);
            log(String.format(Locale.ROOT, "every monitor reports content scale %.2f, so the scale-change checks cannot run here; "
                + "the window is moved between %s and %s anyway", monitorA.scale(), monitorA.name(), monitorB.name()));
        } else {
            log("moving between " + monitorA.name() + " and " + monitorB.name() + ", which have different scales");
        }
        return true;
    }

    /** A 16:9 window that fits inside both work areas with its frame, at most 1440x810. */
    private void sizeWindow() {
        int width = 1440;
        for (Monitor m : List.of(monitorA, monitorB)) {
            width = Math.min(width, m.workWidth() - frame[0] - frame[2] - 40);
            width = Math.min(width, (m.workHeight() - frame[1] - frame[3] - 40) * 16 / 9);
        }
        windowWidth = Math.max(640, width);
        windowHeight = windowWidth * 9 / 16;
        log("window size " + windowWidth + "x" + windowHeight + ", frame " + Arrays.toString(frame));
    }

    private void moveOnto(Minecraft c, Monitor m) {
        int x = m.workX() + frame[0] + (m.workWidth() - frame[0] - frame[2] - windowWidth) / 2;
        int y = m.workY() + frame[1] + (m.workHeight() - frame[1] - frame[3] - windowHeight) / 2;
        GLFW.glfwSetWindowPos(c.getWindow().handle(), x, y);
        log("moved the window to " + x + "," + y + " on " + m.name());
    }

    /** Centres the window on the edge the two monitors share; false when they do not touch side by side. */
    private boolean straddle(Minecraft c) {
        Monitor a = monitorA, b = monitorB;
        int cx, cy;
        if (b.x() >= a.x() + a.width() || b.x() + b.width() <= a.x()) {
            cx = b.x() >= a.x() + a.width() ? b.x() : a.x();
            cy = (Math.max(a.y(), b.y()) + Math.min(a.y() + a.height(), b.y() + b.height())) / 2;
        } else if (b.y() >= a.y() + a.height() || b.y() + b.height() <= a.y()) {
            cy = b.y() >= a.y() + a.height() ? b.y() : a.y();
            cx = (Math.max(a.x(), b.x()) + Math.min(a.x() + a.width(), b.x() + b.width())) / 2;
        } else {
            log("the two monitors overlap, so there is no shared edge to straddle; skipping that step");
            return false;
        }
        GLFW.glfwSetWindowPos(c.getWindow().handle(), cx - windowWidth / 2, cy - windowHeight / 2);
        log("moved the window to straddle the shared edge at " + cx + "," + cy);
        return true;
    }

    /** Reads the window and screen after a move and checks sharpness, fit and the window's monitor. */
    private Reading verify(Minecraft c, String label, Monitor expected) {
        var window = c.getWindow();
        long handle = window.handle();
        int[] fw = {0}, fh = {0}, ww = {0}, wh = {0}, px = {0}, py = {0};
        float[] sx = {0}, sy = {0};
        GLFW.glfwGetFramebufferSize(handle, fw, fh);
        GLFW.glfwGetWindowSize(handle, ww, wh);
        GLFW.glfwGetWindowPos(handle, px, py);
        GLFW.glfwGetWindowContentScale(handle, sx, sy);
        var quality = screen.rasterQuality();
        log(String.format(Locale.ROOT, "%s: window at %d,%d size %dx%d, framebuffer %dx%d, content scale %.2fx%.2f, GUI scale %d (%dx%d), "
                + "layout scale %.4f, raster %dx%d at %.4f (target %.4f), %d scale events%s",
            label, px[0], py[0], ww[0], wh[0], fw[0], fh[0], sx[0], sy[0], window.getGuiScale(), window.getGuiScaledWidth(),
            window.getGuiScaledHeight(), screen.layoutScale(), quality.pixelWidth(), quality.pixelHeight(), quality.actualScale(),
            quality.desiredScale(), scaleEvents, windowsDpi(handle)));
        if (expected != null) {
            check(px[0] >= expected.x() && py[0] >= expected.y() && px[0] + ww[0] <= expected.x() + expected.width()
                && py[0] + wh[0] <= expected.y() + expected.height(), label + ": the window sits wholly on that monitor");
            check(Math.abs(sx[0] - expected.scale()) < .01F, label + ": the window reports that monitor's scale (" + sx[0] + ")");
        } else {
            boolean onA = monitorA.contains(px[0], py[0] + wh[0] / 2.0) || monitorA.contains(px[0] + ww[0] - 1, py[0] + wh[0] / 2.0);
            boolean onB = monitorB.contains(px[0], py[0] + wh[0] / 2.0) || monitorB.contains(px[0] + ww[0] - 1, py[0] + wh[0] / 2.0);
            check(onA && onB, label + ": the window covers part of both monitors");
        }
        check(window.getWidth() == fw[0] && window.getHeight() == fh[0], label + ": Minecraft has the current framebuffer size");
        check(screen.width == window.getGuiScaledWidth() && screen.height == window.getGuiScaledHeight(),
            label + ": the screen follows the scaled window (" + screen.width + "x" + screen.height + ")");
        // Minecraft rounds the GUI up to whole units, so its area can overhang the framebuffer slightly.
        int areaWidth = window.getGuiScaledWidth() * window.getGuiScale(), areaHeight = window.getGuiScaledHeight() * window.getGuiScale();
        check(!quality.upscaled() && Math.abs(quality.pixelWidth() - areaWidth) <= 2 && Math.abs(quality.pixelHeight() - areaHeight) <= 2,
            label + ": the surface is drawn at full resolution, not enlarged (" + quality.pixelWidth() + "x" + quality.pixelHeight()
                + " for a " + areaWidth + "x" + areaHeight + " GUI area)");
        check(Math.abs(quality.pixelWidth() - fw[0]) <= window.getGuiScale() && Math.abs(quality.pixelHeight() - fh[0]) <= window.getGuiScale(),
            label + ": the surface's pixels match the framebuffer (" + quality.pixelWidth() + "x" + quality.pixelHeight() + " for " + fw[0] + "x" + fh[0] + ")");
        boolean all = true;
        for (String look : LooksShowcase.IDS)
            for (String id : new String[] {"play", "more", "gear", "tabs-2", "music", "hints", "hard", "volume", "region", "name", "key"})
                all &= screen.regionBounds(look + ":" + id).filter(this::inside).isPresent();
        check(all, label + ": every control in every look is laid out on screen");
        if (Platform.get() == Platform.WINDOWS) {
            int awareness = windowsAwareness(handle);
            check(awareness == User32.DPI_AWARENESS_PER_MONITOR_AWARE,
                label + ": Windows treats the window as per-monitor DPI aware, so it never stretches its pixels (awareness " + awareness + ")");
        }
        return new Reading(fw[0], fh[0], sx[0], window.getGuiScale(), screen.layoutScale(), quality.pixelWidth(), quality.pixelHeight(), quality.actualScale());
    }

    private boolean inside(UiRect r) {
        return r.x() >= 0 && r.y() >= 0 && r.right() <= screen.width * screen.layoutScale() + 1 && r.bottom() <= screen.height * screen.layoutScale() + 1;
    }

    private static int windowsAwareness(long handle) {
        try {
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(handle);
            return User32.GetAwarenessFromDpiAwarenessContext(User32.GetWindowDpiAwarenessContext(hwnd));
        } catch (Throwable error) {
            return -2;
        }
    }

    private static String windowsDpi(long handle) {
        if (Platform.get() != Platform.WINDOWS) return "";
        try {
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(handle);
            return ", Windows DPI " + User32.GetDpiForWindow(hwnd) + ", awareness " + windowsAwareness(handle);
        } catch (Throwable error) {
            return ", Windows DPI unavailable (" + error + ")";
        }
    }

    /** Puts the real cursor on a control's centre; the next stage checks the screen hovers it. */
    private void hoverStart(Minecraft c, String id) {
        var r = screen.regionBounds(id).orElseThrow(() -> new IllegalStateException("Missing hit target: " + id));
        double[] at = toWindow(c, r.centerX(), r.centerY());
        GLFW.glfwSetCursorPos(c.getWindow().handle(), at[0], at[1]);
    }

    private void hoverFinish(Minecraft c, String id, String where) throws Exception {
        if (id.equals(hovered())) {
            check(true, "on " + where + ": the real cursor hovers the control it was placed on (" + id + ")");
            return;
        }
        // GLFW may not report a move it made itself; hand Minecraft the cursor position GLFW now holds.
        log("on " + where + ": GLFW did not report the cursor move by itself (hovering " + hovered() + "); delivering GLFW's cursor position");
        deliverCursor(c);
        check(id.equals(hovered()), "on " + where + ": the cursor position GLFW reports hovers the control it was placed on (" + hovered() + ")");
    }

    /** A real left click: GLFW moves the cursor, Minecraft's own mouse handler maps it and presses. */
    private void click(Minecraft c, String id) throws Exception {
        var r = screen.regionBounds(id).orElseThrow(() -> new IllegalStateException("Missing hit target: " + id));
        double[] at = toWindow(c, r.centerX(), r.centerY());
        GLFW.glfwSetCursorPos(c.getWindow().handle(), at[0], at[1]);
        deliverCursor(c);
        Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
        button.setAccessible(true);
        var left = new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
        button.invoke(c.mouseHandler, c.getWindow().handle(), left, GLFW.GLFW_PRESS);
        button.invoke(c.mouseHandler, c.getWindow().handle(), left, GLFW.GLFW_RELEASE);
    }

    /** Layout units to window coordinates, the inverse of Minecraft's own mouse mapping. */
    private double[] toWindow(Minecraft c, float layoutX, float layoutY) {
        var w = c.getWindow();
        return new double[] {layoutX / screen.layoutScale() * w.getScreenWidth() / w.getGuiScaledWidth(),
            layoutY / screen.layoutScale() * w.getScreenHeight() / w.getGuiScaledHeight()};
    }

    private void deliverCursor(Minecraft c) throws Exception {
        double[] x = {0}, y = {0};
        GLFW.glfwGetCursorPos(c.getWindow().handle(), x, y);
        Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(c.mouseHandler, c.getWindow().handle(), x[0], y[0]);
    }

    /** Rests the cursor on empty background so screenshots show no hover. */
    private void park(Minecraft c) throws Exception {
        GLFW.glfwSetCursorPos(c.getWindow().handle(), 4, 4);
        deliverCursor(c);
    }

    private String hovered() {
        try {
            Field field = UiScreen.class.getDeclaredField("hoveredId");
            field.setAccessible(true);
            return (String) field.get(screen);
        } catch (ReflectiveOperationException error) {
            return "?";
        }
    }

    /** The framebuffer screenshot, and on Windows a capture of the real desktop where the window is. */
    private void shoot(Minecraft c, String name) {
        Screenshot.grab(c.gameDirectory, name + ".png", c.gameRenderer.mainRenderTarget(), 1, message -> { });
        if (Platform.get() != Platform.WINDOWS) return;
        try {
            long handle = c.getWindow().handle();
            GLFW.glfwFocusWindow(handle);
            int[] px = {0}, py = {0}, ww = {0}, wh = {0};
            GLFW.glfwGetWindowPos(handle, px, py);
            GLFW.glfwGetWindowSize(handle, ww, wh);
            Path dir = c.gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            Path script = dir.resolve("desktop-capture.ps1");
            Files.writeString(script, CAPTURE_SCRIPT, StandardCharsets.US_ASCII);
            captureName = "desktop-" + name + ".png";
            capture = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
                String.valueOf(px[0]), String.valueOf(py[0]), String.valueOf(ww[0]), String.valueOf(wh[0]),
                dir.resolve(captureName).toString()).redirectErrorStream(true).start();
        } catch (Exception error) {
            log("desktop capture could not start: " + error);
            capture = null;
        }
    }

    private void finishCapture() {
        try {
            String output = new String(capture.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            capture.waitFor(1, TimeUnit.SECONDS);
            log("desktop capture " + captureName + " exit " + capture.exitValue() + (output.isEmpty() ? "" : ": " + output));
        } catch (Exception error) {
            log("desktop capture " + captureName + " failed: " + error);
        }
        capture = null;
    }

    /** Copies the window's client area from the real desktop, as Windows composites it, in physical pixels. */
    private static final String CAPTURE_SCRIPT = """
        param([int]$x, [int]$y, [int]$w, [int]$h, [string]$out)
        Add-Type -AssemblyName System.Drawing
        Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public static class PaneDpi { [DllImport("user32.dll")] public static extern IntPtr SetThreadDpiAwarenessContext(IntPtr c); }'
        $old = [PaneDpi]::SetThreadDpiAwarenessContext([IntPtr](-4))
        $bitmap = New-Object System.Drawing.Bitmap $w, $h
        $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
        $graphics.CopyFromScreen($x, $y, 0, 0, (New-Object System.Drawing.Size $w, $h))
        $bitmap.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
        Write-Output ("captured {0}x{1} at {2},{3}, previous awareness context {4}" -f $w, $h, $x, $y, $old)
        """;

    private void skip() {
        done = true;
        System.out.println("[MonitorTest] complete PASS skipped=single-scale checks=" + checks);
        Minecraft.getInstance().stop();
    }

    private void advance(long millis) { stage++; deadline = System.nanoTime() + millis * 1_000_000; }
    private void log(String message) { System.out.println("[MonitorTest] " + message); }

    private void check(boolean passed, String message) {
        checks++;
        failed |= !passed;
        System.out.println("[MonitorTest] " + message + ": " + (passed ? "PASS" : "FAIL"));
    }

    private void finish(Minecraft c) {
        done = true;
        GLFW.glfwSetWindowContentScaleCallback(c.getWindow().handle(), null);
        if (capture != null) capture.destroyForcibly();
        System.out.println("[MonitorTest] " + checks + " checks, " + scaleEvents + " content scale events");
        System.out.println("[MonitorTest] complete " + (failed ? "FAIL" : sameScale ? "PASS skipped=single-scale" : "PASS") + " checks=" + checks);
        c.stop();
    }
}
