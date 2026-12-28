package dev.pane.mixin;

import dev.pane.ui.internal.DebugOverlayGate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips the F3 overlay while a HUD that claimed {@code UiHud.DEBUG_OVERLAY} is presented. */
@Mixin(DebugScreenOverlay.class)
abstract class DebugOverlayReplacementMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void panelib$replaced(GuiGraphicsExtractor graphics, CallbackInfo info) {
        if (DebugOverlayGate.replaced()) info.cancel();
    }
}
