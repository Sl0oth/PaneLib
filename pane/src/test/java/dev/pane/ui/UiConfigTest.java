package dev.pane.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Settings read and changed without a screen. */
class UiConfigTest {
    private static final UiSettings OPTIONS = UiSettings.builder()
        .toggle("Show HUD", "hud", true)
        .slider("Opacity", "opacity", 0, 100, 80)
        .stepper("Columns", "columns", 1, 8, 1, 3)
        .color("Tint", "tint", 0xFFEAC780, false)
        .dropdown("Layout", "layout", "auto", List.of(new UiSelectOption("auto", "Automatic"), new UiSelectOption("fixed", "Fixed")))
        .build();
    @TempDir Path folder;

    @Test void readsDefaultsWithNoFileAndWritesNone() {
        Path file = folder.resolve("mod.properties");
        var config = OPTIONS.load(file);
        assertTrue(config.booleanValue("hud"));
        assertEquals(80, config.numberValue("opacity"));
        assertEquals(3, config.intValue("columns"));
        assertEquals(0xFFEAC780, config.colorValue("tint"));
        assertEquals("auto", config.stringValue("layout"));
        assertFalse(Files.exists(file));
    }

    @Test void repairsBadFileValues() throws Exception {
        Path file = folder.resolve("mod.properties");
        Files.writeString(file, "hud=false\nopacity=900\nlayout=gone\ncolumns=5\n");
        var config = OPTIONS.load(file);
        assertFalse(config.booleanValue("hud"));
        assertEquals(80, config.numberValue("opacity"));
        assertEquals("auto", config.stringValue("layout"));
        assertEquals(5, config.intValue("columns"));
    }

    @Test void setSavesTellsListenersAndKeepsOtherProperties() throws Exception {
        Path file = folder.resolve("mod.properties");
        Files.writeString(file, "other=kept\n");
        var config = OPTIONS.load(file);
        var seen = new ArrayList<Boolean>();
        assertSame(config, config.apply(c -> seen.add(c.booleanValue("hud"))));
        Map<String, Object> before = config.values();
        assertTrue(config.set("hud", false));
        assertTrue(config.set("hud", false));
        assertTrue(config.set("columns", 4));
        assertEquals(List.of(true, false, false), seen, "runs at once, then once per real change");
        assertEquals(true, before.get("hud"), "an earlier snapshot doesn't change");
        var again = OPTIONS.load(file);
        assertFalse(again.booleanValue("hud"));
        assertEquals(4, again.intValue("columns"));
        assertTrue(Files.readString(file).contains("other=kept"));
    }

    @Test void mistakesNameTheKey() {
        var config = OPTIONS.load(folder.resolve("mod.properties"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> config.booleanValue("hdu")).getMessage().contains("hdu"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> config.booleanValue("opacity")).getMessage().contains("opacity"));
        assertThrows(IllegalArgumentException.class, () -> config.colorValue("layout"));
        assertThrows(IllegalArgumentException.class, () -> config.set("opacity", 101));
        assertThrows(IllegalArgumentException.class, () -> config.set("hud", "yes"));
        assertThrows(IllegalArgumentException.class, () -> config.set("new", true));
        assertEquals(80, config.numberValue("opacity"));
    }

    @Test void aFailedWriteStillAppliesAndSaysSo() throws Exception {
        Path blocked = Files.writeString(folder.resolve("blocked"), "a file, not a folder");
        var config = OPTIONS.load(blocked.resolve("mod.properties"));
        assertFalse(config.set("hud", false));
        assertFalse(config.booleanValue("hud"));
    }

    @Test void hotkeyNamesThatWouldLoseThePlayersKeyAreRefused() {
        assertDoesNotThrow(() -> UiHotkey.requireName("My mod settings"));
        for (String bad : new String[] {null, " ", "My mod: settings"})
            assertThrows(IllegalArgumentException.class, () -> UiHotkey.requireName(bad));
    }
}
