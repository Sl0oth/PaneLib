package dev.pane.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Retained in-game HUD. Attach once on the client thread; update values only when their displayed
 * representation changes. World changes release textures and clear world values. A HUD takes no
 * input unless {@link #setInteractive} turns it on; then its buttons, toggles and sliders work while
 * the chat screen has freed the cursor.
 */
public final class UiHud implements AutoCloseable {
    /**
     * Minecraft's debug overlay (the F3 screen: its text columns and the charts drawn with it), for
     * {@link #replaceVanilla}. Fabric's {@code VanillaHudElements} has no ID for it because the game
     * draws it outside the HUD, over screens and toasts. Claim it and show your HUD while
     * {@code Minecraft.getInstance().debugEntries.isOverlayVisible()} to give F3 your own look.
     */
    public static final Identifier DEBUG_OVERLAY = Identifier.fromNamespaceAndPath("panelib", "debug_overlay");
    private long minecraftTextureRevision = UiCanvas.minecraftTextureRevision();
    private int width, height;
    private boolean scalesWithGui;
    private String editableName;
    private UiHudPlacement editableDefaults;
    private java.util.function.Consumer<UiHudPlacement> onMoved;
    private final UiTheme theme;
    private final UiPainter painter;
    private final NativeOverlayRenderer nativeOverlay;
    private final Map<String, NativeBounds> nativeSlots = new LinkedHashMap<>();
    private final UiHudNativeCache nativePlacement = new UiHudNativeCache();
    private final NativeTextRenderer nativeText = new NativeTextRenderer();
    private int nativeTextCount;
    private int nativeItemCount, nativeEntityCount;
    private final Map<String, Object> values = new HashMap<>();
    private final Map<String, UiAnimationClock.State> animations = new HashMap<>();
    private Set<Identifier> replacedVanillaElements = Set.of();
    private final UiHudPlacementResolver placement = new UiHudPlacementResolver();
    private UiRenderSettings renderSettings = UiRenderSettings.hud(), measuredSettings;
    private UiRasterQuality raster;
    private boolean enabled = true, visible = true, showOnScreens, animating, presentationAnimating, closed;
    private float motionScale, lastOpacity = -1;
    private final UiRepaintArea repaints = new UiRepaintArea();
    private Identifier id;
    private UiRetainedTexture surface;
    /** Pixels glass and blur read in the latest paint. */
    private List<java.awt.Rectangle> backdropReads = List.of();
    private long frames, paints, uploadedPixels, allocations, lastPaint, lastRasterNanos, lastUploadNanos;
    private long totalRasterNanos, totalUploadNanos, maximumRasterNanos;
    private UiRect lastBounds = new UiRect(0, 0, 0, 0);
    private java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> interactiveOn;
    private final UiHudInput input = new UiHudInput();
    private final Map<String, Runnable> actionHandlers = new HashMap<>();
    private java.util.function.BiConsumer<String, Object> onChange;

    /** A HUD {@code width} by {@code height} UI points painted by {@code painter}, without native Minecraft content. */
    public UiHud(int width, int height, UiTheme theme, UiPainter painter) {
        this(width, height, theme, painter, NativeOverlayRenderer.NONE);
    }

    /** Native content uses the same slot IDs/helpers as UiScreen and follows this HUD's lifecycle. */
    public UiHud(int width, int height, UiTheme theme, UiPainter painter, NativeOverlayRenderer nativeOverlay) {
        this.nativeOverlay = Objects.requireNonNull(nativeOverlay, "nativeOverlay");
        if (width < 1 || height < 1 || width > 1024 || height > 1024)
            throw new IllegalArgumentException("A HUD must be 1..1024 UI points on each axis");
        this.width = width; this.height = height;
        raster = new UiRasterQuality(width,height,0,0,1,0);
        this.theme = theme == null ? UiTheme.dark() : theme;
        this.painter = Objects.requireNonNull(painter, "painter");
        motionScale = this.theme.motionScale();
    }

    /** Registers this HUD under {@code id} so it draws every frame; returns this HUD. Call on the client thread. */
    public UiHud attach(Identifier id) {
        requireClientThread();
        if (closed || this.id != null) throw new IllegalStateException("HUD is closed or already attached");
        Registry.install();
        if (Registry.huds.containsKey(id)) throw new IllegalArgumentException("HUD id already attached: " + id);
        this.id = Objects.requireNonNull(id);
        Registry.huds.put(id, this);
        return this;
    }
    /**
     * Stores a value the painter reads. A changed value repaints on the next frame: the whole HUD, or
     * only the area the painter gave this key with {@link UiContext#repaintScope}.
     */
    public void setValue(String key, Object value) {
        requireClientThread();
        if (closed) return;
        if (!Objects.equals(values.put(key, value), value)) repaints.key(key);
    }
    /** The value stored under {@code key} by {@link #setValue} or by a control, or null. */
    public Object value(String key) { return values.get(key); }

    /**
     * Lets the HUD's buttons, toggles, checkboxes, steppers and sliders take the mouse while the chat
     * screen is open, the way players reach HUD widgets in other mods; the HUD stays drawn there.
     * Clicks that land on a control do not reach chat. Text fields, dropdowns and key bindings need a
     * {@link UiScreen}. A chat screen opened through {@link UiChat#replaceScreen} counts as chat.
     */
    public UiHud setInteractive(boolean value) {
        return setInteractive(value ? screen -> screen instanceof net.minecraft.client.gui.screens.ChatScreen
            || dev.pane.ui.internal.ChatScreenGate.opened(screen) : null);
    }
    /** Takes the mouse on the screens {@code screens} accepts, such as your own overlay screen; null takes none. */
    public UiHud setInteractive(java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> screens) {
        requireClientThread();
        interactiveOn = screens;
        if (screens == null && input.clear()) repaints.all();
        return this;
    }
    /** Whether {@link #setInteractive} is on. */
    public boolean interactive() { return interactiveOn != null; }
    /** Runs {@code handler} when a button or hit region with this action is clicked on an interactive HUD. */
    public UiHud onAction(String action, Runnable handler) {
        requireClientThread();
        actionHandlers.put(Objects.requireNonNull(action, "action"), Objects.requireNonNull(handler, "handler"));
        return this;
    }
    /** Receives the key and new value whenever a control on an interactive HUD changes one. */
    public UiHud onChange(java.util.function.BiConsumer<String, Object> listener) {
        requireClientThread();
        onChange = listener;
        return this;
    }

    private boolean takesInput(Minecraft client) {
        var screen = client.gui.screen();
        return interactiveOn != null && screen != null && visible && surface != null && interactiveOn.test(screen);
    }
    /** A GUI-pixel point in the HUD's own points, from where it was last drawn. */
    private float localX(double guiX) { return (float) ((guiX - lastBounds.x()) * width / Math.max(1e-3F, lastBounds.width())); }
    private float localY(double guiY) { return (float) ((guiY - lastBounds.y()) * height / Math.max(1e-3F, lastBounds.height())); }

    private void handle(UiHudInput.Result result) {
        if (result.repaint()) repaints.all();
        if (result.changedKey() != null && onChange != null) onChange.accept(result.changedKey(), values.get(result.changedKey()));
        if (result.action() != null) {
            Runnable handler = actionHandlers.get(result.action());
            if (handler != null) handler.run();
        }
    }
    /** A mouse press or release on a screen, in GUI pixels; returns whether this HUD took it. */
    boolean mouse(Minecraft client, double guiX, double guiY, int button, boolean down) {
        if (closed || button != 0 || !eligible(client) || !takesInput(client)) return false;
        var result = down ? input.press(localX(guiX), localY(guiY), values) : input.release(localX(guiX), localY(guiY), values);
        handle(result);
        return result.consumed();
    }

    /** Repaints on the next frame. */
    public void invalidate() { requireClientThread(); if (!closed) repaints.all(); }
    /** Whether the HUD is shown when enabled. */
    public boolean visible() { return visible; }
    /** Shows or hides the HUD without releasing what it replaces. */
    public void setVisible(boolean value) { requireClientThread(); visible = value; }
    /** Whether the HUD is enabled and not closed. */
    public boolean enabled() { return enabled && !closed; }
    /** Immediately deactivate rendering and replacement claims. Values and visible preference survive. */
    public void setEnabled(boolean value) {
        requireClientThread();
        if (closed || enabled == value) return;
        enabled = value;
        if (!value) { releaseSurface(); animations.clear(); animating = presentationAnimating = false; }
        repaints.all();
    }
    /**
     * Replace these Fabric HUD elements only while this attached HUD is presented. Calling again
     * replaces the declaration; no arguments releases every claim. No vanilla changes by default.
     * Hide retains claims through its exit fade; disable/close restores immediately. Other active
     * PaneLib owners may still claim the same element. Original callbacks are delegated to, never
     * reinstalled over another mod's later wrapper. Call only from client lifecycle code.
     * Takes Fabric's {@code VanillaHudElements} IDs and {@link #DEBUG_OVERLAY}.
     */
    public UiHud replaceVanilla(Identifier... elements) {
        requireClientThread();
        if (closed) throw new IllegalStateException("HUD is closed");
        Objects.requireNonNull(elements, "elements");
        Set<Identifier> next = new LinkedHashSet<>();
        for (Identifier element : elements) next.add(Objects.requireNonNull(element, "element"));
        Registry.replacements.replace(this, next, this::replacementActive);
        replacedVanillaElements = Collections.unmodifiableSet(next);
        return this;
    }
    /** Vanilla HUD elements this HUD hides while it shows. */
    public Set<Identifier> replacedVanillaElements() { return replacedVanillaElements; }

    private boolean eligible(Minecraft client) {
        return !closed && enabled && id != null && client.level != null && client.player != null
            && !client.gui.hud.isHidden() && (showOnScreens || client.gui.screen() == null
                || interactiveOn != null && interactiveOn.test(client.gui.screen()));
    }
    private boolean replacementActive() {
        if (!eligible(Minecraft.getInstance())) return false;
        if (visible) return true;
        // The vanilla callbacks may run before our renderer. Evaluate the same visibility track
        // here so restoration does not depend on last frame's texture or callback ordering.
        return surface != null && visibilityOpacity(System.nanoTime()) > 0;
    }
    private float visibilityOpacity(long now) {
        return new UiAnimationClock(animations, now, motionScale)
            .value("\0hud:visible", 0, visible ? 1 : 0, 220, 0, UiEasing.EASE_OUT);
    }
    /**
     * Changes the HUD's size in UI points (GUI pixels when it {@linkplain #setScalesWithGui scales
     * with the GUI}), such as a label whose text grew. Repaints on the next frame; an unchanged size
     * does nothing.
     */
    public void setSize(int width, int height) {
        requireClientThread();
        if (width < 1 || height < 1 || width > 1024 || height > 1024)
            throw new IllegalArgumentException("A HUD must be 1..1024 UI points on each axis");
        if (closed || width == this.width && height == this.height) return;
        this.width = width; this.height = height;
        repaints.all();
    }
    /** Width in UI points, or GUI pixels when it scales with the GUI. */
    public int width() { return width; }
    /** Height in UI points, or GUI pixels when it scales with the GUI. */
    public int height() { return height; }

    /**
     * With {@code true}, the size, margins and offsets are Minecraft GUI pixels, so the HUD grows and
     * shrinks with the GUI Scale option like vanilla's own HUD. The default, {@code false}, keeps
     * the same physical size at every GUI scale. Pixels stay sharp either way.
     */
    public void setScalesWithGui(boolean value) {
        requireClientThread();
        if (scalesWithGui == value) return;
        scalesWithGui = value; repaints.all();
    }
    /** Whether the size and placement are in GUI pixels; see {@link #setScalesWithGui}. */
    public boolean scalesWithGui() { return scalesWithGui; }

    /**
     * Lets players move this HUD in {@link UiHudEditor}, where it shows as {@code name}. When the
     * editor closes, {@code onMoved} receives the new placement so you can save it; Reset in the
     * editor goes back to {@code defaults}. Passing a null name makes the HUD fixed again.
     */
    public void setEditable(String name, UiHudPlacement defaults, java.util.function.Consumer<UiHudPlacement> onMoved) {
        requireClientThread();
        if (name == null) { editableName = null; editableDefaults = null; this.onMoved = null; return; }
        editableName = name;
        editableDefaults = Objects.requireNonNull(defaults, "defaults");
        this.onMoved = Objects.requireNonNull(onMoved, "onMoved");
    }
    /** The name shown in the HUD editor, or null when players can't move this HUD. */
    public String editableName() { return editableName; }

    UiHudPlacement editableDefaults() { return editableDefaults; }
    boolean showsOnScreens() { return showOnScreens; }
    float motionScale() { return motionScale; }
    void moved(UiHudPlacement placement) { if (onMoved != null) onMoved.accept(placement); }
    /** Where the HUD was last drawn, in GUI pixels; empty before its first frame. */
    UiRect lastBounds() { return lastBounds; }
    /** GUI pixels per placement unit: 1 when it scales with the GUI, else the GUI pixels in one point. */
    static float unitsPerGui(Minecraft client, boolean scalesWithGui) {
        if (scalesWithGui) return 1;
        float dpi = Math.max(1, (float) client.getWindow().getWidth() / client.getWindow().getScreenWidth());
        return (float) client.getWindow().getGuiScale() / dpi;
    }
    /** Attached HUDs in attach order, for the editor. */
    static List<UiHud> attached() { return List.copyOf(Registry.huds.values()); }
    /** Whether the HUD would draw this frame, given a world and the screen rules. */
    boolean presented() { return eligible(Minecraft.getInstance()) && visible; }

    /** Set fixed placement and remove any responsive policy. Position-only changes reuse pixels. */
    public void setPlacement(UiHudPlacement value) { requireClientThread(); placement.setPlacement(value); }
    /** Fixed or most recently resolved placement; before first policy resolution, the prior value. */
    public UiHudPlacement placement() { return placement.placement(); }
    /**
     * Install/refresh responsive placement. Resolves on the next visible frame, then only when
     * logical viewport dimensions change. Reinstall after changing captured settings. Position-only
     * changes reuse pixels; size changes update resolution within budget. setPlacement restores fixed placement.
     */
    public void setPlacementPolicy(UiHudPlacementPolicy policy) { requireClientThread(); placement.setPolicy(policy); }
    /** Per-widget raster ceilings. Resolution follows effective displayed scale within this budget. */
    public void setRenderSettings(UiRenderSettings settings) { requireClientThread(); renderSettings=Objects.requireNonNull(settings); }
    /** The raster ceilings this HUD paints within. */
    public UiRenderSettings renderSettings() { return renderSettings; }
    /** Latest displayed target and retained raster dimensions; pixel dimensions are zero without a surface. */
    public UiRasterQuality rasterQuality() { return raster; }
    /** Bytes in one retained RGBA raster; CPU/GPU copies and layer scratch buffers are additional. */
    public long rasterBytes() { return (long)raster.pixelWidth()*raster.pixelHeight()*4; }
    /** Whether the HUD stays drawn while a screen is open. */
    public void setShowOnScreens(boolean value) { requireClientThread(); showOnScreens = value; }
    /** Scales this HUD's animation durations, from 0 (none) to 2. */
    public void setMotionScale(float value) {
        requireClientThread();
        if (Float.isFinite(value)) { motionScale = Math.max(0, Math.min(2, value)); repaints.all(); }
    }
    /** Counters and timings since the HUD was created. Diagnostics. */
    public Snapshot snapshot() {
        return new Snapshot(frames, paints, uploadedPixels, allocations, surface != null, animating || presentationAnimating,
            lastBounds, lastRasterNanos, lastUploadNanos, totalRasterNanos, totalUploadNanos, maximumRasterNanos);
    }
    /** Frames drawn, paints, pixels uploaded, allocations, whether a surface exists or animation runs, the drawn bounds, and raster and upload timings. */
    public record Snapshot(long frames, long paints, long uploadedPixels, long allocations, boolean hasSurface,
                           boolean animating, UiRect bounds, long lastRasterNanos, long lastUploadNanos,
                           long totalRasterNanos, long totalUploadNanos, long maximumRasterNanos) { }

    /** Native submissions in the latest visible frame; zero while suppressed or closed. */
    public int nativeItemCount() { return nativeItemCount; }
    /** Native entity submissions in the latest visible frame; zero while suppressed or closed. */
    public int nativeEntityCount() { return nativeEntityCount; }
    /** Native slot-coordinate rebuilds; unchanged presented frames reuse the mapping. */
    public long nativePlacementCount() { return nativePlacement.builds(); }
    /** Native text submissions in the latest visible frame, not glyph count. */
    public int nativeTextCount() { return nativeTextCount; }
    /** Cumulative native line measurements; stable labels reuse cached layout. */
    public long nativeTextLayoutCount() { return nativeText.layouts(); }
    private void clearNativeCounts() { nativeItemCount = nativeEntityCount = nativeTextCount = 0; }

    private void extract(GuiGraphicsExtractor graphics) {
        clearNativeCounts();
        Minecraft client = Minecraft.getInstance();
        if (!eligible(client)) return;
        long revision = UiCanvas.minecraftTextureRevision();
        if (minecraftTextureRevision != revision) {
            minecraftTextureRevision = revision;
            repaints.all();
        }
        long now = System.nanoTime();
        frames++;
        var clock = new UiAnimationClock(animations, now, motionScale);
        float opacity = clock.value("\0hud:visible", 0, visible ? 1 : 0, 220, 0, UiEasing.EASE_OUT);
        if (opacity <= 0 && !visible) { releaseSurface(); presentationAnimating = false; return; }
        float pointsPerGui = unitsPerGui(client, scalesWithGui);
        UiHudPlacement resolved = placement.resolve(graphics.guiWidth() * pointsPerGui, graphics.guiHeight() * pointsPerGui);
        UiRect target = resolved.bounds(graphics.guiWidth(), graphics.guiHeight(), width, height, pointsPerGui);
        float desired = (float)Math.max(target.width()*client.getWindow().getGuiScale()/width,
            target.height()*client.getWindow().getGuiScale()/height);
        UiRasterQuality nextRaster=raster;
        if(surface==null||desired!=raster.desiredScale()||!renderSettings.equals(measuredSettings))
            nextRaster=UiHudRaster.resolve(width,height,desired,renderSettings);
        int pixelWidth=nextRaster.pixelWidth(),pixelHeight=nextRaster.pixelHeight();
        if (surface == null || !surface.matches(pixelWidth, pixelHeight)) {
            releaseSurface();
            surface = new UiRetainedTexture("pane-hud", pixelWidth, pixelHeight);
            repaints.all(); allocations++;
        }
        raster=nextRaster;measuredSettings=renderSettings;
        // The pointer is read once a frame: hover follows it and a held slider follows a drag.
        if (takesInput(client)) handle(input.move(localX(client.mouseHandler.getScaledXPos(client.getWindow())),
            localY(client.mouseHandler.getScaledYPos(client.getWindow())), values));
        else if (input.clear()) repaints.all();
        // Showing and hiding fades the finished texture on the GPU; only changed content repaints.
        repaints.advance(now, lastPaint, UiFrameRate.intervalNanos(renderSettings.maximumFrameRate(), now));
        if (repaints.pending()) paint(now);
        lastOpacity = opacity;
        float x = Math.max(0, Math.min(graphics.guiWidth() - target.width(), clock.value("\0hud:x", target.x(), 320, UiEasing.SPRING)));
        float y = Math.max(0, Math.min(graphics.guiHeight() - target.height(), clock.value("\0hud:y", target.y(), 320, UiEasing.SPRING)));
        presentationAnimating = clock.active();
        lastBounds = new UiRect(x, y, target.width(), target.height());
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y + (1 - opacity) * 6 / pointsPerGui);
        graphics.pose().scale(target.width() / width, target.height() / height);
        ((dev.pane.mixin.GuiGraphicsBlitInvoker) graphics).panelib$innerBlit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
            surface.view(), sampler, 0, 0, width, height, 0, 1, 0, 1,
            Math.round(Math.max(0, Math.min(1, opacity)) * 255) << 24 | 0xFFFFFF);
        graphics.pose().popMatrix();
        if (nativeOverlay != NativeOverlayRenderer.NONE && !nativeSlots.isEmpty()) {
            double guiScale = client.getWindow().getGuiScale();
            UiRect presented = new UiRect(x, y + (1 - opacity) * 6 / pointsPerGui, target.width(), target.height());
            Map<String, NativeBounds> slots = nativePlacement.resolve(nativeSlots, presented, width, height, guiScale);
            var context = new NativeOverlayContext(graphics, "hud", slots, guiScale,
                (int) client.mouseHandler.getScaledXPos(client.getWindow()),
                (int) client.mouseHandler.getScaledYPos(client.getWindow()), client.gui.screen() != null, nativeText);
            graphics.nextStratum();
            graphics.enableScissor((int) Math.floor(presented.x()), (int) Math.floor(presented.y()),
                (int) Math.ceil(presented.right()), (int) Math.ceil(presented.bottom()));
            try {
                dev.pane.ui.internal.NativeOpacity.with(lastOpacity, () -> nativeOverlay.render(context));
            } finally { graphics.disableScissor(); }
            nativeItemCount = context.renderedItemCount();
            nativeEntityCount = context.renderedEntityCount();
            nativeTextCount = context.renderedTextCount();
        }
    }

    private void paint(long now) {
        long started = System.nanoTime();
        var image = surface.image;
        double scaleX = image.getWidth() / (double) width, scaleY = image.getHeight() / (double) height;
        UiRect region = repaints.take(width, height);
        // Glass reads the pixels around it, so an area that touches some grows to cover what it reads.
        if (region != null) region = UiGlassCache.cover(region, backdropReads, scaleX, scaleY);
        var pixels = region == null ? null : UiRetainedTexture.PixelRect.of(region, scaleX, scaleY, image.getWidth(), image.getHeight());
        if (pixels == null) surface.clear();
        else surface.clear(pixels);
        var graphics = image.createGraphics();
        var clock = new UiAnimationClock(animations, now, motionScale);
        var nextSlots = new LinkedHashMap<String, NativeBounds>();
        var hits = new ArrayList<UiHitRegion>();
        var animationBounds = new HashMap<String, UiRect>();
        var interactions = new UiInteractionState();
        try {
            if (pixels != null) graphics.clipRect(pixels.x(), pixels.y(), pixels.width(), pixels.height());
            graphics.scale(scaleX, scaleY);
            UiCanvas canvas = new UiCanvas(graphics, image);
            canvas.backdropReads = new ArrayList<>();
            var context = new UiContext(canvas, theme, width, height, theme.accent(), new UiRect(0, 0, width, height),
                input.hovered(), input.pressed(), 1, 1, false, (int) paints, values, hits, nextSlots,
                new LinkedHashMap<>(), animationBounds, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new UiTextInputState(null, 0, 0), new ArrayList<>(), new ArrayList<>(), clock, 1, null).withInteractions(interactions);
            painter.paint(context);
            backdropReads = List.copyOf(canvas.backdropReads);
        } finally { graphics.dispose(); }
        input.painted(hits);
        if(!nativeSlots.equals(nextSlots)) {
            nativeSlots.clear(); nativeSlots.putAll(nextSlots);nativePlacement.clear();
        }
        animating = clock.active();
        repaints.painted(now, region, interactions.live, animationBounds, clock.activeIds());
        lastRasterNanos = System.nanoTime() - started;
        long uploadStarted = System.nanoTime();
        uploadedPixels += pixels == null ? surface.upload() : surface.upload(pixels);
        lastUploadNanos = System.nanoTime() - uploadStarted;
        totalRasterNanos += lastRasterNanos; totalUploadNanos += lastUploadNanos;
        maximumRasterNanos = Math.max(maximumRasterNanos, lastRasterNanos);
        paints++; lastPaint = now;
    }

    private void worldChanged() {
        input.clear();
        releaseSurface(); values.clear(); animations.clear(); animating = presentationAnimating = false; repaints.all();
    }
    private void releaseSurface() {
        if (surface != null) surface.close();
        surface = null; nativeSlots.clear(); nativePlacement.clear(); nativeText.clear(); clearNativeCounts(); lastOpacity = -1;
        if(raster.pixelWidth()!=0)raster=new UiRasterQuality(width,height,0,0,raster.desiredScale(),0);
    }
    @Override public void close() {
        requireClientThread();
        if (closed) return;
        closed = true;
        Registry.replacements.remove(this);
        replacedVanillaElements = Set.of();
        if (id != null) Registry.huds.remove(id, this);
        releaseSurface(); values.clear(); animations.clear();
    }
    private static void requireClientThread() {
        Minecraft client = Minecraft.getInstance();
        if (client != null && !client.isSameThread() && !RenderSystem.isOnRenderThread()) throw new IllegalStateException("HUD updates belong on the Minecraft client thread");
    }

    private static final class Registry {
        static final Map<Identifier, UiHud> huds = new LinkedHashMap<>();
        static final UiHudReplacements replacements = new UiHudReplacements((element, wrapper) -> {
            // The debug overlay isn't a Fabric HUD element; PaneLib's own mixin asks the claims instead.
            if (!DEBUG_OVERLAY.equals(element)) HudElementRegistry.replaceElement(element, wrapper);
        });
        static { dev.pane.ui.internal.DebugOverlayGate.install(() -> replacements.active(DEBUG_OVERLAY)); }
        static boolean installed;
        static Object world;
        /** The HUD drawn last is on top, so it is asked first. */
        static boolean mouse(Minecraft client, double x, double y, int button, boolean down) {
            var ordered = new ArrayList<>(huds.values());
            for (int i = ordered.size() - 1; i >= 0; i--) if (ordered.get(i).mouse(client, x, y, button, down)) return true;
            return false;
        }
        static void install() {
            if (installed) return;
            installed = true;
            HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("panelib", "retained_huds"), (graphics, delta) -> {
                    for (UiHud hud : huds.values()) hud.extract(graphics);
                });
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((shown, event) ->
                    !mouse(client, event.x(), event.y(), event.button(), true));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseRelease(screen).register((shown, event) ->
                    !mouse(client, event.x(), event.y(), event.button(), false));
            });
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                for (UiHud hud : huds.values()) {
                    if (!hud.eligible(client)) hud.clearNativeCounts();
                }
                if (world == client.level) return;
                world = client.level;
                for (UiHud hud : huds.values()) hud.worldChanged();
            });
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
                for (UiHud hud : huds.values()) hud.worldChanged();
                huds.clear(); replacements.clear(); world = null;
            });
        }
    }
}
