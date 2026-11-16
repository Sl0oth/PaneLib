package dev.pane.ui;

/**
 * Optional per-button paint overrides. Unset values inherit sensible theme defaults.
 * This is the fully custom recipe; {@link UiContext.ButtonStyle} instead picks one of Pane's four
 * built-in looks. Set one for a whole document with {@link UiDocument.Builder#buttonStyle}.
 * <p>
 * Beyond colours and a radius, a style can give the button any {@link UiShape} (pill, circle,
 * cut corners, slanted, a polygon or your own outline), a gradient fill, separate hover colours for
 * the text and border, and an underline, so an outline, ghost, underline-only or game-style button
 * is one style rather than a hand-painted control. The pointer target and the focus ring follow
 * the shape. Derive a variant, such as a selected tab, with {@link #toBuilder()}.
 */
public final class UiButtonStyle {
    private final Integer background, hoverBackground, pressedBackground, border, text, focus, shadow;
    private final Float radius, borderWidth, textSize, shadowSpread, shadowOffsetX, shadowOffsetY;
    private final Integer fontStyle;
    private final String fontFamily;
    private final UiShape shape;
    private final Integer gradientTo, hoverText, hoverBorder, underline;
    private final Float gradientDegrees, underlineWidth;

    private UiButtonStyle(Builder b) {
        shape = b.shape;
        gradientTo = b.gradientTo;
        gradientDegrees = b.gradientDegrees;
        hoverText = b.hoverText;
        hoverBorder = b.hoverBorder;
        underline = b.underline;
        underlineWidth = b.underlineWidth;
        background = b.background;
        hoverBackground = b.hoverBackground;
        pressedBackground = b.pressedBackground;
        border = b.border;
        text = b.text;
        focus = b.focus;
        shadow = b.shadow;
        radius = b.radius;
        borderWidth = b.borderWidth;
        textSize = b.textSize;
        shadowSpread = b.shadowSpread;
        shadowOffsetX = b.shadowOffsetX;
        shadowOffsetY = b.shadowOffsetY;
        fontStyle = b.fontStyle;
        fontFamily = b.fontFamily;
    }

    /** Starts a style with every value unset, so each uses the default. */
    public static Builder builder() { return new Builder(); }
    /** The background colour as ARGB, or null when unset, which uses the default. */
    public Integer background() { return background; }
    /** The hover background colour as ARGB, or null when unset, which uses the default. */
    public Integer hoverBackground() { return hoverBackground; }
    /** The pressed background colour as ARGB, or null when unset, which uses the default. */
    public Integer pressedBackground() { return pressedBackground; }
    /** The border colour as ARGB, or null when unset, which uses the default. */
    public Integer border() { return border; }
    /** The text colour as ARGB, or null when unset, which uses the default. */
    public Integer text() { return text; }
    /** The focus colour as ARGB, or null when unset, which uses the default. */
    public Integer focus() { return focus; }
    /** The shadow colour as ARGB, or null when unset, which uses the default. */
    public Integer shadow() { return shadow; }
    /** The radius, or null when unset, which uses the default. */
    public Float radius() { return radius; }
    /** The border width, or null when unset, which uses the default. */
    public Float borderWidth() { return borderWidth; }
    /** The text size, or null when unset, which uses the default. */
    public Float textSize() { return textSize; }
    /** The shadow spread, or null when unset, which uses the default. */
    public Float shadowSpread() { return shadowSpread; }
    /** The shadow offset x, or null when unset, which uses the default. */
    public Float shadowOffsetX() { return shadowOffsetX; }
    /** The shadow offset y, or null when unset, which uses the default. */
    public Float shadowOffsetY() { return shadowOffsetY; }
    /** The font style, or null when unset, which uses the default. */
    public Integer fontStyle() { return fontStyle; }
    /** The font family, or null when unset, which uses the default. */
    public String fontFamily() { return fontFamily; }
    /** The outline, or null when unset, which uses the rounded rectangle of {@link #radius()}. */
    public UiShape shape() { return shape; }
    /** The colour a gradient fill ends on, or null for a flat fill. */
    public Integer gradientTo() { return gradientTo; }
    /** The direction of a gradient fill in degrees clockwise from east, or null for a flat fill. */
    public Float gradientDegrees() { return gradientDegrees; }
    /** The text colour while hovered, or null to keep the text colour. */
    public Integer hoverText() { return hoverText; }
    /** The border colour while hovered, or null to keep the border colour. */
    public Integer hoverBorder() { return hoverBorder; }
    /** The colour of a bar along the bottom edge, or null for none. */
    public Integer underline() { return underline; }
    /** The thickness of the bar along the bottom edge, or null for none. */
    public Float underlineWidth() { return underlineWidth; }

    /** A builder holding every value of this style, to make a variant: {@code style.toBuilder().background(accent).build()}. */
    public Builder toBuilder() {
        Builder b = new Builder();
        b.background = background; b.hoverBackground = hoverBackground; b.pressedBackground = pressedBackground;
        b.border = border; b.text = text; b.focus = focus; b.shadow = shadow;
        b.radius = radius; b.borderWidth = borderWidth; b.textSize = textSize;
        b.shadowSpread = shadowSpread; b.shadowOffsetX = shadowOffsetX; b.shadowOffsetY = shadowOffsetY;
        b.fontStyle = fontStyle; b.fontFamily = fontFamily; b.shape = shape;
        b.gradientTo = gradientTo; b.gradientDegrees = gradientDegrees; b.hoverText = hoverText; b.hoverBorder = hoverBorder;
        b.underline = underline; b.underlineWidth = underlineWidth;
        return b;
    }

    /** Collects values for one style; any left unset uses the default. */
    public static final class Builder {
        /** A builder with every value unset; {@link #build()} fills in the defaults. Usually reached through {@code builder()}. */
        public Builder() { }

        private Integer background, hoverBackground, pressedBackground, border, text, focus, shadow;
        private Float radius, borderWidth, textSize, shadowSpread, shadowOffsetX, shadowOffsetY;
        private Integer fontStyle;
        private String fontFamily;
        private UiShape shape;
        private Integer gradientTo, hoverText, hoverBorder, underline;
        private Float gradientDegrees, underlineWidth;

        /** Sets the background colour, as ARGB. */
        public Builder background(int value) { background = value; return this; }
        /** Sets the hover background colour, as ARGB. */
        public Builder hoverBackground(int value) { hoverBackground = value; return this; }
        /** Sets the pressed background colour, as ARGB. */
        public Builder pressedBackground(int value) { pressedBackground = value; return this; }
        /** Sets the border colour, as ARGB. */
        public Builder border(int value) { border = value; return this; }
        /** Sets the text colour, as ARGB. */
        public Builder text(int value) { text = value; return this; }
        /** Sets the focus colour, as ARGB. */
        public Builder focus(int value) { focus = value; return this; }
        /** Sets the radius. */
        public Builder radius(float value) { radius = Math.max(0, value); return this; }
        /** Sets the border width. */
        public Builder borderWidth(float value) { borderWidth = Math.max(0, value); return this; }
        /** Sets the text size. */
        public Builder textSize(float value) { textSize = Math.max(1, value); return this; }
        /** Sets the font style. */
        public Builder fontStyle(int value) { fontStyle = value; return this; }
        /** Sets the font family. */
        public Builder fontFamily(String value) { fontFamily = value; return this; }

        /** Adds a retained raster shadow. A zero spread disables it. */
        public Builder shadow(int color, float spread, float offsetX, float offsetY) {
            shadow = color;
            shadowSpread = Math.max(0, spread);
            shadowOffsetX = offsetX;
            shadowOffsetY = offsetY;
            return this;
        }

        /**
         * Gives the button an outline other than a rounded rectangle: {@code UiShape.pill()},
         * {@code circle()}, {@code chamfer(6)}, {@code slant(10)}, {@code polygon(6)} or your own.
         * The border, shadow, focus ring and pointer target all follow it. Null goes back to {@link #radius}.
         */
        public Builder shape(UiShape value) { shape = value; return this; }

        /**
         * Fills the button with a ramp from {@code from} to {@code to}, angled in degrees clockwise
         * from east (90 runs top to bottom). Hover and press tint both ends.
         */
        public Builder gradient(int from, int to, float degrees) {
            background = from; gradientTo = to; gradientDegrees = degrees; return this;
        }

        /** Sets the text and icon colour while hovered, as ARGB, such as an outline button whose label inverts as it fills. */
        public Builder hoverText(int value) { hoverText = value; return this; }

        /** Sets the border colour while hovered, as ARGB. */
        public Builder hoverBorder(int value) { hoverBorder = value; return this; }

        /**
         * Draws a bar {@code thickness} units tall along the bottom edge, inside the shape: with a
         * transparent background and {@code borderWidth(0)} this is an underline-only button or tab.
         * A zero thickness removes it.
         */
        public Builder underline(int color, float thickness) {
            underline = color; underlineWidth = Math.max(0, thickness); return this;
        }

        /** The finished, immutable style. */
        public UiButtonStyle build() { return new UiButtonStyle(this); }
    }
}
