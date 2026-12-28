package dev.pane.ui;

/** Receives everything a player does on a screen: actions, changed values, submitted fields and page switches. */
@FunctionalInterface
public interface UiEventHandler {
    /** Receives one event together with the screen it came from. */
    void onEvent(UiScreen screen, UiEvent event);
}
