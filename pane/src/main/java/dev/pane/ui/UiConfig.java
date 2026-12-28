package dev.pane.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A mod's saved settings, readable without a screen. Get one from {@link UiSettings#load} at startup,
 * read it anywhere, and show {@link #screen} to let the player edit it; a save there updates this
 * object. Reads are safe from any thread. Change values and add listeners on the client thread.
 *
 * <p>Asking for a key the settings don't declare, or as the wrong type, throws with the key's name.</p>
 */
public final class UiConfig {
    private final UiSettings settings;
    private final Path file;
    private final List<Consumer<UiConfig>> listeners = new ArrayList<>();
    /** Replaced as a whole, so a reader never sees half a save. */
    private volatile Map<String, Object> values;

    UiConfig(UiSettings settings, Path file) {
        this.settings = settings;
        this.file = Objects.requireNonNull(file, "file");
        var loaded = UiSettingsFile.load(file, settings.defaults());
        settings.repair(loaded);
        values = Collections.unmodifiableMap(loaded);
    }

    /** The value of a toggle. */
    public boolean booleanValue(String key) { return read(key, Boolean.class); }
    /** The value of a slider or stepper, or a key binding's code. */
    public double numberValue(String key) { return read(key, Number.class).doubleValue(); }
    /** {@link #numberValue} rounded to a whole number, such as a stepper's count or a key binding's code. */
    public int intValue(String key) { return (int) Math.round(numberValue(key)); }
    /** The value of a text field, or a dropdown's chosen option value. */
    public String stringValue(String key) { return read(key, String.class); }
    /** A colour setting as ARGB. */
    public int colorValue(String key) {
        Integer color = UiColor.parse(stringValue(key));
        if (color == null) throw new IllegalArgumentException("Setting " + key + " is not a colour");
        return color;
    }
    /** Every value by key, as of now; it doesn't change later. */
    public Map<String, Object> values() { return values; }

    private <T> T read(String key, Class<T> type) {
        Object value = values.get(key);
        if (value == null) throw new IllegalArgumentException("No setting named " + key + "; declared: " + values.keySet());
        if (!type.isInstance(value))
            throw new IllegalArgumentException("Setting " + key + " holds a " + value.getClass().getSimpleName() + ", not a " + type.getSimpleName());
        return type.cast(value);
    }

    /**
     * Changes one value and saves, such as from a hotkey that toggles a HUD. A value the setting
     * doesn't allow throws. Returns false when the file could not be written; the new value still
     * applies until the game closes.
     */
    public boolean set(String key, Object value) {
        Object stored = value instanceof Number number ? (Object) number.doubleValue() : value;
        Object previous = values.get(key);
        if (previous == null) throw new IllegalArgumentException("No setting named " + key + "; declared: " + values.keySet());
        if (!settings.accepts(key, stored)) throw new IllegalArgumentException("Setting " + key + " can't be " + value);
        if (previous.equals(stored)) return true;
        var next = new LinkedHashMap<>(values);
        next.put(key, stored);
        boolean saved = true;
        try { UiSettingsFile.save(file, next, null); }
        catch (IOException | RuntimeException failed) { saved = false; }
        replace(next);
        return saved;
    }

    /**
     * Runs {@code listener} now and after every change, so the code that applies your settings is
     * written once: {@code config.apply(c -> hud.setVisible(c.booleanValue("hud")))}. Returns this object.
     */
    public UiConfig apply(Consumer<UiConfig> listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
        listener.accept(this);
        return this;
    }

    /** The searchable settings screen, in the dark theme. Call {@link UiScreen#open} on it. */
    public UiScreen screen(String title) { return screen(title, UiTheme.dark()); }

    /** As {@link #screen(String)} with your theme. */
    public UiScreen screen(String title, UiTheme theme) {
        return settings.screen(title, file, theme, this::saved);
    }

    /** Your own settings layout, wired as {@link UiSettings#bindEditor} does; a save there updates this object. */
    public UiScreen bindEditor(UiScreen editor) { return settings.bindEditor(editor, file, this::saved); }

    void saved(UiScreen screen) { replace(screen.savedSettings()); }

    private void replace(Map<String, Object> next) {
        values = Collections.unmodifiableMap(new LinkedHashMap<>(next));
        for (var listener : List.copyOf(listeners)) listener.accept(this);
    }
}
