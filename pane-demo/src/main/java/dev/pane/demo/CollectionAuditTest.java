package dev.pane.demo;

import dev.pane.ui.*;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;

/** Title-screen test. Uses a disposable client directory, never opens a world. */
final class CollectionAuditTest {
    private UiScreen screen;
    private int stage, checks;
    private long next;
    private boolean done;
    private UiScreen settings;
    private Path file;
    private int idle, columns;

    void tick(Minecraft client) {
        if (done || client.gui.overlay() != null || System.nanoTime() < next) return;
        try {
            if (screen == null) {
                if (!(client.gui.screen() instanceof TitleScreen)) return;
                client.getWindow().setWindowed(1100, 680);
                screen = UiScreen.open("Buffer test", ui -> {
                    ui.canvas().fill(0xFF121619, 0, 0, ui.width(), ui.height());
                    ui.list("rows", new UiRect(30, 30, 760, 420), 50000, 32, 4, (row, item) -> {
                        var r = item.bounds();
                        row.canvas().fill((item.index() & 1) == 0 ? 0xFF2D594F : 0xFF815333, r.x(), r.y(), r.width(), r.height());
                        row.canvas().text("Line " + item.index(), r.x() + 10, r.y() + 6, 14, -1);
                    });
                });
                next = System.nanoTime() + 2_000_000_000L;
                return;
            }
            switch (stage++) {
                case 0 -> {
                    check(screen.diagnostics().virtualCompositionActive(), "GPU list active");
                    check(screen.scrollToItem("rows", 12345), "jump to distant row");
                }
                case 1 -> {
                    System.out.printf("[CollectionTest] buffers=%d cached=%d atlases=%d rasters=%d uploaded=%d%n",
                        screen.diagnostics().virtualRowBufferAllocationCount(), screen.diagnostics().virtualCachedRows("rows"),
                        screen.diagnostics().virtualAtlasAllocationCount(), screen.diagnostics().virtualRowRasterCount(), screen.diagnostics().virtualRowUploadPixels());
                    capture(client, "rows");
                }
                case 2 -> {
                    check(screen.diagnostics().virtualRowBufferAllocationCount() == 1, "one scratch buffer pair for 50,000 rows");
                    file = Files.createTempDirectory(client.gameDirectory.toPath(), "routes-test-").resolve("options.properties");
                    Files.writeString(file, "external=keep\ngap=999\nsize=obsolete\n");
                    screen = RidgelineShowcase.create(client.gui.screen(), file).open();
                }
                case 3 -> {
                    check(screen.numberValue("gap", 0) == 8 && screen.stringValue("size", "").equals("normal"), "invalid file values repaired");
                    check(screen.diagnostics().virtualCompositionActive() && screen.diagnostics().virtualCachedRows("atlas") < 20, "bounded grid");
                    columns = 1;
                    while (screen.regionBounds("route-" + columns).orElseThrow().y() == screen.regionBounds("route-0").orElseThrow().y()) columns++;
                    check(columns > 1, "multiple columns");
                    UiNarration second = screen.controls().stream().filter(c -> c.id().equals("route-1"))
                        .findFirst().orElseThrow().narration();
                    check(second.position() == 2 && second.count() == RidgelineShowcase.COUNT, "card position counts items, not rows");
                    capture(client, "ridgeline");
                    idle = screen.paintCount();
                }
                case 4 -> {
                    check(screen.paintCount() == idle, "zero idle page paints");
                    check(screen.focus("route-0"), "focus first card");
                    key(screen, GLFW.GLFW_KEY_RIGHT);
                    check(screen.focusedId().orElseThrow().equals("route-1"), "right moves across");
                    for (int i = 0; i < 8; i++) key(screen, GLFW.GLFW_KEY_DOWN);
                    check(screen.focusedId().orElseThrow().equals("route-" + (8 * columns + 1)), "down scrolls across the viewport edge");
                    check(screen.virtualFirstVisible("atlas") > 0, "rows revealed");
                    key(screen, GLFW.GLFW_KEY_ENTER);
                }
                case 5 -> {
                    check(screen.numberValue("selected", -1) == 8 * columns + 1, "Enter selects a distant card");
                    click(screen, "pin");
                    check(screen.numberValue("pinned", -1) == 8 * columns + 1, "click pins selected route");
                    click(screen, "settings");
                    settings = (UiScreen) client.gui.screen();
                }
                case 6 -> {
                    capture(client, "settings");
                    check(!settings.settingsChanged(), "loaded draft is clean");
                    click(settings, "elevation");
                    check(settings.settingsChanged(), "toggle marks draft changed");
                    settings.revertSettings();
                    check(!settings.settingsChanged() && settings.booleanValue("elevation", false), "revert restores file");
                    click(settings, "pane.settings.query");
                    "pine".codePoints().forEach(cp -> settings.charTyped(new CharacterEvent(cp)));
                }
                case 7 -> {
                    check(settings.regionBounds("trees").isPresent() && settings.regionBounds("gap:up").isEmpty(), "search hides unrelated controls");
                    click(settings, "trees");
                    click(settings, "pane.settings.query:clear");
                }
                case 8 -> {
                    check(!settings.booleanValue("trees", true), "hidden values survive filtering");
                    capture(client, "draft");
                    check(settings.focus("gap:up"), "stepper returns after clearing");
                    key(settings, GLFW.GLFW_KEY_ENTER);
                    settings.setValue("outline", "#0");
                    click(settings, "pane.settings.save");
                    check(client.gui.screen() == settings && settings.invalidSetting().orElseThrow().equals("outline")
                        && !Files.readString(file).contains("outline"), "incomplete colour blocks save");
                }
                case 9 -> {
                    check(settings.focusedId().orElseThrow().equals("outline"), "focus moves to invalid colour");
                    settings.setValue("outline", "#EFA422");
                    click(settings, "pane.settings.save");
                    check(client.gui.screen() == screen && !settings.settingsChanged(), "successful save returns to parent");
                    check(Files.readString(file).contains("external=keep"), "preserve unrelated properties");
                    check(screen.numberValue("gap", 0) == 10 && !screen.booleanValue("trees", true), "saved changes applied");
                }
                case 10 -> {
                    click(screen, "settings");
                    settings = (UiScreen) client.gui.screen();
                }
                case 11 -> {
                    check(settings.numberValue("gap", 0) == 10, "reopen loads saved values");
                    click(settings, "pane.settings.reset");
                    check(settings.numberValue("gap", 0) == 8 && settings.settingsChanged(), "defaults only change the draft");
                    click(settings, "pane.settings.cancel");
                    check(client.gui.screen() == screen && screen.numberValue("gap", 0) == 10, "cancel leaves saved values unchanged");
                    client.getWindow().setWindowed(510, 420);
                    next = System.nanoTime() + 1_500_000_000L;
                    return;
                }
                case 12 -> {
                    capture(client, "compact");
                    check(screen.regionBounds("pin").isPresent() && screen.regionBounds("route-0").isPresent(), "compact screen keeps buttons");
                    click(screen, "route-0");
                    check(screen.numberValue("selected", -1) == 0, "card pointer target after resize");
                }
                case 13 -> {
                    click(screen, "locate");
                    int pin = (int) screen.numberValue("pinned", -1);
                    check(screen.numberValue("selected", -1) == pin && screen.regionBounds("route-" + pin).isPresent(),
                        "pin link reveals its route after resize");
                    click(screen, "settings");
                    settings = (UiScreen) client.gui.screen();
                }
                case 14 -> {
                    capture(client, "compact-settings");
                    click(settings, UiSettings.QUERY);
                    "paper".codePoints().forEach(cp -> settings.charTyped(new CharacterEvent(cp)));
                }
                case 15 -> {
                    check(settings.regionBounds("grain").isPresent() && settings.regionBounds("elevation").isEmpty(),
                        "new paper controls are searchable");
                    click(settings, "grain");
                    check(!settings.booleanValue("grain", true), "texture setting updates in the draft");
                    click(settings, UiSettings.CANCEL);
                    check(client.gui.screen() == screen, "compact editor returns to index");
                }
                case 16 -> {
                    check(screen.booleanValue("grain", false), "cancel preserves the paper setting");
                    client.getWindow().setWindowed(1100, 680);
                    screen = ExampleGallery.createScreen(null).open();
                    next = System.nanoTime() + 1_500_000_000L;
                    return;
                }
                case 17 -> {
                    capture(client, "shelf");
                    click(screen, "ridgeline");
                    check(client.gui.screen() != screen, "gallery opens Ridgeline");
                }
                case 18 -> {
                    var launched = (UiScreen) client.gui.screen();
                    check(launched.regionBounds("route-1").isPresent(), "gallery route cards rendered");
                    key(launched, GLFW.GLFW_KEY_ESCAPE);
                    check(client.gui.screen() == screen, "Escape returns to the gallery");
                }
                default -> {
                    done = true;
                    System.out.println("[CollectionTest] complete PASS checks=" + checks);
                    client.stop();
                }
            }
            next = System.nanoTime() + 600_000_000L;
        } catch (Throwable failure) {
            failure.printStackTrace();
            done = true;
            System.out.println("[CollectionTest] complete FAIL " + failure);
            client.stop();
        }
    }

    private void key(UiScreen owner, int code) {
        owner.keyPressed(new KeyEvent(code, 0, 0));
    }

    private void click(UiScreen owner, String id) {
        var b = owner.regionBounds(id).orElseThrow(() -> new AssertionError("Missing hit target " + id));
        var event = new MouseButtonEvent(b.centerX() / owner.layoutScale(), b.centerY() / owner.layoutScale(),
            new MouseButtonInfo(0, 0));
        owner.mouseMoved(event.x(), event.y());
        owner.mouseClicked(event, false);
        owner.mouseReleased(event);
    }

    private void capture(Minecraft client, String name) {
        Screenshot.grab(client.gameDirectory, name + ".png", client.gameRenderer.mainRenderTarget(), 1, message -> {});
    }

    private void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
        System.out.println("[CollectionTest] PASS " + label);
        checks++;
    }
}
