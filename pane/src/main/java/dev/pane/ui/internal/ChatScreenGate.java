package dev.pane.ui.internal;

import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;

/**
 * Holds the screen factory that replaces Minecraft's chat screen, for PaneLib's mixin.
 * <p><b>Internal:</b> public only so PaneLib's mixins can reach it; not part of PaneLib's API.
 */
public final class ChatScreenGate {
    private static Function<String, ? extends Screen> factory;
    private static WeakReference<Screen> opened = new WeakReference<>(null);
    private ChatScreenGate() {}

    /** Set by {@code UiChat}; null restores Minecraft's chat screen. */
    public static void install(Function<String, ? extends Screen> value) { factory = value; }

    /** Whether chat currently opens a replacement screen. */
    public static boolean active() { return factory != null; }

    /** The replacement screen for a chat line starting with {@code initial}, or null when chat isn't replaced. */
    public static Screen open(String initial) {
        if (factory == null) return null;
        Screen screen = Objects.requireNonNull(factory.apply(initial), "The chat screen factory returned null");
        opened = new WeakReference<>(screen);
        return screen;
    }

    /** Whether {@code screen} is the replacement chat screen opened last. */
    public static boolean opened(Screen screen) { return screen != null && screen == opened.get(); }
}
