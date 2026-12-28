package dev.pane.ui.internal;

import java.util.function.BooleanSupplier;

/**
 * Tells PaneLib's mixin whether a presented HUD has replaced Minecraft's debug overlay.
 * <p><b>Internal:</b> public only so PaneLib's mixins can reach it; not part of PaneLib's API.
 */
public final class DebugOverlayGate {
    private static BooleanSupplier replaced = () -> false;
    private DebugOverlayGate() {}

    /** Set once by the HUD registry. */
    public static void install(BooleanSupplier value) { replaced = value; }

    /** Whether vanilla's debug overlay should be skipped this frame. */
    public static boolean replaced() { return replaced.getAsBoolean(); }
}
