package dev.pane.demo;

import dev.pane.ui.*;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Random;
import javax.imageio.ImageIO;

/** Shared ink, paper and lettering for the trail index and its editor. */
final class RidgelinePrint {
    static final int PAPER = 0xFFF4E8C8, IVORY = 0xFFFFF6DB, INK = 0xFF102D2C,
        RED = 0xFFBD381D, GOLD = 0xFFFFC33B, TEAL = 0xFF00685F;
    static final String DISPLAY = font("Anton-Regular"), SCRIPT = font("DMSerifDisplay-Italic"),
        TYPE = font("IBMPlexMono-Medium");

    private static String font(String name) {
        String id = "ridgeline-" + name;
        return UiCanvas.registerFont(id, RidgelinePrint.class.getResourceAsStream(
            "/assets/pane_demo/fonts/ridgeline/" + name + ".ttf")) ? id : UiCanvas.SANS;
    }

    // The slices share one raster. Neither resizing nor scrolling creates new images.
    private static final BufferedImage[] PRINTS = prints();
    private static BufferedImage[] prints() {
        try (var stream = RidgelinePrint.class.getResourceAsStream("/assets/pane_demo/textures/ridgeline/atlas.png")) {
            var sheet = ImageIO.read(stream);
            int side = sheet.getWidth() / 3;
            BufferedImage[] prints = new BufferedImage[9];
            for (int i = 0; i < prints.length; i++)
                prints[i] = sheet.getSubimage(i % 3 * side + 4, i / 3 * side + 4, side - 8, side - 8);
            return prints;
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read the Ridgeline illustrations", ex);
        }
    }

    static void art(UiContext ui, UiRect r, int i) {
        UiCanvas c = ui.canvas();
        c.image(PRINTS[i % PRINTS.length], r, UiImageOptions.photo());
        int fog = (int) ui.numberValue("haze", 18);
        if (fog > 0) c.gradientRect(UiCanvas.alpha(PAPER, fog * 2), 0x00F4E8C8, 90,
            r.x(), r.y(), r.width(), r.height(), 0);
    }

    static void paper(UiContext ui, UiRect page, boolean vertical) {
        UiCanvas c = ui.canvas();
        int stock = switch (ui.stringValue("paper", "parchment")) {
            case "sage" -> 0xFFD6E5D2;
            case "white" -> 0xFFF9F8F2;
            default -> PAPER;
        };
        float x = page.x(), y = page.y();
        c.fill(stock, x, y, page.width(), page.height());
        if (ui.booleanValue("grain", true)) {
            c.grain(0x12563112, .058F, x, y, page.width(), page.height());
            c.grain(0x2CFFFFFF, .16F, x, y, page.width(), page.height());
        }
        // Rough cut along the spine, then fine printed contour lines in the margin.
        var random = new Random(901);
        var edge = c.path().moveTo(x, y);
        float length = vertical ? page.height() : page.width();
        for (float t = 0; t < length; t += 2) {
            float torn = 2 + random.nextFloat() * 4;
            edge.lineTo(vertical ? x - torn : x + t, vertical ? y + t : y - torn);
        }
        edge.lineTo(vertical ? x : page.right(), vertical ? page.bottom() : y).close().fill(stock);
        if (!ui.booleanValue("contours", true)) return;
        c.withClip(x, y, page.width(), page.height(), () -> {
            for (int n = 0; n < 28; n++) {
                var line = c.path();
                for (int step = 0; step <= 60; step++) {
                    double a = step * .06 - .42;
                    double radius = (14 + 9 * n) * (1 + .13 * Math.cos(5*a + .05*n) + .07 * Math.sin(9*a));
                    float px = page.right() - 44 + (float) (radius * Math.cos(a));
                    float py = y - 18 + (float) (radius * .66 * Math.sin(a));
                    if (step == 0) line.moveTo(px, py);
                    else line.lineTo(px, py);
                }
                line.stroke(0x31586E51, n % 5 == 0 ? 1.3F : .65F);
            }
        });
    }

    static void masthead(UiCanvas c, float x, float y) {
        c.path().moveTo(x,y).lineTo(x+156,y).lineTo(x+144,y+38).lineTo(x,y+38).close().fill(RED);
        c.path().moveTo(x+10,y+29).lineTo(x+23,y+8).lineTo(x+30,y+20).lineTo(x+34,y+14)
            .lineTo(x+44,y+29).lineTo(x+37,y+29).lineTo(x+34,y+24).lineTo(x+30,y+29)
            .lineTo(x+23,y+18).lineTo(x+16,y+29).close().fill(IVORY);
        c.centeredText("RIDGELINE", x+93, y+18, 19, IVORY, Font.PLAIN, DISPLAY);
        c.line(GOLD, 3, x+159, y+1, x+148, y+37);
    }

    static void compass(UiCanvas c, float x, float y) {
        c.circle(INK, x, y, 27);
        c.strokeCircle(GOLD, 1, x, y, 24);
        c.centeredText("N", x, y-18, 8, IVORY, Font.BOLD, TYPE);
        for (int i = 0; i < 8; i++) {
            int k = i;
            c.withRotation(i*45, x, y, () -> {
                float tip = y - (k%2 == 0 ? 14 : 8);
                c.path().moveTo(x, tip).lineTo(x+3, y).lineTo(x, y).close().fill(k == 0 ? 0xFFFF5527 : IVORY);
                c.path().moveTo(x, tip).lineTo(x-3, y).lineTo(x, y).close().fill(k == 0 ? RED : 0xFFAE9768);
            });
        }
        c.circle(GOLD, x, y, 2);
    }

    static void pines(UiCanvas c, float right, float base, float scale) {
        for (int i = 0; i < 6; i++) {
            float x = right - i * 13 * scale;
            float h = (34 + (i * 37) % 49) * scale;
            c.fill(INK, x - 1, base - h, 2, h);
            for (int j = 0; j < 7; j++) {
                float y = base - h + j * h * .11F, w = h * (.065F + j * .018F);
                c.path().moveTo(x, y).lineTo(x+w, y+h*.29F).lineTo(x, y+h*.23F)
                    .lineTo(x-w, y+h*.29F).close().fill(INK);
            }
        }
    }

    static void type(UiCanvas c, String value, float x, float y, float size, int color) {
        c.text(value, x, y, size, color, Font.PLAIN, TYPE);
    }

    static void rule(UiCanvas c, float x, float y, float end) {
        c.line(INK, 1.6F, x, y, end, y);
        c.path().moveTo(x, y+4).lineTo(end, y+4).strokeDashed(0xA2102D2C, .8F, 3);
    }

    /** A notched trail marker, including the matching pointer outline. */
    static void flag(UiContext ui, String id, String label, UiRect r, int bg, int fg) {
        float x = r.x(), y = r.y(), end = r.right(), cy = r.centerY();
        var shape = ui.canvas().path().moveTo(x,y).lineTo(end,y).lineTo(end-8,cy)
            .lineTo(end,r.bottom()).lineTo(x,r.bottom()).close();
        ui.shapedButton(id, label, id, shape, true, (c,state) -> {
            shape.fill(state.pressed() ? RED : state.hovered() ? TEAL : bg);
            int ink = state.pressed() || state.hovered() ? IVORY : fg;
            boolean pin = id.equals("pin");
            if (pin) {
                c.line(ink, 2, x+14, cy-8, x+14, cy+8);
                c.path().moveTo(x+14,cy-8).lineTo(x+26,cy-4).lineTo(x+14,cy).close().fill(ink);
            }
            c.centeredText(label, r.centerX() + (pin ? 8 : -4), cy-1, 14, ink, Font.PLAIN, DISPLAY);
        });
    }
}
