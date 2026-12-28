package dev.pane.ui;

import dev.pane.ui.internal.ChatScreenGate;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiChatTest {
    private final List<String> history = new ArrayList<>(), chat = new ArrayList<>(), commands = new ArrayList<>();

    private String send(String line) { return UiChat.send(line, history::add, chat::add, commands::add); }
    private static Screen screen() { return new Screen(null, null, null) {}; }

    @AfterEach void restore() { UiChat.restoreScreen(); }

    @Test void sendsLikeVanillaChat() {
        assertEquals("hello world", send("   hello    world  "));
        assertEquals("/tp ~ ~10 ~", send("/tp  ~ ~10   ~"));
        assertEquals(List.of("hello world"), chat);
        assertEquals(List.of("tp ~ ~10 ~"), commands);
        assertEquals(List.of("hello world", "/tp ~ ~10 ~"), history);
    }

    @Test void blankLinesSendNothing() {
        assertEquals("", send("    "));
        assertEquals("", send(null));
        assertTrue(history.isEmpty() && chat.isEmpty() && commands.isEmpty());
    }

    @Test void longLinesAreCutToChatLength() {
        assertEquals(256, send("a".repeat(400)).length());
        assertEquals(256, chat.getFirst().length());
    }

    @Test void replacementOpensForEachChatAndRestores() {
        assertFalse(UiChat.screenReplaced());
        assertNull(ChatScreenGate.open(""));
        List<String> initials = new ArrayList<>();
        UiChat.replaceScreen(initial -> { initials.add(initial); return screen(); });
        assertTrue(UiChat.screenReplaced());
        Screen first = ChatScreenGate.open("/"), second = ChatScreenGate.open("/give @s diamond");
        assertNotSame(first, second);
        assertEquals(List.of("/", "/give @s diamond"), initials);
        // Only the screen opened last counts as the open chat, for interactive HUDs.
        assertTrue(ChatScreenGate.opened(second));
        assertFalse(ChatScreenGate.opened(first));
        assertFalse(ChatScreenGate.opened(null));
        UiChat.restoreScreen();
        assertFalse(UiChat.screenReplaced());
        assertNull(ChatScreenGate.open(""));
    }

    @Test void factoryMustReturnAScreen() {
        assertThrows(NullPointerException.class, () -> UiChat.replaceScreen(null));
        UiChat.replaceScreen(initial -> null);
        assertThrows(NullPointerException.class, () -> ChatScreenGate.open(""));
    }

    @SuppressWarnings("unchecked")
    @Test void interactiveHudsTakeTheReplacementChat() throws Exception {
        Screen chatScreen = screen(), other = screen();
        var hud = new UiHud(10, 10, null, ui -> { }).setInteractive(true);
        var field = UiHud.class.getDeclaredField("interactiveOn");
        field.setAccessible(true);
        var takes = (java.util.function.Predicate<Screen>) field.get(hud);
        assertFalse(takes.test(chatScreen));
        UiChat.replaceScreen(initial -> chatScreen);
        ChatScreenGate.open("");
        assertTrue(takes.test(chatScreen));
        assertFalse(takes.test(other));
    }
}
