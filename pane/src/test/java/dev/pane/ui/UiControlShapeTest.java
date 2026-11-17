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

/** Built-in controls in any shape and look: shaped styles, document and scoped control shapes, painted choices. */
class UiControlShapeTest {
    private static final int RED = 0xFFFF0000, BLUE = 0xFF0000FF, GREEN = 0xFF00FF00;
    private final BufferedImage image = new BufferedImage(240, 160, BufferedImage.TYPE_INT_ARGB);
    private final List<UiHitRegion> hits = new ArrayList<>();
    private final Map<String, Object> state = new HashMap<>();
    private UiInteractionState interactions = new UiInteractionState();

    private UiContext paint(String hovered, String focused, Consumer<UiContext> painter) {
        hits.clear();
        var g = image.createGraphics();
        try {
            g.setComposite(java.awt.AlphaComposite.Clear); g.fillRect(0, 0, 240, 160);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            var ui = new UiContext(new UiCanvas(g, image), UiTheme.dark(), 240, 160, 0xFF5B9BE3, new UiRect(0, 0, 240, 160),
                hovered, null, 1, 1, false, 0, state, hits, new LinkedHashMap<>(), new LinkedHashMap<>(), new HashMap<>(),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new UiTextInputState(focused, 0, 0),
                new ArrayList<>(), new ArrayList<>(), null, 1, null).withInteractions(interactions);
            painter.accept(ui);
            return ui;
        } finally { g.dispose(); }
    }
    private UiContext paint(Consumer<UiContext> painter) { return paint(null, null, painter); }
    private int alpha(int x, int y) { return image.getRGB(x, y) >>> 24; }
    private boolean painted(int x, int y) { return alpha(x, y) > 200; }
    private UiHitRegion hit(String id) { return hits.stream().filter(h -> h.id().equals(id)).findFirst().orElseThrow(); }

    @Test void everyFactoryShapeFitsItsBounds() {
        paint(ui -> {
            var c = ui.canvas();
            assertTrue(UiShape.rect().outline(c, 10, 10, 40, 20).contains(11, 11));
            var circle = UiShape.circle().outline(c, 10, 10, 40, 40);
            assertTrue(circle.contains(30, 30)); assertFalse(circle.contains(12, 12), "a circle's corner is empty");
            var pill = UiShape.pill().outline(c, 10, 10, 80, 20);
            assertTrue(pill.contains(50, 11)); assertFalse(pill.contains(11, 11));
            var tab = UiShape.rounded(10, 10, 0, 0).outline(c, 10, 10, 60, 30);
            assertFalse(tab.contains(11, 11), "rounded top corner"); assertTrue(tab.contains(11, 39), "square bottom corner");
            var cut = UiShape.chamfer(8).outline(c, 10, 10, 60, 30);
            assertFalse(cut.contains(12, 12)); assertTrue(cut.contains(40, 25));
            var lean = UiShape.slant(10).outline(c, 10, 10, 60, 30);
            assertFalse(lean.contains(12, 12)); assertTrue(lean.contains(12, 38));
            var hex = UiShape.polygon(6).outline(c, 10, 10, 40, 40);
            assertTrue(hex.contains(30, 12), "a corner points up"); assertFalse(hex.contains(12, 14));
            var flat = UiShape.polygon(6, 30).outline(c, 10, 10, 40, 40);
            assertTrue(flat.contains(30, 31)); assertFalse(flat.contains(30, 10.5F), "turned, an edge is on top");
            var squircle = UiShape.squircle(1).outline(c, 10, 10, 40, 40);
            assertTrue(squircle.contains(30, 11)); assertFalse(squircle.contains(10.5F, 10.5F));
            assertTrue(UiShape.squircle(0).outline(c, 10, 10, 40, 40).contains(10.5F, 10.5F), "no reach is a square");
        });
        assertThrows(IllegalArgumentException.class, () -> UiShape.polygon(2));
    }

    @Test void aCircleButtonTakesNoClickInItsCorners() {
        var round = UiButtonStyle.builder().shape(UiShape.circle()).build();
        paint(ui -> {
            ui.iconButton("gear", "Settings", UiIcon.SETTINGS, "settings", 20, 20, 40, round, true);
            ui.button("go", "Go", "go", 100, 20, 40, 40, round);
        });
        assertTrue(hit("gear").contains(40, 40)); assertFalse(hit("gear").contains(22, 22), "corner of a round icon button");
        assertTrue(hit("go").contains(120, 40)); assertFalse(hit("go").contains(102, 58));
        assertFalse(painted(22, 22), "the corner is not painted either"); assertTrue(painted(40, 25));
    }

    @Test void aSlantedButtonsFocusRingFollowsItsEdge() {
        var slanted = UiButtonStyle.builder().shape(UiShape.slant(16)).background(RED).borderWidth(0).build();
        paint(null, "play", ui -> ui.button("play", "Play", "play", 40, 40, 120, 40, slanted));
        assertFalse(hit("play").contains(42, 42), "the cut-away top-left corner takes no click");
        assertTrue(hit("play").contains(42, 78));
        assertNotEquals(0, alpha(37, 79) , "the ring hugs the leaning left edge at the bottom");
        assertEquals(0, alpha(37, 41), "and leaves the empty corner alone");
    }

    @Test void gradientUnderlineAndHoverColoursPaint() {
        var ramp = UiButtonStyle.builder().gradient(RED, BLUE, 90).borderWidth(0).build();
        paint(ui -> ui.button("ramp", "", "ramp", 20, 20, 100, 60, ramp));
        int top = image.getRGB(70, 22), bottom = image.getRGB(70, 78);
        assertTrue((top >> 16 & 0xFF) > (top & 0xFF), "red at the top");
        assertTrue((bottom & 0xFF) > (bottom >> 16 & 0xFF), "blue at the bottom");

        var underline = UiButtonStyle.builder().background(0).borderWidth(0).underline(GREEN, 3).build();
        paint(ui -> ui.button("tab", "", "tab", 20, 20, 100, 30, underline));
        assertEquals(GREEN, image.getRGB(70, 48)); assertEquals(0, alpha(70, 30), "underline-only: nothing above the bar");

        var outline = UiButtonStyle.builder().background(0).text(RED).hoverText(BLUE).border(RED).hoverBorder(BLUE).build();
        assertEquals(BLUE, outline.hoverText()); assertEquals(BLUE, outline.hoverBorder());
        paint("o", null, ui -> ui.button("o", "", "o", 20, 20, 100, 30, outline.toBuilder().hoverBackground(GREEN).build()));
        assertTrue(alpha(70, 35) > 0, "an outline button fills toward its hover colour");
        var copy = outline.toBuilder().background(GREEN).build();
        assertEquals(GREEN, copy.background()); assertEquals(RED, copy.text()); assertEquals(BLUE, copy.hoverBorder());
        assertNull(copy.shape());
    }

    @Test void aDocumentControlShapeReachesEveryBuiltInControl() {
        var doc = UiDocument.builder("t").controlShape(UiShape.rect()).page(UiPage.of("p", "P", ui -> { })).build();
        assertTrue(doc.controlShape().isPresent());
        assertTrue(UiDocument.builder("t").page(UiPage.of("p", "P", ui -> { })).build().controlShape().isEmpty());

        paint(ui -> ui.toggle("t", 20, 20, false));
        assertFalse(painted(20, 20), "a default toggle is a pill");
        paint(ui -> ui.withControlShape(UiShape.rect(), square -> square.toggle("t", 20, 20, false)));
        assertTrue(painted(20, 20), "with a square control shape its corner fills");
        assertNull(interactions.controlShape, "the scoped shape is restored");

        paint(ui -> ui.withControlShape(UiShape.rect(), square -> {
            square.progress(20, 60, 100, 10, .5);
            square.checkbox("c", "Check", 20, 90, 80, true);
            square.button("b", "Button", "b", 140, 20, 80, 30);
        }));
        assertTrue(painted(20, 60), "square progress track"); assertTrue(painted(20, 91), "square checkbox");
        assertTrue(painted(140, 20), "square default button");

        // A style that sets its own radius keeps it.
        var rounded = UiButtonStyle.builder().radius(12).background(RED).build();
        paint(ui -> ui.withControlShape(UiShape.rect(), square -> square.button("r", "R", "r", 20, 20, 80, 30, rounded)));
        assertFalse(painted(20, 20));
    }

    @Test void aChamferedControlShapeCutsButtonsAndFields() {
        interactions.controlShape = UiShape.chamfer(8);
        paint(ui -> {
            ui.button("b", "Button", "b", 20, 20, 100, 30);
            ui.textField("name", "Name", 20, 70, 100, "");
        });
        assertFalse(painted(21, 21)); assertTrue(painted(70, 35));
        assertFalse(hit("b").contains(21, 21), "a default button's pointer target follows the control shape");
        assertFalse(painted(21, 71), "the text field's corner is cut"); assertTrue(painted(70, 85));
    }

    @Test void styledTabsFollowTheirShapeAndStoreTheChoice() {
        var plate = UiButtonStyle.builder().shape(UiShape.slant(12)).background(RED).build();
        var items = List.of(new UiSelectOption("a", "Alpha"), new UiSelectOption("b", "Beta"), new UiSelectOption("c", "Gamma"));
        var chosen = new String[1];
        var ui = paint(c -> chosen[0] = c.tabs("tabs", "tab", items, 10, 20, 220, 30, 8, "b", plate, null));
        assertEquals("b", chosen[0]); assertEquals("b", state.get("tab"));
        var beta = hit("tabs-1");
        assertTrue(beta.action().endsWith("select:" + UiValueKey.encode("tab") + "=b"));
        assertFalse(beta.contains(beta.x() + 1, beta.y() + 1), "a slanted tab's corner takes no click");
        var narration = interactions.live.narrations.get("tabs-1");
        assertEquals(UiNarration.Role.TAB, narration.role()); assertEquals("on", narration.state()); assertEquals(2, narration.position());
        assertTrue(hits.stream().filter(h -> h.id().startsWith("tabs-")).count() == 3);
        assertNotNull(ui);
    }

    @Test void paintedChoicesGetTheirStateAndKeepInputAndNarration() {
        var seen = new ArrayList<UiChoiceState>();
        paint("lamp", "box", ui -> {
            ui.paintedToggle("lamp", "lamp", "Lamp", 10, 10, 40, 20, true, true, (c, s) -> seen.add(s));
            ui.paintedCheckbox("box", "box", "Agree", 10, 40, 100, 20, false, true, (c, s) -> seen.add(s));
            ui.paintedRadio("easy", "level", "easy", "Easy", 10, 70, 60, 20, true, true, (c, s) -> seen.add(s));
            ui.paintedRadio("hard", "level", "hard", "Hard", 80, 70, 60, 20, false, false, (c, s) -> seen.add(s));
            ui.paintedTabs("view", "view", List.of(new UiSelectOption("map", "Map"), new UiSelectOption("list", "List")),
                10, 100, 200, 24, 4, "list", (c, s) -> seen.add(s));
        });
        assertEquals(6, seen.size());
        var lamp = seen.get(0);
        assertTrue(lamp.selected()); assertEquals(1, lamp.amount(), 1e-4); assertTrue(lamp.hovered()); assertEquals(new UiRect(10, 10, 40, 20), lamp.bounds());
        assertTrue(seen.get(1).focused()); assertFalse(seen.get(1).selected());
        assertTrue(seen.get(2).selected()); assertFalse(seen.get(3).enabled());
        assertFalse(seen.get(4).selected()); assertTrue(seen.get(5).selected()); assertEquals("List", seen.get(5).label());
        assertEquals(98, seen.get(5).bounds().width(), 1e-4, "two tabs share the width less the gap");
        assertTrue(hit("lamp").action().endsWith("toggle:lamp"));
        assertTrue(hit("box").action().endsWith("toggle:box"));
        assertTrue(hits.stream().noneMatch(h -> h.id().equals("hard")), "a disabled option takes no input");
        assertEquals(UiNarration.Role.TOGGLE, interactions.live.narrations.get("lamp").role());
        assertEquals("Agree", interactions.live.narrations.get("box").label());
        assertNotEquals(0, alpha(9, 50), "Pane draws the focus ring round a painted checkbox");
    }

    @Test void aScopedThemeRecoloursBuiltInControls() {
        paint(ui -> ui.withTheme(UiTheme.light().withAccent(GREEN), light -> {
            assertEquals(GREEN, light.accent());
            light.progress(20, 20, 100, 10, 1);
        }));
        assertEquals(GREEN, image.getRGB(70, 25));
        paint(ui -> ui.progress(20, 20, 100, 10, 1));
        assertEquals(0xFF5B9BE3, image.getRGB(70, 25), "outside, the page accent");
    }
}
