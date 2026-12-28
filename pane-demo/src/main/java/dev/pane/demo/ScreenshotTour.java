package dev.pane.demo;

import dev.pane.ui.*;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;

/**
 * Captures the README and gallery screenshots in a fresh survival world: the example HUDs over
 * the landscape, the field kit open beside it, PaneOS with the world as its wallpaper, and the glass
 * inventory, the F3 instrument panel and the terminal chat as stills plus frame sequences for GIFs. {@code -PscreenshotTour},
 * optional {@code -PtourSeed=<seed>} and {@code -PtourOnly=inventory|f3|chat}; files land in the run directory's {@code screenshots/}.
 */
final class ScreenshotTour {
    private int stage;
    private long deadline;
    private boolean done;
    private UiScreen kit;
    /** Frame sequences step the screen's clock by one fixed frame, so motion is smooth however slowly frames are grabbed. */
    private static final double FRAME = 1000 / 30D;
    /** {@code lead} frames are stepped but not grabbed, so a film can start already in motion. */
    private record Film(String name, int frames, FrameStep step, int lead) {
        Film(String name, int frames, FrameStep step) { this(name, frames, step, 0); }
    }
    private interface FrameStep { void apply(int frame) throws Exception; }
    private Film film;
    private int frame;
    private double clock, shot = Double.NaN;
    /** The clock the film's subject last painted; the grab waits for it to match the step. */
    private java.util.function.DoubleSupplier painted = () -> GlassInventoryShowcase.paintedClock;

    void tick(Minecraft c) {
        if (done || c.gui.overlay() != null) return;
        if (perf >= 0) { measure(c); return; }
        if (chatPerf >= 0) { chatMeasure(c); return; }
        if (System.nanoTime() < deadline) return;
        try {
            if (film != null) { roll(c); return; }
            switch (stage) {
                case 0 -> {
                    if (!(c.gui.screen() instanceof TitleScreen)) return;
                    c.getWindow().setWindowed(1600, 900);
                    c.options.tutorialStep = TutorialSteps.NONE;
                    c.getTutorial().setStep(TutorialSteps.NONE);
                    c.options.renderDistance().set(12);
                    c.options.guiScale().set(3);
                    c.resizeGui();
                    c.options.pauseOnLostFocus = false;
                    long seed = Long.getLong("pane.demo.tourSeed", 2048L);
                    c.createWorldOpenFlows().createFreshLevel("panelib-screenshots-" + System.currentTimeMillis(),
                        new LevelSettings("PaneLib screenshots", GameType.SURVIVAL,
                            new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(seed, true, false), WorldPresets::createNormalWorldDimensions, null);
                    advance(1000);
                }
                case 1 -> {
                    if (c.player == null || c.level == null) return;
                    ExampleHudController.select("none");
                    // The earlier shots keep vanilla chat; the terminal chat has its own stages.
                    TerminalChat.instance().setEnabled(false);
                    command(c, "time set 1500");
                    command(c, "weather clear 100000");
                    for (String rule : new String[] {"doDaylightCycle", "advance_time"}) command(c, "gamerule " + rule + " false");
                    String[] hotbar = {"diamond_sword", "iron_pickaxe", "bow", "torch 48", "cooked_beef 12", "oak_planks 64", "compass", "shield"};
                    for (String item : hotbar) command(c, "give @s " + item);
                    // Let the chunks around spawn load before choosing a viewpoint.
                    advance(9000);
                }
                case 2 -> { viewpoint(c); advance(2500); }
                case 3 -> {
                    // Clear the plants at the player's feet so the view opens onto the landscape.
                    for (String plant : new String[] {"short_grass", "tall_grass", "fern", "large_fern", "short_dry_grass", "tall_dry_grass", "bush"})
                        { command(c, "fill ~-12 ~-6 ~-12 ~12 ~3 ~12 air replace " + plant); }
                    c.player.getInventory().setSelectedSlot(3);
                    advance(5000);
                    String only = System.getProperty("pane.demo.tourOnly");
                    if ("inventory".equals(only)) stage = 19;
                    if ("f3".equals(only)) stage = 29;
                    if ("chat".equals(only)) stage = 35;
                }
                case 4 -> { capture(c, "world-plain"); ExampleHudController.select("vanilla-hud"); advance(2500); }
                case 5 -> { capture(c, "hud-vanilla"); ExampleHudController.select("wayfarer-hud"); advance(3000); }
                case 6 -> { capture(c, "hud-wayfarer"); ExampleHudController.select("none"); kit = InWorldShowcase.createScreen(); c.gui.setScreen(kit); advance(1500); }
                case 7 -> { move(c, "slot-hit0"); advance(1400); }
                case 8 -> { capture(c, "kit-loadout"); click(c, tab("waypoints")); advance(900); }
                case 9 -> { click(c, "sort"); advance(1200); }
                case 10 -> {
                    capture(c, "kit-waypoints"); c.gui.setScreen(null);
                    // Tip the view down so the blocky ground, not the sky, fills the desktop.
                    command(c, "tp @s ~ ~ ~ ~ 16");
                    // F1: the held item would sit in the wallpaper. Screens still draw with the HUD hidden.
                    if (!c.gui.hud.isHidden()) c.gui.hud.toggle();
                    advance(1500);
                }
                // PaneOS over the same world: it captures the frame behind it as its wallpaper.
                case 11 -> { kit = PaneOsShowcase.createScreen(null); c.gui.setScreen(kit); advance(PaneOsLock.BOOT_MILLIS + 2200); }
                case 12 -> { capture(c, "paneos-lock"); type("pane"); kit.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0)); advance(1800); }
                case 13 -> { click(c, "welcome:continue"); advance(500); }
                case 14 -> {
                    PaneOsEvents.handleAction(kit, "music:1");
                    kit.setValue("size:music:x", -250D); kit.setValue("size:music:y", -150D);
                    open("music", 40, -40);
                    open("calculator", 90, 20);
                    // The first-unlock tip would cover the corner of the world.
                    kit.setValue("notice:at", 0D);
                    advance(1600);
                }
                case 15 -> advance(1500);
                case 16 -> {
                    capture(c, "paneos-desktop");
                    // Dark appearance with Control Center open, so its glass sits on the world itself.
                    PaneOsEvents.handleAction(kit, "close:calculator");
                    PaneOsEvents.handleAction(kit, "darkmode");
                    PaneOsEvents.handleAction(kit, "cc");
                    advance(900);
                }
                case 17 -> { move(c, "cc:wifi"); advance(900); }
                case 18 -> { capture(c, "paneos-control"); c.gui.setScreen(null); if (c.gui.hud.isHidden()) c.gui.hud.toggle(); advance(600); }
                // The glass inventory over the world: stills, then the rise, a pointer sweep and the voxel shatter.
                case 19 -> {
                    // A fixed lookout over the river valley (seed 2048), raised on a pillar above the near slope.
                    command(c, "fill -51 106 -56 -51 117 -56 stone");
                    command(c, "tp @s -50.5 118 -55.5 300 24");
                    // The window can be resized during a long tour; the GIFs need the same 16:9 frame every run.
                    c.getWindow().setWindowed(1600, 900);
                    if (!c.gui.hud.isHidden()) c.gui.hud.toggle();
                    advance(1500);
                }
                case 20 -> {
                    kit = GlassInventoryShowcase.createScreen();
                    kit.setValue("clock", clock = 0);
                    kit.setValue("open:at", -10_000D);
                    c.gui.setScreen(kit);
                    advance(1500);
                }
                case 21 -> { moveTo(c, 720, 120); at(clock + 100); advance(1000); }
                case 22 -> {
                    if (kit.diagnostics().performanceSnapshot().nativeEntityCount() != 1) throw new IllegalStateException("armored player preview was not drawn");
                    capture(c, "inventory-rest");
                    kit.setValue("cursor", true);
                    move(c, "slot" + (GlassInventoryShowcase.STORAGE + 12));
                    advance(400);
                }
                case 23 -> { at(clock + 1500); advance(600); }
                case 24 -> {
                    capture(c, "inventory-hover");
                    kit.setValue("cursor", false);
                    moveTo(c, 720, 120);
                    at(clock + 1500);
                    double base = clock + 1000;
                    kit.setValue("open:at", base + 200);
                    film = new Film("inventory-rise", (int) ((200 + GlassInventoryShowcase.RISE_MS + 250) / FRAME), i -> at(base + i * FRAME));
                }
                // The sweep starts and ends resting on the selected hotbar slot, so the GIF loops without a jump.
                case 25 -> { kit.setValue("cursor", true); move(c, "slot" + SWEEP[0]); at(clock + 1500); advance(400); }
                case 26 -> film = new Film("inventory-sweep", (SWEEP.length - 1) * 9 + 13, sweep(c, clock + 1000));
                case 27 -> {
                    kit.setValue("cursor", false);
                    moveTo(c, 720, 120);
                    double base = clock + 1000, broken = base + 270, rebuilt = broken + VoxelShatter.MILLIS + 300;
                    film = new Film("inventory-shatter", (int) ((rebuilt + VoxelShatter.MILLIS + 700 - base) / FRAME), i -> {
                        double t = base + i * FRAME;
                        kit.setValue("closing", t >= broken && t < rebuilt);
                        kit.setValue("shatter:at", t < broken ? Double.NaN : t < rebuilt ? broken : rebuilt);
                        at(t);
                    });
                }
                case 28 -> { c.gui.setScreen(null); if (c.gui.hud.isHidden()) c.gui.hud.toggle(); advance(600); }
                // F3 as an instrument panel, from the same lookout: a still, frame-rate phases, then a film of it turning.
                case 29 -> {
                    command(c, "fill -51 106 -56 -51 117 -56 stone");
                    command(c, "gamemode creative");
                    command(c, "tp @s -50.5 118 -55.5 " + F3_YAW + " " + F3_PITCH);
                    c.getWindow().setWindowed(1600, 900);
                    // No input reaches the game during a tour; the AFK limit would cap it at 30 fps after a minute.
                    afk = c.options.inactivityFpsLimit().get();
                    c.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
                    c.debugEntries.setOverlayVisible(true);
                    // The slim torch keeps the view open under the instruments; an empty hand is a big blocky arm.
                    c.player.getInventory().setSelectedSlot(3);
                    // One full five-second sweep of the scope, from live frames.
                    advance(6500);
                }
                case 30 -> { c.gui.hud.getChat().clearMessages(false); advance(600); }
                case 31 -> {
                    var panel = F3InstrumentPanel.instance();
                    if (panel.huds().stream().anyMatch(h -> h.snapshot().paints() == 0)) throw new IllegalStateException("F3 panel did not paint");
                    if (!panel.hasTarget() || panel.huds().get(4).nativeItemCount() != 1) throw new IllegalStateException("rangefinder has no target icon");
                    capture(c, "f3-rest");
                    perfLimit = c.options.framerateLimit().get(); perfVsync = c.options.enableVsync().get();
                    c.options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
                    c.options.enableVsync().set(false);
                    perf = 0; phase(c);
                }
                case 32 -> {
                    c.player.getAbilities().flying = true;
                    c.player.onUpdateAbilities();
                    c.player.snapTo(-50.5, 118, -55.5, F3_YAW, F3_PITCH);
                    advance(1500);
                }
                case 33 -> {
                    // Turn out and back while rising four blocks and settling again, so the film loops on its first frame.
                    // Two unrecorded laps first fill the scope with the same calm stepped frames (the first lap still loads
                    // terrain), so the recorded lap's last frame meets its first.
                    double base = clock = 0, frames = 150;
                    painted = () -> F3InstrumentPanel.paintedClock;
                    film = new Film("f3-live", (int) frames * 3, i -> {
                        double turn = Math.sin(2 * Math.PI * i / frames), rise = (1 - Math.cos(2 * Math.PI * i / frames)) / 2;
                        c.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                        c.player.snapTo(-50.5, 118 + 4 * rise, -55.5, F3_YAW + 62 * (float) turn, F3_PITCH - 9 * (float) Math.sin(4 * Math.PI * i / frames));
                        c.player.setOldPosAndRot();
                        F3InstrumentPanel.clock = clock = base + i * FRAME;
                    }, (int) frames * 2);
                }
                case 34 -> {
                    F3InstrumentPanel.clock = Double.NaN;
                    painted = () -> GlassInventoryShowcase.paintedClock;
                    c.debugEntries.setOverlayVisible(false);
                    c.options.inactivityFpsLimit().set(afk);
                    command(c, "gamemode survival");
                    advance(600);
                }
                // Chat as a terminal, from the same lookout: stills, a live film, a scroll film, then frame-rate phases.
                case 35 -> {
                    command(c, "fill -51 106 -56 -51 117 -56 stone");
                    command(c, "tp @s -50.5 118 -55.5 300 24");
                    c.getWindow().setWindowed(1600, 900);
                    if (!c.gui.hud.isHidden()) c.gui.hud.toggle();
                    afk = c.options.inactivityFpsLimit().get();
                    c.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
                    TerminalChat.instance().setEnabled(true);
                    TerminalChat.closeOnSend = false;
                    advance(1500);
                }
                case 36 -> {
                    // After the setup commands' feedback has landed, so it isn't part of the conversation.
                    var chat = TerminalChat.instance();
                    chat.clear();
                    backlog(chat, 5200);
                    // The real chat key path: Gui.openChatScreen must open the terminal, not vanilla's ChatScreen.
                    c.gui.openChatScreen(net.minecraft.client.gui.components.ChatComponent.ChatMethod.MESSAGE);
                    if (c.gui.screen() == null || c.gui.screen() != TerminalChat.instance().screen()) throw new IllegalStateException("chat key opened " + c.gui.screen());
                    kit = TerminalChat.instance().screen();
                    painted = () -> TerminalChat.paintedClock;
                    at(clock = 0);
                    advance(1200);
                }
                case 37 -> {
                    var chat = TerminalChat.instance();
                    System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] chat %d messages, %d lines, full rewrap %.2f ms%n",
                        chat.messageCount(), chat.lineCount(), chat.rewrapNanos() / 1e6);
                    conversation(chat, 0);
                    // A real command through the client's chat path; its feedback carries a real item hover.
                    UiChat.send("/give @s diamond_sword[enchantments={sharpness:5,unbreaking:3,mending:1}]");
                    advance(1200);
                }
                case 38 -> { conversation(TerminalChat.instance(), 1); advance(800); }
                case 39 -> {
                    var chat = TerminalChat.instance();
                    int[] link = chat.newestItem(net.minecraft.world.item.Items.TRIDENT);
                    UiRect bounds = link == null ? null : chat.segmentBounds(link[0], link[1]);
                    if (bounds == null) throw new IllegalStateException("no item link on screen");
                    moveTo(c, bounds.x() + bounds.width() * .6, bounds.centerY());
                    at(clock + 100);
                    advance(900);
                }
                case 40 -> { c.getWindow().setWindowed(1600, 900); at(clock + 100); advance(500); }
                case 41 -> {
                    capture(c, "chat-open");
                    if (kit.diagnostics().performanceSnapshot().nativeItemCount() < 2) throw new IllegalStateException("item icons were not drawn: " + kit.diagnostics().performanceSnapshot().nativeItemCount());
                    moveTo(c, 1500, 120);
                    type("/t");
                    at(clock + 4200);
                    advance(1200);
                }
                case 42 -> { c.getWindow().setWindowed(1600, 900); at(clock + 100); advance(700); }
                case 43 -> {
                    capture(c, "chat-commands");
                    setDraft("");
                    allocations("before the live film");
                    at(clock + 1000);
                    double base = clock + 1000;
                    film = new Film("chat-live", LIVE_FRAMES, i -> live(c, i, base));
                }
                case 44 -> {
                    allocations("after the live film");
                    double base = clock + 1000, top = Math.max(0, TerminalChat.instance().lineCount() * TerminalChat.LH - logHeight());
                    film = new Film("chat-scroll", SCROLL_FRAMES, i -> {
                        kit.scrollTo("log", top - SCROLL_LINES * TerminalChat.LH * scrollCurve(i));
                        at(base + i * FRAME);
                    });
                }
                case 45 -> {
                    kit.scrollToEnd("log");
                    perfLimit = c.options.framerateLimit().get(); perfVsync = c.options.enableVsync().get();
                    c.options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
                    c.options.enableVsync().set(false);
                    kit.setValue("clock", null);
                    // Frames are counted by a HUD element, so the HUD shows while measuring.
                    if (c.gui.hud.isHidden()) c.gui.hud.toggle();
                    chatPerf = 0; chatPhase(c);
                }
                case 46 -> {
                    // Closed chat: the HUD shows the newest lines in the same style, then fades them like vanilla.
                    TerminalChat.closeOnSend = true;
                    c.gui.setScreen(null);
                    if (c.gui.hud.isHidden()) c.gui.hud.toggle();
                    UiChat.send("gg, logging off in 5");
                    advance(1500);
                }
                case 47 -> {
                    var hud = TerminalChat.instance().hud();
                    if (hud.snapshot().paints() == 0) throw new IllegalStateException("closed-chat HUD did not paint");
                    capture(c, "chat-hud");
                    painted = () -> GlassInventoryShowcase.paintedClock;
                    TerminalChat.instance().setEnabled(false);
                    c.options.inactivityFpsLimit().set(afk);
                    advance(600);
                }
                case 48 -> { c.disconnect(new TitleScreen(), false); advance(1500); }
                default -> {
                    if (c.level != null) return;
                    System.out.println("[ScreenshotTour] complete PASS");
                    done = true;
                    c.stop();
                }
            }
        } catch (Throwable error) {
            error.printStackTrace();
            System.out.println("[ScreenshotTour] complete FAIL " + error);
            done = true;
            c.stop();
        }
    }

    /** The highest loaded ground near spawn, looking toward the lowest, most open direction. */
    private void viewpoint(Minecraft c) {
        var level = c.level;
        var origin = c.player.blockPosition();
        int bestX = origin.getX(), bestZ = origin.getZ(), bestY = Integer.MIN_VALUE;
        for (int dx = -96; dx <= 96; dx += 4) for (int dz = -96; dz <= 96; dz += 4) {
            int x = origin.getX() + dx, z = origin.getZ() + dz;
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y > bestY && level.getBlockState(new net.minecraft.core.BlockPos(x, y - 1, z)).getFluidState().isEmpty()) {
                bestY = y; bestX = x; bestZ = z;
            }
        }
        float bestYaw = 0; double lowest = Double.MAX_VALUE;
        for (int angle = 0; angle < 360; angle += 15) {
            double rad = Math.toRadians(angle), sum = 0; int n = 0;
            for (int d = 24; d <= 72; d += 8) {
                int x = bestX + (int) Math.round(-Math.sin(rad) * d), z = bestZ + (int) Math.round(Math.cos(rad) * d);
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                sum += level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z); n++;
            }
            if (n > 0 && sum / n < lowest) { lowest = sum / n; bestYaw = angle; }
        }
        System.out.println("[ScreenshotTour] viewpoint " + bestX + " " + bestY + " " + bestZ + " yaw " + bestYaw + " ground ahead " + Math.round(lowest));
        command(c, "tp @s " + (bestX + .5) + " " + bestY + " " + (bestZ + .5) + " " + bestYaw + " 3");
    }

    private void command(Minecraft c, String command) {
        if (c.player != null) c.player.connection.sendCommand(command);
    }

    private String tab(String value) {
        // Tabs register each option as "<id>-<index>".
        return switch (value) { case "waypoints" -> "tabs-1"; case "settings" -> "tabs-2"; default -> "tabs-0"; };
    }

    private UiRect region(String id) {
        return kit.regionBounds(id).orElseThrow(() -> new IllegalStateException("no region " + id));
    }

    private void move(Minecraft c, String id) throws Exception { moveTo(c, region(id).centerX(), region(id).centerY()); }

    /** Moves the pointer to a point in the screen's layout units. */
    private void moveTo(Minecraft c, double x, double y) throws Exception {
        var window = c.getWindow();
        Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(c.mouseHandler, window.handle(), x / kit.layoutScale() * window.getScreenWidth() / window.getGuiScaledWidth(),
            y / kit.layoutScale() * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    /** Inventory slots the pointer loops through: along the hotbar, back along the storage row above, home again. */
    private static final int H = GlassInventoryShowcase.HOTBAR, S = GlassInventoryShowcase.STORAGE + 18;
    private static final int[] SWEEP = {H, H + 1, H + 2, H + 3, S + 3, S + 2, S + 1, S, H};

    /** Each leg eases over six frames and rests three; the last frames let the home slot settle as it began. */
    private FrameStep sweep(Minecraft c, double base) {
        return i -> {
            int leg = Math.min(i / 9, SWEEP.length - 1), into = i - leg * 9;
            UiRect from = region("slot" + SWEEP[leg]), to = region("slot" + SWEEP[Math.min(leg + 1, SWEEP.length - 1)]);
            float e = Math.min(1, into / 6F);
            e = e * e * (3 - 2 * e);
            moveTo(c, from.centerX() + (to.centerX() - from.centerX()) * e, from.centerY() + (to.centerY() - from.centerY()) * e);
            at(base + i * FRAME);
        };
    }

    private void at(double millis) { kit.setValue("clock", clock = millis); }

    /** Grabs the frame whose clock is on screen, then steps to the next one. */
    private void roll(Minecraft c) throws Exception {
        if (!Double.isNaN(shot)) {
            if (painted.getAsDouble() != shot) return;
            if (frame >= film.lead()) capture(c, film.name() + "/" + String.format("%03d", frame - film.lead()), 2);
            frame++;
        }
        if (frame == film.frames()) {
            System.out.println("[ScreenshotTour] " + film.name() + " " + (frame - film.lead()) + " frames");
            film = null; frame = 0; shot = Double.NaN;
            advance(500);
            return;
        }
        film.step().apply(frame);
        shot = clock;
    }

    private void click(Minecraft c, String id) throws Exception {
        move(c, id);
        Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
        button.setAccessible(true);
        var left = new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
        button.invoke(c.mouseHandler, c.getWindow().handle(), left, GLFW.GLFW_PRESS);
        button.invoke(c.mouseHandler, c.getWindow().handle(), left, GLFW.GLFW_RELEASE);
    }

    /** Opens a PaneOS window moved from its default place by {@code dx, dy} layout units. */
    private void open(String app, double dx, double dy) {
        kit.setValue("win:" + app + ":x", dx);
        kit.setValue("win:" + app + ":y", dy);
        PaneOsEvents.openApp(kit, app);
    }

    private void type(String text) {
        for (char ch : text.toCharArray()) kit.charTyped(new CharacterEvent(ch));
    }

    private void capture(Minecraft c, String name) { capture(c, name, 1); }

    /** {@code downscale} 2 keeps GIF frames at half the window's backing resolution. */
    private void capture(Minecraft c, String name, int downscale) {
        c.gui.hud.getChat().clearMessages(false);
        new java.io.File(c.gameDirectory, Screenshot.SCREENSHOT_DIR + "/" + name).getParentFile().mkdirs();
        Screenshot.grab(c.gameDirectory, name + ".png", c.gameRenderer.mainRenderTarget(), downscale, message -> { });
    }

    /** The F3 lookout: across the valley, low enough that the rangefinder finds the far slope. */
    private static final float F3_YAW = 300, F3_PITCH = 24;
    /** Frame-rate phases: the panel while turning and idle, vanilla's F3 and F3 off, three rounds, uncapped. */
    private static final String[] PHASES = {"panel turning", "panel idle", "vanilla F3", "F3 off"};
    private static final int ROUNDS = 3;
    private int perf = -1, perfLimit;
    private boolean perfVsync, measuring, spinning;
    private long spinAt;
    private net.minecraft.client.InactivityFpsLimit afk;
    private long phaseAt, frames0, nanos0, cost0, paints0;
    private final double[] fpsSum = new double[PHASES.length], costSum = new double[PHASES.length], paintSum = new double[PHASES.length];

    ScreenshotTour() {
        // Turning phases turn the camera every frame at 90 degrees a second, like a mouse would.
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.MISC_OVERLAYS,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("pane_demo", "tour_spin"), (graphics, delta) -> {
                long now = System.nanoTime();
                wheelFrames++;
                // Wheel-scroll phase: one notch every frame through the open chat's backlog, reversing every 1.5 s.
                if (wheeling && Minecraft.getInstance().gui.screen() instanceof UiScreen open) wheel(open, now);
                var player = Minecraft.getInstance().player;
                if (spinning && player != null) player.setYRot(player.getYRot() + (now - spinAt) / 1e9F * 90);
                spinAt = now;
            });
    }

    private void phase(Minecraft c) {
        String mode = PHASES[perf % PHASES.length];
        spinning = !mode.equals("panel idle");
        F3InstrumentPanel.instance().setEnabled(!mode.startsWith("vanilla"));
        c.debugEntries.setOverlayVisible(!mode.equals("F3 off"));
        phaseAt = System.nanoTime(); measuring = false;
    }

    /** Each phase settles for a second, then counts frames and the panel's raster + upload time for five. */
    private void measure(Minecraft c) {
        var panel = F3InstrumentPanel.instance();
        int mode = perf % PHASES.length;
        long now = System.nanoTime(), cost = 0, paints = 0;
        for (var hud : panel.huds()) { var s = hud.snapshot(); cost += s.totalRasterNanos() + s.totalUploadNanos(); paints += s.paints(); }
        if (!measuring && now - phaseAt >= 1_000_000_000L) {
            measuring = true; frames0 = panel.frames(); nanos0 = now; cost0 = cost; paints0 = paints;
        } else if (measuring && now - nanos0 >= 5_000_000_000L) {
            double seconds = (now - nanos0) / 1e9, frames = panel.frames() - frames0;
            double fps = frames / seconds, ms = (cost - cost0) / 1e6 / frames, rate = (paints - paints0) / seconds;
            fpsSum[mode] += fps; costSum[mode] += ms; paintSum[mode] += rate;
            System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] f3 perf %-13s %.0f fps, panel %.3f ms/frame, %.1f HUD paints/s%n", PHASES[mode], fps, ms, rate);
            if (mode < 2 && paints == paints0) for (var hud : panel.huds())
                System.out.println("[ScreenshotTour] WARN panel not painting: enabled=" + hud.enabled() + " visible=" + hud.visible() + " screen=" + c.gui.screen() + " " + hud.snapshot());
            if (++perf < PHASES.length * ROUNDS) { phase(c); return; }
            for (int i = 0; i < PHASES.length; i++)
                System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] f3 perf mean %-13s %.0f fps, panel %.3f ms/frame, %.1f HUD paints/s%n",
                    PHASES[i], fpsSum[i] / ROUNDS, costSum[i] / ROUNDS, paintSum[i] / ROUNDS);
            perf = -1; spinning = false;
            String[] names = {"scope", "heading", "position", "system", "target"};
            for (int i = 0; i < names.length; i++) {
                var s = panel.huds().get(i).snapshot();
                System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] f3 hud %-8s %5d paints, raster %.3f ms + upload %.3f ms per paint%n", names[i], s.paints(),
                    s.totalRasterNanos() / 1e6 / Math.max(1, s.paints()), s.totalUploadNanos() / 1e6 / Math.max(1, s.paints()));
            }
            F3InstrumentPanel.instance().setEnabled(true);
            c.debugEntries.setOverlayVisible(true);
            c.options.framerateLimit().set(perfLimit);
            c.options.enableVsync().set(perfVsync);
            advance(1000);
        }
    }

    // ---- Terminal chat ----

    private static final String[] PEOPLE = {"Juniper", "quartzfox", "Mossy", "kiwi_", "Ferro", "tidepool", "Bramble", "nyx"};
    private static final String[] SAYINGS = {
        "anyone up for the nether tonight?", "who took the last of the iron", "brb, creeper blew a hole in the wall",
        "the villagers finally restocked mending books", "is the end portal lit yet", "lol", "same", "nice",
        "can someone toss me some bread, I'm starving", "found a shipwreck off the coast, two maps inside",
        "the sorting system works now, put stuff in the top chest", "who keeps leaving the door open at spawn",
        "raid at the village, need help", "omw", "getting dark, heading back", "anyone have spare string?",
        "wither farm is done, don't go in without a totem", "I think there's a stronghold under the lake",
        "fixed the rail line, it goes all the way to the mesa now", "what's the seed again", "gg",
        "trading hall is finally finished, 14 librarians", "elytra acquired!!", "who wants to build the bridge with me"};
    private static final String[] EVENTS = {"%s joined the game", "%s left the game", "%s fell from a high place",
        "%s was slain by a Zombie", "%s has made the advancement [Stone Age]", "%s has made the advancement [Hot Stuff]",
        "%s drowned", "%s has made the advancement [We Need to Go Deeper]", "%s was blown up by a Creeper"};

    private static final net.minecraft.world.item.Item[] LOOT = {net.minecraft.world.item.Items.ELYTRA, net.minecraft.world.item.Items.TOTEM_OF_UNDYING,
        net.minecraft.world.item.Items.NETHERITE_INGOT, net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE, net.minecraft.world.item.Items.ENDER_PEARL,
        net.minecraft.world.item.Items.DIAMOND_PICKAXE, net.minecraft.world.item.Items.SHULKER_BOX, net.minecraft.world.item.Items.BEACON};
    private static final String[] OFFERS = {"anyone want a ", "found a ", "trading a ", "who dropped a "};

    /** Thousands of earlier messages over the last few hours, deterministic, so the scrollback is real work to scroll. */
    private static void backlog(TerminalChat chat, int count) {
        var random = new java.util.Random(7);
        var time = java.time.LocalTime.now().minusSeconds(2L * count);
        for (int i = 0; i < count; i++, time = time.plusSeconds(2)) {
            String who = PEOPLE[random.nextInt(PEOPLE.length)];
            int roll = random.nextInt(100);
            java.util.List<TerminalChat.Seg> body = roll < 4
                ? java.util.List.of(TerminalChat.text(OFFERS[random.nextInt(OFFERS.length)]), TerminalChat.item(stack(LOOT[random.nextInt(LOOT.length)])))
                : roll < 7 ? java.util.List.of(TerminalChat.text("meet at " + (random.nextInt(4000) - 2000) + " " + (40 + random.nextInt(60)) + " " + (random.nextInt(4000) - 2000)))
                : java.util.List.of(TerminalChat.text(SAYINGS[random.nextInt(SAYINGS.length)]));
            if (roll < 76) chat.add(TerminalChat.Kind.PLAYER, who, body, time);
            else if (roll < 94) chat.add(TerminalChat.Kind.SYSTEM, null, java.util.List.of(TerminalChat.text(String.format(EVENTS[random.nextInt(EVENTS.length)], who))), time);
            else chat.add(TerminalChat.Kind.SELF, "Sl0oth", body, time);
        }
    }

    private static net.minecraft.world.item.ItemStack stack(net.minecraft.world.item.Item item) { return new net.minecraft.world.item.ItemStack(item); }

    /** The conversation on screen in the stills: part 0 before the real /give, part 1 after its feedback. */
    private static void conversation(TerminalChat chat, int part) {
        var P = TerminalChat.Kind.PLAYER;
        if (part == 0) {
            chat.add(TerminalChat.Kind.SYSTEM, null, java.util.List.of(TerminalChat.text("Juniper joined the game")));
            chat.add(P, "Juniper", java.util.List.of(TerminalChat.text("evening! who's up for the ocean monument tonight?")));
            chat.add(P, "quartzfox", java.util.List.of(TerminalChat.text("me, once the iron farm is done")));
            chat.add(P, "quartzfox", java.util.List.of(TerminalChat.text("the golems keep spawning on the roof for some reason")));
            chat.add(TerminalChat.Kind.SYSTEM, null, java.util.List.of(TerminalChat.text("Mossy has made the advancement [Diamonds!]")));
            chat.add(P, "Mossy", java.util.List.of(TerminalChat.text("found a "), TerminalChat.item(stack(net.minecraft.world.item.Items.HEART_OF_THE_SEA)),
                TerminalChat.text("! base: -312 64 1180")));
            var trident = stack(net.minecraft.world.item.Items.TRIDENT);
            var enchantments = Minecraft.getInstance().level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            trident.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.IMPALING), 5);
            trident.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOYALTY), 3);
            trident.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 3);
            chat.add(TerminalChat.Kind.SELF, "Sl0oth", java.util.List.of(TerminalChat.text("perfect, that's a conduit. I'll bring potions and my "),
                TerminalChat.item(trident)));
        } else {
            chat.add(P, "Juniper", java.util.List.of(TerminalChat.text("@Sl0oth can you craft the conduit on the way? recipe: https://minecraft.wiki/w/Conduit")));
            chat.add(TerminalChat.Kind.SYSTEM, null, java.util.List.of(TerminalChat.text("quartzfox was slain by a Drowned")));
            chat.add(P, "quartzfox", java.util.List.of(TerminalChat.text("rip. my stuff is at 140 41 -2210 if anyone's close")));
        }
    }

    private static final int LIVE_FRAMES = 210, SCROLL_FRAMES = 170, SCROLL_LINES = 1400;
    private static final String TYPED = "omw, bringing night vision for everyone";

    /** Messages arrive, the player types a reply and sends it with Enter through the real chat path. */
    private void live(Minecraft c, int i, double base) {
        var chat = TerminalChat.instance();
        var P = TerminalChat.Kind.PLAYER;
        if (i == 14) chat.add(TerminalChat.Kind.SYSTEM, null, java.util.List.of(TerminalChat.text("kiwi_ joined the game")));
        if (i == 30) chat.add(P, "kiwi_", java.util.List.of(TerminalChat.text("hi all o/ what did I miss")));
        if (i == 52) chat.add(P, "Mossy", java.util.List.of(TerminalChat.text("monument raid, meet at the base. bring a "),
            TerminalChat.item(stack(net.minecraft.world.item.Items.MILK_BUCKET)), TerminalChat.text(" for the fatigue")));
        int typing = i - 72;
        if (typing >= 0 && typing % 2 == 0 && typing / 2 < TYPED.length()) kit.charTyped(new CharacterEvent(TYPED.charAt(typing / 2)));
        if (i == 72 + TYPED.length() * 2 + 12) kit.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
        if (i == 186) chat.add(P, "Juniper", java.util.List.of(TerminalChat.text("legend, see you there")));
        at(base + i * FRAME);
    }

    /** Up through the backlog and home again, easing at both ends, so the film loops. */
    private static double scrollCurve(int i) {
        int leg = 72, hold = 13;
        double t = i < leg ? i / (double) leg : i < leg + hold ? 1 : i < 2 * leg + hold ? 1 - (i - leg - hold) / (double) leg : 0;
        return t * t * t * (t * (6 * t - 15) + 10);
    }

    private void allocations(String when) {
        System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] chat %s: %d atlas allocations, %d row buffer allocations, %d row rasters, %d paints%n",
            when, kit.diagnostics().virtualAtlasAllocationCount(), kit.diagnostics().virtualRowBufferAllocationCount(), kit.diagnostics().virtualRowRasterCount(), kit.paintCount());
    }

    private float logHeight() { return kit.scrollViewport("log").map(UiRect::height).orElse(0F); }

    /** Clears the prompt the way a player would: select all, then backspace. */
    private void setDraft(String ignored) {
        kit.keyPressed(new KeyEvent(GLFW.GLFW_KEY_A, 0, GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER));
        kit.keyPressed(new KeyEvent(GLFW.GLFW_KEY_BACKSPACE, 0, 0));
    }

    /** Chat frame-rate phases: wheel-scrolling the backlog, open and idle, composing, closed, and vanilla's chat open. */
    private static final String[] CHAT_PHASES = {"scrolling", "open idle", "composing", "closed", "vanilla open"};
    private int chatPerf = -1;
    private boolean wheeling;
    private long wheelFrames, extractNanos, extractStart;
    private UiScreen chatScreen;
    private final java.util.Set<Object> timed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private void wheel(UiScreen open, long now) {
        var view = open.scrollViewport("log").orElse(null);
        if (view == null) return;
        double notch = (now - phaseAt) / 1_500_000_000L % 2 == 0 ? 1 : -1;
        open.mouseScrolled(view.centerX() / open.layoutScale(), view.centerY() / open.layoutScale(), 0, notch);
    }

    private void chatPhase(Minecraft c) {
        String mode = CHAT_PHASES[chatPerf % CHAT_PHASES.length];
        var chat = TerminalChat.instance();
        wheeling = mode.equals("scrolling");
        chat.setEnabled(!mode.startsWith("vanilla"));
        if (mode.equals("closed")) c.gui.setScreen(null);
        else if (mode.startsWith("vanilla")) c.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
        else if (c.gui.screen() == null || c.gui.screen() != chat.screen()) c.gui.openChatScreen(net.minecraft.client.gui.components.ChatComponent.ChatMethod.MESSAGE);
        var screen = c.gui.screen();
        if (screen instanceof UiScreen ui) {
            kit = ui;
            if (mode.equals("composing")) { if (kit.stringValue("draft", "").isEmpty()) type("on my way"); }
            else if (!kit.stringValue("draft", "").isEmpty()) setDraft("");
        }
        if (screen != null && timed.add(screen)) {
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.beforeExtract(screen).register((s, g, x, y, d) -> extractStart = System.nanoTime());
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, g, x, y, d) -> extractNanos += System.nanoTime() - extractStart);
        }
        chatScreen = screen instanceof UiScreen ui ? ui : null;
        phaseAt = System.nanoTime(); measuring = false;
    }

    private final double[] chatFps = new double[CHAT_PHASES.length], chatCost = new double[CHAT_PHASES.length],
        chatPaints = new double[CHAT_PHASES.length], chatRows = new double[CHAT_PHASES.length];
    private long rows0, pagePaints0, extract0;

    private void chatMeasure(Minecraft c) {
        int mode = chatPerf % CHAT_PHASES.length;
        long now = System.nanoTime();
        long rows = chatScreen == null ? 0 : chatScreen.diagnostics().virtualRowRasterCount();
        var hudStats = TerminalChat.instance().hud().snapshot();
        long pagePaints = chatScreen == null ? hudStats.paints() : chatScreen.paintCount();
        // With chat closed the cost is the HUD's own raster and upload.
        long spent = c.gui.screen() == null ? hudStats.totalRasterNanos() + hudStats.totalUploadNanos() : extractNanos;
        if (!measuring && now - phaseAt >= 1_000_000_000L) {
            measuring = true; frames0 = wheelFrames; nanos0 = now; rows0 = rows; pagePaints0 = pagePaints; extract0 = spent;
        } else if (measuring && now - nanos0 >= 4_000_000_000L) {
            double seconds = (now - nanos0) / 1e9, frames = wheelFrames - frames0;
            double fps = frames / seconds, ms = (spent - extract0) / 1e6 / Math.max(1, frames);
            double paints = (pagePaints - pagePaints0) / seconds, rowRate = (rows - rows0) / seconds;
            chatFps[mode] += fps; chatCost[mode] += ms; chatPaints[mode] += paints; chatRows[mode] += rowRate;
            System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] chat perf %-12s %.0f fps, screen %.3f ms/frame, %.1f paints/s, %.1f row rasters/s%n",
                CHAT_PHASES[mode], fps, ms, paints, rowRate);
            if (++chatPerf < CHAT_PHASES.length * ROUNDS) { chatPhase(c); return; }
            for (int i = 0; i < CHAT_PHASES.length; i++)
                System.out.printf(java.util.Locale.ROOT, "[ScreenshotTour] chat perf mean %-12s %.0f fps, screen %.3f ms/frame, %.1f paints/s, %.1f row rasters/s%n",
                    CHAT_PHASES[i], chatFps[i] / ROUNDS, chatCost[i] / ROUNDS, chatPaints[i] / ROUNDS, chatRows[i] / ROUNDS);
            chatPerf = -1; wheeling = false;
            var chat = TerminalChat.instance();
            chat.setEnabled(true);
            c.gui.openChatScreen(net.minecraft.client.gui.components.ChatComponent.ChatMethod.MESSAGE);
            kit = chat.screen();
            c.options.framerateLimit().set(perfLimit);
            c.options.enableVsync().set(perfVsync);
            advance(1000);
        }
    }

    private void advance(long millis) { stage++; deadline = System.nanoTime() + millis * 1_000_000; }
}
