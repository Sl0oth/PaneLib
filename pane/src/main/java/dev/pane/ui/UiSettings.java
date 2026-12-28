package dev.pane.ui;

import java.awt.Font;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.lwjgl.glfw.GLFW;

/**
 * An immutable settings form. Declare each default once, then use {@link #screen} for a complete
 * searchable editor or {@link #paint} and {@link UiScreen#bindSettings} in your own layout.
 * The definition can be shared across screens. Each screen owns its draft.
 */
public final class UiSettings {
    private static final String PREFIX = "pane.settings.";
    /** Search field ID for a custom editor. */
    public static final String QUERY = PREFIX + "query";
    /** Form ID for a custom editor. */
    public static final String LIST = PREFIX + "list";
    /** Action to restore defaults in the draft. */
    public static final String RESET = PREFIX + "reset";
    /** Action to discard the draft and return to the parent. */
    public static final String CANCEL = PREFIX + "cancel";
    /** Action to validate, save and return to the parent on success. */
    public static final String SAVE = PREFIX + "save";
    private final List<Field> fields;
    private final Map<String, Object> defaults;

    private record Field(String section, String label, String key, String search,
                         Predicate<Object> valid, Consumer<UiForm> draw) {
        boolean matches(String[] terms) {
            for (String term : terms) if (!search.contains(term)) return false;
            return true;
        }
    }

    private UiSettings(Builder builder) {
        fields = List.copyOf(builder.fields);
        defaults = Collections.unmodifiableMap(new LinkedHashMap<>(builder.defaults));
    }

    /** Starts a settings definition. */
    public static Builder builder() { return new Builder(); }
    /** Declared defaults in display order. */
    public Map<String, Object> defaults() { return defaults; }

    /**
     * Reads {@code file} into values your mod can use right away, with no screen open. Invalid or
     * missing values become their defaults. Call once at startup and keep the result.
     */
    public UiConfig load(Path file) { return new UiConfig(this, file); }

    /** Whether {@code value} is allowed for a declared key. */
    boolean accepts(String key, Object value) {
        for (Field field : fields) if (field.key.equals(key)) return field.valid.test(value);
        return false;
    }

    void repair(Map<String, Object> values) {
        for (Field field : fields) if (!field.valid.test(values.get(field.key)))
            values.put(field.key, defaults.get(field.key));
    }

    /** First missing or invalid field in display order. */
    public Optional<String> invalidKey(Map<String, ?> values) {
        for (Field field : fields) if (!field.valid.test(values.get(field.key))) return Optional.of(field.key);
        return Optional.empty();
    }

    private List<Field> matching(String query) {
        if (query == null || query.isBlank()) return fields;
        String[] terms = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return fields.stream().filter(field -> field.matches(terms)).toList();
    }

    /** Keys matching all words in a section, label, key or dropdown choice. */
    public List<String> matchingKeys(String query) {
        return matching(query).stream().map(Field::key).toList();
    }

    /**
     * Draws the matching rows and returns their count. A blank query shows everything.
     * With no matches the caller owns the empty state.
     */
    public int paint(UiContext ui, String id, UiRect bounds, String query) {
        List<Field> visible = matching(query);
        if (!visible.isEmpty()) ui.form(id, bounds, form -> {
            String section = "";
            for (Field field : visible) {
                if (!section.equals(field.section)) form.section(field.section);
                section = field.section;
                field.draw.accept(form);
            }
        });
        return visible.size();
    }

    /** Creates a searchable screen with a fixed footer. Save closes only on success. Escape discards the draft. */
    public UiScreen screen(String title, Path file) {
        return screen(title, file, ignored -> {});
    }

    /** As {@link #screen(String, Path)}, calling the consumer after a successful save, before closing. */
    public UiScreen screen(String title, Path file, Consumer<UiScreen> onSaved) {
        return screen(title, file, UiTheme.dark(), onSaved);
    }

    /** The complete editor with the supplied theme, including its accent, fonts and motion scale. */
    public UiScreen screen(String title, Path file, UiTheme style, Consumer<UiScreen> onSaved) {
        Objects.requireNonNull(onSaved, "onSaved");
        class Editor {
            final UiScreen owner = UiScreen.of(title, style, this::paintEditor);

            void paintEditor(UiContext ui) {
                paintScreen(ui, title, owner);
            }
        }
        return bindEditor(new Editor().owner, file, onSaved);
    }

    /**
     * Adds the built-in editor's behavior to a screen with your own layout. Pass {@link #QUERY}
     * to the search field and {@link #LIST} to {@link #paint}. Use {@link #RESET}, {@link #CANCEL}
     * and {@link #SAVE} as button actions. The callback runs after a successful save, before closing.
     */
    public UiScreen bindEditor(UiScreen editor, Path file, Consumer<UiScreen> onSaved) {
        Objects.requireNonNull(onSaved, "onSaved");
        return editor.bindSettings(file, this)
            .onChange(QUERY, screen -> screen.scrollTo(LIST, 0))
            .onAction(RESET, screen -> {
                screen.resetSettings();
                screen.setValue(QUERY, "");
                screen.scrollTo(LIST, 0);
                screen.toast(new UiToast("defaults", "Defaults restored", "Save to apply these changes."));
            })
            .onAction(CANCEL, UiScreen::onClose)
            .onAction(SAVE, screen -> save(screen, onSaved));
    }

    private void paintScreen(UiContext ui, String title, UiScreen owner) {
        UiCanvas canvas = ui.canvas();
        UiTheme theme = ui.theme();
        canvas.fill(theme.background(), 0, 0, ui.width(), ui.height());
        UiRect room = ui.content().inset(ui.width() < 400 || ui.height() < 360 ? 10 : 24);
        float width = Math.min(580, room.width());
        float x = room.centerX() - width / 2, y = room.y();
        boolean header = room.height() >= 200;
        float headerY = y;
        if (header) y += 34;
        String query = ui.searchField(QUERY, "Search settings", new UiRect(x, y, width, 30), "");
        float footer = room.bottom() - 32;
        UiRect body = new UiRect(x, y + 38, width, footer - y - 48);
        if (paint(ui, LIST, body, query) == 0 && body.height() >= 30)
            canvas.text("No matching settings", x, body.y() + 6, 12, theme.mutedText());
        if (header) {
            boolean changed = owner.settingsChanged();
            String status = width < 325 ? "Edited" : "Unsaved changes";
            float tag = changed ? canvas.textWidth(status, 10, Font.PLAIN, theme.fontFamily()) : 0;
            String heading = canvas.ellipsize(title, Math.max(0, width - tag - 12), 18, Font.BOLD, theme.fontFamily());
            canvas.text(heading, x, headerY, 18, theme.text(), Font.BOLD, theme.fontFamily());
            if (changed) canvas.text(status, x + width - tag, headerY + 6, 10, theme.accent(), Font.PLAIN, theme.fontFamily());
        }
        var buttons = ui.row(new UiRect(x, footer, width, 32)).gap(6).distribute(1, 1, 1);
        ui.button(RESET, width < 360 ? "Defaults" : "Reset all", RESET, buttons.get(0));
        ui.button(CANCEL, "Cancel", CANCEL, buttons.get(1));
        ui.button(SAVE, "Save", SAVE, buttons.get(2), UiContext.ButtonStyle.PRIMARY);
    }

    private void save(UiScreen screen, Consumer<UiScreen> onSaved) {
        if (screen.saveSettings()) { onSaved.accept(screen); screen.onClose(); return; }
        var invalid = screen.invalidSetting();
        if (invalid.isPresent()) {
            String key = invalid.get();
            screen.setValue(QUERY, "");
            screen.requestFocus(key);
            String label = fields.stream().filter(f -> f.key.equals(key)).findFirst().orElseThrow().label;
            screen.toast(new UiToast("error", "Check " + label, "Enter a valid value before saving."));
        } else screen.toast(new UiToast("error", "Could not save settings", "Check the file and try again."));
    }

    /** Adds rows in display order. Arguments follow the same order as {@link UiForm}. */
    public static final class Builder {
        private final List<Field> fields = new ArrayList<>();
        private final Map<String, Object> defaults = new LinkedHashMap<>();
        private final Set<String> ids = new HashSet<>();
        private String section = "";

        private Builder() { }

        /** Heading for the following rows. Empty groups disappear during search. */
        public Builder section(String title) {
            section = Objects.requireNonNull(title).strip();
            if (section.isEmpty()) throw new IllegalArgumentException("A section needs a title");
            return this;
        }

        private Builder add(String label, String key, Object fallback, String terms,
                            Predicate<Object> valid, Consumer<UiForm> draw, String... suffixes) {
            if (key == null || key.isBlank() || key.startsWith(PREFIX) || label == null || label.isBlank()
                    || !valid.test(fallback))
                throw new IllegalArgumentException("Invalid setting or default for " + key);
            UiContext.requireConsumerInteractionId(key);
            if (ids.contains(key)) throw new IllegalArgumentException("Duplicate setting or control " + key);
            for (String suffix : suffixes) if (ids.contains(key + suffix))
                throw new IllegalArgumentException("Duplicate control " + key + suffix);
            ids.add(key);
            for (String suffix : suffixes) ids.add(key + suffix);
            defaults.put(key, fallback);
            String search = (section + " " + label + " " + key + " " + terms).toLowerCase(Locale.ROOT);
            fields.add(new Field(section, label, key, search, valid, draw));
            return this;
        }

        /** An on/off switch. */
        public Builder toggle(String label, String key, boolean fallback) {
            return add(label, key, fallback, "", Boolean.class::isInstance, f -> f.toggle(label, key, fallback));
        }

        /** Single-line text with the standard form limit of 256 UTF-16 units. */
        public Builder text(String label, String key, String placeholder, String fallback) {
            return add(label, key, fallback, "", v -> v instanceof String s && s.length() <= 256
                && s.indexOf('\n') < 0 && s.indexOf('\r') < 0, f -> f.text(label, key, placeholder, fallback));
        }

        private static Predicate<Object> range(double min, double max) {
            if (!(max > min) || !Double.isFinite(max - min)) throw new IllegalArgumentException("Invalid range");
            return v -> v instanceof Number n && n.doubleValue() >= min && n.doubleValue() <= max;
        }

        /** Continuous number with inclusive bounds. */
        public Builder slider(String label, String key, double min, double max, double fallback) {
            return add(label, key, fallback, "", range(min, max), f -> f.slider(label, key, min, max, fallback));
        }

        /** Number adjusted with minus and plus buttons. */
        public Builder stepper(String label, String key, double min, double max, double step, double fallback) {
            if (!(step > 0) || !Double.isFinite(step)) throw new IllegalArgumentException("Invalid step");
            return add(label, key, fallback, "", range(min, max),
                f -> f.stepper(label, key, min, max, step, fallback), ":up", ":down");
        }

        /** Choice with a stable saved value and a separately searchable display label. */
        public Builder dropdown(String label, String key, String fallback, List<UiSelectOption> options) {
            var choices = List.copyOf(options);
            var values = new HashSet<String>();
            var terms = new StringBuilder();
            for (var option : choices) {
                if (!values.add(option.value())) throw new IllegalArgumentException("Duplicate choice " + option.value());
                terms.append(option.label()).append(' ').append(option.value()).append(' ');
            }
            return add(label, key, fallback, terms.toString(), values::contains, f -> f.dropdown(label, key, fallback, choices));
        }

        /** Keyboard shortcut, optionally allowing mouse buttons. */
        public Builder keybind(String label, String key, int fallback, boolean mouseButtons) {
            return add(label, key, (double) fallback, "", v -> v instanceof Number n && n.doubleValue() == n.intValue()
                && (n.intValue() == UiKeyNames.UNBOUND || n.intValue() >= GLFW.GLFW_KEY_SPACE && n.intValue() <= GLFW.GLFW_KEY_LAST
                    || mouseButtons && UiKeyNames.isMouse(n.intValue()) && UiKeyNames.mouseButton(n.intValue()) <= GLFW.GLFW_MOUSE_BUTTON_LAST),
                f -> f.keybind(label, key, fallback, mouseButtons));
        }

        /** Hex colour and HSV sliders, with an optional opacity channel. */
        public Builder color(String label, String key, int fallback, boolean opacity) {
            return add(label, key, UiColor.hex(opacity ? fallback : fallback | 0xFF000000), "", v -> {
                Integer parsed = v instanceof String s ? UiColor.parse(s) : null;
                return parsed != null && (opacity || (parsed >>> 24) == 255);
            }, f -> f.color(label, key, fallback, opacity), ":hue", ":saturation", ":brightness", ":opacity", ":synced", ":sliders");
        }

        /** Freezes the rows and their defaults. */
        public UiSettings build() { return new UiSettings(this); }
    }
}
