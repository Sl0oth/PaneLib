package dev.pane.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

/** Ellipses, arcs, pies, shape fills and strokes, shaped shadows, inner shadows and path strokes. */
class UiCanvasShapesTest {
    private static final int RED = 0xFFFF0000, BLUE = 0xFF0000FF;
    private final BufferedImage image = new BufferedImage(200, 120, BufferedImage.TYPE_INT_ARGB);

    private void paint(java.util.function.Consumer<UiCanvas> painter) {
        var g = image.createGraphics();
        try {
            g.setComposite(java.awt.AlphaComposite.Clear); g.fillRect(0, 0, 200, 120);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            painter.accept(new UiCanvas(g, image));
        } finally { g.dispose(); }
    }
    private int alpha(int x, int y) { return image.getRGB(x, y) >>> 24; }
    private boolean painted(int x, int y) { return alpha(x, y) > 200; }

    @Test void ellipsesFillAndStrokeInsideTheirBounds() {
        paint(c -> c.ellipse(RED, 20, 20, 100, 40));
        assertTrue(painted(70, 40)); assertTrue(painted(22, 40)); assertFalse(painted(22, 22));
        paint(c -> c.strokeEllipse(RED, 4, 20, 20, 100, 40));
        assertTrue(painted(21, 40), "the stroke reaches the bounds"); assertEquals(0, alpha(18, 40), "and stays inside them");
        assertEquals(0, alpha(70, 40), "an outline is hollow");
    }

    @Test void arcsAndPiesSweepClockwiseFromEast() {
        // A quarter from the top (-90) clockwise to the east (0).
        paint(c -> c.strokeArc(RED, 6, 100, 60, 40, -90, 90, false));
        assertTrue(painted(128, 31), "upper right quadrant"); assertFalse(painted(72, 31), "upper left is empty");
        assertFalse(painted(128, 89), "lower right is empty");
        paint(c -> c.pie(RED, 100, 60, 40, 0, 90));
        assertTrue(painted(115, 75), "south-east wedge"); assertFalse(painted(85, 75)); assertFalse(painted(115, 45));
        paint(c -> c.strokeArc(RED, 6, 100, 60, 40, 0, 0, true));
        assertEquals(0, alpha(140, 60), "an empty sweep draws nothing");
    }

    @Test void shapesFillStrokeAndClip() {
        paint(c -> c.shape(RED, 20, 20, 60, 60, UiShape.polygon(4)));
        assertTrue(painted(50, 50)); assertFalse(painted(24, 24), "a diamond's corners are empty");
        paint(c -> c.strokeShape(RED, 2, 20, 20, 60, 40, UiShape.chamfer(10)));
        assertTrue(painted(50, 21)); assertEquals(0, alpha(50, 40), "hollow"); assertEquals(0, alpha(21, 21), "cut corner");
        paint(c -> c.gradientShape(RED, BLUE, 0, 20, 20, 100, 40, UiShape.pill()));
        assertTrue((image.getRGB(35, 40) >> 16 & 0xFF) > (image.getRGB(35, 40) & 0xFF));
        assertTrue((image.getRGB(105, 40) & 0xFF) > (image.getRGB(105, 40) >> 16 & 0xFF));
        paint(c -> c.withClip(UiShape.circle(), 20, 20, 40, 40, () -> c.fill(RED, 0, 0, 200, 120)));
        assertTrue(painted(40, 40)); assertFalse(painted(22, 22), "a round avatar clip"); assertFalse(painted(100, 40));
        paint(c -> c.shape(RED, 10, 10, 20, 20, null));
        assertTrue(painted(11, 11), "no shape is a plain rectangle");
    }

    @Test void shadowsFollowAShapeAndInnerShadowsStayInside() {
        paint(c -> c.shadow(0xFF000000, 8, 0, 0, 60, 30, 80, 40, UiShape.slant(30)));
        assertTrue(alpha(130, 50) > 0, "shade spreads past the leaning right edge");
        assertTrue(alpha(130, 50) < alpha(100, 50), "and fades away from the shape");
        assertTrue(alpha(52, 28) < alpha(62, 68), "the empty top-left of a slant casts less than its filled bottom-left");
        paint(c -> c.innerShadow(0xFF000000, 10, 40, 30, 100, 60, 8));
        assertTrue(alpha(42, 60) > alpha(60, 60), "darkest at the edge"); assertEquals(0, alpha(90, 60), "clear in the middle");
        assertEquals(0, alpha(38, 60), "nothing outside");
        paint(c -> c.glow(0xFFFF0000, 6, 60, 30, 40, 40, UiShape.circle()));
        assertTrue(alpha(80, 50) > 0);
    }

    @Test void pathsStrokeWithGradientsAndDashes() {
        paint(c -> c.path().moveTo(10, 60).lineTo(190, 60).strokeGradient(RED, BLUE, 0, 6));
        assertTrue((image.getRGB(15, 60) >> 16 & 0xFF) > 200); assertTrue((image.getRGB(185, 60) & 0xFF) > 200);
        paint(c -> c.path().moveTo(10, 60).lineTo(190, 60).strokeDashed(RED, 4, 10));
        int on = 0, off = 0;
        for (int x = 12; x < 188; x++) if (painted(x, 60)) on++; else off++;
        assertTrue(on > 60 && off > 60, "dashes and gaps: " + on + " on, " + off + " off");
        paint(c -> assertFalse(c.path().contains(1, 1), "an empty path contains nothing"));
    }
}
