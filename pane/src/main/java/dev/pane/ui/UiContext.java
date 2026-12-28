package dev.pane.ui;

import java.awt.Font;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.BiConsumer;

/** Drawing, state, hit testing, and native-overlay registration for one page paint. */
public final class UiContext {
    static final String INTERNAL_ACTION_PREFIX = "\u0000pane:";
    /**
     * Colour role of a default button: the accent, a raised neutral, no background, or a destructive red.
     * This picks one of Pane's four built-in looks; {@link UiButtonStyle} is the separate, fully custom recipe.
     */
    public enum ButtonStyle {
        /** Filled with the page accent. */
        PRIMARY,
        /** A raised neutral surface. */
        SECONDARY,
        /** No background until hovered. */
        GHOST,
        /** A dark red fill, for destructive actions. */
        DANGER
    }
    /** Corner shape of a default button, from square corners to a full pill. */
    public enum Shape {
        /** Nearly square corners, two units. */
        SQUARE,
        /** The theme's small radius. */
        ROUNDED,
        /** The theme's medium radius. */
        SOFT,
        /** Fully rounded ends. */
        PILL
    }

    private static final UiButtonStyle DEFAULT_BUTTON_STYLE = UiButtonStyle.builder().build();

    /** The document's style for a control drawn without one, or Pane's own. */
    private UiButtonStyle buttonStyle() { return interactions.buttonStyle == null ? DEFAULT_BUTTON_STYLE : interactions.buttonStyle; }
    private UiInputStyle inputStyle() { return interactions.inputStyle == null ? UiInputStyle.defaults() : interactions.inputStyle; }
    private UiMenuStyle menuStyle() { return interactions.menuStyle == null ? UiMenuStyle.defaults() : interactions.menuStyle; }

    private UiInteractionState interactions = new UiInteractionState();
    private UiRect focusClip;
    private java.awt.Shape affineFocusClip;
    /** Local-to-document mapping inside affine groups (after this context's offset); null when only translated. */
    private java.awt.geom.AffineTransform documentMatrix;
    private final UiCanvas canvas;
    private final UiTheme theme;
    private final int width;
    private final int height;
    private final int accent;
    private final UiRect content;
    private final String hoveredId;
    private final String pressedId;
    private final float motion;
    private final float interactionMotion;
    private final boolean animating;
    private final int paintCount;
    private final Map<String, Object> state;
    private final List<UiHitRegion> hitRegions;
    private final Map<String, NativeBounds> nativeBounds;
    private final Map<String, UiRect> nativeOverlayLayers;
    private final Map<String, UiRect> animationBounds;
    private final List<UiScrollRegion> scrollRegions;
    private final List<UiInputRegion> inputRegions;
    private final List<UiTooltip> tooltips;
    private final List<UiMenu> menus;
    private final List<UiDialogRequest> dialogs;
    private final UiTextInputState textInput;
    private final UiAnimationClock animationClock;
    private final double nativeScale;
    private final float offsetX;
    private final float offsetY;
    private final UiRect inputClip;
    private final List<UiVirtualListRequest> virtualLists;

    UiContext(UiCanvas canvas, UiTheme theme, int width, int height, int accent, UiRect content,
              String hoveredId, String pressedId, float motion, float interactionMotion,
              boolean animating, int paintCount, Map<String, Object> state, List<UiHitRegion> hitRegions,
              Map<String, NativeBounds> nativeBounds, Map<String, UiRect> nativeOverlayLayers,
              Map<String, UiRect> animationBounds,
              List<UiScrollRegion> scrollRegions,
              List<UiInputRegion> inputRegions, List<UiTooltip> tooltips, UiTextInputState textInput,
              List<UiMenu> menus, List<UiDialogRequest> dialogs, UiAnimationClock animationClock,
              double nativeScale, List<UiVirtualListRequest> virtualLists) {
        this(canvas, theme, width, height, accent, content, hoveredId, pressedId, motion, interactionMotion,
            animating, paintCount, state, hitRegions, nativeBounds, nativeOverlayLayers, animationBounds, scrollRegions, inputRegions, textInput,
            tooltips, menus, dialogs, animationClock, nativeScale, 0, 0, null, virtualLists);
    }

    UiContext(UiCanvas canvas, UiTheme theme, int width, int height, int accent, UiRect content,
                      String hoveredId, String pressedId, float motion, float interactionMotion,
                      boolean animating, int paintCount, Map<String, Object> state, List<UiHitRegion> hitRegions,
                      Map<String, NativeBounds> nativeBounds, Map<String, UiRect> nativeOverlayLayers,
                      Map<String, UiRect> animationBounds,
                      List<UiScrollRegion> scrollRegions,
                      List<UiInputRegion> inputRegions, UiTextInputState textInput, List<UiTooltip> tooltips,
                      List<UiMenu> menus, List<UiDialogRequest> dialogs, UiAnimationClock animationClock,
                      double nativeScale,
                      float offsetX, float offsetY, UiRect inputClip,
                      List<UiVirtualListRequest> virtualLists) {
        this.canvas = canvas;
        this.theme = theme;
        this.width = width;
        this.height = height;
        this.accent = accent;
        this.content = content;
        this.hoveredId = hoveredId;
        this.pressedId = pressedId;
        this.motion = motion;
        this.interactionMotion = interactionMotion;
        this.animating = animating;
        this.paintCount = paintCount;
        this.state = state;
        this.hitRegions = hitRegions;
        this.nativeBounds = nativeBounds;
        this.nativeOverlayLayers = nativeOverlayLayers;
        this.animationBounds = animationBounds;
        this.scrollRegions = scrollRegions;
        this.inputRegions = inputRegions;
        this.tooltips = tooltips;
        this.menus = menus;
        this.dialogs = dialogs;
        this.textInput = textInput;
        this.animationClock = animationClock;
        this.nativeScale = nativeScale;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.inputClip = inputClip;
        this.virtualLists = virtualLists;
    }

    UiContext withInteractions(UiInteractionState shared) { interactions = shared; return this; }

    /** Child sharing every output list and the retained interaction/focus state. */
    private UiContext derive(UiCanvas canvas, UiRect content, float offsetX, float offsetY, UiRect inputClip,
                             List<UiVirtualListRequest> virtualLists) {
        var child = new UiContext(canvas, theme, width, height, accent, content, hoveredId, pressedId,
            motion, interactionMotion, animating, paintCount, state, hitRegions, nativeBounds, nativeOverlayLayers, animationBounds, scrollRegions,
            inputRegions, textInput, tooltips, menus, dialogs, animationClock, nativeScale,
            offsetX, offsetY, inputClip, virtualLists);
        child.interactions = interactions; child.focusClip = focusClip; child.affineFocusClip = affineFocusClip;
        child.documentMatrix = documentMatrix;
        return child;
    }

    /** Same drawing surface and state, re-aimed at a different content rectangle. */
    UiContext withContent(UiRect newContent) {
        return derive(canvas, newContent, offsetX, offsetY, inputClip, virtualLists);
    }

    /** The canvas this context paints on. */
    public UiCanvas canvas() { return canvas; }
    /** The document theme. */
    public UiTheme theme() { return theme; }
    /** Width of the whole page in layout units. */
    public int width() { return width; }
    /** Height of the whole page in layout units. */
    public int height() { return height; }
    /** Accent colour of the current page, as ARGB. */
    public int accent() { return accent; }
    /** The page content area the shell left for this painter, in layout units. */
    public UiRect content() { return content; }
    /** Left edge of {@link #content()}. */
    public float contentX() { return content.x(); }
    /** Top edge of {@link #content()}. */
    public float contentY() { return content.y(); }
    /** Width of {@link #content()}. */
    public float contentWidth() { return content.width(); }
    /** Height of {@link #content()}. */
    public float contentHeight() { return content.height(); }

    /**
     * Eased 0..1 progress of the current <em>page</em> transition, or 1 when none is running.
     * Use this for entrance motion. It deliberately does not restart on hover, so pointing at
     * a control cannot replay a page-level animation. A page that never reads it is painted once
     * when it opens, rather than on every frame of the transition.
     */
    public float motion() {
        interactions.live.motionRead = true;
        return motion;
    }

    /**
     * Eased 0..1 progress of the current hover or press transition. Use this for control-level
     * feedback such as hover tints.
     */
    /** Progress of the current hover or press animation. A paint that reads it repaints with every hover and press. */
    public float interactionMotion() {
        interactions.live.interactionMotionRead = true;
        return interactionMotion;
    }

    /** True while a finite animation is still scheduling repaints. */
    public boolean animating() {
        if (animating) interactions.live.motionRead = true;
        return animating || animationClock != null && animationClock.active();
    }

    /** How many times this screen has rasterized its surface. A diagnostic, not a frame count. */
    public int paintCount() { return paintCount; }

    /**
     * Sets what Minecraft's narrator says about control {@code id}, replacing the description a
     * built-in control gives itself. Use it for controls without words of their own, such as icon
     * buttons and switches, and for hit areas painted by hand. Call it on every paint, like the control.
     * <p><b>Experimental</b>, like {@link UiNarration}.
     */
    public void narration(String id, UiNarration narration) {
        if (id == null || narration == null) return;
        interactions.live.namedNarrations.put(id, narration);
    }

    private void describe(String id, UiNarration.Role role, String label, String state) {
        if (id != null) interactions.live.narrations.put(id, UiNarration.of(role, label, state));
    }

    /** Give a form control its visible label while keeping its current state and role. */
    void formLabel(String id, String label) {
        UiNarration n = interactions.live.narrations.get(id);
        if (n != null && label != null && !label.isBlank()) {
            interactions.live.narrations.put(id, new UiNarration(n.role(), label, n.state(), n.position(), n.count()));
        }
    }

    private static String onOff(boolean on) { return on ? "on" : "off"; }

    /** Whether the pointer is over control {@code id}. Reading it ties that control's pixels to its hover, so its hover changes repaint it. */
    public boolean hovered(String id) {
        if (id == null) return false;
        interactions.live.interactionReads.add(id);
        return id.equals(hoveredId);
    }

    /** Whether control {@code id} is being pressed. Reading it ties that control's pixels to its press, so a press repaints it. */
    public boolean pressed(String id) {
        if (id == null) return false;
        interactions.live.interactionReads.add(id);
        return id.equals(pressedId);
    }
    /** True when this control has keyboard focus. */
    public boolean focused(String id) { return textInput != null && textInput.focused(id); }

    /**
     * Smoothly approaches {@code target} and schedules repaints only until the transition ends.
     * Reuse a stable id on every paint. The first value is adopted immediately; later target
     * changes animate from the value currently on screen.
     * State is retained while the id is painted or belongs to a retained virtual row.
     */
    public float animate(String id, float target, int durationMillis, UiEasing easing) {
        return animationClock == null ? target : animationClock.value(id, target, durationMillis, easing);
    }

    /**
     * Smooth shortest-path angular motion (degrees), normalized to [0, 360). Suitable for a
     * scrolling compass: 359 to 1 crosses north instead of spinning backward through 358 degrees.
     * Uses the same finite motion clock and reduced-motion policy as animate.
     */
    public float animateAngle(String id, float targetDegrees, int durationMillis, UiEasing easing) {
        if (!Float.isFinite(targetDegrees)) throw new IllegalArgumentException("Angle must be finite");
        return animationClock == null ? ((targetDegrees % 360) + 360) % 360
            : animationClock.angle(id, targetDegrees, durationMillis, easing);
    }

    /** Initial entrance plus delayed/staggered start. Later interruptions retarget without delay.
     * An id removed from the page or an evicted virtual row starts a fresh entrance when reintroduced. */
    public float animateFrom(String id, float initial, float target, int durationMillis, int delayMillis,
                             UiEasing easing, UiRect repaintBounds) {
        registerAnimationBounds(id, repaintBounds);
        return animationClock == null ? target : animationClock.value(id, initial, target, durationMillis, delayMillis, easing);
    }

    /** Plays sequential scalar keyframes; change revision to replay, continuing from the sampled value.
     * State belongs to painted controls/retained rows; reintroducing an evicted id starts fresh even at the same revision. */
    public float sequence(String id, long revision, UiTimeline timeline, UiRect repaintBounds) {
        if (timeline == null) throw new IllegalArgumentException("Timeline is required");
        registerAnimationBounds(id, repaintBounds);
        return animationClock == null ? timeline.endValue() : animationClock.sequence(id, revision, timeline);
    }

    /**
     * Transforms a group and its exact hit polygons. Buttons, sliders, text fields and text areas work
     * inside, with the pointer mapped into the group. Scroll viewports and native overlays belong
     * outside affine groups; use withTranslation there.
     * Compose with withLayer for one group opacity rather than per-operation opacity.
     */
    public void withTransform(UiTransform transform, float pivotX, float pivotY, Consumer<UiContext> painter) {
        transformed(transform, pivotX, pivotY, painter, true);
    }

    /**
     * Paints any group through a transform for an entrance, exit or minimize effect: text editors,
     * sliders and scroll viewports included, exactly as they look untransformed. Unlike
     * {@link #withTransform} nothing inside takes pointer or keyboard input while presented, and
     * native slots are hidden; paint the group normally once the transition settles.
     */
    public void withPresentation(UiTransform transform, float pivotX, float pivotY, Consumer<UiContext> painter) {
        transformed(transform, pivotX, pivotY, painter, false);
    }

    private void transformed(UiTransform transform, float pivotX, float pivotY, Consumer<UiContext> painter, boolean interactive) {
        if (transform == null || painter == null || transform.opacity() <= 0) return;
        var hits = new java.util.ArrayList<UiHitRegion>();
        var natives = new java.util.LinkedHashMap<String, NativeBounds>();
        var covers = new java.util.LinkedHashMap<String, UiRect>();
        var bounds = new java.util.HashMap<String, UiRect>();
        var scrolls = new java.util.ArrayList<UiScrollRegion>();
        var inputs = new java.util.ArrayList<UiInputRegion>();
        var tips = new java.util.ArrayList<UiTooltip>();
        var nextMenus = new java.util.ArrayList<UiMenu>();
        var nextDialogs = new java.util.ArrayList<UiDialogRequest>();
        UiContext child = new UiContext(canvas, theme, width, height, accent, content, hoveredId, pressedId,
            motion, interactionMotion, animating, paintCount, state, hits, natives, covers, bounds, scrolls,
            inputs, tips, textInput, nextMenus, nextDialogs, animationClock, nativeScale, null);
        // The group keeps its own keyboard targets, which are mapped onto the page below, and shares the rest.
        child.interactions = new UiInteractionState(interactions.offsets, interactions.editors, interactions.textLayouts, interactions.scrollEnds);
        child.interactions.live = interactions.live;
        child.interactions.buttonStyle = interactions.buttonStyle;
        child.interactions.labelTooltips = interactions.labelTooltips;
        child.interactions.inputStyle = interactions.inputStyle;
        child.interactions.menuStyle = interactions.menuStyle;
        child.documentMatrix = java.awt.geom.AffineTransform.getTranslateInstance(offsetX, offsetY);
        child.documentMatrix.concatenate(transform.matrix(pivotX, pivotY));
        if (documentMatrix != null) child.documentMatrix.preConcatenate(documentMatrix);
        java.awt.Shape ringClip = focusRingClip();
        if (ringClip != null) {
            try {
                child.affineFocusClip = transform.matrix(pivotX, pivotY).createInverse().createTransformedShape(ringClip);
            } catch (java.awt.geom.NoninvertibleTransformException exception) {
                throw new IllegalArgumentException("Focus transform must be invertible", exception);
            }
        }
        canvas.withTransform(transform, pivotX, pivotY, () -> painter.accept(child));
        var matrix = java.awt.geom.AffineTransform.getTranslateInstance(offsetX, offsetY);
        matrix.concatenate(transform.matrix(pivotX, pivotY));
        // Bounds supplied inside the group are transformed back to document coordinates.
        for (var entry : bounds.entrySet()) animationBounds.put(entry.getKey(), transformedRect(matrix, entry.getValue()));
        if (!interactive) return;
        if (!scrolls.isEmpty() || !natives.isEmpty() || !covers.isEmpty())
            throw new IllegalArgumentException("Affine groups support drawing, buttons, sliders and text inputs; keep scrolls and native slots outside, or use withPresentation");
        java.awt.geom.AffineTransform inverse;
        try { inverse = matrix.createInverse(); }
        catch (java.awt.geom.NoninvertibleTransformException flat) { inverse = null; }
        for (UiInputRegion input : inputs) {
            if (inverse == null) continue;
            UiRect box = transformedRect(matrix, input.bounds());
            var registered = new UiInputRegion(input.id(), input.key(), box, input.maxLength(), input.multiline(),
                input.caretXs(), input.caretYs(), input.lines(), input.masked(), input.readOnly(), toLocal(input.toLocal(), inverse));
            interactions.inputs.put(input.id(), registered);
            UiRect clipped = inputClip == null ? box : intersect(box, inputClip);
            if (clipped.width() > 0 && clipped.height() > 0) inputRegions.add(clipped.equals(box) ? registered
                : new UiInputRegion(input.id(), input.key(), clipped, input.maxLength(), input.multiline(),
                    input.caretXs(), input.caretYs(), input.lines(), input.masked(), input.readOnly(), registered.toLocal()));
        }
        for (UiHitRegion hit : hits) {
            java.awt.Shape shape = hit.hitShape() == null
                ? new java.awt.geom.Rectangle2D.Float(hit.x(), hit.y(), hit.width(), hit.height()) : hit.hitShape();
            shape = matrix.createTransformedShape(shape);
            var rect = shape.getBounds2D();
            UiRect box = new UiRect((float) rect.getX(), (float) rect.getY(), (float) rect.getWidth(), (float) rect.getHeight());
            UiRect keyboardBox = focusClip == null ? box : intersect(box, focusClip);
            if (keyboardBox.width() > 0 && keyboardBox.height() > 0)
                interactions.register(new UiHitRegion(hit.id(), hit.action(), keyboardBox.x(), keyboardBox.y(), keyboardBox.width(), keyboardBox.height()));
            if (inputClip != null) box = intersect(box, inputClip);
            boolean slider = inverse != null && hit.action().startsWith(INTERNAL_ACTION_PREFIX + "slider:");
            // A slider keeps its track in the group's coordinates; the pointer is mapped into them.
            if (box.width() > 0 && box.height() > 0) hitRegions.add(slider
                ? new UiHitRegion(hit.id(), hit.action(), box.x(), box.y(), box.width(), box.height(),
                    hit.trackX(), hit.trackWidth(), shape, toLocal(hit.toLocal(), inverse))
                : new UiHitRegion(hit.id(), hit.action(), box.x(), box.y(), box.width(), box.height(), box.x(), box.width(), shape));
        }
        for (UiTooltip tip : tips) {
            UiRect anchor = transformedRect(matrix, tip.anchor());
            if (inputClip != null) anchor = intersect(anchor, inputClip);
            if (anchor.width() > 0 && anchor.height() > 0) tooltips.add(new UiTooltip(tip.id(), tip.text(), anchor));
        }
        for (UiMenu menu : nextMenus) {
            UiRect anchor = transformedRect(matrix, menu.anchor());
            if (inputClip != null) anchor = intersect(anchor, inputClip);
            if (anchor.width() > 0 && anchor.height() > 0) menus.add(new UiMenu(menu.id(), anchor, menu.items(), menu.selectedItemId(), menu.style()));
        }
        interactions.buttons.putAll(child.interactions.buttons);
        dialogs.addAll(nextDialogs);
    }

    /** Maps a point outside a group into the coordinates of something inside it, which may sit in a nested group. */
    private static java.awt.geom.AffineTransform toLocal(java.awt.geom.AffineTransform inner, java.awt.geom.AffineTransform inverse) {
        if (inner == null) return inverse;
        var combined = new java.awt.geom.AffineTransform(inner);
        combined.concatenate(inverse);
        return combined;
    }

    private static UiRect transformedRect(java.awt.geom.AffineTransform matrix, UiRect source) {
        var rect = matrix.createTransformedShape(new java.awt.geom.Rectangle2D.Float(
            source.x(), source.y(), source.width(), source.height())).getBounds2D();
        return new UiRect((float) rect.getX(), (float) rect.getY(), (float) rect.getWidth(), (float) rect.getHeight());
    }

    /**
     * Smoothly approaches {@code target} and records the only region this animation changes.
     * PaneLib uses that bound to limit repaint work while the animation runs. Include any
     * shadow, glow, or translation the painter applies in {@code repaintBounds}.
     */
    public float animate(String id, float target, int durationMillis, UiEasing easing, UiRect repaintBounds) {
        registerAnimationBounds(id, repaintBounds);
        return animate(id, target, durationMillis, easing);
    }

    /** Bounded boolean convenience variant of {@link #animate(String, float, int, UiEasing, UiRect)}. */
    public float animate(String id, boolean active, int durationMillis, UiEasing easing, UiRect repaintBounds) {
        return animate(id, active ? 1F : 0F, durationMillis, easing, repaintBounds);
    }

    /** Convenience for a 0..1 state transition using Pane's restrained default curve. */
    public float animate(String id, boolean active, int durationMillis) {
        return animate(id, active ? 1F : 0F, durationMillis, UiEasing.PAPER);
    }

    /** Convenience for a bounded 0..1 state transition using Pane's restrained default curve. */
    public float animate(String id, boolean active, int durationMillis, UiRect repaintBounds) {
        return animate(id, active ? 1F : 0F, durationMillis, UiEasing.PAPER, repaintBounds);
    }

    /**
     * Paints a translated group while moving its hit regions, tooltips, text inputs, and native
     * overlay slots by the same amount. Use this instead of translating only {@link #canvas()} when
     * a group contains anything interactive or rendered by Minecraft itself.
     */
    public void withTranslation(float x, float y, Consumer<UiContext> painter) {
        if (painter == null) return;
        UiContext translated = derive(canvas, content, offsetX + x, offsetY + y, inputClip, virtualLists);
        canvas.withTranslation(x, y, () -> painter.accept(translated));
    }

    /**
     * Paints a group once into its own texture and lets the GPU move, scale, rotate and fade it
     * toward {@code target} on every frame, without repainting the page. Change {@code revision}
     * whenever the content changes; a new {@code target} on a later paint starts a fresh animation
     * from the transform currently on screen. Transforms pivot on the centre of {@code bounds}.
     * Bounds must include shadows plus a small transparent margin, which also keeps rotated edges
     * antialiased; anything painted outside them is cut off.
     * Drawing only: register interactive targets outside the layer. Inside HUDs, virtual-list rows,
     * affine groups and manual canvas transforms the group is drawn in place at {@code target}.
     */
    public void gpuLayer(String id, UiRect bounds, Object revision, UiTransform target, int durationMillis,
                         UiEasing easing, Consumer<UiCanvas> painter) {
        if (id == null || id.isBlank() || bounds == null || target == null || painter == null
                || bounds.width() <= 0 || bounds.height() <= 0) return;
        var collector = interactions.gpuLayers;
        if (collector != null && collector.accepts(canvas, offsetX, offsetY)) {
            collector.requests.add(new UiGpuLayers.Request(id, bounds, bounds.translate(offsetX, offsetY), revision,
                null, target, durationMillis, easing, inputClip, null, painter));
            return;
        }
        canvas.withTransform(target, bounds.centerX(), bounds.centerY(), () -> painter.accept(canvas));
    }

    /**
     * {@link #gpuLayer} for a whole group of controls, such as a window opening, closing or
     * minimizing: the group is painted once exactly as {@link #withPresentation} would, editors and
     * glass included and without taking input, and the GPU animates it from {@code from} (or, for a
     * layer already on screen, from where it is) to {@code target} with no page repaints. Glass in
     * the group reads the page behind it as that page was painted. The layer draws above the page.
     * Where GPU layers are unavailable the group is presented in place at {@code target}.
     */
    public void gpuGroup(String id, UiRect bounds, Object revision, UiTransform from, UiTransform target, int durationMillis,
                         UiEasing easing, Consumer<UiContext> painter) {
        if (id == null || id.isBlank() || bounds == null || target == null || painter == null
                || bounds.width() <= 0 || bounds.height() <= 0) return;
        var collector = interactions.gpuLayers;
        if (collector != null && collector.accepts(canvas, offsetX, offsetY)) {
            collector.requests.add(new UiGpuLayers.Request(id, bounds, bounds.translate(offsetX, offsetY), revision,
                from, target, durationMillis, easing, inputClip, canvas, layer -> painter.accept(detached(layer))));
            return;
        }
        withPresentation(target, bounds.centerX(), bounds.centerY(), painter);
    }

    /**
     * Shows or hides a group, such as a panel or overlay, with the GPU animating between
     * {@code hidden} and its natural place, so the page never repaints during the transition.
     * Settled and shown, the group paints normally and takes input; settled and hidden, it paints
     * nothing. The first paint of an id is already settled. Call it on every paint with the current
     * {@code shown}; reversing mid-way continues from where the group is.
     */
    public void gpuTransition(String id, UiRect bounds, Object revision, boolean shown, UiTransform hidden,
                              int durationMillis, UiEasing easing, Consumer<UiContext> painter) {
        if (id == null || bounds == null || hidden == null || painter == null) return;
        var transition = interactions.transitions.computeIfAbsent(id, key -> new UiInteractionState.Transition(shown));
        long now = System.nanoTime();
        if (transition.shown != shown) { transition.shown = shown; transition.changedAt = now; }
        long elapsed = (now - transition.changedAt) / 1_000_000;
        if (elapsed >= durationMillis) { if (shown) painter.accept(this); return; }
        UiTransform settled = UiTransform.identity();
        gpuGroup("transition:" + id, bounds, revision, shown ? hidden : settled, shown ? settled : hidden, durationMillis, easing, painter);
        refreshAfter(durationMillis - elapsed + 16, bounds);
    }

    /**
     * Paints a group the pointer drags smoothly, such as a window, with a {@link #dragArea} for
     * {@code key} inside it. While that drag moves, the group is lifted into a GPU layer that follows
     * the pointer with no page repaints and is drawn above the page; otherwise it paints normally.
     * {@code bounds} must hold the group and its shadow; change {@code revision} when its content changes.
     */
    public void dragLayer(String key, UiRect bounds, Object revision, Consumer<UiContext> painter) {
        if (painter == null) return;
        var collector = interactions.gpuLayers;
        if (dragging(key) && bounds != null && collector != null && collector.accepts(canvas, offsetX, offsetY)) {
            gpuGroup(UiGpuLayers.DRAG_PREFIX + key, bounds, revision, null, UiTransform.identity(), 0, null, painter);
            return;
        }
        painter.accept(this);
    }

    /**
     * Declares that state keys starting with {@code keyPrefix} only change what is painted inside
     * {@code bounds}, such as one window's own selection and fields. Changing such a key, by
     * {@link UiScreen#setValue}, {@link UiHud#setValue}, a selectable, toggle or slider, then repaints
     * only that region instead of the page or HUD. Declare it on every paint; keys read anywhere outside the region must
     * not use the prefix. Several declarations of one prefix combine.
     */
    public void repaintScope(String keyPrefix, UiRect bounds) {
        if (keyPrefix == null || keyPrefix.isEmpty() || bounds == null) return;
        UiRect area = documentRect(bounds);
        interactions.live.scopes.merge(keyPrefix, area, UiRect::union);
    }

    /** True while the pointer is moving a {@link #dragArea} for {@code key}. */
    public boolean dragging(String key) {
        return key != null && key.equals(interactions.live.draggingKey) && interactions.live.dragMoved;
    }

    /** A context over another canvas, such as a GPU layer, whose controls paint but take no input. */
    private UiContext detached(UiCanvas target) {
        var child = new UiContext(target, theme, width, height, accent, content, null, null, motion, interactionMotion, animating,
            paintCount, state, new java.util.ArrayList<>(), new java.util.LinkedHashMap<>(), new java.util.LinkedHashMap<>(),
            new java.util.HashMap<>(), new java.util.ArrayList<>(), new java.util.ArrayList<>(), new java.util.ArrayList<>(),
            new UiTextInputState(null, 0, 0), new java.util.ArrayList<>(), new java.util.ArrayList<>(), animationClock, nativeScale, null);
        return child;
    }

    /** True group fade with shared input/layout state. A fully transparent group has no hit targets. */
    public void withLayer(UiLayer layer, float opacity, UiRect bounds, Consumer<UiContext> painter) {
        if (painter == null) return;
        canvas.withLayer(layer, opacity, bounds, group -> {
            UiContext child = derive(group, content, offsetX, offsetY, intersect(inputClip, bounds.translate(offsetX, offsetY)), null);
            child.focusClip = intersect(focusClip, bounds.translate(offsetX, offsetY));
            painter.accept(child);
        });
    }

    /** The screen state value stored under {@code key}, or null. */
    public Object value(String key) { return state.get(key); }

    /** The boolean stored under {@code key}, or {@code fallback} when it holds none. */
    public boolean booleanValue(String key, boolean fallback) {
        Object value = state.get(key);
        return value instanceof Boolean bool ? bool : fallback;
    }

    /** The string stored under {@code key}, or {@code fallback} when it holds none. */
    public String stringValue(String key, String fallback) {
        Object value = state.get(key);
        return value instanceof String text ? text : fallback;
    }

    /** True when {@code key} currently holds {@code value}. For radio groups and tabs. */
    public boolean selected(String key, String value) {
        return value != null && value.equals(stringValue(key, null));
    }

    /**
     * The game frame beneath this screen when it was opened with
     * {@link UiScreenOptions.Builder#worldSnapshot(boolean)}; empty until the first capture arrives
     * (the page repaints then), and always empty on HUDs and screens that did not ask for it.
     */
    public java.util.Optional<UiWorldSnapshot> worldSnapshot() { return java.util.Optional.ofNullable(interactions.worldSnapshot); }

    /** The number stored under {@code key}, or {@code fallback} when it holds none. */
    public double numberValue(String key, double fallback) {
        return number(state.get(key), fallback);
    }

    /** A stored number, or stored text that reads as one, such as the "3" a {@link #selectable} choice wrote. */
    static double number(Object value, double fallback) {
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text && !text.isBlank()) {
            try {
                double parsed = Double.parseDouble(text.trim());
                if (Double.isFinite(parsed)) return parsed;
            } catch (NumberFormatException notANumber) { return fallback; }
        }
        return fallback;
    }

    /**
     * Writes screen state. Painters may call this to seed defaults; it does not schedule a
     * repaint, because the value is already visible in the paint that is running.
     */
    public void setValue(String key, Object value) { state.put(key, value); }

    /** Registers a consumer control. Built-in popup/toast ID namespaces are reserved. */
    public void hit(String id, String action, float x, float y, float width, float height) {
        addHit(id, action, x, y, width, height, x, width);
    }

    void internalHit(String id, String action, float x, float y, float width, float height) {
        addHit(id, internalAction(action), x, y, width, height, x, width);
    }

    static String internalAction(String action) {
        return INTERNAL_ACTION_PREFIX + (action == null ? "" : action);
    }

    /**
     * Registers a region that sets {@code key} to {@code value} when clicked. This is the
     * primitive behind radio groups, tabs, segmented controls and filter chips: read the
     * result back with {@link #selected} or {@link #stringValue}.
     */
    public void selectable(String id, String key, String value,
                           float x, float y, float width, float height) {
        internalHit(id, "select:" + UiValueKey.encode(key) + "=" + value, x, y, width, height);
    }

    void hitTracked(String id, String action, float x, float y, float width, float height,
                    float trackX, float trackWidth) {
        addHit(id, action, x, y, width, height, trackX, trackWidth);
    }

    /**
     * Reserves a rectangle for Minecraft's own renderer. The bounds are converted to the
     * physical pixels a {@link NativeOverlayRenderer} needs and published under {@code id}.
     */
    public void nativeSlot(String id, float x, float y, float width, float height) {
        UiRect bounds = new UiRect(x + offsetX, y + offsetY, width, height);
        // Native overlays render after the cached surface and cannot be clipped by AWT. Hide a
        // partially scrolled slot rather than letting an item or entity escape its viewport.
        if (inputClip != null && !inputClip.contains(bounds)) return;
        nativeBounds.put(id, new NativeBounds(bounds.x() * nativeScale, bounds.y() * nativeScale,
            bounds.width() * nativeScale, bounds.height() * nativeScale));
    }

    /**
     * Marks a named rectangular Pane region to be composited again after Minecraft's native item
     * and entity overlays. Use this for a detail sheet, modal, drawer, popover, or overlapping
     * card that should visually cover any native slot beneath it.
     *
     * <p>Slots remain always on top unless they intersect a registered layer, preserving the
     * existing {@link #nativeSlot(String, float, float, float, float)} behaviour. The layer does
     * not draw anything by itself: paint the Pane content normally, then register the final
     * bounds of the opaque or translucent region that should sit above native rendering.</p>
     *
     * <p>Bounds use layout coordinates and follow {@link #withTranslation}. Within a scroll
     * viewport, Pane clips the composited layer to the visible viewport. Register stable ids on
     * every paint; a duplicate id replaces that layer's previous bounds for the current surface.</p>
     */
    public void nativeOverlayLayer(String id, float x, float y, float width, float height) {
        if (id == null || id.isBlank() || width <= 0 || height <= 0) return;
        UiRect bounds = new UiRect(x + offsetX, y + offsetY, width, height);
        if (inputClip != null) bounds = intersect(inputClip, bounds);
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        // This is a retained Pane rectangle, not a native-renderer rectangle. Preserve its
        // layout coordinates until the final GUI composite so a GUI-scale or backing-scale
        // conversion cannot shift the visible cover away from the Pane content it represents.
        nativeOverlayLayers.put(id, bounds);
    }

    /** A layout that places children top to bottom inside {@code bounds}. */
    public UiLayout column(UiRect bounds) { return UiLayout.column(bounds); }
    /** A layout that places children left to right inside {@code bounds}. */
    public UiLayout row(UiRect bounds) { return UiLayout.row(bounds); }
    /** A layout that places children on top of one another, each filling {@code bounds}. */
    public UiLayout stack(UiRect bounds) { return UiLayout.stack(bounds); }
    /** A grid of {@code columns} equal columns and rows {@code rowHeight} tall, {@code gap} apart. */
    public UiGrid grid(UiRect bounds, int columns, float rowHeight, float gap) {
        return UiGrid.columns(bounds, columns, rowHeight, gap);
    }
    /** A grid with as many columns as fit at least {@code minimumWidth} wide each. */
    public UiGrid responsiveGrid(UiRect bounds, float minimumWidth, float rowHeight, float gap) {
        return UiGrid.responsive(bounds, minimumWidth, rowHeight, gap);
    }

    /**
     * Paints vertically scrollable content clipped to {@code viewport}.
     * <p>
     * Build a {@link UiLayout} first, then pass its {@link UiLayout#contentHeight()} here so the
     * scroll range exactly matches the rectangles the painter reserved.
     */
    public void scroll(String id, UiRect viewport, float contentHeight, Consumer<UiContext> painter) {
        scroll(id, viewport, contentHeight, UiScrollFollow.NONE, painter);
    }

    /** Optional end following, resolved against this paint's extent before drawing or registering hits. */
    public void scroll(String id, UiRect viewport, float contentHeight, UiScrollFollow follow, Consumer<UiContext> painter) {
        java.util.Objects.requireNonNull(follow, "follow");
        if (id == null || id.isBlank() || viewport == null || painter == null) return;
        float maxOffset = Math.max(0, contentHeight - viewport.height());
        float offset = (float) interactions.scrollEnds.resolve(id, interactions.offsets.getOrDefault(id, 0D), maxOffset, follow);
        interactions.offsets.put(id, (double) offset);
        UiRect actualViewport = viewport.translate(offsetX, offsetY);
        UiRect visibleViewport = intersect(inputClip, actualViewport);
        scrollRegions.add(new UiScrollRegion(id, actualViewport, contentHeight, visibleViewport));
        collectModalControl(id);

        UiContext scrolled = derive(canvas, new UiRect(viewport.x(), viewport.y(), viewport.width(), contentHeight),
            offsetX, offsetY - offset, visibleViewport, virtualLists);
        canvas.withClip(viewport.x(), viewport.y(), viewport.width(), viewport.height(), () ->
            canvas.withTranslation(0, -offset, () -> interactions.inScroll(
                new UiScrollRegion(id, actualViewport, contentHeight, visibleViewport), () -> painter.accept(scrolled))));

        if (maxOffset > 0) drawScrollBar(viewport, contentHeight, offset);
    }

    /**
     * Whether the scroll region {@code id} painted earlier in this pass is showing its last line:
     * true when it cannot scroll or sits at its maximum offset. With {@link UiScrollFollow#WHEN_AT_END}
     * this is also whether new content will keep following, so a "Jump to latest" control can
     * appear exactly when it is false.
     */
    public boolean scrollAtEnd(String id) {
        return interactions.scrollEnds.atEnd(id, interactions.offsets.getOrDefault(id, 0D));
    }

    /**
     * The current vertical offset of scroll region {@code id}, in layout units; 0 before it first
     * paints. Read it after the region's {@link #scroll} call to paint only the visible rows.
     */
    public double scrollOffset(String id) {
        return interactions.offsets.getOrDefault(id, 0D);
    }

    /**
     * A scrolling grid backed by the same bounded row atlas as {@link #virtualList}.
     * The painter gets the flat item index and its cell. Use {@link UiGrid#rowOf} when
     * revealing or invalidating a row on the screen. Choose a row height of at least one.
     */
    public void virtualGrid(String id, UiGrid grid, int itemCount, BiConsumer<UiContext, UiVirtualItem> painter) {
        java.util.Objects.requireNonNull(grid, "grid");
        java.util.Objects.requireNonNull(painter, "painter");
        if (!(grid.rowHeight() >= 1) || !Float.isFinite(grid.rowHeight() + grid.rowGap()))
            throw new IllegalArgumentException("Grid needs a finite row height of at least one and a finite gap");
        virtualList(id, grid.bounds(), grid.rows(itemCount), grid.rowHeight(), grid.rowGap(), (row, item) -> {
            int start = item.index() * grid.columns();
            int end = start + Math.min(itemCount - start, grid.columns());
            for (int i = start; i < end; i++) {
                int firstHit = row.hitRegions.size();
                painter.accept(row, new UiVirtualItem(i, grid.cell(i)));
                // A card's position is its flat index, even when several share one GPU row.
                for (int h = firstHit; h < row.hitRegions.size(); h++) {
                    String target = row.hitRegions.get(h).id();
                    var live = row.interactions.live;
                    UiNarration own = live.namedNarrations.getOrDefault(target, live.narrations.get(target));
                    if (own != null && own.position() > 0) continue;
                    var descriptions = live.namedNarrations.containsKey(target) ? live.namedNarrations : live.narrations;
                    descriptions.put(target, new UiNarration(UiNarration.Role.LIST_ROW,
                        own == null ? "" : own.label(), own == null ? null : own.state(), i + 1, itemCount));
                }
            }
        });
    }

    /**
     * Paints only a bounded visible/overscan window of a large fixed-height list. PaneLib retains
     * those rows in a GPU atlas, moves them without repainting page chrome, and uploads only rows
     * that enter the cache or are explicitly invalidated.
     */
    public void virtualList(String id, UiRect viewport, int itemCount, float rowHeight, float gap,
                            BiConsumer<UiContext, UiVirtualItem> painter) {
        virtualList(id, viewport, itemCount, rowHeight, gap, UiScrollFollow.NONE, painter);
    }

    /** Virtual-list equivalent of scroll's end-follow policy; empty lists register a zero extent. */
    public void virtualList(String id, UiRect viewport, int itemCount, float rowHeight, float gap,
                            UiScrollFollow follow, BiConsumer<UiContext, UiVirtualItem> painter) {
        java.util.Objects.requireNonNull(follow, "follow");
        if (id == null || id.isBlank() || viewport == null || painter == null || itemCount < 0) return;
        rowHeight = Math.max(1, rowHeight);
        gap = Math.max(0, gap);
        float stride = rowHeight + gap;
        float contentHeight = itemCount * rowHeight + Math.max(0, itemCount - 1) * gap;
        float maxOffset = Math.max(0, contentHeight - viewport.height());
        float offset = (float) interactions.scrollEnds.resolve(id, interactions.offsets.getOrDefault(id, 0D), maxOffset, follow);
        interactions.offsets.put(id, (double) offset);
        UiRect actualViewport = viewport.translate(offsetX, offsetY);
        scrollRegions.add(new UiScrollRegion(id, actualViewport, contentHeight, intersect(inputClip, actualViewport)));
        collectModalControl(id);

        if (itemCount == 0) return;

        if (virtualLists != null) {
            virtualLists.add(new UiVirtualListRequest(id, viewport, itemCount, rowHeight, gap,
                contentHeight, theme, width, height, accent, content, state, nativeScale,
                offsetX, offsetY, painter, interactions.offsets).withEditors(interactions));
            return;
        }

        int first = Math.max(0, (int) Math.floor(offset / stride) - 1);
        int last = Math.min(itemCount, (int) Math.ceil((offset + viewport.height()) / stride) + 1);
        UiContext scrolled = derive(canvas, new UiRect(viewport.x(), viewport.y(), viewport.width(), contentHeight),
            offsetX, offsetY - offset, intersect(inputClip, actualViewport), null);
        float finalRowHeight = rowHeight;
        canvas.withClip(viewport.x(), viewport.y(), viewport.width(), viewport.height(), () ->
            canvas.withTranslation(0, -offset, () -> {
                for (int index = first; index < last; index++) {
                    UiRect bounds = new UiRect(viewport.x(), viewport.y() + index * stride,
                        viewport.width(), finalRowHeight);
                    painter.accept(scrolled, new UiVirtualItem(index, bounds));
                }
            }));

        if (maxOffset > 0) drawScrollBar(viewport, contentHeight, offset);
    }

    /** Logical clip only: a transient dirty-paint clip must never become a focus outline. */
    private java.awt.Shape focusRingClip() {
        java.awt.geom.Area clip = affineFocusClip == null ? null : new java.awt.geom.Area(affineFocusClip);
        if (inputClip != null) {
            var rectangle = new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Float(
                inputClip.x(), inputClip.y(), inputClip.width(), inputClip.height()));
            if (clip == null) clip = rectangle; else clip.intersect(rectangle);
        }
        return clip == null ? null : java.awt.geom.AffineTransform.getTranslateInstance(-offsetX, -offsetY)
            .createTransformedShape(clip);
    }

    /** Keep the outside focus stroke visible even at a scroll's hard content boundary. */
    private void drawFocusRing(int color, float x, float y, float width, float height, float radius) {
        if (affineFocusClip != null) {
            canvas.clippedFocusRing(color, x, y, width, height, radius, focusRingClip());
            return;
        }
        if (inputClip != null) {
            // Clip coordinates are screen-local; drawing coordinates include the context translation.
            float left = Math.max(x, inputClip.x() - offsetX + 1);
            float top = Math.max(y, inputClip.y() - offsetY + 1);
            float right = Math.min(x + width, inputClip.right() - offsetX - 1);
            float bottom = Math.min(y + height, inputClip.bottom() - offsetY - 1);
            x = left; y = top; width = right - left; height = bottom - top;
        }
        if (width > 0 && height > 0) canvas.strokeRoundRect(color, 1.2F, x, y, width, height,
            Math.min(radius, Math.min(width, height) / 2));
    }

    private void addHit(String id, String action, float x, float y, float width, float height,
                        float trackX, float trackWidth) {
        addHit(id, action, x, y, width, height, trackX, trackWidth, null);
    }

    /** {@code shape}, when present, is the exact pointer target in this context's coordinates. */
    private void addHit(String id, String action, float x, float y, float width, float height,
                        float trackX, float trackWidth, java.awt.Shape shape) {
        requireConsumerInteractionId(id);
        collectModalControl(id);
        UiRect bounds = new UiRect(x + offsetX, y + offsetY, width, height);
        UiRect keyboardBounds = focusClip == null ? bounds : intersect(bounds, focusClip);
        if (keyboardBounds.width() > 0 && keyboardBounds.height() > 0) {
            interactions.register(new UiHitRegion(id, action, keyboardBounds.x(), keyboardBounds.y(),
                keyboardBounds.width(), keyboardBounds.height(), trackX + offsetX, trackWidth));
        }
        if (inputClip != null) bounds = intersect(bounds, inputClip);
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        hitRegions.add(new UiHitRegion(id, action, bounds.x(), bounds.y(), bounds.width(), bounds.height(),
            trackX + offsetX, trackWidth, shape == null ? null
                : java.awt.geom.AffineTransform.getTranslateInstance(offsetX, offsetY).createTransformedShape(shape)));
    }

    static void requireConsumerInteractionId(String id) {
        if (id != null && (id.startsWith("menu:") && id.indexOf(':', 5) >= 0 || id.startsWith("menu-body:")
                || id.startsWith("toast-dismiss:") || id.equals("dialog-confirm")
                || id.equals("dialog-cancel") || id.equals("dialog-body") || id.equals("dialog-backdrop"))) {
            throw new IllegalArgumentException("Control ID '" + id
                + "' is reserved for PaneLib popup/toast interactions; choose an application-specific ID");
        }
    }

    /** Inside a {@link #modal}'s painter, records a control or scroll region that may take input while it shows. */
    private void collectModalControl(String id) {
        var modal = interactions.live.modal;
        if (modal != null && modal.collecting && id != null) modal.controls.add(id);
    }

    /** A built-in control's surface: the control shape when one is set, else a rounded rectangle. */
    private void controlFill(int color, float x, float y, float width, float height, float radius) {
        UiShape shape = interactions.controlShape;
        if (shape == null) canvas.roundRect(color, x, y, width, height, radius);
        else canvas.shape(color, x, y, width, height, shape);
    }

    /** A built-in control's outline, inside its bounds: the control shape when one is set, else a rounded rectangle. */
    private void controlStroke(int color, float stroke, float x, float y, float width, float height, float radius) {
        UiShape shape = interactions.controlShape;
        if (shape == null) canvas.strokeRoundRect(color, stroke, x, y, width, height, radius);
        else canvas.strokeShape(color, stroke, x, y, width, height, shape);
    }

    /** The focus ring {@code x, y, width, height} of a built-in control; with a control shape it follows that shape two units inside the ring's bounds. */
    private void controlFocusRing(float x, float y, float width, float height, float radius) {
        UiShape shape = interactions.controlShape;
        if (shape == null) drawFocusRing(accent, x, y, width, height, radius);
        else canvas.shapeFocusRing(accent, shape.outline(canvas, x + 2, y + 2, Math.max(0, width - 4), Math.max(0, height - 4)).shape());
    }

    private static UiRect controlRepaintBounds(float x, float y, float width, float height, float padding) {
        float safePadding = Math.max(0, padding);
        return new UiRect(x - safePadding, y - safePadding,
            width + safePadding * 2, height + safePadding * 2);
    }

    private void registerAnimationBounds(String id, UiRect bounds) {
        if (animationBounds == null || id == null || id.isBlank() || bounds == null) return;
        UiRect translated = bounds.translate(offsetX, offsetY);
        UiRect previous = animationBounds.get(id);
        if (previous == null) {
            animationBounds.put(id, translated);
            return;
        }
        float x = Math.min(previous.x(), translated.x());
        float y = Math.min(previous.y(), translated.y());
        float right = Math.max(previous.right(), translated.right());
        float bottom = Math.max(previous.bottom(), translated.bottom());
        animationBounds.put(id, new UiRect(x, y, right - x, bottom - y));
    }

    private void addInput(String id, String key, float x, float y, float width, float height,
                          int maxLength, boolean multiline, float[] caretXs, float[] caretYs, List<UiTextLine> lines, boolean masked) {
        addInput(id, key, x, y, width, height, maxLength, multiline, caretXs, caretYs, lines, masked, false);
    }

    private void addInput(String id, String key, float x, float y, float width, float height,
                          int maxLength, boolean multiline, float[] caretXs, float[] caretYs, List<UiTextLine> lines,
                          boolean masked, boolean readOnly) {
        UiRect bounds = new UiRect(x + offsetX, y + offsetY, width, height);
        // UiInputRegion owns defensive copies. Only allocate a translated intermediate when needed.
        float[] movedXs = caretXs, movedYs = caretYs;
        if (caretXs != null && offsetX != 0) {
            movedXs = caretXs.clone();
            for (int i = 0; i < movedXs.length; i++) movedXs[i] += offsetX;
        }
        if (caretYs != null && offsetY != 0) {
            movedYs = caretYs.clone();
            for (int i = 0; i < movedYs.length; i++) movedYs[i] += offsetY;
        }
        var movedLines = offsetX == 0 && offsetY == 0 ? lines
            : lines.stream().map(line -> line.translate(offsetX, offsetY)).toList();
        var registered = new UiInputRegion(id, key, bounds, maxLength, multiline, movedXs, movedYs, movedLines, masked, readOnly);
        interactions.inputs.put(id, registered);
        UiRect clipped = inputClip == null ? bounds : intersect(bounds, inputClip);
        if (clipped.width() > 0 && clipped.height() > 0)
            inputRegions.add(clipped.equals(bounds) ? registered
                : new UiInputRegion(id, key, clipped, maxLength, multiline, movedXs, movedYs, movedLines, masked, readOnly));
    }

    /**
     * A scrolling list whose rows have different heights, such as chat messages or cards with wrapped
     * text. {@code heightOf} gives each row's height from its index and is asked for every row on each
     * paint, so keep it cheap (cache measured text). Only the rows in view, and one past each edge so
     * Tab can walk on through the list, are painted. Unlike {@link #virtualList}, rows repaint with the
     * page while scrolling.
     */
    public void variableList(String id, UiRect viewport, int itemCount, java.util.function.IntToDoubleFunction heightOf,
                             float gap, BiConsumer<UiContext, UiVirtualItem> painter) {
        java.util.Objects.requireNonNull(heightOf, "heightOf");
        java.util.Objects.requireNonNull(painter, "painter");
        if (id == null || id.isBlank() || viewport == null) return;
        int count = Math.max(0, itemCount);
        float spacing = Math.max(0, gap);
        float[] tops = variableTops(count, heightOf, spacing);
        float total = count == 0 ? 0 : tops[count] - spacing;
        scroll(id, viewport, total, inner -> {
            double offset = interactions.offsets.getOrDefault(id, 0D);
            // One row past each edge is painted, clipped away, so Tab can reach its controls and scroll them in.
            int first = Math.max(0, firstVariableRow(tops, count, spacing, offset) - 1), last = first;
            while (last < count && (last <= first || tops[last - 1] < offset + viewport.height())) last++;
            for (int index = first; index < last; index++) {
                float height = tops[index + 1] - tops[index] - spacing;
                painter.accept(inner, new UiVirtualItem(index, new UiRect(viewport.x(), viewport.y() + tops[index], viewport.width(), height)));
            }
        });
    }

    /** Where each row starts, with one more entry for where a row after the last would start. */
    static float[] variableTops(int count, java.util.function.IntToDoubleFunction heightOf, float gap) {
        float[] tops = new float[count + 1];
        for (int index = 0; index < count; index++) {
            double height = heightOf.applyAsDouble(index);
            tops[index + 1] = tops[index] + (float) (Double.isFinite(height) ? Math.max(0, height) : 0) + gap;
        }
        return tops;
    }

    /** The first row whose bottom, not counting the gap after it, lies below {@code offset}. */
    static int firstVariableRow(float[] tops, int count, float gap, double offset) {
        int low = 0, high = count;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (tops[middle + 1] - gap <= offset) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    /**
     * A viewport that scrolls sideways over content {@code contentWidth} wide, for carousels, wide
     * tables and timelines. The wheel scrolls it when the pointer is over it and no vertical scroll
     * region is; a trackpad's sideways swipe, or Shift with the wheel on macOS, always does. Put a
     * vertical {@link #scroll} inside it, or it inside one, to scroll both ways. Virtual lists inside
     * it paint their visible rows with the page.
     */
    public void scrollHorizontal(String id, UiRect viewport, float contentWidth, Consumer<UiContext> painter) {
        if (id == null || id.isBlank() || viewport == null || painter == null) return;
        float maxOffset = Math.max(0, contentWidth - viewport.width());
        float offset = (float) interactions.scrollEnds.resolve(id, interactions.offsets.getOrDefault(id, 0D), maxOffset, UiScrollFollow.NONE);
        interactions.offsets.put(id, (double) offset);
        UiRect actualViewport = viewport.translate(offsetX, offsetY);
        UiRect visibleViewport = intersect(inputClip, actualViewport);
        var region = new UiScrollRegion(id, actualViewport, contentWidth, visibleViewport, true);
        scrollRegions.add(region);
        collectModalControl(id);
        UiContext scrolled = derive(canvas, new UiRect(viewport.x(), viewport.y(), contentWidth, viewport.height()),
            offsetX - offset, offsetY, visibleViewport, null);
        canvas.withClip(viewport.x(), viewport.y(), viewport.width(), viewport.height(), () ->
            canvas.withTranslation(-offset, 0, () -> interactions.inScroll(region, () -> painter.accept(scrolled))));
        if (maxOffset <= 0) return;
        float track = Math.max(0, viewport.width() - 8);
        float thumb = Math.min(track, Math.max(18, track * viewport.width() / Math.max(viewport.width(), contentWidth)));
        float thumbX = viewport.x() + 4 + Math.max(0, track - thumb) * offset / maxOffset;
        canvas.roundRect(UiCanvas.fade(theme.border(), .45F), viewport.x() + 4, viewport.bottom() - 4, track, 2, 1);
        canvas.roundRect(UiCanvas.fade(theme.mutedText(), .65F), thumbX, viewport.bottom() - 4, thumb, 2, 1);
    }

    private void drawScrollBar(UiRect viewport, float contentHeight, float offset) {
        float trackHeight = Math.max(0, viewport.height() - 8);
        float thumbHeight = Math.max(18, trackHeight * viewport.height() / Math.max(viewport.height(), contentHeight));
        thumbHeight = Math.min(trackHeight, thumbHeight);
        float travel = Math.max(0, trackHeight - thumbHeight);
        float maxOffset = Math.max(1, contentHeight - viewport.height());
        float thumbY = viewport.y() + 4 + travel * offset / maxOffset;
        canvas.roundRect(UiCanvas.fade(theme.border(), .45F), viewport.right() - 4, viewport.y() + 4, 2, trackHeight, 1);
        canvas.roundRect(UiCanvas.fade(theme.mutedText(), .65F), viewport.right() - 4, thumbY, 2, thumbHeight, 1);
    }


    /** Either rectangle may be an absent clip. */
    private static UiRect intersect(UiRect first, UiRect second) {
        return first == null ? second : second == null ? first : first.intersection(second);
    }

    /**
     * Paints with built-in controls taking {@code shape} in place of their rounded corners, as
     * {@link UiDocument.Builder#controlShape} does for the whole document, but only inside
     * {@code painter}: a cut-corner settings panel beside a rounded chat list. Null keeps radii inside.
     */
    public void withControlShape(UiShape shape, Consumer<UiContext> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        UiShape previous = interactions.controlShape;
        interactions.controlShape = shape;
        try { painter.accept(this); } finally { interactions.controlShape = previous; }
    }

    /**
     * Paints with built-in controls in {@code theme}'s colours, radii and font, and its accent, only
     * inside {@code painter}: a light card on a dark screen, or a red danger zone. Popups, tooltips
     * and dialogs keep the document's theme. Controls with a style of their own keep it.
     */
    public void withTheme(UiTheme theme, Consumer<UiContext> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        if (theme == null) { painter.accept(this); return; }
        var child = new UiContext(canvas, theme, width, height, theme.accent(), content, hoveredId, pressedId,
            motion, interactionMotion, animating, paintCount, state, hitRegions, nativeBounds, nativeOverlayLayers, animationBounds, scrollRegions,
            inputRegions, textInput, tooltips, menus, dialogs, animationClock, nativeScale,
            offsetX, offsetY, inputClip, virtualLists);
        child.interactions = interactions; child.focusClip = focusClip; child.affineFocusClip = affineFocusClip;
        child.documentMatrix = documentMatrix;
        painter.accept(child);
    }

    /** A surface panel with the theme's card colour, border and radius. */
    public void card(float x, float y, float width, float height) {
        card(x, y, width, height, theme.mediumRadius(), theme.surface());
    }

    /** A surface panel with its own radius and colour and the theme's border. */
    public void card(float x, float y, float width, float height, float radius, int color) {
        controlFill(color, x, y, width, height, radius);
        controlStroke(theme.border(), .75F, x, y, width, height, radius);
    }

    /** A default button: {@code action} reaches the event listener when it is clicked or activated from the keyboard. */
    public void button(String id, String label, String action, float x, float y, float width, float height,
                       ButtonStyle style, Shape shape) {
        java.awt.Shape outline = drawDefaultButton(id, label, x, y, width, height, style, shape);
        describe(id, UiNarration.Role.BUTTON, label, null);
        styledHit(id, action, x, y, width, height, outline);
    }

    /**
     * A button in the document's button style, or a rounded neutral button when the document sets none.
     * {@code action} is what {@link UiScreen#onAction} and the screen's event handler receive.
     */
    public void button(String id, String label, String action, float x, float y, float width, float height) {
        if (interactions.buttonStyle != null) button(id, label, action, x, y, width, height, interactions.buttonStyle);
        else button(id, label, action, x, y, width, height, ButtonStyle.SECONDARY, Shape.ROUNDED);
    }

    /** As {@link #button(String, String, String, float, float, float, float)}, filling {@code bounds}, such as a layout cell. */
    public void button(String id, String label, String action, UiRect bounds) {
        button(id, label, action, bounds.x(), bounds.y(), bounds.width(), bounds.height());
    }

    /** A rounded default button of colour role {@code style} filling {@code bounds}. */
    public void button(String id, String label, String action, UiRect bounds, ButtonStyle style) {
        button(id, label, action, bounds.x(), bounds.y(), bounds.width(), bounds.height(), style, Shape.ROUNDED);
    }

    /** A completely restylable button for design systems that do not use Pane's defaults. */
    public void button(String id, String label, String action, float x, float y, float width, float height,
                       UiButtonStyle style) {
        button(id, label, action, x, y, width, height, style, true);
    }

    /** A completely restylable button with an explicit enabled state. */
    public void button(String id, String label, String action, float x, float y, float width, float height,
                       UiButtonStyle style, boolean enabled) {
        java.awt.Shape outline = paintStyledButton(id, label, x, y, width, height, style, enabled, false);
        describe(id, UiNarration.Role.BUTTON, label, null);
        if (enabled) styledHit(id, action, x, y, width, height, outline);
    }

    /**
     * A restylable button with a leading icon. The icon and label are centred together; the label
     * is the button's accessible name and is shortened with an ellipsis when the width is too small.
     */
    public void button(String id, String label, UiSymbol icon, String action, float x, float y, float width, float height,
                       UiButtonStyle style, boolean enabled) {
        java.awt.Shape outline = paintStyledButton(id, label, icon, false, x, y, width, height, style, enabled, false);
        describe(id, UiNarration.Role.BUTTON, label, null);
        if (enabled) styledHit(id, action, x, y, width, height, outline);
    }

    /**
     * The width a styled button needs for its label and optional icon, with the standard side
     * padding. A menu trigger adds room for its arrow; see {@link #menuButtonWidth}.
     */
    public float buttonWidth(String label, UiSymbol icon, UiButtonStyle style) {
        return contentWidth(label, icon, false, style == null ? buttonStyle() : style);
    }

    /** The width a styled {@link #menuButton(String, String, UiSymbol, float, float, float, float, UiButtonStyle, boolean, List)} needs. */
    public float menuButtonWidth(String label, UiSymbol icon, UiButtonStyle style) {
        return contentWidth(label, icon, true, style == null ? buttonStyle() : style);
    }

    private float contentWidth(String label, UiSymbol icon, boolean chevron, UiButtonStyle paint) {
        float size = paint.textSize() == null ? 9 : paint.textSize();
        int fontStyle = paint.fontStyle() == null ? Font.BOLD : paint.fontStyle();
        String family = paint.fontFamily() == null ? theme.fontFamily() : paint.fontFamily();
        float text = label == null || label.isEmpty() ? 0 : canvas.textWidth(label, size, fontStyle, family);
        float gap = Math.round(size * .55F), w = text;
        if (icon != null) w += iconSize(size) + (text > 0 ? gap : 0);
        if (chevron) w += chevronSize(size) + gap;
        return Math.round(w + buttonPadding(size) * 2);
    }

    private static float iconSize(float textSize) { return Math.round(textSize * 1.15F); }
    private static float chevronSize(float textSize) { return Math.round(textSize * .8F); }
    private static float buttonPadding(float textSize) { return Math.max(8, Math.round(textSize)); }

    private java.awt.Shape paintStyledButton(String id, String label, float x, float y, float width, float height,
                                   UiButtonStyle style, boolean enabled, boolean selector) {
        return paintStyledButton(id, label, null, false, x, y, width, height, style, enabled, selector);
    }

    /** The outline a styled control takes: its own shape, else the context's control shape unless it set a radius. */
    private UiShape styledShape(UiButtonStyle paint) {
        if (paint.shape() != null) return paint.shape();
        return paint.radius() == null ? interactions.controlShape : null;
    }

    /**
     * Paints a styled button and returns its outline when it is not a rounded rectangle, so the
     * caller registers that outline as the pointer target; null means the rectangle is the target.
     */
    private java.awt.Shape paintStyledButton(String id, String label, UiSymbol icon, boolean chevron, float x, float y,
                                   float width, float height, UiButtonStyle style, boolean enabled, boolean selector) {
        UiButtonStyle paint = style == null ? buttonStyle() : style;
        UiShape shape = styledShape(paint);
        float shadowPadding = paint.shadowSpread() == null ? 4 : Math.max(4, paint.shadowSpread() + 4);
        UiRect repaintBounds = controlRepaintBounds(x, y, width, height, shadowPadding);
        float hover = animate("custom-button:" + id + ":hover", enabled && hovered(id), 120, UiEasing.PAPER, repaintBounds);
        float down = animate("custom-button:" + id + ":press", enabled && pressed(id), 90, UiEasing.PAPER, repaintBounds);
        int base = paint.background() == null ? (selector ? theme.raisedSurface() : accent) : paint.background();
        final int resolvedFill = styledFill(paint, base, hover, down);
        final Integer resolvedEnd = paint.gradientTo() == null ? null : styledFill(paint, paint.gradientTo(), hover, down);
        int border = paint.border() == null ? theme.border() : paint.border();
        if (paint.hoverBorder() != null && hover > 0) border = UiCanvas.mix(border, paint.hoverBorder(), hover);
        final int resolvedBorder = border;
        int text = styledText(paint, selector, hover);
        int focus = paint.focus() == null ? accent : paint.focus();
        float radius = paint.radius() == null ? theme.smallRadius() : paint.radius();
        float borderWidth = paint.borderWidth() == null ? .8F : paint.borderWidth();
        float textSize = paint.textSize() == null ? 9 : paint.textSize();
        int fontStyle = paint.fontStyle() == null ? (selector ? Font.PLAIN : Font.BOLD) : paint.fontStyle();
        String family = paint.fontFamily() == null ? theme.fontFamily() : paint.fontFamily();
        if (paint.shadow() != null && paint.shadowSpread() != null && paint.shadowSpread() > 0 && down < .5F) {
            float ox = paint.shadowOffsetX() == null ? 0 : paint.shadowOffsetX(), oy = paint.shadowOffsetY() == null ? 0 : paint.shadowOffsetY();
            if (shape == null) canvas.shadow(paint.shadow(), paint.shadowSpread(), ox, oy, x, y, width, height, radius);
            else canvas.shadow(paint.shadow(), paint.shadowSpread(), ox, oy, x, y, width, height, shape);
        }
        UiPath outline = shape == null ? null : shape.outline(canvas, x, y, width, height);
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            if (outline == null) {
                if (resolvedEnd == null) canvas.roundRect(resolvedFill, x, y, width, height, radius);
                else canvas.gradientRect(resolvedFill, resolvedEnd, paint.gradientDegrees(), x, y, width, height, radius);
                if (borderWidth > 0) canvas.strokeRoundRect(resolvedBorder, borderWidth, x, y, width, height, radius);
            } else {
                if (resolvedEnd == null) outline.fill(resolvedFill);
                else outline.fillGradient(resolvedFill, resolvedEnd, paint.gradientDegrees());
                if (borderWidth > 0) canvas.strokeShape(resolvedBorder, borderWidth, x, y, width, height, shape);
            }
            if (paint.underline() != null && paint.underlineWidth() != null && paint.underlineWidth() > 0) {
                float bar = Math.min(height, paint.underlineWidth());
                Runnable underline = () -> canvas.fill(paint.underline(), x, y + height - bar, width, bar);
                if (outline == null) canvas.withRoundedClip(x, y, width, height, radius, underline);
                else canvas.withClip(outline, underline);
            }
            if (selector) {
                float padding = Math.min(10, Math.max(0, width / 2));
                float arrowWidth = Math.min(8, Math.max(0, width - padding * 2));
                float arrowX = x + width - padding - arrowWidth;
                float labelWidth = Math.max(0, arrowX - x - padding - 6);
                String display = canvas.ellipsize(label, labelWidth, textSize, fontStyle, family);
                canvas.withClip(x + padding, y, labelWidth, Math.max(0, height), () ->
                    canvas.text(display, x + padding, y + (height - canvas.textHeight(textSize, fontStyle, family)) / 2,
                        textSize, text, fontStyle, family));
                float arrowY = y + height / 2 - 2;
                canvas.polygon(text, arrowX, arrowY, arrowX + arrowWidth, arrowY, arrowX + arrowWidth / 2, arrowY + 5);
            } else if (icon == null && !chevron) {
                canvas.centeredText(label, x + width / 2, y + height / 2, textSize, text, fontStyle, family);
            } else {
                paintButtonContent(label, icon, chevron, x, y, width, height, textSize, text, fontStyle, family);
            }
            if (enabled && focused(id)) {
                if (outline == null) drawFocusRing(focus, x - 2, y - 2, width + 4, height + 4, radius + 2);
                else canvas.shapeFocusRing(focus, outline.shape());
            }
        });
        return outline == null ? null : outline.shape();
    }

    /** A styled background tinted by hover and press: toward the style's own colours when it sets them. */
    private static int styledFill(UiButtonStyle paint, int base, float hover, float down) {
        int fill = hover > 0
            ? UiCanvas.mix(base, paint.hoverBackground() == null ? UiCanvas.lighten(base, .08F) : paint.hoverBackground(), hover)
            : base;
        if (down > 0) fill = UiCanvas.mix(fill,
            paint.pressedBackground() == null ? UiCanvas.darken(base, .14F) : paint.pressedBackground(), down);
        return fill;
    }

    private int styledText(UiButtonStyle paint, boolean selector, float hover) {
        int text = paint.text() == null ? (selector ? theme.text() : theme.accentText()) : paint.text();
        return paint.hoverText() != null && hover > 0 ? UiCanvas.mix(text, paint.hoverText(), hover) : text;
    }

    /** Registers a styled control's pointer target: its outline when it has one, else its rectangle. */
    private void styledHit(String id, String action, float x, float y, float width, float height, java.awt.Shape outline) {
        if (outline == null) { addHit(id, action, x, y, width, height, x, width); return; }
        var bounds = outline.getBounds2D();
        addHit(id, action, (float) bounds.getX(), (float) bounds.getY(), (float) bounds.getWidth(), (float) bounds.getHeight(),
            (float) bounds.getX(), (float) bounds.getWidth(), outline);
    }

    /** Icon, label and optional menu arrow, centred together; the label gives way first. */
    private void paintButtonContent(String label, UiSymbol icon, boolean chevron, float x, float y, float width,
                                    float height, float textSize, int color, int fontStyle, String family) {
        float gap = Math.round(textSize * .55F), is = icon == null ? 0 : iconSize(textSize), cs = chevron ? chevronSize(textSize) : 0;
        float pad = Math.min(buttonPadding(textSize), Math.max(0, width / 2));
        String text = label == null ? "" : label;
        float fixed = is + cs + (chevron ? gap : 0), room = Math.max(0, width - pad * 2 - fixed - (icon != null && !text.isEmpty() ? gap : 0));
        String shown = text.isEmpty() ? "" : canvas.ellipsize(text, room, textSize, fontStyle, family);
        float tw = shown.isEmpty() ? 0 : canvas.textWidth(shown, textSize, fontStyle, family);
        float total = fixed + tw + (icon != null && tw > 0 ? gap : 0), cx = x + Math.max(pad, (width - total) / 2), cy = y + height / 2;
        float stroke = Math.max(1.1F, textSize / 7F);
        if (icon != null) { icon.draw(canvas, color, cx, cy - is / 2, is, stroke); cx += is + (tw > 0 ? gap : 0); }
        if (tw > 0) { canvas.text(shown, cx, cy - canvas.textHeight(textSize, fontStyle, family) / 2, textSize, color, fontStyle, family); cx += tw; }
        if (chevron) UiIcon.CHEVRON_DOWN.draw(canvas, UiCanvas.fade(color, .7F), cx + gap, cy - cs / 2 + .5F, cs, stroke);
    }

    /**
     * A square, restylable button showing only an icon. {@code label} is required: it is the
     * accessible name and the hover tooltip, since the icon alone does not say what it does.
     */
    public void iconButton(String id, String label, UiSymbol icon, String action, float x, float y, float size,
                           UiButtonStyle style, boolean enabled) {
        if (label == null || label.isBlank()) throw new IllegalArgumentException("Icon buttons need a label");
        java.awt.Shape outline = paintStyledButton(id, "", null, false, x, y, size, size, style, enabled, false);
        UiButtonStyle paint = style == null ? buttonStyle() : style;
        float hover = paint.hoverText() == null ? 0 : animate("custom-button:" + id + ":hover", enabled && hovered(id), 120,
            UiEasing.PAPER, controlRepaintBounds(x, y, size, size, paint.shadowSpread() == null ? 4 : Math.max(4, paint.shadowSpread() + 4)));
        int color = styledText(paint, false, hover);
        float is = Math.round(size * .42F);
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            if (icon != null) icon.draw(canvas, color, x + (size - is) / 2, y + (size - is) / 2, is, Math.max(1.1F, size / 22F));
        });
        describe(id, UiNarration.Role.BUTTON, label, null);
        if (enabled) { styledHit(id, action, x, y, size, size, outline); tooltip(id, label); }
    }

    /** Compact code-drawn icon button with the same input and focus behavior as a text button. */
    public void iconButton(String id, UiIcon icon, String action, float x, float y, float size,
                           ButtonStyle style, Shape shape) {
        boolean hover = hovered(id), down = pressed(id);
        UiRect repaintBounds = controlRepaintBounds(x, y, size, size, 4);
        float hoverAmount = animate("icon-button:" + id + ":hover", hover, 120, UiEasing.PAPER, repaintBounds);
        float pressAmount = animate("icon-button:" + id + ":press", down, 90, UiEasing.PAPER, repaintBounds);
        float radius = radius(shape, size);
        int fill = UiCanvas.mix(fill(style), 0xFFFFFFFF, (style == ButtonStyle.GHOST ? .06F : .08F) * hoverAmount);
        fill = UiCanvas.mix(fill, 0xFF000000, .12F * pressAmount);
        int iconColor = foreground(style);
        UiShape outlineShape = shape == Shape.ROUNDED || shape == Shape.SOFT ? interactions.controlShape : null;
        UiPath outline = outlineShape == null ? null : outlineShape.outline(canvas, x, y, size, size);
        if (outline == null) {
            canvas.roundRect(fill, x, y, size, size, radius);
            if (style != ButtonStyle.GHOST) canvas.strokeRoundRect(theme.border(), .8F, x, y, size, size, radius);
        } else {
            outline.fill(fill);
            if (style != ButtonStyle.GHOST) canvas.strokeShape(theme.border(), .8F, x, y, size, size, outlineShape);
        }
        if (icon != null) icon.draw(canvas, iconColor, x + size * .25F, y + size * .25F, size * .5F, 1.6F);
        if (focused(id)) {
            if (outline == null) drawFocusRing(accent, x - 2, y - 2, size + 4, size + 4, radius + 2);
            else canvas.shapeFocusRing(accent, outline.shape());
        }
        describe(id, UiNarration.Role.BUTTON, null, null);
        styledHit(id, action, x, y, size, size, outline == null ? null : outline.shape());
    }

    /** A toggle whose id is its state key. */
    public void toggle(String key, float x, float y, boolean fallback) { toggle(key, key, x, y, fallback); }

    /** A switch storing a boolean under {@code key}. It has no words of its own; give it a {@link #tooltip} or {@link #narration}. */
    public void toggle(String id, String key, float x, float y, boolean fallback) {
        toggle(id, key, x, y, fallback, true);
    }

    /**
     * {@link #toggle(String, String, float, float, boolean)} that can be turned off: a disabled
     * switch is dimmed, keeps its stored value, takes no click and is skipped by Tab.
     */
    public void toggle(String id, String key, float x, float y, boolean fallback, boolean enabled) {
        // Seed the fallback just like text fields and dropdowns. Without this, a true fallback
        // looked enabled on first paint but the first click wrote true again instead of toggling.
        state.putIfAbsent(key, fallback);
        boolean on = booleanValue(key, fallback);
        float onMotion = animate("toggle:" + id, on, 150, UiEasing.PAPER,
            controlRepaintBounds(x, y, 31, 18, 4));
        UiShape shape = interactions.controlShape;
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            if (shape == null) {
                canvas.roundRect(UiCanvas.mix(0xFF343941, accent, onMotion), x, y, 31, 18, 9);
                canvas.circle(0xFFF0F3F7, x + 9 + 13 * onMotion, y + 9, 6.5F);
            } else {
                canvas.shape(UiCanvas.mix(0xFF343941, accent, onMotion), x, y, 31, 18, shape);
                canvas.shape(0xFFF0F3F7, x + 2.5F + 13 * onMotion, y + 2.5F, 13, 13, shape);
            }
        });
        if (enabled && focused(id)) controlFocusRing(x - 2, y - 2, 35, 22, 11);
        describe(id, UiNarration.Role.TOGGLE, null, onOff(on));
        if (enabled) internalHit(id, "toggle:" + key, x, y, 31, 18);
    }

    /** A normal button whose click toggles a boolean state value. */
    public void toggleButton(String id, String key, String offLabel, String onLabel,
                             float x, float y, float width, float height, boolean fallback,
                             ButtonStyle offStyle, ButtonStyle onStyle, Shape shape) {
        state.putIfAbsent(key, fallback);
        boolean enabled = booleanValue(key, fallback);
        java.awt.Shape outline = drawDefaultButton(id, enabled ? onLabel : offLabel, x, y, width, height,
            enabled ? onStyle : offStyle, shape);
        describe(id, UiNarration.Role.TOGGLE, enabled ? onLabel : offLabel, onOff(enabled));
        styledHit(id, internalAction("toggle:" + key), x, y, width, height, outline);
    }

    /** A checkbox whose id is its state key; returns whether it is checked. */
    public boolean checkbox(String key, String label, float x, float y, float width, boolean fallback) {
        return checkbox(key, key, label, x, y, width, fallback);
    }

    /** Checkbox with a native label, state binding, focus ring, and finite check animation. */
    public boolean checkbox(String id, String key, String label, float x, float y, float width,
                            boolean fallback) {
        return checkbox(id, key, label, x, y, width, fallback, true);
    }

    /**
     * {@link #checkbox(String, String, String, float, float, float, boolean)} that can be turned
     * off: a disabled checkbox is dimmed, keeps its stored value, takes no click and is skipped by Tab.
     */
    public boolean checkbox(String id, String key, String label, float x, float y, float width,
                            boolean fallback, boolean enabled) {
        state.putIfAbsent(key, fallback);
        boolean checked = booleanValue(key, fallback);
        float amount = animate("checkbox:" + id, checked, 130, UiEasing.PAPER,
            controlRepaintBounds(x, y - 1, Math.max(16, width), 20, 3));
        float size = 16, cy = y + 9;
        int fill = UiCanvas.mix(theme.raisedSurface(), accent, amount);
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            controlFill(fill, x, y + 1, size, size, Math.min(4, theme.smallRadius()));
            controlStroke(checked ? UiCanvas.lighten(accent, .15F) : theme.border(), .9F,
                x, y + 1, size, size, Math.min(4, theme.smallRadius()));
            if (amount > .05F) {
                canvas.withOpacity(amount, () -> {
                    canvas.line(theme.accentText(), 1.7F, x + 4, cy, x + 7, cy + 3);
                    canvas.line(theme.accentText(), 1.7F, x + 7, cy + 3, x + 13, cy - 4);
                });
            }
            canvas.text(label, x + 24, y + 3, 9, theme.text(), Font.PLAIN, theme.fontFamily());
        });
        if (enabled && focused(id)) controlFocusRing(x - 2, y - 1, width + 4, 20, 6);
        describe(id, UiNarration.Role.CHECKBOX, label, onOff(checked));
        if (enabled) internalHit(id, "toggle:" + key, x, y - 1, Math.max(size, width), 20);
        return checked;
    }

    /**
     * One option in a native radio group. Options sharing {@code key} are mutually exclusive. The
     * circle takes the control shape when one is set, so a square look has square radio buttons.
     */
    public boolean radio(String id, String key, String value, String label,
                         float x, float y, float width, boolean selectedByDefault) {
        return radio(id, key, value, label, x, y, width, selectedByDefault, true);
    }

    /**
     * {@link #radio(String, String, String, String, float, float, float, boolean)} that can be
     * turned off: a disabled option is dimmed, takes no click and is skipped by Tab.
     */
    public boolean radio(String id, String key, String value, String label,
                         float x, float y, float width, boolean selectedByDefault, boolean enabled) {
        if (selectedByDefault) state.putIfAbsent(key, value);
        boolean selected = selected(key, value);
        float amount = animate("radio:" + id, selected, 130, UiEasing.PAPER,
            controlRepaintBounds(x, y - 1, Math.max(16, width), 20, 3));
        float cx = x + 8, cy = y + 9;
        UiShape shape = interactions.controlShape;
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            if (shape == null) {
                canvas.circle(theme.raisedSurface(), cx, cy, 8);
                canvas.strokeCircle(selected ? accent : theme.border(), 1.1F, cx, cy, 7.4F);
                if (amount > .02F) canvas.circle(accent, cx, cy, 4.5F * amount);
            } else {
                canvas.shape(theme.raisedSurface(), x, y + 1, 16, 16, shape);
                canvas.strokeShape(selected ? accent : theme.border(), 1.1F, x + .5F, y + 1.5F, 15, 15, shape);
                float dot = 9 * amount;
                if (amount > .02F) canvas.shape(accent, cx - dot / 2, cy - dot / 2, dot, dot, shape);
            }
            canvas.text(label, x + 22, y + 3, 9, theme.text(), Font.PLAIN, theme.fontFamily());
        });
        if (enabled && focused(id)) {
            if (shape == null) drawFocusRing(accent, x - 2, y - 1, width + 4, 20, 10);
            else controlFocusRing(x - 2, y - 1, width + 4, 20, 10);
        }
        describe(id, UiNarration.Role.RADIO, label, onOff(selected));
        if (enabled) selectable(id, key, value, x, y - 1, Math.max(16, width), 20);
        return selected;
    }

    /** Equal-width segmented tabs backed by a normal string state value. */
    public String tabs(String id, String key, List<UiSelectOption> items, float x, float y,
                       float width, float height, String fallback) {
        return tabs(id, key, items, x, y, width, height, fallback, true);
    }

    /**
     * {@link #tabs(String, String, List, float, float, float, float, String)} that can be turned
     * off: disabled tabs are dimmed, keep the chosen value, take no click and are skipped by Tab.
     */
    public String tabs(String id, String key, List<UiSelectOption> items, float x, float y,
                       float width, float height, String fallback, boolean enabled) {
        if (items == null || items.isEmpty()) return fallback == null ? "" : fallback;
        String selected = stringValue(key, fallback == null ? items.getFirst().value() : fallback);
        state.putIfAbsent(key, selected);
        float itemWidth = width / items.size();
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            controlFill(theme.surface(), x, y, width, height, Math.min(theme.smallRadius(), height / 2));
            controlStroke(theme.border(), .8F, x, y, width, height, Math.min(theme.smallRadius(), height / 2));
        });
        for (int i = 0; i < items.size(); i++) {
            UiSelectOption item = items.get(i);
            float itemX = x + i * itemWidth;
            String itemId = id + "-" + i;
            float amount = animate("tabs:" + itemId, item.value().equals(selected), 150, UiEasing.PAPER,
                controlRepaintBounds(itemX, y, itemWidth, height, 2));
            canvas.withOpacity(enabled ? 1 : .42F, () -> {
                if (amount > .01F) controlFill(UiCanvas.fade(accent, .16F + .14F * amount),
                    itemX + 3, y + 3, itemWidth - 6, height - 6,
                    Math.max(0, Math.min(theme.smallRadius() - 2, (height - 6) / 2)));
                int text = UiCanvas.mix(theme.mutedText(), item.value().equals(selected) ? accent : theme.text(), amount);
                canvas.centeredText(item.label(), itemX + itemWidth / 2, y + height / 2, 8, text,
                    item.value().equals(selected) ? Font.BOLD : Font.PLAIN, theme.fontFamily());
            });
            interactions.live.narrations.put(itemId, new UiNarration(UiNarration.Role.TAB, item.label(),
                onOff(item.value().equals(selected)), i + 1, items.size()));
            if (enabled) selectable(itemId, key, item.value(), itemX, y, itemWidth, height);
        }
        return selected;
    }

    /**
     * Tabs drawn as styled buttons, {@code gap} apart, so they can be pills, cut-corner plates,
     * slanted shards or underlined words: {@code style} paints the tabs that are not chosen and
     * {@code selectedStyle} the chosen one. A null {@code style} is the document's button style or a
     * quiet surface; a null {@code selectedStyle} is {@code style} filled with the accent. Each tab's
     * id is {@code id + "-" + index}, its pointer target follows its style's shape, and choosing one
     * writes its value under {@code key}. Returns the chosen value.
     */
    public String tabs(String id, String key, List<UiSelectOption> items, float x, float y, float width, float height,
                       float gap, String fallback, UiButtonStyle style, UiButtonStyle selectedStyle) {
        return tabs(id, key, items, x, y, width, height, gap, fallback, style, selectedStyle, true);
    }

    /**
     * {@link #tabs(String, String, List, float, float, float, float, float, String, UiButtonStyle, UiButtonStyle)}
     * that can be turned off: disabled tabs are dimmed, keep the chosen value, take no click and are skipped by Tab.
     */
    public String tabs(String id, String key, List<UiSelectOption> items, float x, float y, float width, float height,
                       float gap, String fallback, UiButtonStyle style, UiButtonStyle selectedStyle, boolean enabled) {
        if (items == null || items.isEmpty()) return fallback == null ? "" : fallback;
        String selected = stringValue(key, fallback == null ? items.getFirst().value() : fallback);
        state.putIfAbsent(key, selected);
        UiButtonStyle resting = style != null ? style : interactions.buttonStyle != null ? interactions.buttonStyle
            : UiButtonStyle.builder().background(theme.surface()).text(theme.mutedText()).border(theme.border()).fontStyle(Font.BOLD).build();
        UiButtonStyle chosen = selectedStyle != null ? selectedStyle
            : resting.toBuilder().background(accent).text(theme.accentText()).build();
        float safeGap = Math.max(0, gap);
        float itemWidth = Math.max(0, (width - safeGap * (items.size() - 1)) / items.size());
        for (int i = 0; i < items.size(); i++) {
            UiSelectOption item = items.get(i);
            float itemX = x + i * (itemWidth + safeGap);
            String itemId = id + "-" + i;
            boolean on = item.value().equals(selected);
            java.awt.Shape outline = paintStyledButton(itemId, item.label(), itemX, y, itemWidth, height, on ? chosen : resting, enabled, false);
            interactions.live.narrations.put(itemId, new UiNarration(UiNarration.Role.TAB, item.label(), onOff(on), i + 1, items.size()));
            if (enabled) styledHit(itemId, internalAction("select:" + UiValueKey.encode(key) + "=" + item.value()), itemX, y, itemWidth, height, outline);
        }
        return selected;
    }

    /**
     * Tabs drawn entirely by {@code painter}, once per tab with that tab's {@link UiChoiceState}
     * (its label, whether it is chosen, an animated amount and its bounds). Tabs are equal-width and
     * {@code gap} apart; ids, narration and the stored value work as in {@link #tabs}. Returns the chosen value.
     */
    public String paintedTabs(String id, String key, List<UiSelectOption> items, float x, float y, float width, float height,
                              float gap, String fallback, BiConsumer<UiCanvas, UiChoiceState> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        if (items == null || items.isEmpty()) return fallback == null ? "" : fallback;
        String selected = stringValue(key, fallback == null ? items.getFirst().value() : fallback);
        state.putIfAbsent(key, selected);
        float safeGap = Math.max(0, gap);
        float itemWidth = Math.max(0, (width - safeGap * (items.size() - 1)) / items.size());
        for (int i = 0; i < items.size(); i++) {
            UiSelectOption item = items.get(i);
            float itemX = x + i * (itemWidth + safeGap);
            String itemId = id + "-" + i;
            boolean on = item.value().equals(selected);
            float amount = animate("tabs:" + itemId, on, 150, UiEasing.PAPER, controlRepaintBounds(itemX, y, itemWidth, height, 4));
            paintChoice(itemId, item.label(), on, amount, true, itemX, y, itemWidth, height, painter);
            interactions.live.narrations.put(itemId, new UiNarration(UiNarration.Role.TAB, item.label(), onOff(on), i + 1, items.size()));
            selectable(itemId, key, item.value(), itemX, y, itemWidth, height);
        }
        return selected;
    }

    /**
     * A switch drawn entirely by {@code painter}: a square lamp, a lever, a two-word segmented
     * pill. The whole rectangle is the pointer target; a click, Enter or Space flips the boolean
     * under {@code key}, which Pane stores, narrates and animates ({@link UiChoiceState#amount}).
     * {@code label} names it for the narrator and may be null. Returns whether it is on.
     */
    public boolean paintedToggle(String id, String key, String label, float x, float y, float width, float height,
                                 boolean fallback, boolean enabled, BiConsumer<UiCanvas, UiChoiceState> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        requireConsumerInteractionId(id);
        state.putIfAbsent(key, fallback);
        boolean on = booleanValue(key, fallback);
        float amount = animate("toggle:" + id, on, 150, UiEasing.PAPER, controlRepaintBounds(x, y, width, height, 4));
        paintChoice(id, label, on, amount, enabled, x, y, width, height, painter);
        describe(id, UiNarration.Role.TOGGLE, label, onOff(on));
        if (enabled) internalHit(id, "toggle:" + key, x, y, width, height);
        return on;
    }

    /**
     * A checkbox drawn entirely by {@code painter}, label included, so the box can be any shape and
     * the tick any mark. It behaves as {@link #checkbox}: the rectangle toggles the boolean under
     * {@code key}. Returns whether it is checked.
     */
    public boolean paintedCheckbox(String id, String key, String label, float x, float y, float width, float height,
                                   boolean fallback, boolean enabled, BiConsumer<UiCanvas, UiChoiceState> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        requireConsumerInteractionId(id);
        state.putIfAbsent(key, fallback);
        boolean checked = booleanValue(key, fallback);
        float amount = animate("checkbox:" + id, checked, 130, UiEasing.PAPER, controlRepaintBounds(x, y, width, height, 4));
        paintChoice(id, label, checked, amount, enabled, x, y, width, height, painter);
        describe(id, UiNarration.Role.CHECKBOX, label, onOff(checked));
        if (enabled) internalHit(id, "toggle:" + key, x, y, width, height);
        return checked;
    }

    /**
     * One option of a radio group drawn entirely by {@code painter}, such as a difficulty card or a
     * colour swatch. Options sharing {@code key} are mutually exclusive, as in {@link #radio}.
     * Returns whether this option is chosen.
     */
    public boolean paintedRadio(String id, String key, String value, String label, float x, float y, float width, float height,
                                boolean selectedByDefault, boolean enabled, BiConsumer<UiCanvas, UiChoiceState> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        requireConsumerInteractionId(id);
        if (selectedByDefault) state.putIfAbsent(key, value);
        boolean chosen = selected(key, value);
        float amount = animate("radio:" + id, chosen, 130, UiEasing.PAPER, controlRepaintBounds(x, y, width, height, 4));
        paintChoice(id, label, chosen, amount, enabled, x, y, width, height, painter);
        describe(id, UiNarration.Role.RADIO, label, onOff(chosen));
        if (enabled) selectable(id, key, value, x, y, width, height);
        return chosen;
    }

    private void paintChoice(String id, String label, boolean on, float amount, boolean enabled, float x, float y,
                             float width, float height, BiConsumer<UiCanvas, UiChoiceState> painter) {
        var choice = new UiChoiceState(label, on, amount, enabled, enabled && hovered(id), enabled && pressed(id),
            enabled && focused(id), new UiRect(x, y, width, height));
        canvas.withOpacity(enabled ? 1 : .42F, () -> painter.accept(canvas, choice));
        if (choice.focused()) controlFocusRing(x - 2, y - 2, width + 4, height + 4, Math.min(height / 2 + 2, 8));
    }

    /** Non-interactive compact status label. Returns its measured width for adjacent layout. */
    public float badge(String label, float x, float y, float height, int background, int textColor) {
        float width = canvas.textWidth(label, 7, Font.BOLD, theme.fontFamily()) + 16;
        controlFill(background, x, y, width, height, height / 2);
        canvas.centeredText(label, x + width / 2, y + height / 2, 7, textColor, Font.BOLD, theme.fontFamily());
        return width;
    }

    /**
     * A status label painted by {@code style}: its background or gradient, border, shape, shadow,
     * underline, text colour, size and font. Unset parts are the accent, no border, rounded ends
     * (or the control shape) and 7-unit bold text. It takes no input. Returns its width, measured
     * from the label, for the next item.
     */
    public float badge(String label, float x, float y, float height, UiButtonStyle style) {
        UiButtonStyle paint = style == null ? DEFAULT_BUTTON_STYLE : style;
        String text = label == null ? "" : label;
        float size = paint.textSize() == null ? 7 : paint.textSize();
        int fontStyle = paint.fontStyle() == null ? Font.BOLD : paint.fontStyle();
        String family = paint.fontFamily() == null ? theme.fontFamily() : paint.fontFamily();
        float width = Math.round(canvas.textWidth(text, size, fontStyle, family) + Math.max(16, size * 2));
        UiShape shape = paint.shape() != null ? paint.shape()
            : paint.radius() != null ? UiShape.rounded(paint.radius())
            : interactions.controlShape != null ? interactions.controlShape : UiShape.pill();
        int fill = paint.background() == null ? accent : paint.background();
        if (paint.shadow() != null && paint.shadowSpread() != null && paint.shadowSpread() > 0)
            canvas.shadow(paint.shadow(), paint.shadowSpread(), paint.shadowOffsetX() == null ? 0 : paint.shadowOffsetX(),
                paint.shadowOffsetY() == null ? 0 : paint.shadowOffsetY(), x, y, width, height, shape);
        if (paint.gradientTo() == null) canvas.shape(fill, x, y, width, height, shape);
        else canvas.gradientShape(fill, paint.gradientTo(), paint.gradientDegrees(), x, y, width, height, shape);
        float border = paint.borderWidth() != null ? paint.borderWidth() : paint.border() != null ? .8F : 0;
        if (border > 0) canvas.strokeShape(paint.border() == null ? theme.border() : paint.border(), border, x, y, width, height, shape);
        if (paint.underline() != null && paint.underlineWidth() != null && paint.underlineWidth() > 0) {
            float bar = Math.min(height, paint.underlineWidth());
            canvas.withClip(shape, x, y, width, height, () -> canvas.fill(paint.underline(), x, y + height - bar, width, bar));
        }
        canvas.centeredText(text, x + width / 2, y + height / 2, size, paint.text() == null ? theme.accentText() : paint.text(),
            fontStyle, family);
        return width;
    }

    /** Compact removable tag. Returns its measured width for adjacent flow layout. */
    public float tag(String id, String label, String removeAction, float x, float y, float height,
                     int background, int textColor) {
        float labelWidth = canvas.textWidth(label, 8, Font.PLAIN, theme.fontFamily());
        float width = labelWidth + (removeAction == null ? 18 : height + 15);
        controlFill(background, x, y, width, height, height / 2);
        canvas.text(label, x + 9, y + (height - 9) / 2, 8, textColor, Font.PLAIN, theme.fontFamily());
        if (removeAction != null) {
            float iconSize = Math.min(10, height * .42F);
            UiIcon.CLOSE.draw(canvas, textColor, x + width - height / 2 - iconSize / 2,
                y + height / 2 - iconSize / 2, iconSize, 1.2F);
            hit(id, removeAction, x, y, width, height);
        }
        return width;
    }

    /** Native determinate progress bar. */
    public void progress(float x, float y, float width, float height, double value) {
        float amount = (float) Math.max(0, Math.min(1, value));
        controlFill(theme.raisedSurface(), x, y, width, height, height / 2);
        if (amount > 0) controlFill(accent, x, y, Math.max(height, width * amount), height, height / 2);
    }

    /**
     * A progress bar in its own colours and shape: {@code track} behind, {@code fill} for the done
     * part, both taking {@code shape} (a cut bar, a slanted health bar). A null shape is the control
     * shape when one is set, else rounded ends. {@code value} runs from 0 to 1.
     */
    public void progress(float x, float y, float width, float height, double value, int track, int fill, UiShape shape) {
        progress(x, y, width, height, value, track, fill, fill, shape);
    }

    /**
     * {@link #progress(float, float, float, float, double, int, int, UiShape)} whose done part is a
     * left-to-right ramp from {@code fill} to {@code fillTo}, such as red to orange for a heat bar.
     */
    public void progress(float x, float y, float width, float height, double value, int track, int fill, int fillTo,
                         UiShape shape) {
        float amount = Double.isFinite(value) ? (float) Math.max(0, Math.min(1, value)) : 0;
        UiShape outline = shape != null ? shape : interactions.controlShape != null ? interactions.controlShape : UiShape.pill();
        canvas.shape(track, x, y, width, height, outline);
        if (amount <= 0) return;
        // The done part keeps the shape's ends, so it never shrinks below the bar's height.
        float done = Math.max(Math.min(height, width), width * amount);
        if (fill == fillTo) canvas.shape(fill, x, y, done, height, outline);
        else canvas.gradientShape(fill, fillTo, 0, x, y, done, height, outline);
    }

    /**
     * A round progress ring {@code size} across: the theme's raised surface as the track and the
     * accent sweeping clockwise from the top as {@code value} goes from 0 to 1.
     */
    public void progressRing(float x, float y, float size, double value) {
        progressRing(x, y, size, value, Math.max(2, size / 9), theme.raisedSurface(), accent);
    }

    /** {@link #progressRing(float, float, float, double)} with its own line {@code thickness} and colours. */
    public void progressRing(float x, float y, float size, double value, float thickness, int track, int fill) {
        float amount = Double.isFinite(value) ? (float) Math.max(0, Math.min(1, value)) : 0;
        float stroke = Math.max(.5F, Math.min(thickness, size / 2)), radius = (size - stroke) / 2;
        float cx = x + size / 2, cy = y + size / 2;
        canvas.strokeArc(track, stroke, cx, cy, radius, -90, 360, false);
        if (amount > 0) canvas.strokeArc(fill, stroke, cx, cy, radius, -90, 360 * amount, amount < 1);
    }

    /**
     * A spinning arc {@code size} across in the accent colour, for work of unknown length. While it
     * is painted it repaints only its own square, once per displayed frame; stop painting it and the
     * screen is idle again. With motion turned off it stands still.
     */
    public void spinner(float x, float y, float size) {
        spinner(x, y, size, Math.max(2, size / 9), accent);
    }

    /** {@link #spinner(float, float, float)} with its own line {@code thickness} and colour. */
    public void spinner(float x, float y, float size, float thickness, int color) {
        float stroke = Math.max(.5F, Math.min(thickness, size / 2)), radius = (size - stroke) / 2;
        float turn = loop(900, controlRepaintBounds(x, y, size, size, 2));
        float cx = x + size / 2, cy = y + size / 2;
        canvas.strokeArc(UiCanvas.fade(color, .2F), stroke, cx, cy, radius, -90, 360, false);
        canvas.strokeArc(color, stroke, cx, cy, radius, -90 + 360 * turn, 100, true);
    }

    /** A slider from {@code minimum} to {@code maximum} whose id is its state key; returns its value. */
    public double slider(String key, float x, float y, float width, double minimum, double maximum, double fallback) {
        return slider(key, key, x, y, width, minimum, maximum, fallback);
    }

    /** A slider storing a value from 0 to 1 under {@code key}. */
    public void slider(String id, String key, float x, float y, float width, double fallback) {
        slider(id, key, x, y, width, 0, 1, fallback);
    }

    /** Slider storing a value in an arbitrary numeric range. */
    public double slider(String id, String key, float x, float y, float width,
                         double minimum, double maximum, double fallback) {
        return slider(id, key, x, y, width, minimum, maximum, fallback, true);
    }

    /**
     * {@link #slider(String, String, float, float, float, double, double, double)} that can be
     * turned off: a disabled slider is dimmed, keeps its value, takes no drag and is skipped by Tab.
     */
    public double slider(String id, String key, float x, float y, float width,
                         double minimum, double maximum, double fallback, boolean enabled) {
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || !Double.isFinite(maximum - minimum) || maximum <= minimum) {
            throw new IllegalArgumentException("maximum must be greater than minimum");
        }
        double current = numberValue(key, fallback);
        double stored = Double.isFinite(current) ? Math.max(minimum, Math.min(maximum, current)) : minimum;
        state.putIfAbsent(key, stored);
        float normalized = (float) ((stored - minimum) / (maximum - minimum));
        describe(id, UiNarration.Role.SLIDER, null, Math.round(normalized * 100) + "%");
        paintSlider(id, key, x, y, width, normalized, minimum, maximum, enabled);
        return stored;
    }

    /**
     * Slider drawn entirely by {@code painter}, such as a thick pill with an icon. The whole
     * rectangle is the pointer target and its width is the track: pointer, drag and keyboard
     * steps behave exactly as {@link #slider}. Returns the stored value.
     */
    public double paintedSlider(String id, String key, float x, float y, float width, float height,
                                double minimum, double maximum, double fallback,
                                BiConsumer<UiCanvas, UiSliderState> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || !Double.isFinite(maximum - minimum) || maximum <= minimum)
            throw new IllegalArgumentException("maximum must be greater than minimum");
        requireConsumerInteractionId(id);
        double current = numberValue(key, fallback);
        double stored = Double.isFinite(current) ? Math.max(minimum, Math.min(maximum, current)) : minimum;
        state.putIfAbsent(key, stored);
        float position = (float) ((stored - minimum) / (maximum - minimum));
        painter.accept(canvas, new UiSliderState(position, stored, hovered(id), pressed(id), focused(id)));
        if (focused(id)) drawFocusRing(accent, x - 2, y - 2, width + 4, height + 4, Math.min(height / 2 + 2, 12));
        hitTracked(id, internalAction("slider:" + key + ":" + minimum + ":" + maximum), x, y, width, height, x, width);
        return stored;
    }

    private void paintSlider(String id, String key, float x, float y, float width, float value,
                             double minimum, double maximum, boolean enabled) {
        UiShape knob = interactions.controlShape;
        float kx = x + width * value;
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            controlFill(theme.raisedSurface(), x, y + 6, width, 4, 2);
            controlFill(accent, x, y + 6, width * value, 4, 2);
            if (knob == null) {
                canvas.circle(theme.text(), kx, y + 8, 6.5F);
                canvas.circle(accent, kx, y + 8, 4.5F);
            } else {
                canvas.shape(theme.text(), kx - 6.5F, y + 1.5F, 13, 13, knob);
                canvas.shape(accent, kx - 4.5F, y + 3.5F, 9, 9, knob);
            }
        });
        if (!enabled) return;
        if (focused(id)) controlFocusRing(x - 3, y - 3, width + 6, 22, 11);
        // The grab area is padded, but the value must still map to the visible track.
        hitTracked(id, internalAction("slider:" + key + ":" + minimum + ":" + maximum),
            x - 8, y - 2, width + 16, 20, x, width);
    }

    /**
     * A number with a minus and a plus button that change it by {@code step} between {@code minimum}
     * and {@code maximum}. The buttons' ids are {@code key + ":down"} and {@code key + ":up"}.
     * Returns the stored value.
     */
    public double stepper(String key, float x, float y, float width, double minimum, double maximum, double step, double fallback) {
        return stepper(key, x, y, width, minimum, maximum, step, fallback, true);
    }

    /**
     * {@link #stepper(String, float, float, float, double, double, double, double)} that can be
     * turned off: a disabled stepper is dimmed, keeps its value, and its buttons take no click and are skipped by Tab.
     */
    public double stepper(String key, float x, float y, float width, double minimum, double maximum, double step, double fallback,
                          boolean enabled) {
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || maximum <= minimum || !Double.isFinite(step) || step <= 0)
            throw new IllegalArgumentException("A stepper needs maximum above minimum and a step above zero");
        double current = numberValue(key, fallback);
        double stored = Double.isFinite(current) ? Math.max(minimum, Math.min(maximum, current)) : minimum;
        state.putIfAbsent(key, stored);
        float height = 28, side = 28;
        String text = formatNumber(stored, step);
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            controlFill(theme.raisedSurface(), x, y, width, height, theme.smallRadius());
            controlStroke(theme.border(), .8F, x, y, width, height, theme.smallRadius());
            canvas.centeredText(text, x + width / 2, y + height / 2, 10, theme.text(), Font.PLAIN, theme.fontFamily());
            stepButton(key + ":down", "\u2212", x, y, side, height, enabled && stored > minimum, key, -step, minimum, maximum);
            stepButton(key + ":up", "+", x + width - side, y, side, height, enabled && stored < maximum, key, step, minimum, maximum);
        });
        describe(key + ":up", UiNarration.Role.BUTTON, "Increase", text);
        describe(key + ":down", UiNarration.Role.BUTTON, "Decrease", text);
        return stored;
    }

    private void stepButton(String id, String symbol, float x, float y, float width, float height, boolean enabled,
                            String key, double delta, double minimum, double maximum) {
        float hover = enabled ? animate("button:" + id + ":hover", hovered(id), 120, UiEasing.PAPER, controlRepaintBounds(x, y, width, height, 4)) : 0;
        if (hover > 0) controlFill(UiCanvas.alpha(theme.text(), Math.round(22 * hover)), x + 3, y + 3, width - 6, height - 6, theme.smallRadius());
        canvas.centeredText(symbol, x + width / 2, y + height / 2, 12, enabled ? theme.text() : UiCanvas.alpha(theme.mutedText(), 110), Font.BOLD, theme.fontFamily());
        if (focused(id)) controlFocusRing(x + 1, y + 1, width - 2, height - 2, theme.smallRadius());
        if (enabled) internalHit(id, "step:" + delta + ":" + minimum + ":" + maximum + ":" + key, x, y, width, height);
    }

    /** A value without a trailing ".0" when its step is whole, otherwise with up to four decimals. */
    static String formatNumber(double value, double step) {
        if (step == Math.rint(step) && value == Math.rint(value) && Math.abs(value) < 1e15) return Long.toString((long) value);
        String text = String.format(java.util.Locale.ROOT, "%.4f", value);
        text = text.replaceAll("0+$", "");
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }

    /**
     * A button that shows a key and, once clicked, takes the next key pressed as its new value.
     * The stored value is the GLFW key code; Escape while listening stores {@link UiKeyNames#UNBOUND}.
     * Returns the stored code. Read it later with {@code (int) screen.numberValue(key, fallbackKey)}.
     */
    public int keybind(String key, float x, float y, float width, float height, int fallbackKey) {
        return keybind(key, x, y, width, height, fallbackKey, false);
    }

    /**
     * A key binding that, with {@code mouseButtons}, also takes a mouse button clicked while it
     * listens. A button is stored as {@link UiKeyNames#mouse}; {@link UiKeyNames#isDown} reads either.
     */
    public int keybind(String key, float x, float y, float width, float height, int fallbackKey, boolean mouseButtons) {
        return keybind(key, x, y, width, height, fallbackKey, mouseButtons, true);
    }

    /**
     * {@link #keybind(String, float, float, float, float, int, boolean)} that can be turned off: a
     * disabled binding is dimmed, keeps its key, takes no click and is skipped by Tab.
     */
    public int keybind(String key, float x, float y, float width, float height, int fallbackKey, boolean mouseButtons,
                       boolean enabled) {
        state.putIfAbsent(key, fallbackKey);
        int code = (int) numberValue(key, fallbackKey);
        boolean listening = enabled && key.equals(interactions.live.capturingKey);
        float hover = animate("button:" + key + ":hover", enabled && hovered(key), 120, UiEasing.PAPER, controlRepaintBounds(x, y, width, height, 4));
        int fill = UiCanvas.mix(theme.raisedSurface(), 0xFFFFFFFF, .08F * hover);
        String label = canvas.ellipsize(listening ? mouseButtons ? "Press a key or button\u2026" : "Press a key\u2026" : UiKeyNames.name(code),
            width - 12, 9, Font.BOLD, theme.fontFamily());
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            controlFill(listening ? UiCanvas.mix(theme.raisedSurface(), accent, .25F) : fill, x, y, width, height, theme.smallRadius());
            controlStroke(listening ? accent : theme.border(), listening ? 1.2F : .8F, x, y, width, height, theme.smallRadius());
            canvas.centeredText(label, x + width / 2, y + height / 2, 9,
                code == UiKeyNames.UNBOUND && !listening ? theme.mutedText() : theme.text(), Font.BOLD, theme.fontFamily());
        });
        if (enabled && focused(key)) controlFocusRing(x - 2, y - 2, width + 4, height + 4, theme.smallRadius() + 2);
        describe(key, UiNarration.Role.BUTTON, "Key binding", listening ? "press a key" : UiKeyNames.name(code));
        if (enabled) internalHit(key, (mouseButtons ? "mousebind:" : "keybind:") + key, x, y, width, height);
        return code;
    }

    /** The colour stored under {@code key} by {@link #colorPicker} or as hex text, or {@code fallback}. */
    public int colorValue(String key, int fallback) {
        return UiColor.hex(stringValue(key, null), fallback);
    }

    /** Height of a {@link #colorPicker}, with or without its opacity slider. */
    public static float colorPickerHeight(boolean opacity) { return (opacity ? 4 : 3) * 24 + 34; }

    /**
     * A colour picker: hue, saturation and brightness sliders, an optional opacity slider, and a hex
     * field beside a swatch. The colour is stored under {@code key} as hex text such as {@code #58A6FF},
     * so it saves with {@link UiScreen#settings} and can be typed or pasted. The sliders keep their
     * positions under {@code key + ":hue"}, {@code ":saturation"}, {@code ":brightness"} and
     * {@code ":opacity"}. Returns the colour; it is {@link #colorPickerHeight} tall.
     */
    public int colorPicker(String key, float x, float y, float width, int fallback, boolean opacity) {
        int chosen = opacity ? fallback : fallback | 0xFF000000;
        state.putIfAbsent(key, UiColor.hex(chosen));
        String hueKey = key + ":hue", saturationKey = key + ":saturation", brightnessKey = key + ":brightness", opacityKey = key + ":opacity";
        String syncedKey = key + ":synced", slidersKey = key + ":sliders";
        Integer typed = UiColor.parse(stringValue(key, null));
        Integer synced = UiColor.parse(stringValue(syncedKey, null));
        int color = typed != null ? typed : synced != null ? synced : chosen;
        if (!opacity) color |= 0xFF000000;
        String sliders = numberValue(hueKey, -1) + "," + numberValue(saturationKey, -1) + "," + numberValue(brightnessKey, -1) + "," + numberValue(opacityKey, -1);
        if (synced == null || typed != null && color != synced) {
            // First paint, or the hex text or a caller changed the colour: move the sliders to it.
            float[] hsv = UiColor.toHsv(color);
            // A grey has no hue and black no saturation; keep where those sliders were.
            if (hsv[1] > 0 || !(state.get(hueKey) instanceof Number)) state.put(hueKey, (double) hsv[0]);
            if (hsv[2] > 0 || !(state.get(saturationKey) instanceof Number)) state.put(saturationKey, (double) hsv[1]);
            state.put(brightnessKey, (double) hsv[2]);
            state.put(opacityKey, (color >>> 24) / 255D);
            state.put(syncedKey, UiColor.hex(color));
            state.put(slidersKey, numberValue(hueKey, 0) + "," + numberValue(saturationKey, 0) + "," + numberValue(brightnessKey, 0) + "," + numberValue(opacityKey, 1));
        } else if (!sliders.equals(stringValue(slidersKey, ""))) {
            // A slider moved: the colour follows it.
            color = UiColor.hsv((float) numberValue(hueKey, 0), (float) numberValue(saturationKey, 0), (float) numberValue(brightnessKey, 0),
                opacity ? (float) numberValue(opacityKey, 1) : 1);
            state.put(key, UiColor.hex(color));
            state.put(syncedKey, UiColor.hex(color));
            state.put(slidersKey, sliders);
            interactions.live.valueChanges.add(key);
        }
        float hue = (float) numberValue(hueKey, 0), saturation = (float) numberValue(saturationKey, 0), brightness = (float) numberValue(brightnessKey, 0);
        int opaque = color | 0xFF000000, shown = color;
        float row = y;
        colorSlider(hueKey, hueKey, x, row, width, 0, 360, (track, w) -> {
            for (int i = 0; i < 6; i++) canvas.gradientRect(UiColor.hsv(i * 60, 1, 1, 1), UiColor.hsv(i * 60 + 60, 1, 1, 1), 0,
                track.x() + w / 6 * i - (i == 0 ? 0 : .5F), track.y(), w / 6 + (i == 0 ? 0 : .5F), track.height(), 0);
        });
        row += 24;
        colorSlider(saturationKey, saturationKey, x, row, width, 0, 1, (track, w) ->
            canvas.gradientRect(UiColor.hsv(hue, 0, brightness, 1), UiColor.hsv(hue, 1, brightness, 1), 0, track.x(), track.y(), w, track.height(), 0));
        row += 24;
        colorSlider(brightnessKey, brightnessKey, x, row, width, 0, 1, (track, w) ->
            canvas.gradientRect(0xFF000000, UiColor.hsv(hue, saturation, 1, 1), 0, track.x(), track.y(), w, track.height(), 0));
        row += 24;
        if (opacity) {
            colorSlider(opacityKey, opacityKey, x, row, width, 0, 1, (track, w) ->
                canvas.gradientRect(opaque & 0xFFFFFF, opaque, 0, track.x(), track.y(), w, track.height(), 0));
            row += 24;
        }
        controlFill(shown, x, row + 2, 30, 30, theme.smallRadius());
        controlStroke(theme.border(), .8F, x, row + 2, 30, 30, theme.smallRadius());
        textField(key, key, opacity ? "#AARRGGBB" : "#RRGGBB", x + 38, row + 2, Math.max(40, width - 38), 30, UiColor.hex(color), 9);
        return color;
    }

    private void colorSlider(String id, String key, float x, float y, float width, double minimum, double maximum,
                             BiConsumer<UiRect, Float> track) {
        paintedSlider(id, key, x, y, width, 18, minimum, maximum, minimum, (paint, slider) -> {
            UiRect bar = new UiRect(x, y + 4, width, 10);
            paint.withRoundedClip(bar.x(), bar.y(), bar.width(), bar.height(), 5, () -> track.accept(bar, width));
            paint.strokeRoundRect(theme.border(), .8F, bar.x(), bar.y(), bar.width(), bar.height(), 5);
            // The knob stays inside the track's ends.
            float knob = x + 7 + (width - 14) * slider.position();
            paint.circle(0xFFFFFFFF, knob, y + 9, slider.pressed() ? 7.5F : 6.5F);
            paint.strokeCircle(0x66000000, 1, knob, y + 9, slider.pressed() ? 7.5F : 6.5F);
        });
    }

    /**
     * Lays out labelled settings rows in {@code bounds}, scrolling when they do not fit:
     * {@code ui.form("settings", bounds, form -> { form.toggle("Show hints", "hints", true); ... })}.
     * {@code rows} runs to measure and again to draw, with one extra measurement when a scrollbar is needed.
     */
    public void form(String id, UiRect bounds, Consumer<UiForm> rows) {
        java.util.Objects.requireNonNull(rows, "rows");
        if (id == null || id.isBlank() || bounds == null) return;
        var measure = new UiForm(this, false, bounds.x(), bounds.y(), bounds.width());
        rows.accept(measure);
        if (measure.height() <= bounds.height()) {
            rows.accept(new UiForm(this, true, bounds.x(), bounds.y(), bounds.width()));
            return;
        }
        // Leave room for the scroll bar beside the controls; wrapped notes are measured at that width.
        float width = bounds.width() - 10;
        var narrow = new UiForm(this, false, bounds.x(), bounds.y(), width);
        rows.accept(narrow);
        scroll(id, bounds, narrow.height(), inner -> rows.accept(new UiForm(inner, true, bounds.x(), bounds.y(), width)));
    }

    /** A single-line text field whose id is its state key; returns its text. */
    public String textField(String key, String placeholder, float x, float y, float width, String fallback) {
        return textField(key, key, placeholder, x, y, width, fallback);
    }

    /** A single-line text field whose id is its state key, filling {@code bounds}; returns its text. */
    public String textField(String key, String placeholder, UiRect bounds, String fallback) {
        return textField(key, key, placeholder, bounds.x(), bounds.y(), bounds.width(), bounds.height(), fallback, 256);
    }

    /** A native, keyboard-editable single-line text field. */
    public String textField(String id, String key, String placeholder, float x, float y, float width,
                            String fallback) {
        return textField(id, key, placeholder, x, y, width, 30, fallback, 256);
    }

    /** Single-line text field with the default height and an explicit user-insertion length limit. */
    public String textField(String id, String key, String placeholder, float x, float y, float width,
                            String fallback, int maxLength) {
        return textField(id, key, placeholder, x, y, width, 30, fallback, maxLength);
    }

    /**
     * Paints a button that opens a native action menu anchored directly beneath it.
     * Selecting an item emits its normal action string through the screen event listener.
     */
    public void menuButton(String id, String label, float x, float y, float width, float height,
                           ButtonStyle style, Shape shape, List<UiMenuItem> items) {
        menuButton(id, label, x, y, width, height, style, shape, items, menuStyle());
    }

    /** Menu trigger with an independently styled popup. */
    public void menuButton(String id, String label, float x, float y, float width, float height,
                           ButtonStyle style, Shape shape, List<UiMenuItem> items, UiMenuStyle menuStyle) {
        java.util.Objects.requireNonNull(menuStyle, "menuStyle");
        if (id == null || id.isBlank() || items == null || items.isEmpty()) return;
        button(id, label, internalAction("menu:" + id), x, y, width, height, style, shape);
        registerMenu(id, x, y, width, height, items, null, menuStyle);
    }

    /** Styled menu trigger; popup rows have their own independent style. */
    public void menuButton(String id, String label, float x, float y, float width, float height,
                           UiButtonStyle triggerStyle, List<UiMenuItem> items, UiMenuStyle menuStyle) {
        menuButton(id, label, x, y, width, height, triggerStyle, true, items, menuStyle);
    }

    /**
     * Styled menu trigger with an optional leading icon and a trailing down arrow, so it reads as
     * a menu rather than a plain button. Size it with {@link #menuButtonWidth}.
     */
    public void menuButton(String id, String label, UiSymbol icon, float x, float y, float width, float height,
                           UiButtonStyle triggerStyle, boolean enabled, List<UiMenuItem> items) {
        menuButton(id, label, icon, x, y, width, height, triggerStyle, enabled, items, menuStyle());
    }

    /** {@link #menuButton(String, String, UiSymbol, float, float, float, float, UiButtonStyle, boolean, List)} with a styled popup. */
    public void menuButton(String id, String label, UiSymbol icon, float x, float y, float width, float height,
                           UiButtonStyle triggerStyle, boolean enabled, List<UiMenuItem> items, UiMenuStyle menuStyle) {
        java.util.Objects.requireNonNull(menuStyle, "menuStyle");
        boolean available = enabled && items != null && !items.isEmpty();
        recordButtonState(id, label, available);
        java.awt.Shape outline = paintStyledButton(id, label, icon, true, x, y, width, height, triggerStyle, available, false);
        describe(id, UiNarration.Role.BUTTON, label, null);
        if (available) {
            styledHit(id, internalAction("menu:" + id), x, y, width, height, outline);
            registerMenu(id, x, y, width, height, items, null, menuStyle);
        }
    }

    /** Styled menu trigger with normal focus, semantic label and disabled handling. */
    public void menuButton(String id, String label, float x, float y, float width, float height,
                           UiButtonStyle triggerStyle, boolean enabled, List<UiMenuItem> items, UiMenuStyle menuStyle) {
        java.util.Objects.requireNonNull(menuStyle, "menuStyle");
        boolean available = enabled && items != null && !items.isEmpty();
        recordButtonState(id, label, available);
        button(id, label, internalAction("menu:" + id), x, y, width, height, triggerStyle, available);
        if (available) {
            labelTooltip(id, label);
            registerMenu(id, x, y, width, height, items, null, menuStyle);
        }
    }

    /**
     * Custom menu trigger using the same painter/state, automatic focus ring and disabled opacity
     * as paintedButton. The painter draws only the trigger; PaneLib owns popup input and placement.
     */
    public void paintedMenuButton(String id, String label, float x, float y, float width, float height,
                                  float radius, boolean enabled, List<UiMenuItem> items, UiMenuStyle menuStyle,
                                  BiConsumer<UiCanvas, UiButtonState> painter) {
        java.util.Objects.requireNonNull(menuStyle, "menuStyle");
        boolean available = enabled && items != null && !items.isEmpty();
        paintedButton(id, label, internalAction("menu:" + id), x, y, width, height, radius, available, painter);
        if (available) registerMenu(id, x, y, width, height, items, null, menuStyle);
    }

    private void registerMenu(String id, float x, float y, float width, float height,
                              List<UiMenuItem> items, String selectedItemId, UiMenuStyle menuStyle) {
        UiRect anchor = new UiRect(x + offsetX, y + offsetY, width, height);
        if (inputClip != null) anchor = intersect(anchor, inputClip);
        if (anchor.width() > 0 && anchor.height() > 0) menus.add(new UiMenu(id, anchor, items, selectedItemId, menuStyle));
    }

    /** A dropdown whose id is its state key, filling {@code bounds}; returns the selected value. */
    public String dropdown(String key, UiRect bounds, String fallback, List<UiSelectOption> options) {
        return dropdown(key, key, bounds.x(), bounds.y(), bounds.width(), bounds.height(), fallback, options);
    }

    /**
     * Paints a native single-value selector. Choosing an option writes {@code key}, emits a
     * normal {@code value} event, and closes the popup.
     */
    public String dropdown(String id, String key, float x, float y, float width, float height,
                           String fallback, List<UiSelectOption> options) {
        return dropdown(id, key, x, y, width, height, fallback, options, menuStyle());
    }

    /** Single-value selector with independently styled popup rows. */
    public String dropdown(String id, String key, float x, float y, float width, float height,
                           String fallback, List<UiSelectOption> options, UiMenuStyle menuStyle) {
        return dropdown(id, key, x, y, width, height, fallback, options, buttonStyle(), true, menuStyle);
    }

    /** Styled selected-value trigger. Unset colors/font inherit the selector's theme defaults. */
    public String dropdown(String id, String key, float x, float y, float width, float height,
                           String fallback, List<UiSelectOption> options, UiButtonStyle triggerStyle, UiMenuStyle menuStyle) {
        return dropdown(id, key, x, y, width, height, fallback, options, triggerStyle, true, menuStyle);
    }

    /** Styled selector with an explicit enabled state; labels fit before the arrow and are clipped. */
    public String dropdown(String id, String key, float x, float y, float width, float height,
                           String fallback, List<UiSelectOption> options, UiButtonStyle triggerStyle,
                           boolean enabled, UiMenuStyle menuStyle) {
        java.util.Objects.requireNonNull(menuStyle, "menuStyle");
        if (id == null || id.isBlank() || key == null || key.isBlank() || options == null || options.isEmpty())
            return fallback == null ? "" : fallback;
        Selection selection = selection(key, fallback, options);
        recordButtonState(id, selection.label().isBlank() ? id : selection.label(), enabled);
        java.awt.Shape outline = paintStyledButton(id, selection.label(), x, y, width, height, triggerStyle, enabled, true);
        if (enabled) {
            styledHit(id, internalAction("menu:" + id), x, y, width, height, outline);
            tooltip(id, selection.label());
            registerMenu(id, x, y, width, height, selection.items(), selection.itemId(), menuStyle);
        }
        return selection.value();
    }

    /**
     * Custom selected-value trigger. The painter state's label is the current option's display
     * label (or unmatched value); binding, focus, disabled opacity and popup navigation stay native.
     */
    public String paintedDropdown(String id, String key, float x, float y, float width, float height,
                                  String fallback, List<UiSelectOption> options, float radius, boolean enabled,
                                  UiMenuStyle menuStyle, BiConsumer<UiCanvas, UiButtonState> painter) {
        java.util.Objects.requireNonNull(menuStyle, "menuStyle");
        java.util.Objects.requireNonNull(painter, "painter");
        if (id == null || id.isBlank() || key == null || key.isBlank() || options == null || options.isEmpty())
            return fallback == null ? "" : fallback;
        Selection selection = selection(key, fallback, options);
        paintedButton(id, selection.label().isBlank() ? id : selection.label(), internalAction("menu:" + id),
            x, y, width, height, radius, enabled, painter);
        if (enabled) registerMenu(id, x, y, width, height, selection.items(), selection.itemId(), menuStyle);
        return selection.value();
    }

    private record Selection(String value, String label, String itemId, List<UiMenuItem> items) { }

    private Selection selection(String key, String fallback, List<UiSelectOption> options) {
        String selected = stringValue(key, fallback == null ? options.getFirst().value() : fallback);
        state.putIfAbsent(key, selected);
        String label = selected;
        String selectedItemId = null;
        List<UiMenuItem> items = new java.util.ArrayList<>(options.size());
        for (int i = 0; i < options.size(); i++) {
            UiSelectOption option = options.get(i);
            if (selectedItemId == null && option.value().equals(selected)) {
                label = option.label();
                selectedItemId = "option-" + i;
            }
            items.add(new UiMenuItem("option-" + i, option.label(), internalAction("dropdown:" + UiValueKey.encode(key) + "=" + option.value())));
        }
        return new Selection(selected, label, selectedItemId, items);
    }

    /** Paints a button that opens a native modal confirmation dialog. */
    public void dialogButton(String id, String label, float x, float y, float width, float height,
                             ButtonStyle style, Shape shape, UiDialog dialog) {
        if (id == null || id.isBlank() || dialog == null) return;
        button(id, label, internalAction("dialog:" + id), x, y, width, height, style, shape);
        dialogs.add(new UiDialogRequest(id, dialog));
    }

    /** Styled confirmation trigger; dialog appearance remains independently configured on the dialog. */
    public void dialogButton(String id, String label, float x, float y, float width, float height,
                             UiButtonStyle triggerStyle, UiDialog dialog) {
        dialogButton(id, label, x, y, width, height, triggerStyle, true, dialog);
    }

    /** Styled confirmation trigger with an explicit enabled state. */
    public void dialogButton(String id, String label, float x, float y, float width, float height,
                             UiButtonStyle triggerStyle, boolean enabled, UiDialog dialog) {
        java.util.Objects.requireNonNull(dialog, "dialog");
        recordButtonState(id, label, enabled);
        button(id, label, internalAction("dialog:" + id), x, y, width, height, triggerStyle, enabled);
        if (enabled) {
            labelTooltip(id, label);
            dialogs.add(new UiDialogRequest(id, dialog));
        }
    }

    /** Custom confirmation trigger with standard button state, focus ring and disabled opacity. */
    public void paintedDialogButton(String id, String label, float x, float y, float width, float height,
                                    float radius, boolean enabled, UiDialog dialog,
                                    BiConsumer<UiCanvas, UiButtonState> painter) {
        java.util.Objects.requireNonNull(dialog, "dialog");
        paintedButton(id, label, internalAction("dialog:" + id), x, y, width, height, radius, enabled, painter);
        if (enabled) dialogs.add(new UiDialogRequest(id, dialog));
    }

    /** A native, keyboard-editable single-line text field with an explicit height and limit. */
    public String textField(String id, String key, String placeholder, float x, float y, float width, float height,
                            String fallback, int maxLength) {
        return paintTextField(id, key, placeholder, x, y, width, height, fallback, maxLength, false, inputStyle());
    }

    /** Password field with the same native editing behavior but masked paint output. */
    public String passwordField(String id, String key, String placeholder, float x, float y, float width,
                                String fallback) {
        return paintTextField(id, key, placeholder, x, y, width, 30, fallback, 256, true, inputStyle());
    }

    /** Password field with the default height and an explicit user-insertion length limit. */
    public String passwordField(String id, String key, String placeholder, float x, float y, float width,
                                String fallback, int maxLength) {
        return paintTextField(id, key, placeholder, x, y, width, 30, fallback, maxLength, true, inputStyle());
    }

    /** Password field with an explicit height and user-insertion length limit. */
    public String passwordField(String id, String key, String placeholder, float x, float y, float width,
                                float height, String fallback, int maxLength) {
        return paintTextField(id, key, placeholder, x, y, width, height, fallback, maxLength, true, inputStyle());
    }

    /** Explicit typography shared by paint, caret, selection, clipping, and pointer placement. */
    public String textField(String id, String key, String placeholder, float x, float y, float width, float height,
                            String fallback, int maxLength, UiInputStyle style) {
        return paintTextField(id, key, placeholder, x, y, width, height, fallback, maxLength, false, style);
    }

    /**
     * {@link #textField(String, String, String, float, float, float, float, String, int, UiInputStyle)}
     * that can be turned off: a disabled field is dimmed, shows its text, cannot be focused or
     * edited, and is skipped by Tab.
     */
    public String textField(String id, String key, String placeholder, float x, float y, float width, float height,
                            String fallback, int maxLength, UiInputStyle style, boolean enabled) {
        return paintTextField(id, key, placeholder, x, y, width, height, fallback, maxLength, false, style, enabled, 0, 0);
    }

    /** A password field with an explicit height, limit and style; its characters are painted masked and never narrated. */
    public String passwordField(String id, String key, String placeholder, float x, float y, float width, float height,
                                String fallback, int maxLength, UiInputStyle style) {
        return paintTextField(id, key, placeholder, x, y, width, height, fallback, maxLength, true, style);
    }

    private void paintInputSurface(UiInputAppearance paint, boolean focused,
                                   float x, float y, float width, float height) {
        float radius = Math.min(UiInputAppearance.metric(paint.radius(), theme.smallRadius()), Math.max(0, height / 2));
        UiShape shape = paint.radius() == null ? interactions.controlShape : null;
        int background = UiInputAppearance.color(paint.background(), theme.raisedSurface());
        if (shape == null) canvas.roundRect(background, x, y, width, height, radius);
        else canvas.shape(background, x, y, width, height, shape);
        float stroke = focused ? UiInputAppearance.metric(paint.focusWidth(), 1.2F) : UiInputAppearance.metric(paint.borderWidth(), .8F);
        int edge = focused ? UiInputAppearance.color(paint.focus(), accent) : UiInputAppearance.color(paint.border(), theme.border());
        if (stroke > 0 && shape == null) canvas.strokeRoundRect(edge, stroke, x, y, width, height, radius);
        else if (stroke > 0) canvas.strokeShape(edge, stroke, x, y, width, height, shape);
    }

    /** Custom painting with normal pointer/keyboard activation, focus ring and disabled handling.
     * The label supplies the button narration and optional tooltip. */
    public void paintedButton(String id, String label, String action, float x, float y, float width, float height,
                              float radius, boolean enabled, java.util.function.BiConsumer<UiCanvas, UiButtonState> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        if (!Float.isFinite(radius) || radius < 0) throw new IllegalArgumentException("Invalid button radius");
        var state = recordButtonState(id, label, enabled);
        canvas.withOpacity(enabled ? 1 : .42F, () -> painter.accept(canvas, state));
        if (state.focused()) drawFocusRing(accent, x - 2, y - 2, width + 4, height + 4, radius + 2);
        if (enabled) {
            hit(id, action, x, y, width, height);
            labelTooltip(id, label);
        }
    }

    /**
     * Custom-shaped control whose pointer target is exactly {@code outline}, so the empty corners of
     * a hexagon, chevron or ring segment never take clicks or hover. Build the outline from
     * {@code canvas().path()} in this context's coordinates; the painter may fill or stroke it.
     * Focus ring, keyboard activation, tooltip and disabled opacity match {@link #paintedButton}.
     */
    public void shapedButton(String id, String label, String action, UiPath outline, boolean enabled,
                             BiConsumer<UiCanvas, UiButtonState> painter) {
        java.util.Objects.requireNonNull(outline, "outline");
        java.util.Objects.requireNonNull(painter, "painter");
        var state = recordButtonState(id, label, enabled);
        canvas.withOpacity(enabled ? 1 : .42F, () -> painter.accept(canvas, state));
        java.awt.Shape shape = outline.shape();
        if (state.focused()) canvas.shapeFocusRing(accent, shape);
        if (!enabled) return;
        var bounds = shape.getBounds2D();
        addHit(id, action, (float) bounds.getX(), (float) bounds.getY(), (float) bounds.getWidth(), (float) bounds.getHeight(),
            (float) bounds.getX(), (float) bounds.getWidth(), shape);
        labelTooltip(id, label);
    }

    private UiButtonState recordButtonState(String id, String label, boolean enabled) {
        describe(id, UiNarration.Role.BUTTON, label, null);
        requireConsumerInteractionId(id);
        if (label == null || label.isBlank()) throw new IllegalArgumentException("A button needs a descriptive label");
        var state = new UiButtonState(label, enabled, enabled && hovered(id), enabled && pressed(id), enabled && focused(id));
        interactions.buttons.put(id, state);
        return state;
    }

    private String paintTextField(String id, String key, String placeholder, float x, float y, float width,
                                  float height, String fallback, int maxLength, boolean masked, UiInputStyle style) {
        return paintTextField(id, key, placeholder, x, y, width, height, fallback, maxLength, masked, style, true, 0, 0);
    }

    /** A single-line field; {@code leftInset} and {@code rightInset} keep room inside its padding for an icon or a button. */
    private String paintTextField(String id, String key, String placeholder, float x, float y, float width,
                                  float height, String fallback, int maxLength, boolean masked, UiInputStyle style,
                                  boolean enabled, float leftInset, float rightInset) {
        java.util.Objects.requireNonNull(style);
        UiInputAppearance paint = style.appearance();
        String family = style.fontFamily() == null ? theme.fontFamily() : style.fontFamily();
        float size = style.fontSize(); int fontStyle = style.fontStyle();
        float paddingX = Math.min(style.paddingX(), Math.max(0, width / 2));
        float paddingY = Math.min(style.paddingY(), Math.max(0, height / 2));
        String initial = fallback == null ? "" : fallback;
        String value = stringValue(key, initial);
        String displayValue = masked ? "•".repeat(value.length()) : value;
        state.putIfAbsent(key, value);
        boolean focused = enabled && focused(id);
        UiTextBoundary.Index boundaries = UiTextBoundary.index(value);
        int cursor = focused && textInput != null ? boundaries.floor(textInput.cursor()) : value.length();
        int selectionStart = focused && textInput != null ? boundaries.floor(textInput.selectionStart()) : cursor;
        int selectionEnd = focused && textInput != null ? boundaries.floor(textInput.selectionEnd()) : cursor;
        float textHeight = canvas.textHeight(size, fontStyle, family);
        float textX = x + paddingX + leftInset, textY = y + (height - textHeight) / 2;
        float innerWidth = Math.max(0, width - paddingX * 2 - leftInset - rightInset);
        UiShapedText shaped=canvas.shapeText(displayValue,size,fontStyle,family,focused?interactions.textLayouts:interactions.restingLayouts);
        float cursorX = shaped.x(cursor);
        float textOffset = Math.max(0, cursorX - innerWidth + 3);
        canvas.withOpacity(enabled ? 1 : .42F, () -> {
            paintInputSurface(paint, focused, x, y, width, height);
            canvas.withClip(textX, y + paddingY, innerWidth, Math.max(0, height - paddingY * 2), () -> {
                if (!value.isEmpty()) {
                    if (selectionEnd > selectionStart) {
                        canvas.shapedSelection(shaped,selectionStart,selectionEnd,textX-textOffset,textY,textHeight,UiInputAppearance.color(paint.selection(), UiCanvas.fade(accent,.45F)));
                    }
                    canvas.shapedText(shaped,textX-textOffset,textY,UiInputAppearance.color(paint.text(), theme.text()));
                } else if (!focused && placeholder != null && !placeholder.isEmpty()) {
                    canvas.shapedText(canvas.shapeText(placeholder,size,fontStyle,family),textX,textY,UiInputAppearance.color(paint.placeholder(), theme.mutedText()));
                }
                if (focused) {
                    float caretX = textX + cursorX - textOffset;
                    canvas.line(UiInputAppearance.color(paint.caret(), accent), 1, caretX, textY, caretX, textY + textHeight);
                }
            });
        });
        describe(id, masked ? UiNarration.Role.PASSWORD : UiNarration.Role.TEXT_FIELD, placeholder, masked ? null : value);
        if (!enabled) return value;
        interactions.live.typography.put(id, new UiInputTypography(size, fontStyle, family, UiInputAppearance.color(paint.text(), theme.text()), accent, theme.raisedSurface()));
        internalHit(id, "input:" + key, x, y, width, height);
        float[] carets = new float[value.length() + 1];
        java.util.Arrays.fill(carets, Float.NaN);
        // Masked display positions are indexed using the original value's grapheme boundaries.
        for (int i = 0; i <= value.length();) {
            carets[i] = textX - textOffset + shaped.x(i);
            if (i == value.length()) break;
            i = boundaries.next(i);
        }
        float[] caretYs = new float[carets.length];
        java.util.Arrays.fill(caretYs, y + height / 2);
        addInput(id, key, x, y, width, height, maxLength, false, carets, caretYs, List.of(), masked);
        return value;
    }

    /** Native multiline editor with soft wrapping, selection, clipboard, and pointer caret placement. */
    public String textArea(String id, String key, String placeholder, float x, float y, float width,
                           float height, String fallback) {
        return textArea(id, key, placeholder, x, y, width, height, fallback, 4096);
    }

    /** Native multiline editor with an explicit user-insertion limit (UTF-16 units).
     * Existing programmatic/fallback values are not truncated. */
    public String textArea(String id, String key, String placeholder, float x, float y, float width,
                           float height, String fallback, int maxLength) {
        return textArea(id, key, placeholder, x, y, width, height, fallback, maxLength, inputStyle());
    }

    /** Multiline input with retained wheel browsing and caret reveal on editing/navigation. */
    public String textArea(String id, String key, String placeholder, float x, float y, float width,
                           float height, String fallback, int maxLength, UiInputStyle style) {
        return paintTextArea(id, key, placeholder, x, y, width, height, fallback, maxLength, style, false, false, null, UiScrollFollow.NONE);
    }

    /**
     * Read-only, scrollable text that can be selected and copied but not edited, such as a log,
     * a chat transcript or generated code. {@code text} is shown as given on every paint. With
     * {@code lineNumbers}, each line of {@code text} is numbered in a gutter on its first visual row.
     * Web links are underlined in the accent colour and open, through Minecraft's link
     * confirmation, when clicked.
     */
    public void textView(String id, String text, float x, float y, float width, float height,
                         UiInputStyle style, boolean lineNumbers) {
        textView(id, text, x, y, width, height, style, lineNumbers, UiScrollFollow.NONE);
    }

    /**
     * {@link #textView(String, String, float, float, float, float, UiInputStyle, boolean)} that can
     * follow new text: with {@link UiScrollFollow#WHEN_AT_END} a view showing its last line keeps
     * showing it as text is added, like a log. {@code scrollTo}, {@code scrollToEnd},
     * {@link #scrollAtEnd} and {@link #scrollOffset} work on the view's id.
     */
    public void textView(String id, String text, float x, float y, float width, float height,
                         UiInputStyle style, boolean lineNumbers, UiScrollFollow follow) {
        textView(id, UiRichText.plain(text), x, y, width, height, style, lineNumbers, follow);
    }

    /**
     * A text view whose runs keep their own colours, underlines and strikethroughs, such as a log
     * with red error lines. The view's font is used throughout, so bold and italic runs are drawn
     * in it as well.
     */
    public void textView(String id, UiRichText text, float x, float y, float width, float height,
                         UiInputStyle style, boolean lineNumbers, UiScrollFollow follow) {
        String key = "pane:view:" + id;
        UiRichText rich = text == null ? UiRichText.plain("") : text;
        state.put(key, UiTextBoundary.normalizeLines(rich.plainText()));
        paintTextArea(id, key, null, x, y, width, height, "", 0, style, true, lineNumbers, rich,
            follow == null ? UiScrollFollow.NONE : follow);
    }

    /** {@link #textView(String, String, float, float, float, float, UiInputStyle, boolean)} in the default style, without line numbers. */
    public void textView(String id, String text, float x, float y, float width, float height) {
        textView(id, text, x, y, width, height, inputStyle(), false);
    }

    private String paintTextArea(String id, String key, String placeholder, float x, float y, float width,
                                 float height, String fallback, int maxLength, UiInputStyle style,
                                 boolean readOnly, boolean lineNumbers, UiRichText rich, UiScrollFollow follow) {
        java.util.Objects.requireNonNull(style);
        UiInputAppearance paint = style.appearance();
        String family = style.fontFamily() == null ? theme.fontFamily() : style.fontFamily();
        float size = style.fontSize(); int fontStyle = style.fontStyle();
        float paddingX = Math.min(style.paddingX(), Math.max(0, width / 2));
        float paddingY = Math.min(style.paddingY(), Math.max(0, height / 2));
        float textHeight = canvas.textHeight(size, fontStyle, family);
        String value = UiTextBoundary.normalizeLines(stringValue(key, fallback == null ? "" : fallback));
        // Normalize text, but a painter must never silently replace consumer state of another type.
        Object stored = state.get(key);
        if (stored == null || stored instanceof String && !value.equals(stored)) state.put(key, value);
        boolean focused = focused(id);
        UiTextBoundary.Index boundaries = UiTextBoundary.index(value);
        int cursor = focused && textInput != null ? boundaries.floor(textInput.cursor()) : value.length();
        int selectionStart = focused && textInput != null
            ? boundaries.floor(textInput.selectionStart()) : cursor;
        int selectionEnd = focused && textInput != null
            ? boundaries.floor(textInput.selectionEnd()) : cursor;
        paintInputSurface(paint, focused, x, y, width, height);

        // Line numbers take a gutter sized for the largest number, so the text never shifts as it grows.
        int logicalLines = 1;
        if (lineNumbers) for (int i = 0; i < value.length(); i++) if (value.charAt(i) == '\n') logicalLines++;
        float numberSize = size * .85F;
        float gutter = lineNumbers ? Math.round(canvas.textWidth(String.valueOf(logicalLines), numberSize, Font.PLAIN, family) + size) : 0;
        float textX = x + paddingX + gutter;
        float firstBaseline = y + paddingY;
        float innerWidth = Math.max(0, width - paddingX * 2 - gutter);
        float lineHeight = Math.max(textHeight, style.lineHeight());
        List<UiShapedText.Line> lines = canvas.wrapShapedText(value,innerWidth,size,fontStyle,family,focused?interactions.textLayouts:interactions.restingLayouts);
        List<UiTextLine> visualLines = new java.util.ArrayList<>();
        float[] caretXs = new float[value.length() + 1];
        float[] caretYs = new float[value.length() + 1];
        java.util.Arrays.fill(caretXs, Float.NaN);
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            UiShapedText.Line line = lines.get(lineIndex);
            float baseline = firstBaseline + lineIndex * lineHeight;
            float[] lineXs = new float[line.end() - line.start() + 1];
            java.util.Arrays.fill(lineXs, Float.NaN);
            for (int index = line.start(); index <= line.end();) {
                caretXs[index] = textX + Math.min(innerWidth, line.text().x(index-line.start()));
                caretYs[index] = baseline + textHeight / 2;
                lineXs[index - line.start()] = caretXs[index];
                if (index == line.end()) break;
                index = boundaries.next(index);
            }
            visualLines.add(new UiTextLine(line.start(), line.end(), lineXs, baseline + textHeight / 2));
        }
        if (focused && textInput != null && textInput.upstream()) {
            for (UiTextLine line : visualLines) if (cursor == line.end()) {
                caretXs[cursor] = line.x(cursor); caretYs[cursor] = line.y(); break;
            }
        }

        float innerHeight = Math.max(0, height - paddingY * 2);
        UiEditorViewport editor=interactions.editors.computeIfAbsent(id,ignored->{
            // A view coming back, or one scrolled with scrollTo before it first painted, starts where it was left.
            UiEditorViewport created=new UiEditorViewport();
            created.offset=(float)(double)interactions.offsets.getOrDefault(id,0D);
            return created;
        });
        editor.viewport=new UiRect(textX+offsetX,firstBaseline+offsetY,innerWidth,innerHeight);
        editor.readOnly=readOnly;
        float layoutOffset=editor.layout(value,cursor,textInput!=null&&textInput.upstream(),focused,innerWidth,innerHeight,
            (lines.size()-1)*lineHeight+textHeight,caretYs[cursor]-textHeight/2-firstBaseline,textHeight,lineHeight);
        float offset=(float)interactions.scrollEnds.resolve(id,layoutOffset,editor.maximum,follow);
        editor.offset=offset;
        interactions.offsets.put(id,(double)offset);
        for (int i = 0; i < caretYs.length; i++) caretYs[i] -= offset;
        if (lineNumbers) canvas.withClip(x + paddingX, y + paddingY, gutter, innerHeight, () -> {
            int number = 0;
            int numberColor = UiInputAppearance.color(paint.placeholder(), theme.mutedText());
            for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
                UiShapedText.Line line = lines.get(lineIndex);
                boolean starts = line.start() == 0 || value.charAt(line.start() - 1) == '\n';
                if (!starts) continue;
                number++;
                float baseline = firstBaseline + lineIndex * lineHeight - offset;
                if (baseline + textHeight < y + paddingY || baseline >= y + height - paddingY) continue;
                String label = String.valueOf(number);
                float lw = canvas.textWidth(label, numberSize, Font.PLAIN, family);
                canvas.text(label, textX - size * .6F - lw, baseline + (textHeight - canvas.textHeight(numberSize, Font.PLAIN, family)) / 2,
                    numberSize, numberColor, Font.PLAIN, family);
            }
        });
        int textColor = UiInputAppearance.color(paint.text(), theme.text());
        List<TextRun> runs = readOnly ? textRuns(rich, value, textColor) : null;
        canvas.withClip(textX, y + paddingY, innerWidth, innerHeight, () -> {
            if (value.isEmpty() && !focused && placeholder != null && !placeholder.isEmpty()) {
                canvas.shapedText(canvas.shapeText(placeholder,size,fontStyle,family),textX,firstBaseline,UiInputAppearance.color(paint.placeholder(), theme.mutedText()));
            }
            for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
                UiShapedText.Line line = lines.get(lineIndex);
                float baseline = firstBaseline + lineIndex * lineHeight - offset;
                // Selection is clipped to this same line-height box: hidden lines need no draw work.
                if (baseline + textHeight < y + paddingY || baseline >= y + height - paddingY) continue;
                int selectedFrom = Math.max(selectionStart, line.start());
                int selectedTo = Math.min(selectionEnd, line.end());
                if (selectedTo > selectedFrom) {
                    canvas.shapedSelection(line.text(),selectedFrom-line.start(),selectedTo-line.start(),textX,baseline,textHeight,UiInputAppearance.color(paint.selection(), UiCanvas.fade(accent,.45F)));
                }
                if(line.start()==line.end() && selectionStart<=line.start() && selectionEnd>line.end())
                    canvas.fill(UiInputAppearance.color(paint.selection(), UiCanvas.fade(accent,.45F)),textX,baseline,1,textHeight);
                if (runs == null) canvas.shapedText(line.text(),textX,baseline,textColor);
                else paintRuns(line, runs, caretXs, textX, baseline, textHeight, y + paddingY, innerHeight);
            }
            if (focused && !readOnly) canvas.line(UiInputAppearance.color(paint.caret(), accent), 1, caretXs[cursor], caretYs[cursor] - textHeight / 2,
                caretXs[cursor], caretYs[cursor] + textHeight / 2);
        });
        describe(id, UiNarration.Role.TEXT_FIELD, placeholder, value);
        interactions.live.typography.put(id, new UiInputTypography(size, fontStyle, family, UiInputAppearance.color(paint.text(), theme.text()), accent, theme.raisedSurface()));
        internalHit(id, "input:" + key, x, y, width, height);
        addInput(id, key, x, y, width, height, maxLength, true, caretXs, caretYs,
            offset == 0 ? visualLines : visualLines.stream().map(line -> line.translate(0, -offset)).toList(), false, readOnly);
        return value;
    }

    /** One styled stretch of a text view: characters {@code start} to {@code end} share colour and lines. */
    private record TextRun(int start, int end, int color, boolean underline, boolean strike) {}

    /**
     * Splits a view's text into styled runs from its rich spans and its web links, or null when it is
     * all one plain colour and can be drawn a line at a time.
     */
    private List<TextRun> textRuns(UiRichText rich, String value, int textColor) {
        List<UiTextLinks.Link> links = UiTextLinks.find(value);
        List<UiRichText.Span> spans = rich == null ? List.of() : rich.spans();
        boolean styled = spans.stream().anyMatch(span -> span.color() != null || span.underlined() || span.strikethrough());
        if (!styled && links.isEmpty()) return null;
        // Span offsets follow the same line normalization as the value they were joined into.
        java.util.TreeSet<Integer> cuts = new java.util.TreeSet<>(List.of(0, value.length()));
        List<int[]> spanRanges = new java.util.ArrayList<>();
        int at = 0;
        for (UiRichText.Span span : spans) {
            int length = UiTextBoundary.normalizeLines(span.text()).length();
            spanRanges.add(new int[]{at, Math.min(value.length(), at + length)});
            at += length; cuts.add(Math.min(value.length(), at));
        }
        for (UiTextLinks.Link link : links) { cuts.add(link.start()); cuts.add(link.end()); }
        List<TextRun> runs = new java.util.ArrayList<>();
        int spanIndex = 0, linkIndex = 0;
        Integer previous = null;
        for (int cut : cuts) {
            if (previous != null && cut > previous) {
                int start = previous;
                while (spanIndex < spanRanges.size() && spanRanges.get(spanIndex)[1] <= start) spanIndex++;
                while (linkIndex < links.size() && links.get(linkIndex).end() <= start) linkIndex++;
                UiRichText.Span span = spanIndex < spans.size() ? spans.get(spanIndex) : null;
                boolean link = linkIndex < links.size() && links.get(linkIndex).start() <= start;
                int color = link ? accent : span == null || span.color() == null ? textColor
                    : (textColor & 0xFF000000) | (span.color() & 0x00FFFFFF);
                runs.add(new TextRun(start, cut, color, link || span != null && span.underlined(),
                    span != null && span.strikethrough()));
            }
            previous = cut;
        }
        return runs;
    }

    /** Draws one wrapped line run by run, each clipped to its own characters so glyphs keep their shaped positions. */
    private void paintRuns(UiShapedText.Line line, List<TextRun> runs, float[] caretXs, float textX, float top,
                           float textHeight, float clipTop, float clipHeight) {
        int first = 0;
        while (first < runs.size() - 1 && runs.get(first).end() <= line.start()) first++;
        for (int i = first; i < runs.size(); i++) {
            TextRun run = runs.get(i);
            if (run.start() >= line.end()) break;
            int from = Math.max(run.start(), line.start()), to = Math.min(run.end(), line.end());
            float left = from == line.start() ? textX - textHeight : caretX(caretXs, from, textX);
            float right = to == line.end() ? textX + line.text().width() + textHeight : caretX(caretXs, to, textX);
            if (right <= left) continue;
            canvas.withClip(left, clipTop, right - left, clipHeight, () -> canvas.shapedText(line.text(), textX, top, run.color()));
            float stroke = Math.max(1, textHeight / 14F);
            float startX = Math.max(left, textX), endX = Math.min(right, textX + line.text().width());
            if (run.underline() && endX > startX) canvas.fill(run.color(), startX, top + line.text().ascent + 1, endX - startX, stroke);
            if (run.strike() && endX > startX) canvas.fill(run.color(), startX, top + line.text().ascent * .62F, endX - startX, stroke);
        }
    }

    private static float caretX(float[] caretXs, int index, float fallback) {
        for (int i = index; i >= 0; i--) if (!Float.isNaN(caretXs[i])) return caretXs[i];
        return fallback;
    }

    /**
     * Pointer-draggable region, such as a window title bar. Pressing and moving adds the pointer's
     * travel, in layout units, to the numbers {@code key + ":x"} and {@code key + ":y"} (zero until
     * first dragged); paint whatever moves at those offsets. Each step repaints like setValue.
     * A raw click handler can still react to the press, for example to raise a window.
     */
    public void dragArea(String id, String key, float x, float y, float width, float height) {
        internalHit(id, "drag:" + UiValueKey.encode(key), x, y, width, height);
    }

    /**
     * {@link #dragArea(String, String, float, float, float, float)} that names what the drag moves,
     * such as the whole window, so each drag step repaints only where it was and where it goes
     * instead of the page. Include shadows in {@code moves}; paint it at the dragged offsets.
     */
    public void dragArea(String id, String key, float x, float y, float width, float height, UiRect moves) {
        dragArea(id, key, x, y, width, height);
        if (moves != null) interactions.live.dragBounds.put(id, documentRect(moves));
    }

    /**
     * Where the pointer is over a region painted from it, such as a dock that magnifies toward the
     * cursor. Moving inside the region, or leaving it, repaints only the region. Coordinates are local
     * to this context through translations and affine groups, and report the pointer whatever is
     * painted above the region. Outside, or inside virtual-list rows and HUDs, it reports
     * {@link UiPointer#OUTSIDE}.
     */
    public UiPointer pointer(float x, float y, float width, float height) {
        UiRect area = documentRect(new UiRect(x, y, width, height));
        if (inputClip != null) area = intersect(area, inputClip);
        if (area.width() <= 0 || area.height() <= 0) return UiPointer.OUTSIDE;
        var live = interactions.live;
        live.pointerAreas.add(area);
        if (!area.contains(live.pointerX, live.pointerY)) return UiPointer.OUTSIDE;
        var point = new java.awt.geom.Point2D.Float(live.pointerX, live.pointerY);
        if (documentMatrix != null) {
            try { documentMatrix.inverseTransform(point, point); }
            catch (java.awt.geom.NoninvertibleTransformException exception) { return UiPointer.OUTSIDE; }
        }
        return new UiPointer(true, point.x - offsetX, point.y - offsetY);
    }

    /**
     * Repaints {@code bounds}, or the whole page when null, once {@code delayMillis} have passed.
     * Call it on every paint that should keep refreshing, such as a clock asking for the next
     * second; each request repaints only its own bounds when it falls due, and idle screens
     * otherwise cost nothing.
     */
    public void refreshAfter(long delayMillis, UiRect bounds) {
        interactions.live.requestRefresh(System.nanoTime() + Math.max(1, delayMillis) * 1_000_000L,
            bounds == null ? null : documentRect(bounds));
    }

    /**
     * An animation that never ends: a value that climbs from 0 to 1 every {@code periodMillis} and
     * starts again, for a spinning sunburst, a sweeping highlight or a marquee. While a paint calls
     * it, {@code bounds} (the whole page when null) repaints once per displayed frame; stop calling
     * it and the screen is idle again. With motion turned off it stays at 0 and repaints nothing.
     * On a HUD, pass {@code bounds}: without them the whole HUD repaints every frame.
     */
    public float loop(int periodMillis, UiRect bounds) {
        if (animationClock != null && animationClock.motionScale() == 0) return 0;
        interactions.live.requestFrame(bounds == null ? null : documentRect(bounds));
        long period = Math.max(1, periodMillis) * 1_000_000L;
        long now = animationClock == null ? System.nanoTime() : animationClock.now();
        return (float) (Math.floorMod(now, period) / (double) period);
    }

    /**
     * A looping value that swells smoothly from 0 to 1 and back every {@code periodMillis}: the
     * breathing glow on a Play button. It repaints {@code bounds} like {@link #loop}.
     */
    public float pulse(int periodMillis, UiRect bounds) {
        return (float) (.5 - .5 * Math.cos(loop(periodMillis, bounds) * Math.PI * 2));
    }

    private UiRect documentRect(UiRect local) {
        UiRect moved = local.translate(offsetX, offsetY);
        return documentMatrix == null ? moved : transformedRect(documentMatrix, moved);
    }

    /** Makes a custom-painted region switch to another page without reserving an action name. */
    public void pageLink(String id, String pageId, float x, float y, float width, float height) {
        internalHit(id, "page:" + pageId, x, y, width, height);
    }

    /** Paints a default button; returns its outline when the control shape replaced its corners, else null. */
    private java.awt.Shape drawDefaultButton(String id, String label, float x, float y, float width, float height,
                                   ButtonStyle style, Shape shape) {
        boolean hover = hovered(id);
        boolean down = pressed(id);
        UiRect repaintBounds = controlRepaintBounds(x, y, width, height, 4);
        float hoverAmount = animate("button:" + id + ":hover", hover, 120, UiEasing.PAPER, repaintBounds);
        float pressAmount = animate("button:" + id + ":press", down, 90, UiEasing.PAPER, repaintBounds);
        float radius = radius(shape, height);
        UiShape outlineShape = shape == Shape.ROUNDED || shape == Shape.SOFT ? interactions.controlShape : null;
        int border = switch (style) {
            case PRIMARY -> UiCanvas.mix(accent, 0xFFFFFFFF, .15F);
            case DANGER -> stockDanger() ? 0xFF7B3439 : UiCanvas.mix(theme.surface(), theme.danger(), .5F);
            default -> theme.border();
        };
        int fill = UiCanvas.mix(fill(style), 0xFFFFFFFF, (style == ButtonStyle.GHOST ? .05F : .08F) * hoverAmount);
        fill = UiCanvas.mix(fill, 0xFF000000, .12F * pressAmount);
        UiPath outline = outlineShape == null ? null : outlineShape.outline(canvas, x, y, width, height);
        if (outline == null) {
            canvas.roundRect(fill, x, y, width, height, radius);
            canvas.strokeRoundRect(border, .8F, x, y, width, height, radius);
            if (focused(id)) drawFocusRing(accent, x - 2, y - 2, width + 4, height + 4, radius + 2);
        } else {
            outline.fill(fill);
            canvas.strokeShape(border, .8F, x, y, width, height, outlineShape);
            if (focused(id)) canvas.shapeFocusRing(accent, outline.shape());
        }
        canvas.centeredText(label, x + width / 2, y + height / 2, 9, foreground(style), Font.BOLD, theme.fontFamily());
        return outline == null ? null : outline.shape();
    }

    private float radius(Shape shape, float height) {
        return switch (shape) {
            case SQUARE -> 2;
            case ROUNDED -> theme.smallRadius();
            case SOFT -> theme.mediumRadius();
            case PILL -> height / 2;
        };
    }

    private int fill(ButtonStyle style) {
        return switch (style) {
            case PRIMARY -> accent;
            case SECONDARY -> theme.raisedSurface();
            case GHOST -> UiCanvas.alpha(theme.background(), 0);
            case DANGER -> stockDanger() ? 0xFF3A1D20 : UiCanvas.mix(theme.surface(), theme.danger(), .22F);
        };
    }

    private int foreground(ButtonStyle style) {
        return style == ButtonStyle.PRIMARY ? theme.accentText()
            : style == ButtonStyle.DANGER ? stockDanger() ? 0xFFFFB9BD : UiCanvas.mix(theme.danger(), theme.text(), .45F) : theme.text();
    }

    /** A theme that never set its danger colour keeps the reds danger buttons always had. */
    private boolean stockDanger() { return theme.danger() == 0xFFF2666D; }

    /**
     * Opens {@code items} at the pointer when the control already painted with {@code targetId} is
     * right-clicked, such as a desktop background or a file icon. Call it after the control; the
     * topmost control under the pointer decides which context menu opens.
     */
    public void contextMenu(String targetId, List<UiMenuItem> items, UiMenuStyle style) {
        if (targetId == null || items == null || items.isEmpty() || style == null) return;
        for (int i = hitRegions.size() - 1; i >= 0; i--) {
            UiHitRegion region = hitRegions.get(i);
            if (targetId.equals(region.id())) {
                menus.add(new UiMenu(UiMenu.CONTEXT_PREFIX + targetId, new UiRect(region.x(), region.y(), region.width(), region.height()),
                    items, null, style));
                return;
            }
        }
    }

    /**
     * A modal panel, shown while the boolean under {@code key} is true: it dims the whole page,
     * centres a {@code width} by {@code height} panel in the theme's surface colour (and the control
     * shape, when one is set) and runs {@code painter} inside it, whose {@link #content()} is the
     * panel. While it shows, only the controls painted by {@code painter} take the pointer, the
     * keyboard and the wheel; everything beneath is out of reach, Tab included. With
     * {@code dismissable}, Escape or a click outside the panel sets {@code key} to false and sends
     * its value event; without it, only your own control can close it. Call it last in the page, so
     * it paints over everything else. Open it with {@code screen.setValue(key, true)}, close it with
     * {@code false}. Returns whether it is showing. Rows of a {@link #virtualList} inside it take no input.
     */
    public boolean modal(String id, String key, float width, float height, boolean dismissable, Consumer<UiContext> painter) {
        java.util.Objects.requireNonNull(painter, "painter");
        if (id == null || id.isBlank() || key == null || key.isBlank()) throw new IllegalArgumentException("A modal needs an id and a key");
        if (!booleanValue(key, false)) return false;
        float left = -offsetX, top = -offsetY, pageWidth = this.width, pageHeight = this.height;
        float panelWidth = Math.max(0, Math.min(width, pageWidth - 16)), panelHeight = Math.max(0, Math.min(height, pageHeight - 16));
        float px = Math.round(left + (pageWidth - panelWidth) / 2), py = Math.round(top + (pageHeight - panelHeight) / 2);
        canvas.fill(0x99000000, left, top, pageWidth, pageHeight);
        float radius = theme.largeRadius();
        UiShape shape = interactions.controlShape;
        if (shape == null) canvas.shadow(0x70000000, 18, 0, 6, px, py, panelWidth, panelHeight, radius);
        else canvas.shadow(0x70000000, 18, 0, 6, px, py, panelWidth, panelHeight, shape);
        controlFill(theme.surface(), px, py, panelWidth, panelHeight, radius);
        controlStroke(theme.border(), .8F, px, py, panelWidth, panelHeight, radius);
        var modal = new UiInteractionState.Modal(id, key, dismissable);
        interactions.live.modal = modal;
        try {
            // The scrim and the panel background sit above the page and below the panel's controls.
            addHit(modal.scrimId(), internalAction(dismissable ? "toggle:" + key : "modal"), left, top, pageWidth, pageHeight, left, pageWidth);
            addHit(modal.panelId(), internalAction("modal"), px, py, panelWidth, panelHeight, px, panelWidth);
            painter.accept(withContent(new UiRect(px, py, panelWidth, panelHeight)));
        } finally { modal.collecting = false; }
        return true;
    }

    /** Search with a single id for focus and state, filling a layout cell. */
    public String searchField(String key, String placeholder, UiRect bounds, String fallback) {
        return searchField(key, key, placeholder, bounds.x(), bounds.y(), bounds.width(), bounds.height(), fallback);
    }

    /** {@link #searchField(String, String, String, float, float, float, float, String, UiInputStyle)} in the default input style. */
    public String searchField(String id, String key, String placeholder, float x, float y, float width, float height, String fallback) {
        return searchField(id, key, placeholder, x, y, width, height, fallback, inputStyle());
    }

    /**
     * A text field with a magnifying glass before its text and, once it has any, a clear button
     * after it. The field is an ordinary {@link #textField}: typing, selection, the clipboard,
     * undo, input methods and narration work the same. The clear button's id is
     * {@code id + ":clear"}; it empties the field as one undoable edit and keeps the field focused.
     * Returns the text.
     */
    public String searchField(String id, String key, String placeholder, float x, float y, float width, float height,
                              String fallback, UiInputStyle style) {
        java.util.Objects.requireNonNull(style, "style");
        boolean filled = !stringValue(key, fallback == null ? "" : fallback).isEmpty();
        float padding = Math.min(style.paddingX(), Math.max(0, width / 2));
        float icon = Math.round(Math.max(8, Math.min(height * .5F, style.fontSize() * 1.25F)));
        float button = Math.round(Math.max(12, Math.min(height - 8, 20))), inset = (height - button) / 2;
        float bx = x + width - inset - button, by = y + inset;
        String value = paintTextField(id, key, placeholder, x, y, width, height, fallback, 256, false, style, true,
            icon + 6, filled ? Math.max(0, x + width - padding - bx + 4) : 0);
        int muted = UiInputAppearance.color(style.appearance().placeholder(), theme.mutedText());
        UiIcon.SEARCH.draw(canvas, muted, x + padding, y + (height - icon) / 2, icon, Math.max(1.1F, icon / 9));
        if (value.isEmpty()) return value;
        String clearId = id + ":clear";
        float hover = animate("button:" + clearId + ":hover", hovered(clearId), 120, UiEasing.PAPER, controlRepaintBounds(bx, by, button, button, 3));
        if (hover > 0) canvas.circle(UiCanvas.alpha(theme.text(), Math.round(28 * hover)), bx + button / 2, by + button / 2, button / 2);
        float mark = Math.round(button * .5F);
        UiIcon.CLOSE.draw(canvas, UiCanvas.mix(muted, UiInputAppearance.color(style.appearance().text(), theme.text()), hover),
            bx + (button - mark) / 2, by + (button - mark) / 2, mark, 1.4F);
        if (focused(clearId)) controlFocusRing(bx - 2, by - 2, button + 4, button + 4, button / 2 + 2);
        describe(clearId, UiNarration.Role.BUTTON, "Clear", null);
        internalHit(clearId, "clear:" + id, bx, by, button, button);
        return value;
    }

    /** The tooltip that repeats a button's label, unless the document turned those off. */
    private void labelTooltip(String id, String label) {
        if (interactions.labelTooltips) tooltip(id, label);
    }

    /**
     * Adds a delayed native tooltip for a control already painted with {@code targetId}.
     * Call this after the control so Pane can use its exact hit bounds as the anchor.
     */
    public void tooltip(String targetId, String text) {
        if (targetId == null || targetId.isBlank() || text == null || text.isBlank()) return;
        for (int i = hitRegions.size() - 1; i >= 0; i--) {
            UiHitRegion region = hitRegions.get(i);
            if (targetId.equals(region.id())) {
                tooltips.add(new UiTooltip(targetId, text, new UiRect(region.x(), region.y(),
                    region.width(), region.height())));
                return;
            }
        }
    }

    /**
     * Adds a delayed native tooltip for a custom painted rectangle. The rectangle becomes
     * hoverable but remains non-clickable and is not added to keyboard focus traversal.
     */
    public void tooltip(String id, String text, float x, float y, float width, float height) {
        requireConsumerInteractionId(id);
        if (id == null || id.isBlank() || text == null || text.isBlank() || width <= 0 || height <= 0) return;
        UiRect anchor = new UiRect(x + offsetX, y + offsetY, width, height);
        if (inputClip != null) anchor = intersect(anchor, inputClip);
        if (anchor.width() <= 0 || anchor.height() <= 0) return;
        tooltips.add(new UiTooltip(id, text, anchor));
    }
}
