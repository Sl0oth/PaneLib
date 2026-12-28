package dev.pane.mixin;

import dev.pane.ui.internal.ChatScreenGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opens the screen given to {@code UiChat.replaceScreen} where Minecraft would open its own chat screen. */
@Mixin(Gui.class)
abstract class ChatScreenReplacementMixin {
    /** The chat and command keys. */
    @Inject(method = "openChatScreen", at = @At("HEAD"), cancellable = true)
    private void panelib$openChat(ChatComponent.ChatMethod method, CallbackInfo info) {
        if (panelib$open(method.prefix())) info.cancel();
    }

    /** The "suggest command" choice of a signed-command prompt, which opens chat holding that command. */
    @Inject(method = "openChatAndAddText", at = @At("HEAD"), cancellable = true)
    private void panelib$openChatWithText(ChatComponent.ChatMethod method, String text, CallbackInfo info) {
        if (panelib$open(ChatComponent.ChatMethod.COMMAND.prefix() + text)) info.cancel();
    }

    private boolean panelib$open(String initial) {
        if (Minecraft.getInstance().player == null || !ChatScreenGate.active()) return false;
        ((Gui) (Object) this).setScreen(ChatScreenGate.open(initial));
        return true;
    }
}
