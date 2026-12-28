package dev.pane.demo;

import dev.pane.ui.*;
import java.awt.Font;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import static dev.pane.demo.RidgelinePrint.*;
import net.minecraft.client.gui.screens.Screen;

/** An original expedition browser. Only the visible rows of the field guide are painted. */
final class RidgelineShowcase {
    static final int COUNT = 2401;
    static final UiTheme THEME = UiTheme.light().withBackground(PAPER).withText(INK).withAccent(TEAL)
        .withSurface(IVORY).withRaisedSurface(0xFFE8D8B4).withBorder(0xFF9F9676).withMutedText(0xFF495749)
        .withRadii(0, 0, 0).withFontFamily(ExampleFonts.FAMILY);
    private static final String[] NAMES = {"Sunfall", "Ash Vale", "Copper Run", "Juniper", "Moonrise", "Red Bluff",
        "Highwater", "Frostline", "Ember Pass"};
    private static final String[] TERRAIN = {"Alpine crossing", "Volcanic rim", "Sandstone arch", "Hidden falls",
        "Glacial lake", "Canyon overlook", "Coastal path", "Winter refuge", "Autumn woods"};
    static final UiSettings OPTIONS = UiSettings.builder()
        .section("Route cards")
        .toggle("Show elevations", "elevation", true)
        .toggle("Show route numbers", "numbers", true)
        .dropdown("Card size", "size", "normal", List.of(new UiSelectOption("small", "Compact"),
            new UiSelectOption("normal", "Standard"), new UiSelectOption("large", "Large")))
        .stepper("Space between cards", "gap", 4, 20, 2, 8)
        .color("Selection outline", "outline", RED, false)
        .section("Landscape")
        .slider("Haze", "haze", 0, 100, 18)
        .toggle("Pine silhouettes", "trees", true)
        .toggle("Compass rose", "compass", true)
        .section("Field guide")
        .dropdown("Paper color", "paper", "parchment", List.of(new UiSelectOption("parchment", "Parchment"),
            new UiSelectOption("sage", "Sage"), new UiSelectOption("white", "White")))
        .toggle("Paper grain", "grain", true)
        .toggle("Map contours", "contours", true)
        .section("Expedition")
        .text("Team name", "team", "Team", "Northbound")
        .build();

    private UiGrid grid;

    static UiScreen create(Screen parent, Path file) {
        var browser = new RidgelineShowcase();
        var document = UiDocument.builder("Ridgeline").theme(THEME).labelTooltips(false)
            .page(new UiPage("routes", "Routes", "", RED, browser::paint)).build();
        var options = UiScreenOptions.builder().parent(parent).build();
        return UiScreen.create(document, NativeOverlayRenderer.NONE, (owner, event) -> {
            if (event.type() == UiEventType.ACTION && event.key().startsWith("route-")) {
                owner.setValue("selected", Integer.parseInt(event.key().substring(6)));
            }
        }, options).arrowNavigation(true).settings(file, OPTIONS)
            .onAction("settings", owner -> RidgelineSettings.open(owner, file))
            .onAction("locate", owner -> {
                int pin = (int) owner.numberValue("pinned", -1);
                if (pin >= 0) {
                    owner.setValue("selected", pin);
                    owner.scrollToItem("atlas", browser.grid.rowOf(pin));
                    owner.requestFocus("route-" + pin);
                }
            })
            .onAction("pin", owner -> {
                int index = (int) owner.numberValue("selected", 0);
                owner.setValue("pinned", owner.numberValue("pinned", -1) == index ? -1 : index);
            });
    }

    private static String name(int index) { return NAMES[index % NAMES.length]; }
    private static String elevation(int index) { return (1420 + (index * 357 + 613) % 3200) + " m"; }

    private static String number(int i) {
        return (i < 9 ? "00" : i < 99 ? "0" : "") + (i+1);
    }

    private void paint(UiContext ui) {
        UiCanvas c = ui.canvas();
        c.fill(INK, 0, 0, ui.width(), ui.height());
        UiRect room = ui.content();
        boolean wide = room.width() >= 710 && room.height() >= 355;
        UiRect feature = wide ? room.align(UiHudPlacement.Anchor.TOP_LEFT, room.width()*.45F, room.height())
            : room.align(UiHudPlacement.Anchor.TOP_LEFT, room.width(), Math.min(200, room.height()*.38F));
        UiRect page = wide ? room.inset(feature.width(), 0, 0, 0) : room.inset(0, feature.height(), 0, 0);
        int selected = (int) ui.numberValue("selected", 0), pin = (int) ui.numberValue("pinned", -1);
        poster(ui, feature, wide, selected, pin == selected);
        paper(ui, page, wide);
        UiRect shelf = page.inset(wide ? 24 : 14, wide ? 20 : 9, wide ? 24 : 14, 10);
        float x = shelf.x(), y = shelf.y(), end = shelf.right();
        String team = c.ellipsize(ui.stringValue("team", "").strip().toUpperCase(Locale.ROOT),
            shelf.width() - 202, 10, Font.PLAIN, TYPE);
        if (wide) {
            type(c, team.isBlank() ? "FIELD GUIDE" : team + "  /  FIELD GUIDE", x, y, 10, RED);
            y += 12;
        }
        boolean tiny = shelf.width() < 373;
        c.text("Trail index", x, y, tiny ? 22 : 32, INK, Font.PLAIN, SCRIPT);
        if (!tiny && pin < 0) type(c, "2,401 ROUTES", x + 172, y + 19, 10, TEAL);
        if (!tiny && pin >= 0) {
            float px = x + 172, py = y + 11;
            ui.paintedButton("locate", "Go to pinned route", "locate", px, py, 87, 24, 0, true, (g,state) -> {
                g.fill(state.hovered() ? IVORY : GOLD, px, py, 87, 24);
                g.centeredText("PIN / " + number(pin), px+43, py+12, 11, INK, Font.PLAIN, TYPE);
            });
        }
        float sy = y + (tiny ? 0 : 5);
        ui.paintedButton("settings", "Settings", "settings", end-98, sy, 98, 32, 0, true, (g,state) -> {
            g.fill(state.hovered() ? RED : INK, end-98, sy, 98, 32);
            for (int j=0; j<3; j++) {
                float yy = sy+10+j*6;
                g.line(IVORY, 1.2F, end-88, yy, end-72, yy);
                g.fill(GOLD, end-(j == 1 ? 79 : 85), yy-2, 3, 4);
            }
            g.centeredText("SETTINGS", end-37, sy+15, 13, IVORY, Font.PLAIN, DISPLAY);
        });
        float line = y + (tiny ? 39 : 47);
        rule(c, x, line, end);
        UiRect viewport = shelf.inset(0, line+14-shelf.y(), 0, 0);
        String size = ui.stringValue("size", "normal");
        float minimum = switch (size) { case "small" -> 124; case "large" -> 235; default -> 158; };
        float gap = (float) ui.numberValue("gap", 8);
        float preferred = switch (size) { case "small" -> 105; case "large" -> 202; default -> wide ? 150 : 129; };
        // When the last row would be almost visible, fit it cleanly on the page.
        int rows = Math.max(1, Math.round((viewport.height()+gap)/(preferred+gap)));
        float fitted = (viewport.height()+gap)/rows-gap;
        float height = Math.abs(fitted-preferred) < preferred*.12F ? fitted : preferred;
        grid = ui.responsiveGrid(viewport, minimum, height, gap);
        ui.list("atlas", grid, COUNT, (row, item) ->
            card(row, item.bounds().inset(3), item.index(), item.index() == selected, item.index() == pin));
    }

    private static void poster(UiContext ui, UiRect box, boolean wide, int i, boolean pinned) {
        UiCanvas c = ui.canvas();
        float x = box.x(), y = box.y(), w = box.width(), h = box.height(), b = box.bottom();
        boolean shortBox = h < 150;
        float band = Math.clamp(h * .38F, 165, 211);
        float left = x + (wide ? 26 : w * .47F);
        if (wide) {
            art(ui, box.inset(0, 0, 0, band*.66F), i);
            c.gradientRect(0x00102D2C, INK, 90, x, b-band*1.26F, w, band*.61F, 0);
            c.grain(0x38CAAB74, .15F, x, b-band, w, band);
        } else {
            art(ui, box.inset(0, 0, w*.55F, 0), i);
            c.gradientRect(0x00102D2C, INK, 0, x+w*.34F, y, w*.115F, h, 0);
            c.grain(0x38CAAB74, .15F, left, y, w*.53F, h);
        }
        if (wide || w > 368) masthead(c, x, y+(wide ? 24 : 10));
        if (ui.booleanValue("compass", true) && (wide || w > 500 && !shortBox))
            compass(c, wide ? box.right()-50 : box.right()-39, y+(wide ? 47 : 36));
        if (ui.booleanValue("trees", true) && !shortBox)
            pines(c, wide ? box.right()-22 : left-27, wide ? b-band*.69F : b, wide ? 1.2F : .8F);
        String title = name(i).toUpperCase(Locale.ROOT);
        float max = wide ? w-52 : w*.53F-20;
        float size = c.fitTextSize(title, max, wide ? Math.min(76, (band-105)*.69F) : Math.clamp((h-(shortBox ? 78 : 101))*.65F, 15, 48), Font.PLAIN, DISPLAY);
        float top = wide ? b-band : y + Math.max(6, (h-162)*.45F);
        if (!shortBox) {
            String meta = (ui.booleanValue("numbers", true) ? "Nº " + number(i) + "   /   " : "") + TERRAIN[i % TERRAIN.length];
            c.text(c.ellipsize(meta, max-(wide ? 64 : w>500 ? 65 : 0), 16, Font.PLAIN, SCRIPT),
                left, top, 16, GOLD, Font.PLAIN, SCRIPT);
            top += 19;
        }
        c.text(title, left, top, size, IVORY, Font.PLAIN, DISPLAY);
        float actionY = b - (wide ? 59 : 51);
        if (h >= 116) {
            String distance = (4+i%17) + " KM" + (ui.booleanValue("elevation", true) ? "    /    " + elevation(i) : "");
            type(c, distance, left, actionY-23, 12, IVORY);
        }
        flag(ui, "pin", pinned ? "UNPIN ROUTE" : "PIN ROUTE", new UiRect(left, actionY, Math.min(max, 138), 35),
            pinned ? IVORY : GOLD, INK);
    }

    private static void card(UiContext ui, UiRect r, int i, boolean selected, boolean pinned) {
        String id = "route-" + i;
        float x = r.x(), y = r.y(), w = r.width(), h = r.height();
        ui.paintedButton(id, name(i) + " " + (i+1), id, x, y, w, h, 0, true,
            (c,state) -> drawCard(ui, r, i, selected, pinned, state.hovered()));
    }

    static void drawCard(UiContext ui, UiRect r, int i, boolean selected, boolean pinned, boolean hovered) {
        UiCanvas c = ui.canvas();
        float x = r.x(), y = r.y(), w = r.width(), h = r.height();
        int border = selected ? ui.colorValue("outline", RED) : hovered ? TEAL : 0xFFBEB493;
        c.fill(0x445F491F, x+2, y+2, w, h);
        c.fill(border, x, y, w, h);
        float margin = selected || hovered ? 3 : 1;
        c.fill(IVORY, x+margin, y+margin, w-2*margin, h-2*margin);
        art(ui, r.inset(5,5,5,31), i);
        if (ui.booleanValue("numbers", true) || pinned) {
            c.path().moveTo(x+5,y+5).lineTo(x+52,y+5).lineTo(x+43,y+24).lineTo(x+5,y+24).close()
                .fill(pinned ? GOLD : selected ? RED : INK);
            c.centeredText(pinned ? "PIN" : number(i), x+25,y+14,11,pinned ? INK : IVORY,Font.PLAIN,TYPE);
        }
        if (selected) {
            float cx = r.right()-19, cy = y+19;
            c.circle(IVORY,cx,cy,10);
            c.path().moveTo(cx-5,cy).lineTo(cx-1,cy+4).lineTo(cx+5,cy-4).stroke(TEAL,2.5F);
        }
        boolean show = ui.booleanValue("elevation",true) && w >= 126;
        String title = name(i).toUpperCase(Locale.ROOT);
        float size = c.fitTextSize(title, w-(show ? 64 : 16), 14, Font.PLAIN, DISPLAY);
        c.text(title, x+8, r.bottom()-17-size*.68F, size, selected ? RED : INK, Font.PLAIN, DISPLAY);
        if (show) type(c, elevation(i), r.right()-48, r.bottom()-23, 10, TEAL);
    }
}
