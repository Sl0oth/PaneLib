package dev.pane.demo;

import dev.pane.ui.*;
import java.awt.Font;
import java.nio.file.Path;
import static dev.pane.demo.RidgelinePrint.*;
import static dev.pane.demo.RidgelineShowcase.*;

/** PaneLib handles draft validation and persistence while this editor supplies its own layout. */
final class RidgelineSettings {
    private final UiScreen owner;
    private final int route;

    static void open(UiScreen parent, Path file) {
        var settings = new RidgelineSettings(parent);
        OPTIONS.bindEditor(settings.owner, file, saved -> {
            parent.settings(file, OPTIONS);
            parent.scrollTo("atlas", 0);
        }).open();
    }

    private RidgelineSettings(UiScreen parent) {
        route = (int) parent.numberValue("selected", 0);
        var document = UiDocument.builder("Expedition settings").theme(THEME).labelTooltips(false)
            .controlShape(UiShape.chamfer(4))
            .page(new UiPage("editor", "Settings", "", TEAL, this::paint)).build();
        owner = UiScreen.create(document, NativeOverlayRenderer.NONE, (screen, event) -> {},
            UiScreenOptions.builder().parent(parent).build());
    }

    private void paint(UiContext ui) {
        UiCanvas c = ui.canvas();
        UiRect room = ui.content();
        boolean wide = room.width() >= 710 && room.height() >= 355;
        float split = wide ? Math.max(room.width()*.35F, room.width()-650) : 0;
        if (wide) {
            UiRect preview = room.align(UiHudPlacement.Anchor.TOP_LEFT, split, room.height());
            art(ui, preview, route);
            float x = room.x(), b = room.bottom();
            c.gradientRect(0x00102D2C, INK, 90, x, b-176, split, 176, 0);
            masthead(c, x, room.y()+24);
            if (ui.booleanValue("compass",true)) compass(c, x+split-50, room.y()+47);
            if (ui.booleanValue("trees",true)) pines(c, x+split-22, b, 1.3F);
            if (room.height() >= 480) {
                float width = switch (ui.stringValue("size", "normal")) {
                    case "small" -> 144;
                    case "large" -> 216;
                    default -> 180;
                };
                UiRect sample = new UiRect(x+24, b-105-width*.67F, width, width*.67F);
                c.withRotation(-5, sample.centerX(), sample.centerY(), () -> {
                    drawCard(ui, sample, route, true, false, false);
                    c.fill(0xD6E1CB97, sample.centerX()-25, sample.y()-6, 50, 14);
                    c.stripes(0x35553815, 1, 3, 35, sample.centerX()-25, sample.y()-6, 50, 14);
                });
            }
            type(c, "LIVE PREVIEW", x+20, b-83, 11, GOLD);
            String team = c.ellipsize(ui.stringValue("team", ""), split-49, 31, Font.PLAIN, SCRIPT);
            c.text(team, x+20, b-68, 31, IVORY, Font.PLAIN, SCRIPT);
        }
        UiRect page = room.inset(split, 0, 0, 0);
        paper(ui, page, true);
        UiRect form = page.inset(wide ? 27 : 14, wide ? 20 : 10, wide ? 27 : 14, 14);
        float x = form.x(), y = form.y(), width = form.width();
        boolean tight = form.height() < 320 || width < 390;
        if (!tight) {
            type(c, "RIDGELINE   /   FIELD GUIDE", x, y, 10, RED);
            y += 11;
        }
        c.text(tight ? "Settings" : "Expedition settings", x, y, tight ? 22 : 30, INK, Font.PLAIN, SCRIPT);
        if (owner.settingsChanged()) {
            float sticker = form.right()-88, top = y;
            c.withRotation(-4, sticker+44, y+16, () -> {
                c.fill(RED, sticker, top+6, 88, 22);
                c.centeredText("UNSAVED", sticker+44, top+17, 12, IVORY, Font.PLAIN, TYPE);
            });
        }
        y += tight ? 36 : 48;
        String query = ui.searchField(UiSettings.QUERY, "Search settings", new UiRect(x,y,width,31), "");
        float footer = form.bottom()-34;
        UiRect body = new UiRect(x, y+36, width, footer-y-54);
        if (OPTIONS.paint(ui, UiSettings.LIST, body, query) == 0)
            c.text("No matching settings", x, body.y()+10, 15, INK, Font.PLAIN, SCRIPT);
        rule(c, x, footer-12, form.right());
        float w = Math.min(122, (width-14)/3);
        ui.button(UiSettings.RESET, "Reset all", UiSettings.RESET, new UiRect(x, footer, w, 34));
        ui.button(UiSettings.CANCEL, "Cancel", UiSettings.CANCEL, new UiRect(form.right()-2*w-7, footer, w, 34));
        flag(ui, UiSettings.SAVE, "SAVE", new UiRect(form.right()-w, footer, w, 34), RED, IVORY);
    }
}
