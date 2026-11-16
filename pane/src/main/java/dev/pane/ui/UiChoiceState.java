package dev.pane.ui;

/**
 * What a painter for a toggle, checkbox, radio option or tab draws: whether it is chosen, the
 * animated {@code amount} from 0 (off) to 1 (on) that follows it, interaction state and the
 * bounds it fills. Pane still owns the click, the keyboard, focus, narration and the stored value.
 *
 * @param label the control's words, or null for a toggle without any
 * @param selected whether the toggle is on, the box checked, the option or tab chosen
 * @param amount 0 to 1, easing toward {@code selected}, for sliding knobs and fading fills
 * @param enabled whether the control takes input
 * @param hovered whether the pointer is over it
 * @param pressed whether it is being pressed
 * @param focused whether it has keyboard focus; Pane draws the focus ring after the painter
 * @param bounds the rectangle the control fills, in the painter's coordinates
 */
public record UiChoiceState(String label, boolean selected, float amount, boolean enabled, boolean hovered,
                            boolean pressed, boolean focused, UiRect bounds) { }
