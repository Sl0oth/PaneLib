package dev.pane.demo;

import dev.pane.ui.*;
import java.awt.Font;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;

/**
 * The same built-in controls in five original looks side by side, then every {@link UiShape} and
 * the canvas pieces that go with them. Each column is the same calls: what changes is the theme
 * ({@code withTheme}), the control shape ({@code withControlShape}) and a few button styles.
 */
public final class LooksShowcase {
    private static final String MONO = UiCanvas.MONO;
    static final String[] IDS = {"soft", "flat", "line", "cut", "lean"};
    private static final List<UiSelectOption> TABS = List.of(new UiSelectOption("play", "Play"),
        new UiSelectOption("gear", "Gear"), new UiSelectOption("crew", "Crew"));
    private static final List<UiSelectOption> REGIONS = List.of(new UiSelectOption("eu", "Europe"),
        new UiSelectOption("na", "North America"), new UiSelectOption("oc", "Oceania"));

    /** One look: a theme, the shape its controls take, the call that sets it, and its button styles. */
    private record Look(String id, String name, String note, String call, UiTheme theme, UiShape shape, UiShape panel,
                        UiButtonStyle primary, UiButtonStyle secondary, UiButtonStyle icon,
                        UiButtonStyle tab, UiButtonStyle tabOn, float tabGap) { }

    private static final Look[] LOOKS = looks();
    /** How far below the toggle row the disabled toggle sits, for the fixture that clicks it. */
    static final float DISABLED_ROW = 28;
    /** The modal's state key: true while it shows; the look it takes is under {@code MODAL + ":look"}. */
    static final String MODAL = "looks:modal";

    private LooksShowcase() { }

    private static Look[] looks() {
        var soft = UiTheme.light().withBackground(0xFFF3EDE4).withSurface(0xFFFFFBF5).withRaisedSurface(0xFFEDE4D7)
            .withBorder(0xFFD9CCBA).withText(0xFF2B2620).withMutedText(0xFF7D7366).withAccent(0xFFD9653B)
            .withAccentText(0xFFFFFFFF).withRadii(10, 14, 18);
        var flat = UiTheme.dark().withBackground(0xFF15171C).withSurface(0xFF1C1F26).withRaisedSurface(0xFF262A33)
            .withBorder(0xFF353A47).withText(0xFFE8EAF0).withMutedText(0xFF8A90A0).withAccent(0xFFF5D23A)
            .withAccentText(0xFF15171C).withRadii(0, 0, 0).withFontFamily(MONO);
        var line = UiTheme.dark().withBackground(0xFF0D1916).withSurface(0xFF12211D).withRaisedSurface(0xFF172A25)
            .withBorder(0xFF2C4A42).withText(0xFFDDF5EC).withMutedText(0xFF7FA89B).withAccent(0xFF5CE0B0)
            .withAccentText(0xFF0D1916);
        var cut = UiTheme.dark().withBackground(0xFF0F1626).withSurface(0xFF16203A).withRaisedSurface(0xFF1D2A4A)
            .withBorder(0xFF2E4068).withText(0xFFEAF0FF).withMutedText(0xFF8E9CC4).withAccent(0xFFFF8A3D)
            .withAccentText(0xFF101626).withFontFamily(ExampleFonts.FAMILY);
        var lean = UiTheme.dark().withBackground(0xFF17111C).withSurface(0xFF221829).withRaisedSurface(0xFF2C2035)
            .withBorder(0xFF46304F).withText(0xFFF7EEF9).withMutedText(0xFFA58FB0).withAccent(0xFFFF3D8B)
            .withAccentText(0xFFFFFFFF).withFontFamily(ExampleFonts.FAMILY);
        return new Look[] {
            new Look("soft", "Soft", "Rounded, warm and light", "withControlShape(UiShape.rounded(9))", soft,
                UiShape.rounded(9), UiShape.rounded(18),
                UiButtonStyle.builder().background(0xFFD9653B).text(0xFFFFFFFF).shadow(0x55A04020, 8, 0, 3).textSize(10).build(),
                UiButtonStyle.builder().background(0xFFEDE4D7).hoverBackground(0xFFE4D8C7).text(0xFF2B2620).border(0xFFD9CCBA).textSize(10).build(),
                UiButtonStyle.builder().shape(UiShape.circle()).background(0xFFEDE4D7).text(0xFF2B2620).border(0xFFD9CCBA).build(),
                UiButtonStyle.builder().shape(UiShape.pill()).background(0xFFEDE4D7).text(0xFF7D7366).borderWidth(0).build(),
                UiButtonStyle.builder().shape(UiShape.pill()).background(0xFFD9653B).text(0xFFFFFFFF).borderWidth(0).build(), 4),
            new Look("flat", "Flat", "Square, hard edges, mono type", "withControlShape(UiShape.rect())", flat,
                UiShape.rect(), UiShape.rect(),
                UiButtonStyle.builder().background(0xFFF5D23A).hoverBackground(0xFFFFE15C).text(0xFF15171C).borderWidth(0).fontFamily(MONO).textSize(10).build(),
                UiButtonStyle.builder().background(0x00000000).hoverBackground(0x18FFFFFF).text(0xFFE8EAF0).border(0xFF4A5060).fontFamily(MONO).textSize(10).build(),
                UiButtonStyle.builder().background(0xFF262A33).text(0xFFE8EAF0).borderWidth(0).hoverBackground(0xFF333846).build(),
                UiButtonStyle.builder().background(0x00000000).hoverBackground(0x10FFFFFF).text(0xFF8A90A0).borderWidth(0).underline(0xFF353A47, 1).fontFamily(MONO).build(),
                UiButtonStyle.builder().background(0x00000000).hoverBackground(0x10FFFFFF).text(0xFFF5D23A).borderWidth(0).underline(0xFFF5D23A, 2).fontFamily(MONO).build(), 0),
            new Look("line", "Line", "Pills drawn in outline", "withControlShape(UiShape.pill())", line,
                UiShape.pill(), UiShape.rounded(22),
                UiButtonStyle.builder().background(0x005CE0B0).border(0xFF5CE0B0).borderWidth(1.4F).text(0xFF5CE0B0)
                    .hoverBackground(0xFF5CE0B0).hoverText(0xFF0D1916).shape(UiShape.pill()).textSize(10).build(),
                UiButtonStyle.builder().background(0x00000000).borderWidth(0).text(0xFF7FA89B).hoverBackground(0x225CE0B0)
                    .hoverText(0xFFDDF5EC).shape(UiShape.pill()).textSize(10).build(),
                UiButtonStyle.builder().shape(UiShape.circle()).background(0x00000000).border(0xFF2C4A42).borderWidth(1.2F)
                    .text(0xFF5CE0B0).hoverBorder(0xFF5CE0B0).build(),
                UiButtonStyle.builder().shape(UiShape.pill()).background(0x00000000).border(0xFF2C4A42).borderWidth(1).text(0xFF7FA89B).hoverBorder(0xFF5CE0B0).build(),
                UiButtonStyle.builder().shape(UiShape.pill()).background(0x225CE0B0).border(0xFF5CE0B0).borderWidth(1.2F).text(0xFF5CE0B0).build(), 6),
            new Look("cut", "Cut", "Chamfered plates, hex keys", "withControlShape(UiShape.chamfer(5))", cut,
                UiShape.chamfer(5), UiShape.chamfer(18, 0, 18, 0),
                UiButtonStyle.builder().gradient(0xFFFFA25E, 0xFFE0661F, 90).hoverBackground(0xFFFFB27A).text(0xFF101626)
                    .borderWidth(0).shape(UiShape.chamfer(9, 0, 9, 0)).shadow(0x66FF7A1F, 7, 0, 0).textSize(10).build(),
                UiButtonStyle.builder().background(0xFF1D2A4A).hoverBackground(0xFF26375F).text(0xFFEAF0FF).border(0xFF2E4068)
                    .shape(UiShape.chamfer(0, 9, 0, 9)).textSize(10).build(),
                UiButtonStyle.builder().shape(UiShape.polygon(6, 30)).background(0xFF1D2A4A).hoverBackground(0xFF2E4068)
                    .text(0xFFFF8A3D).border(0xFF2E4068).build(),
                UiButtonStyle.builder().shape(UiShape.chamfer(6, 0, 6, 0)).background(0xFF16203A).text(0xFF8E9CC4).border(0xFF2E4068).build(),
                UiButtonStyle.builder().shape(UiShape.chamfer(6, 0, 6, 0)).background(0xFFFF8A3D).text(0xFF101626).borderWidth(0).build(), 4),
            new Look("lean", "Lean", "Slanted shards in motion", "withControlShape(UiShape.slant(6))", lean,
                UiShape.slant(6), UiShape.chamfer(0, 22, 0, 0),
                UiButtonStyle.builder().gradient(0xFFFF3D8B, 0xFF9B4DFF, 0).text(0xFFFFFFFF).borderWidth(0)
                    .shape(UiShape.slant(12)).textSize(10).fontStyle(Font.BOLD | Font.ITALIC).build(),
                UiButtonStyle.builder().background(0xFF2C2035).hoverBackground(0xFF3A2A45).text(0xFFF7EEF9).border(0xFF46304F)
                    .shape(UiShape.slant(12)).textSize(10).fontStyle(Font.BOLD | Font.ITALIC).build(),
                UiButtonStyle.builder().shape(UiShape.polygon(4)).background(0xFF2C2035).hoverBackground(0xFFFF3D8B)
                    .text(0xFFF7EEF9).border(0xFF46304F).build(),
                UiButtonStyle.builder().shape(UiShape.slant(9)).background(0xFF221829).text(0xFFA58FB0).border(0xFF46304F).fontStyle(Font.BOLD | Font.ITALIC).build(),
                UiButtonStyle.builder().shape(UiShape.slant(9)).background(0xFFFF3D8B).text(0xFFFFFFFF).borderWidth(0).fontStyle(Font.BOLD | Font.ITALIC).build(), 2),
        };
    }

    public static UiScreen createScreen(Screen parent) {
        var theme = UiTheme.dark().withBackground(0xFF0C0D10);
        var doc = UiDocument.builder("Looks / PaneLib").theme(theme).shell(UiShell.NONE).labelTooltips(false)
            .scaling(UiScaling.fixed().reference(1280, 720).adaptivity(1).range(.25F, 8)).renderSettings(UiRenderSettings.typography())
            .page(new UiPage("looks", "Looks", "", theme.accent(), LooksShowcase::paint)).build();
        return UiScreen.create(doc, NativeOverlayRenderer.NONE, (s, event) -> {
            if (event.type() != UiEventType.ACTION) return;
            if (event.key().equals("back")) { s.onClose(); return; }
            if (event.key().endsWith(":more")) {
                // Each look's Options button opens the same modal in that look.
                s.setValue(MODAL + ":look", event.key().substring(0, event.key().indexOf(':')));
                s.setValue(MODAL, true);
            }
            if (event.key().equals("modal:close")) s.setValue(MODAL, false);
            s.setValue("last", event.key());
            s.setValue("clicks", s.numberValue("clicks", 0) + 1);
            s.invalidate();
        }, UiScreenOptions.builder().parent(parent).backdrop(UiBackdrop.NONE).build());
    }

    private static void paint(UiContext ui) {
        var g = ui.canvas();
        float w = ui.width(), h = ui.height(), m = 32;
        g.fill(0xFF0C0D10, 0, 0, w, h);
        g.dots(0x0CFFFFFF, .8F, 16, 0, 0, w, h);
        g.text("Looks", m, 26, 26, 0xFFF2F4F7, Font.BOLD, UiCanvas.SANS);
        g.text("The same controls in five looks. Each column changes only its theme, its control shape and a few button styles.",
            m, 60, 11, 0xFF929BAA, Font.PLAIN, UiCanvas.SANS);
        String last = ui.stringValue("last", "");
        if (!last.isEmpty()) g.text("Last action: " + last, w - m - 330, 34, 10, 0xFF929BAA, Font.PLAIN, MONO);
        ui.button("back", "Back", "back", w - m - 80, 26, 80, 28,
            UiButtonStyle.builder().background(0xFF1B1E22).hoverBackground(0xFF262A30).text(0xFFF2F4F7).shape(UiShape.pill()).build());
        float top = 92, gap = 16, colW = (w - m * 2 - gap * 4) / 5, colH = 500;
        for (int i = 0; i < LOOKS.length; i++) {
            Look look = LOOKS[i];
            float x = m + i * (colW + gap);
            ui.withTheme(look.theme(), themed -> themed.withControlShape(look.shape(), styled -> column(styled, look, x, top, colW, colH)));
        }
        shapes(ui, m, top + colH + 18, w - m * 2);
        // Last, so it covers the page: the modal the Options buttons open, in the look that opened it.
        String lookId = ui.stringValue(MODAL + ":look", "soft");
        for (Look look : LOOKS) if (look.id().equals(lookId))
            ui.withTheme(look.theme(), themed -> themed.withControlShape(look.shape(), styled -> modal(styled, look)));
    }

    /** One call: a dimmed page, a centred panel, and only the panel's controls take input until it closes. */
    private static void modal(UiContext ui, Look look) {
        ui.modal("modal", MODAL, 360, 220, true, panel -> {
            var g = panel.canvas();
            var t = panel.theme();
            var box = panel.content();
            float x = box.x() + 22, y = box.y() + 20, iw = box.width() - 44;
            g.text("Options", x, y, 16, t.text(), Font.BOLD, t.fontFamily());
            g.text("Escape or a click outside closes it.", x, y + 24, 9, t.mutedText(), Font.PLAIN, t.fontFamily());
            panel.spinner(x, y + 50, 22);
            g.text("Looking for servers\u2026", x + 32, y + 55, 10, t.text(), Font.PLAIN, t.fontFamily());
            panel.searchField("modal:find", "modal:find", "Filter servers", x, y + 86, iw, 28, "");
            panel.toggle("modal:lan", "modal:lan", x, y + 130, true);
            g.text("Show LAN games", x + 40, y + 133, 9, t.text(), Font.PLAIN, t.fontFamily());
            panel.button("modal:close", "Done", "modal:close", x + iw - 90, y + box.height() - 64, 90, 28, look.primary());
        });
    }

    private static void column(UiContext ui, Look look, float x, float y, float w, float h) {
        var g = ui.canvas();
        var t = ui.theme();
        String p = look.id() + ":";
        g.shadow(0x60000000, 14, 0, 6, x, y, w, h, look.panel());
        g.shape(t.background(), x, y, w, h, look.panel());
        g.strokeShape(t.border(), 1, x, y, w, h, look.panel());
        if (look.id().equals("lean")) g.withClip(look.panel().outline(g, x, y, w, h), () -> g.slantRect(UiCanvas.alpha(t.accent(), 40), x - 30, y, 150, 6, 30));
        float px = x + 16, iw = w - 32, cy = y + 18;
        String family = t.fontFamily();
        g.text(look.name(), px, cy, 18, t.text(), Font.BOLD, family);
        g.text(look.note(), px, cy + 26, 9, t.mutedText(), Font.PLAIN, family);
        cy += 50;

        // Buttons: two styles that take the look's own shape or one of their own. Options opens a modal.
        float bw = Math.round(iw * .55F);
        ui.button(p + "play", "Play now", p + "play", px, cy, bw, 30, look.primary());
        ui.button(p + "more", "Options", p + "more", px + bw + 8, cy, iw - bw - 8, 30, look.secondary());
        cy += 40;

        // Icon buttons: round, hexagonal or diamond, and the pointer target is that shape.
        UiSymbol[] icons = {UiIcon.SETTINGS, UiIcon.STAR, UiIcon.PEOPLE};
        String[] names = {"gear", "star", "crew"};
        for (int k = 0; k < 3; k++)
            ui.iconButton(p + names[k], names[k].equals("gear") ? "Settings" : names[k].equals("star") ? "Favourite" : "Party",
                icons[k], p + names[k], px + k * 38, cy, 32, look.icon(), true);
        // A badge in the chosen tab's style: its shape, fill and type.
        var badge = look.tabOn().toBuilder().textSize(7).build();
        float badgeX = px + iw - ui.canvas().textWidth("NEW", 7, badge.fontStyle() == null ? Font.BOLD : badge.fontStyle(), family) - 22;
        ui.badge("NEW", badgeX, cy + 9, 15, badge);
        cy += 42;

        ui.tabs(p + "tabs", p + "tab", TABS, px, cy, iw, 28, look.tabGap(), "play", look.tab(), look.tabOn());
        cy += 38;

        // A toggle and a checkbox: built in, or painted by hand while Pane keeps their input.
        if (look.id().equals("line")) {
            ui.paintedToggle(p + "music", p + "music", "Music", px, cy - 2, 62, 22, true, true, (c, s) -> {
                var b = s.bounds();
                c.strokeShape(s.hovered() ? t.accent() : t.border(), 1.2F, b.x(), b.y(), b.width(), b.height(), UiShape.pill());
                float half = b.width() / 2, knob = b.x() + 2 + (half - 2) * s.amount();
                c.shape(UiCanvas.fade(t.accent(), .85F), knob, b.y() + 2, half - 2, b.height() - 4, UiShape.pill());
                c.centeredText("OFF", b.x() + half / 2 + 1, b.y() + b.height() / 2, 7.5F, UiCanvas.mix(t.mutedText(), t.background(), 1 - s.amount()), Font.BOLD, family);
                c.centeredText("ON", b.x() + half * 1.5F - 1, b.y() + b.height() / 2, 7.5F, UiCanvas.mix(t.mutedText(), t.background(), s.amount()), Font.BOLD, family);
            });
            g.text("Music", px + 70, cy + 3, 9, t.text(), Font.PLAIN, family);
        } else {
            ui.toggle(p + "music", p + "music", px, cy, true);
            g.text("Music", px + 40, cy + 3, 9, t.text(), Font.PLAIN, family);
        }
        float cx = px + Math.round(iw * .52F);
        if (look.id().equals("lean")) {
            ui.paintedCheckbox(p + "hints", p + "hints", "Hints", cx, cy - 1, iw - (cx - px), 20, true, true, (c, s) -> {
                float bx = s.bounds().x(), by = s.bounds().y() + 2;
                c.shape(UiCanvas.mix(t.raisedSurface(), t.accent(), s.amount()), bx, by, 20, 16, UiShape.slant(5));
                c.strokeShape(s.hovered() ? t.accent() : t.border(), 1, bx, by, 20, 16, UiShape.slant(5));
                if (s.amount() > .05F) c.withOpacity(s.amount(), () -> {
                    c.line(0xFFFFFFFF, 2, bx + 6, by + 4, bx + 14, by + 12);
                    c.line(0xFFFFFFFF, 2, bx + 14, by + 4, bx + 6, by + 12);
                });
                c.text("Hints", bx + 28, by + 2, 9, t.text(), Font.ITALIC, family);
            });
        } else {
            ui.checkbox(p + "hints", p + "hints", "Hints", cx, cy, iw - (cx - px), true);
        }
        cy += DISABLED_ROW;
        // The same two controls, turned off: dimmed, and they take no click or Tab.
        ui.toggle(p + "sync", p + "sync", px, cy, false, false);
        g.text("Sync", px + 40, cy + 3, 9, UiCanvas.fade(t.text(), .5F), Font.PLAIN, family);
        ui.checkbox(p + "locked", p + "locked", "Locked", cx, cy, iw - (cx - px), true, false);
        cy += 30;

        ui.radio(p + "easy", p + "level", "easy", "Easy", px, cy, 80, true);
        ui.radio(p + "hard", p + "level", "hard", "Hard", cx, cy, 80, false);
        cy += 30;

        ui.slider(p + "volume", p + "volume", px + 2, cy, iw - 4, 0, 100, 65);
        cy += 24;
        // A progress bar in the look's own colours with a ramp, and a ring beside it.
        ui.progress(px, cy + 1, iw - 30, 8, .62, t.raisedSurface(), t.accent(), UiCanvas.mix(t.accent(), t.text(), .45F), null);
        ui.progressRing(px + iw - 20, cy - 5, 20, .62);
        cy += 24;

        ui.dropdown(p + "region", p + "region", px, cy, iw, 28, "eu", REGIONS);
        cy += 36;
        ui.textField(p + "name", p + "name", "Server name", px, cy, iw, "");
        cy += 38;
        ui.searchField(p + "find", p + "find", "Search", px, cy, iw, 28, "");
        cy += 36;
        ui.stepper(p + "slots", px, cy, Math.round(iw * .55F), 1, 64, 1, 16);
        ui.keybind(p + "key", px + Math.round(iw * .55F) + 8, cy, iw - Math.round(iw * .55F) - 8, 28, org.lwjgl.glfw.GLFW.GLFW_KEY_R);
        g.text(look.call(), px, y + h - 22, 7.5F, t.mutedText(), Font.PLAIN, MONO);
    }

    /** Every factory shape, a custom one, then the canvas pieces that go with them. */
    private static void shapes(UiContext ui, float x, float y, float w) {
        var g = ui.canvas();
        g.text("SHAPES", x, y, 9, 0xFF929BAA, Font.BOLD, UiCanvas.SANS);
        UiShape star = (c, sx, sy, sw, sh) -> {
            UiPath path = c.path();
            for (int i = 0; i < 10; i++) {
                double a = Math.toRadians(-90 + i * 36);
                float r = i % 2 == 0 ? 1 : .45F;
                path.lineTo(sx + sw / 2 + (float) Math.cos(a) * sw / 2 * r, sy + sh / 2 + (float) Math.sin(a) * sh / 2 * r);
            }
            return path.close();
        };
        Object[][] items = {
            {"rect()", UiShape.rect()}, {"rounded(10)", UiShape.rounded(10)}, {"rounded(14,14,0,0)", UiShape.rounded(14, 14, 0, 0)},
            {"pill()", UiShape.pill()}, {"circle()", UiShape.circle()}, {"chamfer(10)", UiShape.chamfer(10)},
            {"slant(14)", UiShape.slant(14)}, {"polygon(6)", UiShape.polygon(6)}, {"polygon(4)", UiShape.polygon(4)},
            {"squircle(1)", UiShape.squircle(1)}, {"your own", star},
            {"strokeArc", null}, {"pie", null}, {"innerShadow", null}, {"shadow(shape)", null}, {"strokeDashed", null}, {"withClip(circle)", null}};
        float cell = w / items.length, size = 46, top = y + 18;
        for (int i = 0; i < items.length; i++) {
            float cx = x + i * cell + cell / 2, sx = cx - size / 2;
            String label = (String) items[i][0];
            UiShape shape = (UiShape) items[i][1];
            boolean wide = label.startsWith("pill") || label.startsWith("slant") || label.startsWith("rounded(14");
            float sw = wide ? Math.min(cell - 8, 62) : size, left = cx - sw / 2;
            if (shape != null) {
                g.gradientShape(0xFF3A4150, 0xFF262B36, 90, left, top, sw, size, shape);
                g.strokeShape(0xFF58A6FF, 1.2F, left, top, sw, size, shape);
            } else switch (label) {
                case "strokeArc" -> {
                    g.strokeArc(0xFF262B36, 6, cx, top + size / 2, 19, -90, 360, false);
                    g.strokeArc(0xFF58A6FF, 6, cx, top + size / 2, 19, -90, 250, true);
                    g.centeredText("70%", cx, top + size / 2, 9, 0xFFF2F4F7, Font.BOLD, UiCanvas.SANS);
                }
                case "pie" -> {
                    g.circle(0xFF3A4150, cx, top + size / 2, 22);
                    UiIcon.SHIELD.draw(g, 0xFFF2F4F7, cx - 11, top + size / 2 - 11, 22, 1.6F);
                    g.pie(0xB0000000, cx, top + size / 2, 22, -90, 140);
                }
                case "innerShadow" -> {
                    g.roundRect(0xFF4A5366, sx, top, size, size, 8);
                    g.innerShadow(0xF0000000, 10, sx, top, size, size, 8);
                }
                case "shadow(shape)" -> {
                    g.shadow(0xC0FF3D8B, 9, 0, 0, sx + 4, top + 6, size - 8, size - 12, UiShape.slant(10));
                    g.shape(0xFFFF3D8B, sx + 4, top + 6, size - 8, size - 12, UiShape.slant(10));
                }
                case "strokeDashed" -> {
                    g.chamferPath(sx, top, size, size, 8, 8, 8, 8).strokeDashed(0xFF8A90A0, 1.4F, 4);
                    UiIcon.PLUS.draw(g, 0xFF8A90A0, cx - 8, top + size / 2 - 8, 16, 1.6F);
                }
                default -> g.withClip(UiShape.circle(), sx, top, size, size, () -> {
                    g.gradientRect(0xFF5CE0B0, 0xFF2F6FEB, 45, sx, top, size, size, 0);
                    g.centeredText("PL", cx, top + size / 2, 16, 0xFFFFFFFF, Font.BOLD, UiCanvas.SANS);
                });
            }
            float lw = g.textWidth(label, 8, Font.PLAIN, UiCanvas.SANS);
            g.text(label, cx - lw / 2, top + size + 8, 8, 0xFF929BAA, Font.PLAIN, UiCanvas.SANS);
        }
    }
}
