package dev.pane.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class UiSettingsTest {
    private static final UiSettings FORM = UiSettings.builder()
        .section("Player HUD")
        .toggle("Show hints", "hints", true)
        .slider("Sound volume", "vol", 0, 100, 25)
        .stepper("Columns", "cols", 1, 4, 1, 3)
        .section("Controls")
        .keybind("Open", "open", 72, false)
        .keybind("Pick", "pick", UiKeyNames.mouse(2), true)
        .color("Tint", "color", 0xFFEEDDCC, false)
        .text("Panel title", "title", "", "Tools")
        .dropdown("Layout", "mode", "a", List.of(new UiSelectOption("a", "Normal"), new UiSelectOption("b", "Compact")))
        .build();

    @Test void matchesWordsAcrossLabelsSectionsKeysAndOptionNames() {
        assertEquals(List.of("hints", "vol", "cols"), FORM.matchingKeys("  Hud   "));
        assertEquals(List.of("vol"), FORM.matchingKeys("sound PLAYER"));
        assertEquals(List.of("mode"), FORM.matchingKeys("controls   CoMpAcT"));
        assertEquals(List.of(), FORM.matchingKeys("compact hud"));
        assertEquals(List.of("cols"), FORM.matchingKeys("COLS"));
        assertEquals(List.copyOf(FORM.defaults().keySet()), FORM.matchingKeys(null));
    }

    @Test void schemaIsIndependentOfLaterBuilderAndListChanges() {
        var choices = new ArrayList<>(List.of(new UiSelectOption("a", "First")));
        var builder = UiSettings.builder().dropdown("A", "a", "a", choices);
        UiSettings schema = builder.build();
        builder.toggle("B", "b", false);
        choices.clear();
        assertEquals(List.of("a"), schema.matchingKeys("first"));
        assertEquals(Map.of("a","a"), schema.defaults());
        assertThrows(UnsupportedOperationException.class, () -> schema.defaults().clear());
    }

    @Test void rejectsAmbiguousKeysAndBadDefaultsBeforePaint() {
        var b = UiSettings.builder().color("Tint", "ink", 0, true);
        for (String id : List.of("ink", "ink:synced", "ink:hue", "pane.settings.query", "dialog-confirm", " "))
            assertThrows(IllegalArgumentException.class, () -> b.toggle("Other", id, true));
        assertThrows(IllegalArgumentException.class, () -> b.slider("S", "s", 1, 10, 12));
        assertThrows(IllegalArgumentException.class, () -> b.stepper("S", "s", 1, 10, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> b.dropdown("L", "l", "unknown", List.of()));
        assertThrows(IllegalArgumentException.class, () -> b.dropdown("L", "l", "a",
            List.of(new UiSelectOption("a","A"), new UiSelectOption("a","B"))));
        assertThrows(IllegalArgumentException.class, () -> b.keybind("K", "k", UiKeyNames.mouse(0), false));
        assertThrows(IllegalArgumentException.class, () -> b.text("Name", "name", "", "A\nB"));
    }

    @Test void invalidFileValuesRepairIndependentlyAndDraftErrorsRemainVisible() {
        var state = new HashMap<>(FORM.defaults());
        state.put("hints", false);
        state.put("vol", Double.NaN);
        state.put("cols", 99);
        state.put("mode", "deleted");
        state.put("color", "#00000000");
        state.put("open", 64.5);
        assertEquals("vol", FORM.invalidKey(state).orElseThrow());
        FORM.repair(state);
        assertTrue(FORM.invalidKey(state).isEmpty());
        assertEquals(false, state.get("hints"));
        for (String key : List.of("cols","vol","mode","color","open")) assertEquals(FORM.defaults().get(key), state.get(key));
        state.put("color", "#F");
        assertEquals("color", FORM.invalidKey(state).orElseThrow());
        assertEquals("#F", state.get("color"));
        state.put("color", "#FFF");
        assertTrue(FORM.invalidKey(state).isEmpty());
    }

    @Test void savePreservesOtherKeysAndExistingSibling(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("mod.properties"), existing = dir.resolve("mod.properties.tmp");
        Files.writeString(file, "other=123\n");
        Files.writeString(existing, "unrelated");
        UiSettingsFile.save(file, FORM.defaults(), "Test");
        assertEquals(FORM.defaults(), UiSettingsFile.load(file, FORM.defaults()));
        assertEquals("123", UiSettingsFile.load(file, Map.of("other","")).get("other"));
        assertEquals("unrelated", Files.readString(existing));
        try (var files = Files.list(dir)) { assertEquals(2, files.count()); }
    }

    @Test void cannotOverwriteMalformedProperties(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("mod.properties");
        String bad = "other=\\uXYZW\n";
        Files.writeString(file, bad);
        assertThrows(IllegalArgumentException.class, () -> UiSettingsFile.save(file, FORM.defaults(), ""));
        assertEquals(bad, Files.readString(file));
    }
}
