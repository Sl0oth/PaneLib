package dev.pane.demo;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pane.ui.*;
import java.lang.reflect.Method;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;

/**
 * Window and world acceptance: maximize, restore, fullscreen and GUI scale keep the launcher sized to
 * the display with clicks landing through Minecraft's own mouse handler; in a fresh survival world a
 * HUD hides only the vanilla elements it replaces and gives them back when toggled, hidden or removed.
 */
final class WindowHudAuditTest {
    private static final List<Identifier> WATCHED = List.of(VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR,
        VanillaHudElements.FOOD_BAR, VanillaHudElements.CROSSHAIR);
    private final Map<Identifier, Long> drawn = new HashMap<>();
    private final Map<Identifier, Long> baseline = new HashMap<>();
    private UiScreen gallery;
    private TitleScreen parent;
    private int stage, checks, windowWidth, windowHeight;
    private long deadline, frames, pendingWait, fadePaints;
    private boolean failed, done;
    private String pendingClick;
    private Runnable pendingNext;

    private static final UiSettings OPTIONS = UiSettings.builder().toggle("Show HUD", "hud", true).build();
    private static final UiRect DIGIT = new UiRect(220, 20, 70, 40), BAR = new UiRect(20, 90, 200, 16),
        SPINNER = new UiRect(20, 130, 34, 34), CLOCK = new UiRect(300, 130, 40, 30);
    private java.nio.file.Path configFile;
    private UiConfig config;
    private int applied;
    private UiHud region;
    private UiHud.Snapshot regionMark;
    private int[] expected;
    private String comparing;

    /** Text, a soft shadow and round corners cross the areas, so a clipped repaint has edges to get wrong. */
    private static void paintRegions(UiContext ui) {
        var g = ui.canvas();
        g.shadow(0x80000000, 12, 0, 4, 12, 12, 376, 172, 14);
        g.roundRect(0xE0182028, 12, 12, 376, 172, 14);
        g.text("A wide line of text that runs behind it all", 20, 32, 17, 0xFF8090A0);
        ui.repaintScope("digit", DIGIT);
        g.text(Integer.toString((int) ui.numberValue("digit", 0)), 240, 22, 28, 0xFFFFFFFF);
        ui.repaintScope("bar", BAR);
        float bar = ui.animate("bar", (float) ui.numberValue("bar", 0), 400, UiEasing.EASE_OUT, BAR);
        g.roundRect(0xFF5B9BE3, BAR.x(), BAR.y(), BAR.width() * bar, BAR.height(), 8);
        ui.animate("wide", (float) ui.numberValue("wide", 0), 400, UiEasing.EASE_OUT);
        if (!ui.booleanValue("spin", false)) return;
        ui.spinner(SPINNER.x() + 2, SPINNER.y() + 2, 30);
        ui.refreshAfter(250, CLOCK);
        g.fill(0xFF000000 | (int) (System.nanoTime() / 250_000_000L % 4096), CLOCK.x(), CLOCK.y(), CLOCK.width(), CLOCK.height());
    }

    private static Object field(Object owner, String name) throws Exception {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
    private static int[] raster(UiHud hud) throws Exception { return (int[]) field(field(hud, "surface"), "pixels"); }
    private int clockPixel() {
        var q = region.rasterQuality();
        return (int) (CLOCK.centerY() * q.pixelHeight() / region.height()) * q.pixelWidth() + (int) (CLOCK.centerX() * q.pixelWidth() / region.width());
    }
    /** Repaints the whole HUD; {@link #matches} then compares that with what the partial repaints left. */
    private void compareNext(String label) throws Exception {
        expected = raster(region).clone(); comparing = label;
        region.invalidate();
        advance(400);
    }
    private void matches() throws Exception {
        int[] full = raster(region);
        int different = 0;
        for (int i = 0; i < full.length; i++) if (full[i] != expected[i]) different++;
        check(different == 0, comparing + " matches a full repaint pixel for pixel, " + different + " differ");
    }
    private void cost(String label) {
        var now = region.snapshot();
        double paints = Math.max(1, now.paints() - regionMark.paints());
        System.out.printf(Locale.ROOT, "[WindowHudTest] %s: %.3f ms raster, %.3f ms upload per paint over %.0f paints%n", label,
            (now.totalRasterNanos() - regionMark.totalRasterNanos()) / 1e6 / paints, (now.totalUploadNanos() - regionMark.totalUploadNanos()) / 1e6 / paints, paints);
    }
    private void checkBounded(String label, int fewestPaints) throws Exception {
        var now = region.snapshot();
        long paints = now.paints() - regionMark.paints(), each = (now.uploadedPixels() - regionMark.uploadedPixels()) / Math.max(1, paints);
        cost(label);
        check(paints >= fewestPaints && each * 5 < raster(region).length, label + " repaints only its area, " + each + " of "
            + raster(region).length + " pixels a paint over " + paints + " paints");
    }

    /** Counts each watched vanilla element's own renderer; a HUD replacing it wraps this from outside. */
    void install() {
        configFile = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("pane-hotkey-audit.properties");
        try { java.nio.file.Files.deleteIfExists(configFile); } catch (java.io.IOException kept) { throw new java.io.UncheckedIOException(kept); }
        config = OPTIONS.load(configFile).apply(c -> applied++);
        UiHotkey.register("PaneLib audit settings", GLFW.GLFW_KEY_F10, () -> config.screen("Audit").open());
        for (var id : WATCHED)
            HudElementRegistry.replaceElement(id, original -> (graphics, delta) -> {
                drawn.merge(id, 1L, Long::sum);
                original.extractRenderState(graphics, delta);
            });
    }

    private UiHud probe;
    private int pings, changes;

    void tick(Minecraft c) {
        if (done || System.nanoTime() < deadline || c.gui.overlay() != null) return;
        try {
            var window = c.getWindow();
            if (pendingClick != null) { finishClick(c); return; }
            switch (stage) {
                case 0 -> {
                    if (!(c.gui.screen() instanceof TitleScreen title)) return;
                    parent = title;
                    window.setWindowed(1280, 800);
                    gallery = ExampleGallery.createScreen(parent);
                    c.gui.setScreen(gallery);
                    advance(1500);
                }
                case 1 -> {
                    windowWidth = window.getScreenWidth(); windowHeight = window.getScreenHeight();
                    float[] contentX = new float[1], contentY = new float[1];
                    GLFW.glfwGetWindowContentScale(window.handle(), contentX, contentY);
                    System.out.printf("[WindowHudTest] display content scale %.2fx%.2f, window %dx%d, framebuffer %dx%d, GUI scale %d%n",
                        contentX[0], contentY[0], windowWidth, windowHeight, window.getWidth(), window.getHeight(), window.getGuiScale());
                    fits(c, "windowed");
                    clickThen(c, "windowed", 1800, () -> GLFW.glfwMaximizeWindow(window.handle()));
                }
                case 2 -> {
                    check(GLFW.glfwGetWindowAttrib(window.handle(), GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE
                        && window.getScreenWidth() > windowWidth, "window maximizes (" + window.getScreenWidth() + "x" + window.getScreenHeight() + ")");
                    fits(c, "maximized");
                    capture(c, "window-maximized");
                    clickThen(c, "maximized", 1800, () -> GLFW.glfwRestoreWindow(window.handle()));
                }
                case 3 -> {
                    check(Math.abs(window.getScreenWidth() - windowWidth) <= 2 && Math.abs(window.getScreenHeight() - windowHeight) <= 2,
                        "restore returns to the windowed size (" + window.getScreenWidth() + "x" + window.getScreenHeight() + ")");
                    fits(c, "restored");
                    clickThen(c, "restored", 1200, () -> { c.options.guiScale().set(2); c.resizeGui(); });
                }
                case 4 -> {
                    check(window.getGuiScale() == 2, "GUI scale 2 applies");
                    fits(c, "GUI scale 2");
                    clickThen(c, "GUI scale 2", 1200, () -> { c.options.guiScale().set(0); c.resizeGui(); });
                }
                case 5 -> {
                    fits(c, "automatic GUI scale");
                    window.toggleFullScreen();
                    c.options.fullscreen().set(window.isFullscreen());
                    advance(2500);
                }
                case 6 -> {
                    check(window.isFullscreen(), "fullscreen engages (" + window.getScreenWidth() + "x" + window.getScreenHeight() + ")");
                    fits(c, "fullscreen");
                    capture(c, "window-fullscreen");
                    clickThen(c, "fullscreen", 2500, () -> { window.toggleFullScreen(); c.options.fullscreen().set(window.isFullscreen()); });
                }
                case 7 -> {
                    check(!window.isFullscreen(), "fullscreen exits");
                    window.setWindowed(1280, 800);
                    advance(1200);
                }
                case 8 -> {
                    fits(c, "back to windowed");
                    clickThen(c, "back to windowed", 300, () -> { });
                }
                case 9 -> {
                    hover(c, "wayfarer");
                    advance(1500);
                }
                case 10 -> {
                    check(gallery.visibleTooltipId().filter("wayfarer"::equals).isPresent(), "hovering a card shows its tooltip");
                    capture(c, "launcher-tooltip");
                    advance(300);
                }
                case 11 -> {
                    c.gui.setScreen(parent);
                    String id = "window-hud-audit-" + System.currentTimeMillis();
                    c.createWorldOpenFlows().createFreshLevel(id, new LevelSettings("Disposable window and HUD audit", GameType.SURVIVAL,
                        new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(9824L, false, false), WorldPresets::createNormalWorldDimensions, null);
                    c.options.renderDistance().set(5); c.options.simulationDistance().set(5); c.options.pauseOnLostFocus = false;
                    advance(1200);
                }
                case 12 -> {
                    if (c.player == null || c.level == null) return;
                    c.gui.setScreen(null);
                    ExampleHudController.select("none");
                    advance(3000);
                }
                case 13 -> { mark(); advance(1000); }
                case 14 -> {
                    check(allDrew(WATCHED), "vanilla hotbar, hearts, food and crosshair draw without a PaneLib HUD");
                    ExampleHudController.select("wayfarer-hud");
                    advance(2500);
                }
                case 15 -> { mark(); frames = belt().snapshot().frames(); advance(1000); }
                case 16 -> {
                    check(belt().snapshot().hasSurface() && belt().snapshot().frames() > frames, "Wayfarer HUD draws in the world");
                    check(noneDrew(WATCHED), "it hides exactly the vanilla elements it replaces");
                    capture(c, "world-hud-on");
                    fadePaints = belt().snapshot().paints();
                    belt().setVisible(false);
                    advance(700);
                }
                case 17 -> {
                    check(belt().snapshot().paints() == fadePaints, "hiding a HUD fades it without repainting, painted "
                        + (belt().snapshot().paints() - fadePaints));
                    check(!belt().snapshot().hasSurface(), "a hidden HUD frees its surface once faded out");
                    belt().setVisible(true);
                    advance(700);
                }
                case 18 -> {
                    check(belt().snapshot().hasSurface() && belt().snapshot().paints() - fadePaints == 1,
                        "showing a HUD again paints it once, painted " + (belt().snapshot().paints() - fadePaints));
                    toggleKey();
                    advance(900);
                }
                case 19 -> { mark(); advance(1000); }
                case 20 -> {
                    check(ExampleHudController.wayfarer().huds().stream().noneMatch(h -> h.snapshot().hasSurface()), "J toggles every HUD surface off");
                    check(allDrew(WATCHED), "toggled off, vanilla HUD comes back");
                    capture(c, "world-hud-off");
                    toggleKey();
                    advance(900);
                }
                case 21 -> {
                    check(belt().enabled(), "J toggles the HUD back on");
                    c.options.guiScale().set(2);
                    c.resizeGui();
                    advance(1500);
                }
                case 22 -> { mark(); frames = belt().snapshot().frames(); advance(1000); }
                case 23 -> {
                    var bounds = belt().snapshot().bounds();
                    check(belt().snapshot().frames() > frames && bounds != null && bounds.x() >= 0 && bounds.y() >= 0
                        && bounds.right() <= window.getGuiScaledWidth() + 1 && bounds.bottom() <= window.getGuiScaledHeight() + 1,
                        "after a GUI scale change the HUD stays on screen (" + bounds + " in " + window.getGuiScaledWidth() + "x" + window.getGuiScaledHeight() + ")");
                    check(noneDrew(WATCHED), "replaced vanilla elements stay hidden across the scale change");
                    capture(c, "world-hud-scale2");
                    c.options.guiScale().set(0);
                    c.resizeGui();
                    c.gui.hud.toggle();
                    advance(600);
                }
                case 24 -> { mark(); frames = belt().snapshot().frames(); advance(800); }
                case 25 -> {
                    check(c.gui.hud.isHidden() && belt().snapshot().frames() == frames && noneDrew(WATCHED), "F1 hides the PaneLib HUD with vanilla's");
                    c.gui.hud.toggle();
                    advance(600);
                }
                case 26 -> { frames = belt().snapshot().frames(); advance(800); }
                case 27 -> {
                    check(belt().snapshot().frames() > frames, "showing the GUI again resumes the HUD");
                    ExampleHudController.select("none");
                    advance(900);
                }
                case 28 -> {
                    probe = new UiHud(160, 60, UiTheme.dark(), ui -> {
                        ui.canvas().roundRect(ui.theme().surface(), 0, 0, 160, 60, 8);
                        ui.button("ping", "Ping", "ping", 8, 8, 70, 22);
                        ui.toggle("on", 100, 10, false);
                        ui.slider("level", 8, 38, 140, 0, 100, 0);
                    }).setInteractive(true).onAction("ping", () -> pings++).onChange((key, value) -> changes++);
                    probe.attach(Identifier.fromNamespaceAndPath("pane_demo", "input_probe"));
                    advance(700);
                }
                case 29 -> {
                    check(probe.snapshot().frames() > 0 && probe.interactive(), "an interactive HUD draws in the world");
                    clickProbe(c, 43, 19, true, true);
                    check(pings == 0, "with the cursor captured the HUD takes no clicks");
                    c.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
                    advance(700);
                }
                case 30 -> {
                    long before = probe.snapshot().frames();
                    check(c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen, "chat is open");
                    clickProbe(c, 43, 19, true, true);
                    check(pings == 1, "a real click on a HUD button runs its action while chat is open, ran " + pings);
                    clickProbe(c, 115, 19, true, true);
                    check(Boolean.TRUE.equals(probe.value("on")) && changes == 1, "a HUD toggle flips and reports its value");
                    check(c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen, "the clicks did not close chat");
                    clickProbe(c, 20, 47, true, false);
                    moveProbe(c, 140, 47);
                    frames = before;
                    advance(600);
                }
                case 31 -> {
                    check(probe.snapshot().frames() > frames, "the HUD stays drawn under chat");
                    double level = probe.value("level") instanceof Number number ? number.doubleValue() : -1;
                    check(level > 80, "a held HUD slider follows the pointer, at " + level);
                    clickProbe(c, 140, 47, false, true);
                    int paints = (int) probe.snapshot().paints();
                    probe.setInteractive(false);
                    clickProbe(c, 43, 19, true, true);
                    check(pings == 1 && !probe.interactive(), "turning input off stops the HUD taking clicks");
                    check(paints > 3, "hover and press repainted the HUD, " + paints + " paints");
                    c.gui.setScreen(null);
                    probe.close();
                    advance(500);
                }
                case 32 -> {
                    region = new UiHud(400, 200, UiTheme.dark(), WindowHudAuditTest::paintRegions);
                    region.setValue("digit", 1); region.setValue("bar", 0);
                    region.attach(Identifier.fromNamespaceAndPath("pane_demo", "region_probe"));
                    advance(900);
                }
                case 33 -> { regionMark = region.snapshot(); region.setValue("digit", 2); advance(500); }
                case 34 -> {
                    long paints = region.snapshot().paints() - regionMark.paints(), sent = region.snapshot().uploadedPixels() - regionMark.uploadedPixels();
                    check(paints == 1 && sent * 8 < raster(region).length, "a scoped HUD value repaints only its area, " + sent + " of " + raster(region).length + " pixels in " + paints + " paint");
                    compareNext("a scoped repaint");
                }
                case 35 -> { matches(); regionMark = region.snapshot(); region.setValue("bar", 1); advance(900); }
                case 36 -> {
                    checkBounded("a bounded HUD animation", 8);
                    compareNext("a finished animation");
                }
                case 37 -> { matches(); region.setValue("spin", true); advance(300); }
                case 38 -> { regionMark = region.snapshot(); advance(1500); }
                case 39 -> {
                    checkBounded("a HUD spinner", 20);
                    long late = System.nanoTime() / 250_000_000L % 4096 - (raster(region)[clockPixel()] & 0xFFF);
                    check(late >= 0 && late <= 1, "a HUD clock keeps ticking beside the spinner, " + late + " ticks late");
                    region.setValue("spin", false);
                    advance(400);
                }
                case 40 -> {
                    regionMark = region.snapshot();
                    region.setValue("wide", 1);
                    advance(900);
                }
                case 41 -> { cost("the same HUD without bounds"); regionMark = region.snapshot(); advance(700); }
                case 42 -> {
                    check(region.snapshot().paints() == regionMark.paints(), "an idle HUD paints nothing");
                    region.close();
                    KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F10));
                    advance(900);
                }
                case 43 -> {
                    check(c.gui.screen() instanceof UiScreen, "UiHotkey opens the settings screen");
                    var screen = (UiScreen) c.gui.screen();
                    screen.setValue("hud", false);
                    check(config.booleanValue("hud"), "a draft edit leaves the saved settings alone");
                    screen.requestFocus(UiSettings.SAVE);
                    advance(400);
                }
                case 44 -> {
                    c.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
                    advance(400);
                }
                case 45 -> {
                    check(c.gui.screen() == null && !config.booleanValue("hud") && applied == 2,
                        "Save updates UiConfig and runs its listener once, ran " + applied);
                    check(!OPTIONS.load(configFile).booleanValue("hud"), "and the next start reads the saved value");
                    java.nio.file.Files.deleteIfExists(configFile);
                    advance(300);
                }
                case 46 -> {
                    var screen = UiScreen.of("Regions", WindowHudAuditTest::paintRegions).open();
                    screen.setValue("spin", true);
                    advance(2000);
                }
                case 47 -> {
                    var screen = (UiScreen) c.gui.screen();
                    float scale = (float) field(screen, "surfaceQualityScale");
                    int[] pixels = (int[]) field(field(screen, "surface"), "pixels");
                    int at = (int) (CLOCK.centerY() * scale) * screen.rasterQuality().pixelWidth() + (int) (CLOCK.centerX() * scale);
                    long late = System.nanoTime() / 250_000_000L % 4096 - (pixels[at] & 0xFFF);
                    check(late >= 0 && late <= 1, "a screen clock keeps ticking beside a spinner, " + late + " ticks late");
                    screen.onClose();
                    advance(400);
                }
                case 48 -> { mark(); advance(1000); }
                case 49 -> {
                    check(allDrew(WATCHED), "removing the HUD restores vanilla");
                    c.disconnect(new TitleScreen(), false);
                    advance(800);
                }
                default -> {
                    if (c.level != null) return;
                    check(true, "the disposable world disconnects");
                    finish(c);
                }
            }
        } catch (Throwable error) {
            error.printStackTrace();
            check(false, "unexpected " + error);
            finish(c);
        }
    }

    /** The launcher's surface matches the display and every target lies inside the window. */
    private void fits(Minecraft c, String label) {
        var window = c.getWindow();
        var quality = gallery.rasterQuality();
        check(gallery.width == window.getGuiScaledWidth() && gallery.height == window.getGuiScaledHeight(),
            label + ": screen follows the scaled window (" + gallery.width + "x" + gallery.height + ")");
        // Minecraft rounds the GUI up to whole units, so its area can overhang the framebuffer slightly.
        int areaWidth = window.getGuiScaledWidth() * window.getGuiScale(), areaHeight = window.getGuiScaledHeight() * window.getGuiScale();
        check(Math.abs(quality.pixelWidth() - areaWidth) <= 2 && Math.abs(quality.pixelHeight() - areaHeight) <= 2 && !quality.upscaled(),
            label + ": surface is drawn at full resolution (" + quality.pixelWidth() + "x" + quality.pixelHeight()
                + " for a " + areaWidth + "x" + areaHeight + " GUI area)");
        for (String id : new String[] {"paneos", "wayfarer", "mail", "back"}) {
            var r = gallery.regionBounds(id).orElse(null);
            check(r != null && r.x() >= 0 && r.y() >= 0 && r.right() <= gallery.width * gallery.layoutScale() + 1
                && r.bottom() <= gallery.height * gallery.layoutScale() + 1, label + ": " + id + " is on screen");
        }
    }

    /** Clicks Pane Mail through Minecraft's mouse handler; the launcher opens it on a later tick. */
    private void clickThen(Minecraft c, String label, long wait, Runnable next) throws Exception {
        var r = gallery.regionBounds("mail").orElseThrow();
        var window = c.getWindow();
        double x = r.centerX() / gallery.layoutScale() * window.getScreenWidth() / window.getGuiScaledWidth();
        double y = r.centerY() / gallery.layoutScale() * window.getScreenHeight() / window.getGuiScaledHeight();
        Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
        move.setAccessible(true); button.setAccessible(true);
        move.invoke(c.mouseHandler, window.handle(), x, y);
        var left = new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
        button.invoke(c.mouseHandler, window.handle(), left, GLFW.GLFW_PRESS);
        button.invoke(c.mouseHandler, window.handle(), left, GLFW.GLFW_RELEASE);
        pendingClick = label; pendingNext = next; pendingWait = wait;
        advance(900);
    }

    /** The click opened Pane Mail and Escape returns; then the stage's next window change runs. */
    private void finishClick(Minecraft c) {
        String label = pendingClick;
        pendingClick = null;
        var opened = c.gui.screen();
        check(opened instanceof UiScreen mail && mail != gallery && mail.regionBounds("compose").isPresent(),
            label + ": a real click on Pane Mail opens it");
        if (opened instanceof UiScreen mail && mail != gallery) mail.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        check(c.gui.screen() == gallery, label + ": Escape returns to the launcher");
        pendingNext.run();
        deadline = System.nanoTime() + pendingWait * 1_000_000;
    }

    private void hover(Minecraft c, String id) throws Exception {
        var r = gallery.regionBounds(id).orElseThrow();
        var window = c.getWindow();
        Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(c.mouseHandler, window.handle(), r.centerX() / gallery.layoutScale() * window.getScreenWidth() / window.getGuiScaledWidth(),
            r.centerY() / gallery.layoutScale() * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    /** Presses and/or releases the real left button at a point given in the probe HUD's own points. */
    private void clickProbe(Minecraft c, float localX, float localY, boolean press, boolean release) throws Exception {
        moveProbe(c, localX, localY);
        Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
        button.setAccessible(true);
        var left = new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
        if (press) button.invoke(c.mouseHandler, c.getWindow().handle(), left, GLFW.GLFW_PRESS);
        if (release) button.invoke(c.mouseHandler, c.getWindow().handle(), left, GLFW.GLFW_RELEASE);
    }

    private void moveProbe(Minecraft c, float localX, float localY) throws Exception {
        var bounds = probe.snapshot().bounds();
        var window = c.getWindow();
        double guiX = bounds.x() + localX * bounds.width() / probe.width(), guiY = bounds.y() + localY * bounds.height() / probe.height();
        Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(c.mouseHandler, window.handle(), guiX * window.getScreenWidth() / window.getGuiScaledWidth(),
            guiY * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    private UiHud belt() { return ExampleHudController.wayfarer().belt(); }
    private void mark() { baseline.clear(); baseline.putAll(drawn); }
    private long since(Identifier id) { return drawn.getOrDefault(id, 0L) - baseline.getOrDefault(id, 0L); }
    private boolean allDrew(List<Identifier> ids) { return ids.stream().allMatch(id -> since(id) > 0); }
    private boolean noneDrew(List<Identifier> ids) { return ids.stream().allMatch(id -> since(id) == 0); }
    private void toggleKey() { KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_J)); }
    private void advance(long millis) { stage++; deadline = System.nanoTime() + millis * 1_000_000; }

    private void capture(Minecraft c, String name) {
        Screenshot.grab(c.gameDirectory, name + ".png", c.gameRenderer.mainRenderTarget(), 1, message -> { });
    }

    private void check(boolean passed, String message) {
        checks++;
        failed |= !passed;
        System.out.println("[WindowHudTest] " + message + ": " + (passed ? "PASS" : "FAIL"));
    }

    private void finish(Minecraft c) {
        done = true;
        System.out.println("[WindowHudTest] complete " + (failed ? "FAIL" : "PASS") + " checks=" + checks);
        c.stop();
    }
}
