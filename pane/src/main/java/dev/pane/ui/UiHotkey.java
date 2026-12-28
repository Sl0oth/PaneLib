package dev.pane.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** A key that runs your code, listed in Minecraft's Controls screen where players can change it. */
public final class UiHotkey {
    private record Binding(KeyMapping mapping, Runnable action) { }
    private static final List<Binding> BINDINGS = new ArrayList<>();

    private UiHotkey() { }

    /**
     * Registers a key under Miscellaneous. {@code action} runs on the client thread for each press
     * while no screen is open. Call from your client entrypoint; Minecraft takes no new keys later.
     *
     * @param name what Controls shows: a translation key, or plain text. It also identifies the key in
     *             the player's options, so include your mod's name and don't change it later. No colons.
     * @param defaultKey a {@code GLFW.GLFW_KEY_*} code, or {@link UiKeyNames#UNBOUND}
     * @return the Minecraft key mapping, such as for {@code isDown()}
     */
    public static KeyMapping register(String name, int defaultKey, Runnable action) {
        return register(name, defaultKey, KeyMapping.Category.MISC, action);
    }

    /** As {@link #register(String, int, Runnable)}, listed under {@code category}. */
    public static KeyMapping register(String name, int defaultKey, KeyMapping.Category category, Runnable action) {
        requireName(name);
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(action, "action");
        var mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(name, defaultKey, category));
        if (BINDINGS.isEmpty()) ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (var binding : BINDINGS) while (binding.mapping.consumeClick()) binding.action.run();
        });
        BINDINGS.add(new Binding(mapping, action));
        return mapping;
    }

    /** Minecraft splits its options file at the first colon, so a name with one would lose the player's key. */
    static void requireName(String name) {
        if (name == null || name.isBlank() || name.indexOf(':') >= 0)
            throw new IllegalArgumentException("A hotkey needs a name without colons");
    }
}
