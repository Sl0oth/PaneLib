package dev.pane.demo;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestion;
import dev.pane.ui.*;
import java.awt.Font;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.lwjgl.glfw.GLFW;

/**
 * Minecraft's chat, redrawn as a modern terminal: a translucent slate panel over the world, a
 * monospace scrollback, your own messages as highlighted prompt rows, other players as bulleted
 * entries, dim status lines, blue links with real item icons, commands collapsed to one line with
 * their result, a command palette for {@code /} and a composing line with a spinner.
 *
 * <p>The open chat is one {@link UiScreen}: the scrollback is a {@code list} of wrapped lines
 * (monospace, so wrapping is column arithmetic), retained on the GPU and moved without repainting
 * the page. Chat while closed is one {@link UiHud} claiming {@link VanillaHudElements#CHAT}. Messages
 * come from Fabric's message events and leave through {@link UiChat#send}, the client's own path.</p>
 *
 * <p>Time comes from the screen value {@code clock} (milliseconds) when a capture sets it, so a film
 * can step it one fixed frame at a time; otherwise the real clock.</p>
 */
final class TerminalChat {
    // Slate, not black; one soft blue for links, warm amber only for a mention of you.
    static final int PANEL = 0xD9161A20, SOLID = 0xFA1B1F26, EDGE = 0x30FFFFFF, RULE = 0x1CFFFFFF, SELF_ROW = 0x1FFFFFFF,
        TEXT = 0xFFDDE1E6, BRIGHT = 0xFFFFFFFF, DIM = 0xFF858C97, FAINT = 0xFF555C67, BLUE = 0xFF8AB4F8, AMBER = 0xFFE5C07B,
        MENTION_ROW = 0x1AE5C07B, SELECT_ROW = 0x2E8AB4F8;
    private static final int[] HUES = {0xFF9ECE6A, 0xFFBB9AF7, 0xFF7DCFFF, 0xFFE0AF68, 0xFFF7768E, 0xFF73DACA};
    static final String FONT = monoFamily();
    static final float SIZE = 17, LH = 27, PAD = 22, HUD_SIZE = 16, HUD_LH = 25;
    /** Scrollback kept; vanilla keeps 100. Overflow drops the oldest tenth at once. */
    static final int KEEP = 20_000;
    private static final int PLAIN = 0, BOLD = 1, DIMMED = 2, LINK = 3, ITEM = 4, MENTION = 5, GUTTER = 6, CODE = 7;
    enum Kind { SELF, PLAYER, SYSTEM, COMMAND, RESULT }
    record Seg(String text, int style, ItemStack item, ClickEvent click) {
        Seg(String text, int style) { this(text, style, null, null); }
    }
    static final class Message {
        final Kind kind; final String sender; final int hue; final Seg[] segs; final int[] starts; final String text;
        final boolean mention, grouped; final double at;
        Message(Kind kind, String sender, List<Seg> segs, boolean mention, boolean grouped, double at) {
            this.kind = kind; this.sender = sender; this.mention = mention; this.grouped = grouped; this.at = at;
            this.hue = sender == null ? DIM : HUES[Math.floorMod(sender.hashCode(), HUES.length)];
            this.segs = segs.toArray(Seg[]::new);
            starts = new int[this.segs.length + 1];
            var text = new StringBuilder();
            for (int i = 0; i < this.segs.length; i++) { starts[i] = text.length(); text.append(this.segs[i].text); }
            starts[this.segs.length] = text.length();
            this.text = text.toString();
        }
        /** Columns a wrapped line is indented by, so it hangs under the text and not the gutter. */
        int hang() { return kind == Kind.COMMAND ? 6 : kind == Kind.RESULT ? 4 : 2; }
    }

    /** Set by a capture to step time; NaN runs on the real clock. */
    static volatile double clock = Double.NaN;
    /** The clock of the last page paint, so a capture knows its frame is on screen. */
    static volatile double paintedClock = Double.NaN;
    /** Vanilla closes chat after sending; a film keeps it open. */
    static boolean closeOnSend = true;
    private static TerminalChat instance;

    private final List<Message> messages = new ArrayList<>();
    /** The scrollback's wrapped lines: message index (-1 for a blank spacer) and the text range of each. */
    private int[] lineMsg = new int[1024], lineFrom = new int[1024], lineTo = new int[1024];
    private int lines, cols, revision;
    private boolean enabled = true;
    private final UiHud hud;
    private UiScreen screen;
    private Session session;
    private int pendingResult = -1;
    private double resultUntil;
    private String hudKey = "";

    /** Per-screen state: the draft's command suggestions and when composing began. */
    private static final class Session {
        List<Suggestion> items = List.of();
        int selected, start, generation, history = -1;
        boolean hidden;
        double since = Double.NaN;
        String historyDraft = "", hover;
        Map<String, String> usage;
        float viewportY, offset;
    }

    private TerminalChat() {
        hud = new UiHud(780, (int) (HUD_LH * 9 + 14), UiTheme.dark(), this::paintHud, o -> items(o));
        hud.setPlacement(new UiHudPlacement(UiHudPlacement.Anchor.BOTTOM_LEFT, 10, 112, 1));
        // Vanilla's closed chat draws under other screens too; the claim must also hold while ours is open.
        hud.setShowOnScreens(true);
        hud.attach(Identifier.fromNamespaceAndPath("pane_demo", "terminal_chat"));
        hud.replaceVanilla(VanillaHudElements.CHAT);
        UiChat.replaceScreen(this::createScreen);
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) ->
            received(signed == null ? message : signed.decoratedContent(), sender));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) game(message); });
        ClientSendMessageEvents.COMMAND.register(command -> { if (enabled) commandSent(command); });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    static TerminalChat install() { return instance == null ? instance = new TerminalChat() : instance; }
    static TerminalChat instance() { return instance; }
    UiHud hud() { return hud; }
    UiScreen screen() { return screen; }
    int messageCount() { return messages.size(); }
    int lineCount() { return lines; }

    /** Off gives chat back to vanilla at once: its screen, its closed-chat lines. */
    void setEnabled(boolean value) {
        enabled = value;
        hud.setEnabled(value);
        if (value) UiChat.replaceScreen(this::createScreen); else UiChat.restoreScreen();
    }

    void clear() { messages.clear(); lines = 0; pendingResult = -1; changed(); }

    private static String monoFamily() {
        var families = Set.of(java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String name : new String[] {"Menlo", "JetBrains Mono", "Cascadia Mono", "Consolas", "DejaVu Sans Mono"})
            if (families.contains(name)) return name;
        return UiCanvas.MONO;
    }

    private static double now(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        double c = clock;
        return Double.isNaN(c) ? System.nanoTime() / 1e6 : c;
    }
    private double now() { return now(screen == null ? null : screen.value("clock")); }

    // ---- Messages in ----

    private void received(Component body, GameProfile sender) {
        if (!enabled) return;
        var player = Minecraft.getInstance().player;
        if (sender == null) { game(body); return; }
        boolean self = player != null && sender.id().equals(player.getUUID());
        add(self ? Kind.SELF : Kind.PLAYER, sender.name(), segs(body));
    }

    private void game(Component message) {
        if (!enabled) return;
        boolean result = pendingResult >= 0 && now() < resultUntil;
        add(result ? Kind.RESULT : Kind.SYSTEM, null, segs(message));
    }

    private void commandSent(String command) {
        add(Kind.COMMAND, null, List.of(new Seg("  ", GUTTER), new Seg("Ran ", DIMMED), new Seg("/" + command, CODE)));
        pendingResult = messages.size() - 1;
        resultUntil = now() + 1500;
    }

    Message add(Kind kind, String sender, List<Seg> body) { return add(kind, sender, body, LocalTime.now()); }

    /** Adds a message as it arrived: gutter, name and body, with links, items and mentions marked; status lines show {@code time}. */
    Message add(Kind kind, String sender, List<Seg> body, LocalTime time) {
        var segs = new ArrayList<Seg>(body.size() + 4);
        Message last = messages.isEmpty() ? null : messages.getLast();
        boolean grouped = kind == Kind.PLAYER && last != null && last.kind == Kind.PLAYER && Objects.equals(last.sender, sender);
        switch (kind) {
            case SELF -> segs.add(new Seg("  ", GUTTER));
            case PLAYER -> {
                if (grouped) segs.add(new Seg("  ", PLAIN));
                else { segs.add(new Seg("  ", GUTTER)); segs.add(new Seg(sender, BOLD)); segs.add(new Seg(" ", PLAIN)); }
            }
            case SYSTEM -> segs.add(new Seg("· ", GUTTER));
            case RESULT -> segs.add(new Seg("  └ ", GUTTER));
            default -> { }
        }
        boolean mention = false;
        String me = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getGameProfile().name();
        for (Seg seg : body) {
            if (seg.style == PLAIN) mention |= autolink(seg.text, kind == Kind.PLAYER ? me : null, segs);
            else segs.add(seg);
        }
        if (kind == Kind.SYSTEM) segs.add(new Seg(" · " + time.format(TIME), DIMMED));
        if (kind == Kind.SYSTEM || kind == Kind.RESULT || kind == Kind.COMMAND)
            for (int i = 0; i < segs.size(); i++) if (segs.get(i).style == PLAIN) segs.set(i, new Seg(segs.get(i).text, DIMMED));
        var message = new Message(kind, sender, segs, mention, grouped, now());
        messages.add(message);
        if (messages.size() > KEEP) {
            messages.subList(0, KEEP / 10).clear();
            pendingResult = -1;
            if (session != null) session.hover = null;
            rewrap();
        }
        else if (cols > 0) wrap(messages.size() - 1);
        changed();
        return message;
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT);
    private static final Pattern LINKS = Pattern.compile(
        "https?://\\S+[^\\s.,!?)]|(?<![\\w.-])-?\\d{1,7}(?:\\.\\d+)?(?:,? +-?\\d{1,7}(?:\\.\\d+)?){2}(?![\\w.])");

    /** Splits plain text into plain, link and mention segments; true when it mentions {@code me}. */
    private static boolean autolink(String text, String me, List<Seg> out) {
        var pattern = me == null ? LINKS : Pattern.compile(LINKS.pattern() + "|@?\\b" + Pattern.quote(me) + "\\b", Pattern.CASE_INSENSITIVE);
        var match = pattern.matcher(text);
        int at = 0; boolean mention = false;
        while (match.find()) {
            if (match.start() > at) out.add(new Seg(text.substring(at, match.start()), PLAIN));
            String found = match.group();
            if (me != null && found.replace("@", "").equalsIgnoreCase(me)) { out.add(new Seg(found, MENTION)); mention = true; }
            else if (found.startsWith("http")) out.add(new Seg(nbsp(found), LINK, null, new ClickEvent.OpenUrl(java.net.URI.create(found))));
            else out.add(new Seg(nbsp(found), LINK, null, new ClickEvent.SuggestCommand("/tp " + found.replace(",", ""))));
            at = match.end();
        }
        if (at < text.length()) out.add(new Seg(text.substring(at), PLAIN));
        return mention;
    }
    private static String nbsp(String s) { return s.replace(' ', ' '); }

    /** A component's text as segments: hovered items become item links, URL clicks become links. */
    static List<Seg> segs(Component component) {
        var out = new ArrayList<Seg>();
        component.visit((style, text) -> {
            text = text.replace('\n', ' ');
            if (style.getHoverEvent() instanceof HoverEvent.ShowItem show) {
                Seg last = out.isEmpty() ? null : out.getLast();
                // Vanilla splits "[Diamond Sword]" into several pieces sharing one hover.
                if (last != null && last.style == ITEM && last.click == null && ItemStack.matches(last.item, show.item().create()))
                    out.set(out.size() - 1, new Seg(last.text + nbsp(text), ITEM, last.item, null));
                else out.add(new Seg(nbsp(text), ITEM, show.item().create(), null));
            } else if (style.getClickEvent() instanceof ClickEvent.OpenUrl url) out.add(new Seg(nbsp(text), LINK, null, url));
            else if (!text.isEmpty()) {
                Seg last = out.isEmpty() ? null : out.getLast();
                if (last != null && last.style == PLAIN) out.set(out.size() - 1, new Seg(last.text + text, PLAIN));
                else out.add(new Seg(text, PLAIN));
            }
            return Optional.empty();
        }, Style.EMPTY);
        for (int i = 0; i < out.size(); i++) if (out.get(i).style == ITEM) {
            String name = out.get(i).text.replaceAll("^\\[|]$", "");
            out.set(i, new Seg("   " + name, ITEM, out.get(i).item, null));
        }
        return out;
    }

    /** An item link as players paste it, for scripted messages. */
    static Seg item(ItemStack stack) {
        return new Seg("   " + nbsp(stack.getHoverName().getString()), ITEM, stack, null);
    }
    static Seg text(String text) { return new Seg(text, PLAIN); }

    // ---- Wrapping: monospace, so a line is a run of columns ----

    private void setColumns(int value) {
        if (value == cols || value < 8) return;
        cols = value;
        rewrap();
    }

    private void rewrap() {
        lines = 0;
        if (cols > 0) for (int i = 0; i < messages.size(); i++) wrap(i);
    }

    private void wrap(int index) {
        Message m = messages.get(index), previous = index == 0 ? null : messages.get(index - 1);
        // A blank line around your own messages and commands, like turns in a terminal session; chatter stays dense.
        boolean turn = m.kind == Kind.SELF || m.kind == Kind.COMMAND, after = previous != null && (previous.kind == Kind.SELF || previous.kind == Kind.RESULT
            || previous.kind == Kind.COMMAND);
        if (previous != null && m.kind != Kind.RESULT && (turn != after || turn && previous.kind != m.kind || m.kind == Kind.SELF && previous.kind == Kind.SELF)) line(-1, 0, 0);
        wrap(m, cols, (from, to) -> line(index, from, to));
    }

    interface LineSink { void line(int from, int to); }

    /** Breaks at the last space that fits; continuation lines hang under the text. */
    static void wrap(Message m, int cols, LineSink sink) {
        String text = m.text;
        int n = text.length(), start = 0;
        boolean head = true;
        while (start < n || head) {
            int width = Math.max(4, head ? cols : cols - m.hang()), end = Math.min(n, start + width);
            if (end < n) { int space = text.lastIndexOf(' ', end); if (space > start) end = space; }
            sink.line(start, end);
            start = end;
            while (start < n && text.charAt(start) == ' ') start++;
            head = false;
        }
    }

    private void line(int msg, int from, int to) {
        if (lines == lineMsg.length) {
            lineMsg = Arrays.copyOf(lineMsg, lines * 2); lineFrom = Arrays.copyOf(lineFrom, lines * 2); lineTo = Arrays.copyOf(lineTo, lines * 2);
        }
        lineMsg[lines] = msg; lineFrom[lines] = from; lineTo[lines] = to; lines++;
    }

    private void changed() {
        revision++;
        if (screen != null) screen.setValue("rev", revision);
        hud.setValue("rev", revision);
    }

    // ---- Painting one line, shared by the scrollback and the closed-chat HUD ----

    private static float advance(float size) { return Metrics.advance(size); }
    /** Monospace advance per size, measured once. */
    private static final class Metrics {
        private static final Map<Float, Float> ADVANCE = new HashMap<>();
        static float advance(float size) {
            return ADVANCE.computeIfAbsent(size, s -> {
                var image = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g = image.createGraphics();
                g.setRenderingHint(java.awt.RenderingHints.KEY_FRACTIONALMETRICS, java.awt.RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                float w = (float) new Font(FONT, Font.PLAIN, 100).deriveFont(s).getStringBounds("0000000000", g.getFontRenderContext()).getWidth() / 10;
                g.dispose();
                return w;
            });
        }
    }

    /** Paints message {@code mi}'s columns {@code from..to} as one row at {@code x, y}; only screen rows take the pointer. */
    private void paintLine(UiContext ui, int mi, int from, int to, float x, float y, float w, float size, float lh, boolean screenRow) {
        var g = ui.canvas();
        Message m = messages.get(mi);
        boolean head = from == 0;
        float adv = advance(size), top = y + (lh - size * 1.22F) / 2;
        if (m.kind == Kind.SELF) g.fill(SELF_ROW, x, y, w, lh);
        if (m.mention) { g.fill(MENTION_ROW, x, y, w, lh); g.fill(AMBER, x, y, 2.5F, lh); }
        float left = x + PAD + (head ? 0 : m.hang()) * adv;
        for (int s = 0; s < m.segs.length; s++) {
            int a = Math.max(from, m.starts[s]), b = Math.min(to, m.starts[s + 1]);
            if (a >= b && !(m.segs[s].style == GUTTER && head && s == 0)) continue;
            Seg seg = m.segs[s];
            float sx = left + (a - from) * adv;
            String part = m.text.substring(a, Math.max(a, b)).replace(' ', ' ').replace(' ', ' ');
            switch (seg.style) {
                case GUTTER -> gutter(g, m, seg, sx, y, lh, size, adv);
                case BOLD -> g.text(part, sx, top, size, BRIGHT, Font.BOLD, FONT);
                case DIMMED -> g.text(part, sx, top, size, DIM, Font.PLAIN, FONT);
                case CODE -> g.text(part, sx, top, size, 0xFFB4BBC6, Font.PLAIN, FONT);
                case MENTION -> g.text(part, sx, top, size, AMBER, Font.BOLD, FONT);
                case LINK, ITEM -> {
                    String id = mi + "." + s;
                    boolean hover = screenRow && id.equals(session == null ? null : session.hover);
                    float text = sx;
                    if (seg.style == ITEM && a == m.starts[s]) {
                        // The icon fills the link's first two columns; the name starts after the third, a plain space.
                        float icon = Math.round(lh - 6);
                        ui.nativeSlot("i" + id, sx + 1.25F * adv - icon / 2, y + (lh - icon) / 2, icon, icon);
                        text = sx + 3 * adv;
                        part = part.substring(Math.min(part.length(), 3));
                    }
                    g.text(part, text, top, size, hover ? BRIGHT : BLUE, Font.PLAIN, FONT);
                    if (hover) g.fill(BLUE, text, top + size * 1.18F, g.textWidth(part, size, Font.PLAIN, FONT), 1);
                    if (screenRow) {
                        float lw = (b - a) * adv;
                        ui.nativeSlot("h" + id, sx, y, lw, lh);
                        if (seg.click != null) ui.clickArea("l" + id, "link:" + id, sx, y, lw, lh);
                    }
                }
                default -> g.text(part, sx, top, size, m.kind == Kind.SELF ? BRIGHT : TEXT, Font.PLAIN, FONT);
            }
        }
    }

    /** The prompt chevron, a player's bullet, a status dot or a result elbow. */
    private static void gutter(UiCanvas g, Message m, Seg seg, float x, float y, float lh, float size, float adv) {
        float cy = y + lh / 2;
        switch (m.kind) {
            case SELF -> g.path().moveTo(x + adv * .25F, cy - size * .26F).lineTo(x + adv * .72F, cy).lineTo(x + adv * .25F, cy + size * .26F)
                .stroke(DIM, size * .1F);
            case PLAYER -> g.circle(m.hue, x + adv * .45F, cy, size * .2F);
            default -> g.text(seg.text.replace(' ', ' '), x, y + (lh - size * 1.22F) / 2, size, FAINT, Font.PLAIN, FONT);
        }
    }

    /** Draws item icons for the slots a page or HUD reserved. */
    private void items(NativeOverlayContext o) {
        for (String id : o.slotIds()) {
            int dot = id.indexOf('.');
            if (id.charAt(0) != 'i' || dot < 0) continue;
            int mi = Integer.parseInt(id, 1, dot, 10), s = Integer.parseInt(id, dot + 1, id.length(), 10);
            if (mi < messages.size() && s < messages.get(mi).segs.length) o.item(id, messages.get(mi).segs[s].item);
        }
    }

    // ---- The open chat ----

    UiScreen createScreen(String initial) {
        var session = new Session();
        var doc = UiDocument.builder("Chat").shell(UiShell.NONE).theme(UiTheme.dark().withAccent(BLUE))
            .scaling(UiScaling.fixed().reference(1600, 900).adaptivity(1).range(.25F, 8)).renderSettings(UiRenderSettings.typography())
            .page(new UiPage("chat", "Chat", "", BLUE, ui -> paint(ui, session))).build();
        NativeOverlayRenderer overlay = o -> { items(o); hover(o, session); };
        var options = UiScreenOptions.builder().backdrop(UiBackdrop.NONE).pauseGame(false)
            .onKey((s, key) -> key(s, session, key.key())).build();
        UiScreen created = UiScreen.create(doc, overlay, (s, event) -> event(s, session, event), options);
        created.setValue("draft", initial);
        created.requestFocus("input", initial.length(), initial.length());
        created.scrollToEnd("log");
        screen = created;
        this.session = session;
        if (!initial.isEmpty()) draftChanged(created, session, initial);
        return created;
    }

    private void event(UiScreen s, Session session, UiEvent event) {
        switch (event.type()) {
            case VALUE -> { if (event.key().equals("draft")) draftChanged(s, session, event.value()); }
            case SUBMIT -> {
                UiChat.send(event.value());
                session.history = -1;
                setDraft(s, "");
                if (closeOnSend) s.onClose();
            }
            case ACTION -> {
                if (!event.key().startsWith("link:")) return;
                String[] at = event.key().substring(5).split("\\.");
                int mi = Integer.parseInt(at[0]), si = Integer.parseInt(at[1]);
                if (mi >= messages.size() || si >= messages.get(mi).segs.length) return;
                Seg seg = messages.get(mi).segs[si];
                if (seg.click instanceof ClickEvent.OpenUrl url) ConfirmLinkScreen.confirmLinkNow(s, url.uri());
                else if (seg.click instanceof ClickEvent.SuggestCommand suggest) setDraft(s, suggest.command());
            }
            default -> { }
        }
    }

    private void setDraft(UiScreen s, String text) {
        s.setValue("draft", text);
        s.requestFocus("input", text.length(), text.length());
        draftChanged(s, session, text);
    }

    private void draftChanged(UiScreen s, Session session, String draft) {
        if (draft.isEmpty()) session.since = Double.NaN;
        else if (Double.isNaN(session.since)) session.since = now(s.value("clock"));
        session.hidden = false;
        suggest(s, session, draft);
    }

    /** Asks the client's command tree for completions, as vanilla's suggestion box does. */
    private void suggest(UiScreen s, Session session, String draft) {
        int generation = ++session.generation;
        var connection = Minecraft.getInstance().getConnection();
        if (!draft.startsWith("/") || connection == null) {
            if (!session.items.isEmpty()) { session.items = List.of(); s.invalidate(); }
            return;
        }
        var dispatcher = connection.getCommands();
        var reader = new StringReader(draft);
        reader.skip();
        var parse = dispatcher.parse(reader, connection.getSuggestionsProvider());
        dispatcher.getCompletionSuggestions(parse, draft.length()).thenAccept(found -> Minecraft.getInstance().execute(() -> {
            if (generation != session.generation) return;
            session.items = found.getList();
            session.start = found.getRange().getStart();
            session.selected = 0;
            s.setValue("suggest", generation);
        }));
    }

    private boolean suggesting(Session session) { return !session.items.isEmpty() && !session.hidden; }

    private boolean key(UiScreen s, Session session, int key) {
        String draft = s.stringValue("draft", "");
        boolean open = suggesting(session);
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> { if (!open) return false; session.hidden = true; s.invalidate(); return true; }
            case GLFW.GLFW_KEY_TAB -> {
                if (!open) return true;
                Suggestion pick = session.items.get(session.selected);
                setDraft(s, draft.substring(0, Math.min(draft.length(), session.start)) + pick.getText() + (session.start <= 1 ? " " : ""));
                return true;
            }
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                int step = key == GLFW.GLFW_KEY_UP ? -1 : 1;
                if (open) {
                    session.selected = Math.floorMod(session.selected + step, session.items.size());
                    s.setValue("selected", session.selected);
                    return true;
                }
                var recent = Minecraft.getInstance().gui.hud.getChat().getRecentChat();
                if (recent.isEmpty()) return true;
                if (session.history < 0) { session.history = recent.size(); session.historyDraft = draft; }
                session.history = Math.max(0, Math.min(recent.size(), session.history + step));
                String text = session.history == recent.size() ? session.historyDraft : recent.get(session.history);
                s.setValue("draft", text);
                s.requestFocus("input", text.length(), text.length());
                session.hidden = true;
                return true;
            }
            case GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> {
                var view = s.scrollViewport("log");
                if (view.isEmpty()) return true;
                float page = view.get().height() - LH * 2;
                s.scrollTo("log", s.scrollSnapshot("log").map(UiScrollSnapshot::offset).orElse(0D) + (key == GLFW.GLFW_KEY_PAGE_UP ? -page : page));
                return true;
            }
            default -> { return false; }
        }
    }

    /** Hovering an item link shows its card; the native slots already follow the scroll. */
    private void hover(NativeOverlayContext o, Session session) {
        var c = Minecraft.getInstance();
        var window = c.getWindow();
        double scale = window.getGuiScale(), x = c.mouseHandler.getScaledXPos(window) * scale, y = c.mouseHandler.getScaledYPos(window) * scale;
        String found = null;
        for (String id : o.slotIds()) {
            if (id.charAt(0) != 'h') continue;
            var b = o.bounds(id).orElse(null);
            if (b != null && x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height()) { found = id.substring(1); break; }
        }
        if (!Objects.equals(found, session.hover) && screen != null) {
            session.hover = found;
            screen.setValue("hover", found == null ? "" : found);
        }
    }

    // Layout of the open chat, in the page's units.
    private static final float HEADER = 46, STATUS = 32, INPUT = 48, HINT = 38;

    private UiRect panel(UiContext ui) {
        float w = Math.min(1000, ui.width() * .62F), top = Math.max(60, ui.height() * .14F);
        return new UiRect(28, top, w, ui.height() - top - 26);
    }

    private void paint(UiContext ui, Session session) {
        var g = ui.canvas();
        double now = now(ui.value("clock"));
        UiRect p = panel(ui);
        float adv = advance(SIZE);
        setColumns((int) ((p.width() - PAD * 2) / adv));
        g.roundRect(PANEL, p.x(), p.y(), p.width(), p.height(), 12);
        g.strokeRoundRect(EDGE, 1, p.x() + .5F, p.y() + .5F, p.width() - 1, p.height() - 1, 12);
        // Header: who and where, and how much scrollback there is.
        var c = Minecraft.getInstance();
        String who = c.player == null ? "player" : c.player.getGameProfile().name();
        String where = c.getSingleplayerServer() != null ? c.getSingleplayerServer().getWorldData().getLevelName()
            : c.getCurrentServer() != null ? c.getCurrentServer().name : "world";
        float hy = p.y() + (HEADER - SIZE * 1.22F) / 2;
        g.circle(0xFF9ECE6A, p.x() + PAD + 4, p.y() + HEADER / 2, 4);
        g.text(who, p.x() + PAD + 18, hy, SIZE, BRIGHT, Font.BOLD, FONT);
        g.text("@ " + where, p.x() + PAD + 18 + g.textWidth(who + " ", SIZE, Font.BOLD, FONT), hy, SIZE, DIM, Font.PLAIN, FONT);
        String count = String.format(Locale.ROOT, "%,d messages", messages.size());
        g.text(count, p.right() - PAD - g.textWidth(count, SIZE, Font.PLAIN, FONT), hy, SIZE, FAINT, Font.PLAIN, FONT);
        g.fill(RULE, p.x() + 1, p.y() + HEADER, p.width() - 2, 1);

        float inputY = p.bottom() - HINT - INPUT, statusY = inputY - STATUS;
        var log = new UiRect(p.x() + 1, p.y() + HEADER + 8, p.width() - 2, statusY - p.y() - HEADER - 12);
        session.viewportY = log.y();
        ui.list("log", log, lines, LH, 0, UiScrollFollow.WHEN_AT_END, (row, item) -> {
            int i = item.index(), mi = lineMsg[i];
            if (mi >= 0) paintLine(row, mi, lineFrom[i], lineTo[i], item.bounds().x(), item.bounds().y(), item.bounds().width(), SIZE, LH, true);
        });
        session.offset = (float) ui.scrollOffset("log");

        // Composing: a braille spinner, how long you've been typing and how much room is left.
        String draft = ui.stringValue("draft", "");
        if (!Double.isNaN(session.since) && !draft.isEmpty()) {
            double held = now - session.since;
            float sy = statusY + STATUS / 2;
            spinner(g, p.x() + PAD + 2, sy, (int) (held / 80) % SPIN.length);
            float tx = p.x() + PAD + 2 * adv;
            String verb = draft.startsWith("/") ? "Composing command…" : "Composing…";
            g.text(verb, tx, sy - SIZE * .61F, SIZE, BLUE, Font.PLAIN, FONT);
            g.text(String.format(Locale.ROOT, "(%ds · %d/256 · enter to send · esc to cancel)", (int) (held / 1000), draft.length()),
                tx + g.textWidth(verb + " ", SIZE, Font.PLAIN, FONT), sy - SIZE * .61F, SIZE, FAINT, Font.PLAIN, FONT);
            if (Double.isNaN(clock) && !(ui.value("clock") instanceof Number)) ui.refreshAfter(80, new UiRect(p.x(), statusY, p.width(), STATUS));
        }

        // The prompt box.
        float bx = p.x() + 14, bw = p.width() - 28;
        g.strokeRoundRect(draft.isEmpty() ? EDGE : 0x5A8AB4F8, 1, bx + .5F, inputY + .5F, bw - 1, INPUT - 1, 8);
        g.path().moveTo(bx + 16, inputY + INPUT / 2 - 5.5F).lineTo(bx + 22, inputY + INPUT / 2).lineTo(bx + 16, inputY + INPUT / 2 + 5.5F).stroke(BRIGHT, 1.8F);
        ui.textField("input", "draft", "Say something, or / for commands", bx + 32, inputY + 6, bw - 44, INPUT - 12, "", 256, INPUT_STYLE);
        String hint = suggesting(session) ? "tab to complete · ↑↓ to choose · esc to dismiss" : "/ for commands · ↑↓ history · pgup/pgdn scroll · esc to close";
        g.text(hint, bx + 4, p.bottom() - HINT + (HINT - 15 * 1.22F) / 2 - 2, 15, FAINT, Font.PLAIN, FONT);

        if (suggesting(session)) palette(ui, session, draft, p, statusY);
        if (session.hover != null && !session.hover.isEmpty()) card(ui, session, p);
        paintedClock = now;
    }

    private static final UiInputStyle INPUT_STYLE = new UiInputStyle(SIZE, Font.PLAIN, FONT, 0, 0, SIZE * 1.4F)
        .appearance(UiInputAppearance.defaults().background(0).borderWidth(0).focusWidth(0).radius(0)
            .text(BRIGHT).placeholder(FAINT).caret(BRIGHT).selection(0x558AB4F8));

    /** Braille dots, ⠋⠙⠹⠸⠼⠴⠦⠧⠇⠏, drawn as circles so every platform shows the same spinner. */
    private static final int[] SPIN = {0x0B, 0x19, 0x39, 0x38, 0x3C, 0x34, 0x26, 0x27, 0x07, 0x0F};
    private static final float[][] DOTS = {{0, 0}, {0, 1}, {0, 2}, {1, 0}, {1, 1}, {1, 2}};

    private static void spinner(UiCanvas g, float x, float cy, int frame) {
        for (int d = 0; d < DOTS.length; d++) {
            boolean lit = (SPIN[frame] >> d & 1) != 0;
            g.circle(lit ? BLUE : 0x308AB4F8, x + 3 + DOTS[d][0] * 6.5F, cy - 6.5F + DOTS[d][1] * 6.5F, lit ? 2.3F : 1.8F);
        }
    }

    /** The command palette: completions from the command tree, the typed part bold, usage dim. It opens above the composing line. */
    private void palette(UiContext ui, Session session, String draft, UiRect p, float bottom) {
        var g = ui.canvas();
        int rows = Math.min(8, session.items.size()), first = Math.max(0, Math.min(session.selected - rows / 2, session.items.size() - rows));
        float row = 30, head = 32, x = p.x() + 1, w = p.width() - 2, h = head + rows * row + 8, y = bottom - h;
        g.fill(SOLID, x, y, w, h);
        g.fill(RULE, x, y, w, 1);
        ui.nativeOverlayLayer("palette", x, y, w, h);
        float adv = advance(SIZE), left = x + PAD, name = left + 2 * adv, note = name + 17 * adv;
        boolean root = session.start <= 1;
        String count = (session.selected + 1) + " of " + session.items.size();
        g.text(root ? "commands" : "suggestions", left, y + (head - 14 * 1.22F) / 2 + 2, 14, FAINT, Font.PLAIN, FONT);
        g.text(count, x + w - PAD - g.textWidth(count, 14, Font.PLAIN, FONT), y + (head - 14 * 1.22F) / 2 + 2, 14, FAINT, Font.PLAIN, FONT);
        String typed = draft.substring(Math.min(draft.length(), session.start));
        for (int r = 0; r < rows; r++) {
            int index = first + r;
            Suggestion item = session.items.get(index);
            float ry = y + head + r * row, ty = ry + (row - SIZE * 1.22F) / 2;
            boolean selected = index == session.selected;
            if (selected) {
                g.fill(SELECT_ROW, x, ry, w, row);
                g.path().moveTo(left + adv * .25F, ry + row / 2 - SIZE * .26F).lineTo(left + adv * .72F, ry + row / 2)
                    .lineTo(left + adv * .25F, ry + row / 2 + SIZE * .26F).stroke(BLUE, SIZE * .1F);
            }
            String label = (root ? "/" : "") + item.getText();
            int bold = Math.min(label.length(), root ? typed.length() + 1
                : item.getText().regionMatches(true, 0, typed, 0, typed.length()) ? typed.length() : 0);
            g.text(label.substring(0, bold), name, ty, SIZE, BRIGHT, Font.BOLD, FONT);
            g.text(label.substring(bold), name + bold * adv, ty, SIZE, selected ? BLUE : TEXT, Font.PLAIN, FONT);
            String usage = root ? usage(session, item.getText()) : item.getTooltip() == null ? "" : item.getTooltip().getString();
            if (!usage.isEmpty()) g.text(g.ellipsize(usage, x + w - PAD - note, SIZE, Font.PLAIN, FONT), note, ty, SIZE, selected ? DIM : FAINT, Font.PLAIN, FONT);
        }
    }

    /** A root command's arguments, from the command tree's own usage text. */
    private String usage(Session session, String command) {
        if (session.usage == null) {
            session.usage = new HashMap<>();
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
                var dispatcher = connection.getCommands();
                dispatcher.getSmartUsage(dispatcher.getRoot(), connection.getSuggestionsProvider()).forEach((node, text) ->
                    session.usage.put(node.getName(), text.startsWith(node.getName()) ? text.substring(node.getName().length()).trim() : text));
            }
        }
        return session.usage.getOrDefault(command, "");
    }

    /** Where segment {@code s} of message {@code mi} sits in the open chat, in page units, or null when it isn't wrapped. */
    UiRect segmentBounds(int mi, int s) {
        if (session == null || mi >= messages.size()) return null;
        Message m = messages.get(mi);
        int at = m.starts[s];
        for (int i = lines - 1; i >= 0; i--) {
            if (lineMsg[i] != mi || lineFrom[i] > at) continue;
            float adv = advance(SIZE), x = PAD + 29 + ((lineFrom[i] == 0 ? 0 : m.hang()) + at - lineFrom[i]) * adv;
            return new UiRect(x, session.viewportY + i * LH - session.offset, (Math.min(lineTo[i], m.starts[s + 1]) - at) * adv, LH);
        }
        return null;
    }

    /** The newest link to {@code item}: {message, segment}, or null. */
    int[] newestItem(Item item) {
        for (int i = messages.size() - 1; i >= 0; i--) for (int s = 0; s < messages.get(i).segs.length; s++) {
            Seg seg = messages.get(i).segs[s];
            if (seg.style == ITEM && seg.item.is(item)) return new int[] {i, s};
        }
        return null;
    }

    /** Re-wraps the whole scrollback, for measuring. */
    long rewrapNanos() { long t = System.nanoTime(); rewrap(); return System.nanoTime() - t; }

    /** The hovered item link's card: its real tooltip lines, in the terminal's own type. */
    private void card(UiContext ui, Session session, UiRect p) {
        String[] at = session.hover.split("\\.");
        int mi = Integer.parseInt(at[0]), s = Integer.parseInt(at[1]);
        if (mi >= messages.size() || s >= messages.get(mi).segs.length) return;
        Message m = messages.get(mi);
        Seg seg = m.segs[s];
        if (seg.item == null) return;
        var c = Minecraft.getInstance();
        List<Component> tip = new ArrayList<>(seg.item.getTooltipLines(c.level == null ? Item.TooltipContext.EMPTY : Item.TooltipContext.of(c.level), c.player, TooltipFlag.NORMAL));
        tip.removeIf(line -> line.getString().isBlank());
        var g = ui.canvas();
        float adv = advance(SIZE), size = SIZE, lh = 26, w = 0;
        String id = c.level == null ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(seg.item.getItem()).toString();
        for (var line : tip) w = Math.max(w, g.textWidth(line.getString(), size, Font.PLAIN, FONT));
        w = Math.max(w, g.textWidth(id, 14, Font.PLAIN, FONT)) + PAD * 2;
        float h = tip.size() * lh + 22 + 24;
        UiRect link = segmentBounds(mi, s);
        if (link == null) return;
        // Beside the link, bottom-aligned with its line, where chat lines are usually short.
        float x = Math.min(link.right() + 14, ui.width() - w - 16), y = Math.max(8, link.bottom() - h);
        g.roundRect(SOLID, x, y, w, h, 8);
        g.strokeRoundRect(0x668AB4F8, 1, x + .5F, y + .5F, w - 1, h - 1, 8);
        ui.nativeOverlayLayer("card", x, y, w, h);
        for (int i = 0; i < tip.size(); i++) {
            var rich = UiRichText.component(tip.get(i));
            float ty = y + 11 + i * lh + (lh - size * 1.22F) / 2;
            if (i == 0) g.text(tip.get(i).getString(), x + PAD, ty, size, BRIGHT, Font.BOLD, FONT);
            else g.formattedText(rich, x + PAD, ty, size, size * 1.22F, DIM, FONT);
        }
        g.text(id, x + PAD, y + h - 30, 14, FAINT, Font.PLAIN, FONT);
    }

    // ---- The closed chat ----

    private static final int HUD_LINES = 9;
    private static final double SHOW_MS = 10_000, FADE_MS = 1_000;

    /** Recent lines fade out as vanilla's do; the HUD repaints only when a line's fade step changes. */
    private void tick(Minecraft c) {
        if (!enabled) return;
        if (screen != null && c.gui.screen() != screen) { screen = null; session = null; }
        boolean open = screen != null;
        double now = now();
        var key = new StringBuilder(open ? "open" : "");
        if (!open) for (int i = messages.size() - 1, n = 0; i >= 0 && n < HUD_LINES; i--, n++) {
            double age = now - messages.get(i).at;
            if (age >= SHOW_MS) break;
            key.append(i).append(':').append(fadeStep(age)).append(',');
        }
        String next = key.toString();
        if (!next.equals(hudKey)) { hudKey = next; hud.setValue("lines", next); }
    }

    private static int fadeStep(double age) { return (int) Math.max(0, Math.min(10, (SHOW_MS - age) / FADE_MS * 10)); }

    private void paintHud(UiContext ui) {
        if (hudKey.isEmpty() || hudKey.startsWith("open")) return;
        float adv = advance(HUD_SIZE), w = ui.width();
        int hudCols = (int) ((w - PAD * 2) / adv);
        double now = now();
        // Newest at the bottom: wrap the last few messages and keep the lines that fit.
        var rows = new ArrayList<int[]>();
        for (int i = messages.size() - 1; i >= 0 && rows.size() < HUD_LINES; i--) {
            double age = now - messages.get(i).at;
            if (age >= SHOW_MS) break;
            var mine = new ArrayList<int[]>();
            int index = i, fade = fadeStep(age);
            wrap(messages.get(i), hudCols, (from, to) -> mine.add(new int[] {index, from, to, fade}));
            for (int k = mine.size() - 1; k >= 0 && rows.size() < HUD_LINES; k--) rows.add(mine.get(k));
        }
        float y = ui.height() - 7;
        for (int[] row : rows) {
            y -= HUD_LH;
            float alpha = row[3] / 10F;
            int index = row[0];
            float top = y;
            ui.canvas().withOpacity(alpha * alpha, () -> {
                ui.canvas().fill(PANEL, 0, top, w, HUD_LH);
                paintLine(ui, index, row[1], row[2], 0, top, w, HUD_SIZE, HUD_LH, false);
            });
        }
    }
}
