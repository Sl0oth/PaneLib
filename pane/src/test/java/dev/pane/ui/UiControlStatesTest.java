package dev.pane.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** Disabled built-in controls, the shaped radio, styled progress, rings, spinners, styled badges, modals and search fields. */
class UiControlStatesTest {
    private static final int RED = 0xFFFF0000, BLUE = 0xFF0000FF, GREEN = 0xFF00FF00, ACCENT = 0xFF5B9BE3;
    private final BufferedImage image = new BufferedImage(240, 160, BufferedImage.TYPE_INT_ARGB);
    private final List<UiHitRegion> hits = new ArrayList<>();
    private final Map<String, Object> state = new HashMap<>();
    private final UiInteractionState interactions = new UiInteractionState();
    private UiAnimationClock clock;

    private UiContext paint(String hovered, String focused, Consumer<UiContext> painter) {
        hits.clear();
        interactions.beginPaint();
        var g = image.createGraphics();
        try {
            g.setComposite(java.awt.AlphaComposite.Clear); g.fillRect(0, 0, 240, 160);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            var ui = new UiContext(new UiCanvas(g, image), UiTheme.dark(), 240, 160, ACCENT, new UiRect(0, 0, 240, 160),
                hovered, null, 1, 1, false, 0, state, hits, new LinkedHashMap<>(), new LinkedHashMap<>(), new HashMap<>(),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new UiTextInputState(focused, 0, 0),
                new ArrayList<>(), new ArrayList<>(), clock, 1, null).withInteractions(interactions);
            painter.accept(ui);
            return ui;
        } finally { g.dispose(); }
    }
    private UiContext paint(Consumer<UiContext> painter) { return paint(null, null, painter); }
    private int alpha(int x, int y) { return image.getRGB(x, y) >>> 24; }
    private boolean painted(int x, int y) { return alpha(x, y) > 200; }
    private boolean hasHit(String id) { return hits.stream().anyMatch(h -> h.id().equals(id)); }
    private UiHitRegion hit(String id) { return hits.stream().filter(h -> h.id().equals(id)).findFirst().orElseThrow(); }
    private static int red(int argb) { return argb >> 16 & 0xFF; }
    private static int blue(int argb) { return argb & 0xFF; }

    @Test void disabledChoicesAreDimmedTakeNoInputAndKeepTheirValue() {
        var tabs = List.of(new UiSelectOption("a", "A"), new UiSelectOption("b", "B"));
        paint(null, "t", ui -> {
            ui.toggle("t", "t", 10, 10, true, false);
            ui.checkbox("c", "c", "Check", 10, 40, 100, true, false);
            ui.radio("r", "level", "easy", "Easy", 10, 70, 80, true, false);
            ui.tabs("tabs", "tab", tabs, 10, 100, 120, 24, "b", false);
            ui.tabs("styled", "styled", tabs, 10, 130, 120, 24, 4, "a", null, null, false);
        });
        for (String id : List.of("t", "c", "r", "tabs-0", "tabs-1", "styled-0", "styled-1"))
            assertFalse(hasHit(id), id + " takes no click and is not in the Tab order");
        assertEquals(true, state.get("t")); assertEquals(true, state.get("c"));
        assertEquals("easy", state.get("level")); assertEquals("b", state.get("tab"));
        assertTrue(alpha(20, 19) > 0 && alpha(20, 19) < 200, "a disabled toggle is painted, dimmed");
        assertEquals(0, alpha(8, 19), "no focus ring round a disabled toggle, even when focused");
        assertEquals("on", interactions.live.narrations.get("t").state(), "its state is still described");

        paint(ui -> {
            ui.toggle("t", "t", 10, 10, true, true);
            ui.checkbox("c", "c", "Check", 10, 40, 100, true, true);
            ui.radio("r", "level", "easy", "Easy", 10, 70, 80, true, true);
            ui.tabs("tabs", "tab", tabs, 10, 100, 120, 24, "b", true);
        });
        assertTrue(hasHit("t") && hasHit("c") && hasHit("r") && hasHit("tabs-1"), "enabled, they take input as before");
        assertTrue(painted(20, 19));
    }

    @Test void disabledSlidersSteppersKeybindsAndFieldsTakeNoInput() {
        paint(ui -> {
            ui.slider("v", "v", 10, 10, 100, 0, 10, 5, false);
            ui.stepper("n", 10, 40, 100, 0, 10, 1, 5, false);
            ui.keybind("k", 10, 80, 80, 24, 82, false, false);
            ui.textField("f", "f", "Name", 10, 110, 120, 30, "Steve", 32, UiInputStyle.defaults(), false);
        });
        for (String id : List.of("v", "n:up", "n:down", "k", "f")) assertFalse(hasHit(id), id);
        assertEquals(5.0, state.get("v")); assertEquals("Steve", state.get("f"));
        assertEquals("Steve", interactions.live.narrations.get("f").state(), "a disabled field still says what it holds");
        paint(ui -> {
            ui.slider("v", "v", 10, 10, 100, 0, 10, 5, true);
            ui.stepper("n", 10, 40, 100, 0, 10, 1, 5, true);
            ui.keybind("k", 10, 80, 80, 24, 82, false, true);
            ui.textField("f", "f", "Name", 10, 110, 120, 30, "Steve", 32, UiInputStyle.defaults(), true);
        });
        for (String id : List.of("v", "n:up", "n:down", "k", "f")) assertTrue(hasHit(id), id);
    }

    @Test void theRadioTakesTheControlShape() {
        paint(ui -> ui.radio("r", "level", "easy", "", 20, 20, 16, true));
        assertFalse(painted(20, 21), "a radio is round by default");
        paint(ui -> ui.withControlShape(UiShape.rect(), square -> square.radio("r", "level", "easy", "", 20, 20, 16, true)));
        assertTrue(painted(20, 21), "with a square control shape its corner fills");
        assertEquals(ACCENT, image.getRGB(26, 27), "and its dot is square too");
        paint(ui -> ui.withControlShape(UiShape.chamfer(5), cut -> cut.radio("r", "level", "easy", "", 20, 20, 16, true)));
        assertFalse(painted(20, 21), "a cut corner stays empty"); assertTrue(painted(21, 29));
    }

    @Test void styledProgressTakesItsColoursShapeAndRamp() {
        paint(ui -> ui.progress(20, 20, 200, 20, .5, BLUE, RED, UiShape.rect()));
        assertEquals(RED, image.getRGB(22, 22), "the done part is the fill colour, square cornered");
        assertEquals(BLUE, image.getRGB(200, 30), "the rest is the track");
        paint(ui -> ui.progress(20, 20, 200, 20, 1, BLUE, RED, GREEN, UiShape.rect()));
        assertTrue(red(image.getRGB(24, 30)) > 200, "a ramp starts at the fill colour");
        assertTrue((image.getRGB(216, 30) >> 8 & 0xFF) > 200, "and ends at its second colour");
        paint(ui -> ui.progress(20, 20, 200, 20, .5, BLUE, RED, null));
        assertFalse(painted(20, 20), "no shape and no control shape: rounded ends");
        paint(ui -> ui.progress(20, 20, 200, 20, Double.NaN, BLUE, RED, UiShape.rect()));
        assertEquals(BLUE, image.getRGB(22, 22), "a missing value shows an empty bar");
    }

    @Test void aProgressRingSweepsClockwiseFromTheTop() {
        paint(ui -> ui.progressRing(20, 20, 100, .25, 10, BLUE, RED));
        assertEquals(RED, image.getRGB(115, 70), "a quarter reaches the right side");
        assertEquals(BLUE, image.getRGB(25, 70), "the left side is still track");
        assertEquals(0, alpha(70, 70), "the middle is empty");
        paint(ui -> ui.progressRing(20, 20, 100, .5));
        assertNotEquals(0, alpha(70, 25), "the theme ring paints");
    }

    @Test void aSpinnerRepaintsOnlyItsOwnSquareAndStandsStillWithoutMotion() {
        clock = new UiAnimationClock(new HashMap<>(), 450_000_000L, 1);
        paint(ui -> ui.spinner(40, 40, 30));
        var refreshes = interactions.live.refreshes;
        assertEquals(1, refreshes.size());
        assertEquals(UiInteractionState.Refresh.NEXT_FRAME, refreshes.getFirst().atNanos());
        UiRect bounds = refreshes.getFirst().bounds();
        assertTrue(bounds.width() <= 40 && bounds.height() <= 40 && bounds.contains(55, 55), "only its square: " + bounds);
        clock = new UiAnimationClock(new HashMap<>(), 450_000_000L, 0);
        paint(ui -> ui.spinner(40, 40, 30));
        assertTrue(interactions.live.refreshes.isEmpty(), "with motion off it asks for no frames");
        assertNotEquals(0, alpha(55, 41), "and still shows its arc");
        clock = null;
        paint(ui -> { });
        assertTrue(interactions.live.refreshes.isEmpty(), "a page without one is idle");
    }

    @Test void aStyledBadgeTakesItsStyleAndReturnsItsWidth() {
        var style = UiButtonStyle.builder().background(RED).border(BLUE).borderWidth(2).shape(UiShape.rect()).text(GREEN).textSize(9).build();
        float[] width = new float[2];
        paint(ui -> {
            width[0] = ui.badge("LIVE", 20, 20, 18, style);
            width[1] = ui.badge("LIVE", 20, 60, 18, 0xFF000000, 0xFFFFFFFF);
        });
        assertTrue(width[0] > width[1], "larger text measures wider");
        assertEquals(BLUE, image.getRGB(20, 20), "a square border from the style");
        assertEquals(RED, image.getRGB(23, 29), "its background inside");
        assertEquals(0, alpha(20, 60), "the plain badge keeps its rounded ends");
        assertTrue(hits.isEmpty(), "a badge takes no input");
        var ramp = UiButtonStyle.builder().gradient(RED, BLUE, 0).build();
        paint(ui -> width[0] = ui.badge("ABCDEFGH", 20, 20, 20, ramp));
        assertTrue(red(image.getRGB(26, 30)) > blue(image.getRGB(26, 30)), "a gradient badge starts red");
        assertTrue(blue(image.getRGB((int) (20 + width[0] - 6), 30)) > red(image.getRGB((int) (20 + width[0] - 6), 30)), "and ends blue");
        paint(ui -> ui.withControlShape(UiShape.rect(), square -> square.badge("NEW", 20, 20, 16, (UiButtonStyle) null)));
        assertTrue(painted(20, 20), "without a style of its own it follows the control shape");
    }

    @Test void aModalBlocksWhatIsBeneathAndCollectsItsOwnControls() {
        paint(ui -> {
            ui.button("under", "Under", "under", 10, 10, 80, 30);
            assertFalse(ui.modal("confirm", "confirm", 120, 80, true, inner -> inner.button("ok", "OK", "ok", 0, 0, 10, 10)));
        });
        assertNull(interactions.live.modal, "a closed modal paints and blocks nothing");
        assertFalse(hasHit("ok"));

        state.put("confirm", true);
        UiRect[] panel = new UiRect[1];
        paint(ui -> {
            ui.button("under", "Under", "under", 10, 10, 80, 30);
            assertTrue(ui.modal("confirm", "confirm", 120, 80, true, inner -> {
                panel[0] = inner.content();
                inner.button("ok", "OK", "ok", inner.contentX() + 10, inner.contentY() + 40, 50, 24);
            }));
            ui.button("after", "After", "after", 200, 10, 30, 30);
        });
        assertEquals(new UiRect(60, 40, 120, 80), panel[0], "the panel is centred and is the painter's content");
        assertTrue(alpha(5, 5) > 100, "the scrim dims the page");
        var modal = interactions.live.modal;
        assertNotNull(modal);
        assertTrue(modal.allows("ok")); assertFalse(modal.allows("under")); assertFalse(modal.allows("after"));
        assertTrue(modal.surface("confirm") && modal.surface("confirm:panel")); assertFalse(modal.surface("ok"));
        List<String> order = hits.stream().map(UiHitRegion::id).toList();
        assertTrue(order.indexOf("under") < order.indexOf("confirm") && order.indexOf("confirm") < order.indexOf("confirm:panel")
            && order.indexOf("confirm:panel") < order.indexOf("ok"), "scrim over the page, panel over the scrim, controls on top: " + order);
        assertTrue(hit("confirm").action().endsWith("toggle:confirm"), "a click outside a dismissable modal closes it");
        assertTrue(hit("confirm").contains(1, 1) && hit("confirm").contains(239, 159), "the scrim covers the page");
        assertFalse(modal.collecting);

        paint(ui -> ui.modal("lock", "confirm", 120, 80, false, inner -> { }));
        assertFalse(hit("lock").action().contains("toggle"), "a modal only its own control closes ignores a click outside");
        assertThrows(IllegalArgumentException.class, () -> paint(ui -> ui.modal("", "k", 1, 1, true, inner -> { })));
    }

    @Test void aSearchFieldShowsItsClearButtonOnlyWithText() {
        paint(ui -> assertEquals("", ui.searchField("find", "query", "Search", 10, 10, 200, 30, "")));
        assertTrue(hasHit("find")); assertFalse(hasHit("find:clear"), "no clear button while empty");
        assertEquals(UiNarration.Role.TEXT_FIELD, interactions.live.narrations.get("find").role());
        assertTrue(alpha(23, 25) > 0, "the magnifying glass is drawn inside the field's padding");

        state.put("query", "stone");
        paint(ui -> ui.searchField("find", "query", "Search", 10, 10, 200, 30, ""));
        var clear = hit("find:clear");
        assertTrue(clear.action().endsWith("clear:find"));
        assertTrue(clear.x() > 170 && clear.x() + clear.width() <= 210, "the clear button sits at the right end: " + clear);
        List<String> order = hits.stream().map(UiHitRegion::id).toList();
        assertTrue(order.indexOf("find") < order.indexOf("find:clear"), "it lies over the field, so it takes the click");
        assertEquals("Clear", interactions.live.narrations.get("find:clear").label());
        var input = interactions.inputs.get("find");
        assertNotNull(input); assertTrue(input.caretX(0, false) > 30, "the text starts after the icon");
    }
}
