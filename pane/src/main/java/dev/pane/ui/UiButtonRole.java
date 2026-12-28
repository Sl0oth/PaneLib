package dev.pane.ui;

/**
 * Colour role of a default button: the accent, a raised neutral, no background, or a destructive red.
 * This picks one of Pane's four built-in looks; {@link UiButtonStyle} is the separate, fully custom recipe.
 */
public enum UiButtonRole {
    /** Filled with the page accent. */
    PRIMARY,
    /** A raised neutral surface. */
    SECONDARY,
    /** No background until hovered. */
    GHOST,
    /** A dark red fill, for destructive actions. */
    DANGER
}
