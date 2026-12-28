package dev.pane.ui;

import dev.pane.ui.internal.ChatScreenGate;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.StringUtil;
import org.apache.commons.lang3.StringUtils;

/**
 * Replaces Minecraft's chat screen with your own and sends what the player types the way vanilla
 * chat does. Together with {@code hud.replaceVanilla(VanillaHudElements.CHAT)} for the lines shown
 * while chat is closed, and Fabric's {@code ClientReceiveMessageEvents} for incoming messages, it
 * lets a mod give chat a completely different look:
 *
 * <pre>{@code
 * UiChat.replaceScreen(initial -> MyChat.createScreen(initial));
 * // in the screen's submit handler:
 * UiChat.send(screen.stringValue("draft", ""));
 * }</pre>
 *
 * <p>The replacement opens for the chat key (initial text {@code ""}), the command key ({@code "/"})
 * and a signed-command prompt's "suggest command" choice ({@code "/"} followed by the command).
 * The chat shown while sleeping stays Minecraft's, since it carries the leave-bed button.
 * {@link UiHud#setInteractive(boolean) Interactive HUDs} take the mouse on the replacement screen
 * as they do on Minecraft's. Call these on the client thread.</p>
 */
public final class UiChat {
    private UiChat() {}

    /**
     * Opens {@code factory}'s screen wherever Minecraft would open its chat screen, until
     * {@link #restoreScreen}. The factory receives the text the chat line starts with and must
     * return a new screen each time. A later call replaces the earlier factory.
     */
    public static void replaceScreen(Function<String, ? extends Screen> factory) {
        ChatScreenGate.install(Objects.requireNonNull(factory, "factory"));
    }

    /** Opens Minecraft's own chat screen again. */
    public static void restoreScreen() { ChatScreenGate.install(null); }

    /** Whether {@link #replaceScreen} is in effect. */
    public static boolean screenReplaced() { return ChatScreenGate.active(); }

    /**
     * Sends one line exactly as Minecraft's chat screen does: trimmed, runs of spaces collapsed,
     * cut to chat's 256 characters and added to the up-arrow history; a line starting with
     * {@code /} runs as a command, anything else is a chat message. Returns the line as sent, or
     * an empty string when it was blank or no player is in a world.
     */
    public static String send(String line) {
        var client = Minecraft.getInstance();
        if (client == null || client.player == null) return "";
        var connection = client.player.connection;
        return send(line, client.gui.hud.getChat()::addRecentChat, connection::sendChat, connection::sendCommand);
    }

    static String send(String line, Consumer<String> history, Consumer<String> chat, Consumer<String> command) {
        String message = normalize(line);
        if (message.isEmpty()) return message;
        history.accept(message);
        if (message.startsWith("/")) command.accept(message.substring(1));
        else chat.accept(message);
        return message;
    }

    static String normalize(String line) {
        return line == null ? "" : StringUtil.trimChatMessage(StringUtils.normalizeSpace(line.trim()));
    }
}
