# Drawing, themes, animation, and performance

## Canvas

`UiCanvas` is the escape hatch and the foundation. It is not a fallback web renderer: each call
draws Java geometry into PaneLib's retained surface.

```java
UiCanvas g = ui.canvas();

g.roundRect(0xFFFBF7EF, x, y, w, h, 3);
g.strokeRoundRect(0xFF22201C, 1.5F, x, y, w, h, 3);
g.dashedRoundRect(0xFF777168, 1, 5, x + 8, y + 8, w - 16, h - 16, 2);
g.shadow(0x42000000, 7, 2, 3, x, y, w, h, 3);
g.grain(0x12000000, .08F, x, y, w, h);
```

The canvas supports:

- Flat rectangles, independent corner radii, circles, polygons, lines, and dashed lines.
- Free-form quadratic/cubic `UiPath` geometry with fill, gradient fill, and stroke.
- Linear and radial gradients, vignette, soft shadow, and glow.
- Procedural grain, dots, stripes, grids, and scanlines cached as reusable tiles.
- Rectangle, rounded rectangle, and circle clips.
- Translation, rotation, scaling, and grouped opacity.
- Font registration, tracked text, measurement, ellipsis, word wrapping, and wrapped drawing.
- Minecraft texture cover fills and exact source-region crops.
- Backdrop blur for modal scrims and small translucent overlays.

Backdrop blur reads pixels already painted in the current retained surface. Use it sparingly; it
has no idle cost, but it does add CPU work to the invalidation that paints it.

### Text measurement and alignment

Use `textWidth`, not a character-count estimate, for labels in proportional or custom fonts. It
returns the horizontal advance in the same logical canvas units as `text`, and uses the exact
same font size, `Font` style, and family. A null label measures as zero. The three-argument form
uses `UiCanvas.SANS`; pass the same family to the four-argument form when drawing with `text(...,
family)`. That family can be `SANS`, `SERIF`, `MONO`, a system family, or a name passed earlier to
`UiCanvas.registerFont` (an absent family falls back to `SANS`).

```java
import java.awt.Font;

String label = "Nearby trails";
float labelSize = 10;
float labelWidth = g.textWidth(label, labelSize, Font.BOLD, ui.theme().fontFamily());
float labelX = card.x() + (card.width() - labelWidth) / 2F;

g.text(label, labelX, card.y() + 18, labelSize, 0xFFF2F8FB,
    Font.BOLD, ui.theme().fontFamily());
```

For simple centre-on-both-axes placement, `g.centeredText(...)` is also available. Use
`textWidth` when the width feeds another layout calculation, such as centering, label+icon flow,
or a responsive card title.

## Themes

`UiTheme` supplies the defaults used by built-in controls. It does not restrict custom painting.
Start from the dark or light theme and change what differs. Every token has a `with...` method:

```java
UiTheme theme = UiTheme.dark()
    .withBackground(0xFF14161A)
    .withSurface(0xFF1C1F24)
    .withAccent(0xFF1BD96A)
    .withRadii(4, 8, 12)
    .withDensity(.95F)
    .withFontFamily("my-font");
```

`theme.danger()`, `theme.success()` and `theme.warning()` are status colours for your own painting,
with `withDanger` and the rest to change them.

To restyle every control at once, give the document its styles. Controls drawn without a style of
their own use them; a style passed to a control still wins:

```java
UiDocument.builder("My mod")
    .theme(theme)
    .buttonStyle(paperButton)      // buttons and dropdown triggers
    .inputStyle(UiInputStyle.defaults().font("my-font", 11, Font.PLAIN))
    .menuStyle(myMenuStyle)
    .page(home)
    .build();
```

For a one-off button, `UiButtonStyle` overrides every visual part without creating another theme:

```java
UiButtonStyle paperButton = UiButtonStyle.builder()
    .background(0xFFC94F3D)
    .hoverBackground(0xFFD9624E)
    .pressedBackground(0xFFAD3E30)
    .border(0xFF22201C)
    .text(0xFFFBF7EF)
    .focus(0xFF506B79)
    .radius(2)
    .borderWidth(1.5F)
    .shadow(0x55000000, 3, 2, 3)
    .build();

ui.button("save", "Save layout", "save-layout", x, y, 112, 36, paperButton);
```

## Shapes and looks

Built-in controls are not tied to rounded boxes. A `UiShape` is an outline that fits whatever
bounds it is given, and every control can take one:

```java
UiShape.rect()                     // square corners
UiShape.rounded(6)                 // or rounded(8, 8, 0, 0): each corner its own, here a tab
UiShape.pill()                     // fully rounded ends
UiShape.circle()                   // a circle in square bounds: round icon buttons, avatars
UiShape.chamfer(6)                 // cut corners, or chamfer(10, 0, 10, 0) for two
UiShape.slant(12)                  // a parallelogram leaning right
UiShape.polygon(6)                 // a hexagon; polygon(6, 30) puts a flat edge on top
UiShape.squircle(1)                // app-icon corners
(c, x, y, w, h) -> c.path()...     // any outline of your own
```

One call per look:

```java
// A shape for one button, icon button, menu trigger or dropdown. Border, shadow, focus ring and
// pointer target follow it: a round button takes no click in its corners.
var round = UiButtonStyle.builder().shape(UiShape.circle()).build();
ui.iconButton("gear", "Settings", UiIcon.SETTINGS, "settings", x, y, 36, round, true);

// Outline that fills on hover, ghost, underline-only, gradient.
var outline = UiButtonStyle.builder().background(0x00000000).border(accent).borderWidth(1.5F)
    .text(accent).hoverBackground(accent).hoverText(0xFF101010).shape(UiShape.pill()).build();
var underline = UiButtonStyle.builder().background(0x00000000).borderWidth(0).underline(accent, 2).build();
var glossy = UiButtonStyle.builder().gradient(0xFF3A7BFF, 0xFF1B3F99, 90).shape(UiShape.chamfer(6)).build();
var selected = outline.toBuilder().background(accent).text(0xFF101010).build();

// Every built-in control in a shape: buttons, toggles, checkboxes, tabs, sliders, steppers,
// key bindings, progress bars, badges, tags, cards and text fields.
UiDocument.builder("My mod").controlShape(UiShape.chamfer(4));
ui.withControlShape(UiShape.rect(), flat -> { flat.toggle("hints", x, y, true); });  // one part of a page
ui.withTheme(UiTheme.light(), card -> { card.button("ok", "OK", "ok", x, y, 80, 28); }); // another theme's colours

// Tabs as styled buttons: pills, cut plates, slanted shards or underlined words.
ui.tabs("view", "view", items, x, y, 360, 30, 6, "all", underlineStyle, underlineSelected);
```

The controls keep their behaviour in every look. A style or control shape changes only the paint and,
for buttons and tabs, the pointer target. Radio buttons take the control shape like checkboxes,
and stay round when there is none. A style that sets its own
`radius` keeps it under a control shape, and the smaller controls (toggles, checkboxes, sliders)
keep their rectangular pointer targets.

When a look needs more than a style, paint the control yourself and let Pane keep the click, the
keyboard, the focus ring, narration and the stored value. `paintedButton`, `shapedButton`,
`paintedSlider`, `paintedDropdown` and `paintedMenuButton` already did this. Toggles, checkboxes,
radio options and tabs now can too, and their painter gets a `UiChoiceState`: `selected()`, an
animated `amount()` from 0 to 1, hover, press, focus, enabled and the control's `bounds()`.

```java
ui.paintedToggle("lamp", "lamp", "Lamp", x, y, 44, 22, true, true, (c, s) -> {
    c.shape(UiCanvas.mix(0xFF2A2A2A, accent, s.amount()), x, y, 44, 22, UiShape.rect());
    c.shape(0xFFFFFFFF, x + 3 + 22 * s.amount(), y + 3, 16, 16, UiShape.rect());
});
ui.paintedTabs("mode", "mode", items, x, y, 300, 28, 4, "solo", (c, s) -> { /* s.bounds(), s.selected() */ });
```

Progress, rings, spinners and badges come in a look of their own as well:

```java
ui.progress(x, y, 200, 10, health, 0xFF2A1A1A, 0xFFE0403A, 0xFFFFA040, UiShape.slant(4)); // a ramp in a slanted bar
ui.progressRing(x, y, 28, 0.4);                         // or (..., thickness, track, fill)
ui.spinner(x, y, 20);                                   // repaints only its own square while painted
float w = ui.badge("LIVE", x, y, 16, UiButtonStyle.builder().shape(UiShape.chamfer(4))
    .background(0xFFE0403A).border(0xFFFF8080).text(0xFFFFFFFF).build());
```

The canvas draws and clips to the same shapes, with a few more pieces for game UIs:

```java
g.shape(color, x, y, w, h, UiShape.polygon(6));          // fill; strokeShape and gradientShape too
g.withClip(UiShape.circle(), x, y, 32, 32, () -> ...);    // a round avatar or a masked image
g.shadow(0x80000000, 10, 0, 4, x, y, w, h, UiShape.slant(12)); // shadow and glow follow the outline
g.innerShadow(0x90000000, 8, x, y, w, h, 6);              // a sunken well
g.ellipse(color, x, y, w, h);  g.strokeEllipse(color, 1.5F, x, y, w, h);
g.strokeArc(accent, 5, cx, cy, 20, -90, 360 * progress, true); // a progress ring or cooldown
g.pie(0x80000000, cx, cy, 20, -90, 360 * cooldown);       // a cooldown wedge
g.path()...strokeGradient(from, to, 0, 2);                // a fading border on any path
g.path()...strokeDashed(color, 1.5F, 4);                  // a dashed drop target
```

## Finite animation

`ui.animate` retains a value by id. The first target is adopted immediately. When a later paint
changes the target, PaneLib interpolates from the current on-screen value and schedules only the
frames needed to finish it.

```java
UiRect animatedCard = new UiRect(x - 12, y - 16, width + 24, height + 32);
float hover = ui.animate("card-hover:" + card.id(), ui.hovered(card.id()), 150, animatedCard);
float lift = 2 * hover;

ui.withTranslation(-lift, -lift, moved -> {
    drawCard(moved.canvas(), card);
    moved.hit(card.id(), "open-card:" + card.id(), x, y, width, height);
});
```

Available curves are `LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, and `PAPER`. For an arbitrary
numeric target:

```java
float width = ui.animate("details-width", expanded ? 320 : 0, 220, UiEasing.EASE_IN_OUT);
```

All durations are multiplied by the document theme's `motionScale`; setting it to zero snaps
immediately and schedules no animation frames.

For a large custom page, give a custom animation its affected bounds. PaneLib clips repainting to that rectangle while it runs. The main surface uploads full-width
scanline bands spanning the affected rows, including guard rows; a narrow rectangle does not imply
a narrow GPU upload. The bound must include the control's shadow, glow, and
travel distance; the original overload remains safe when that is not practical.

```java
UiRect animatedCard = new UiRect(x - 12, y - 16, width + 24, height + 32);
float hover = ui.animate("project-lift", ui.hovered("project"), 140, animatedCard);
```

### Moving a custom group

Translate through `UiContext` rather than only `UiCanvas` when a moving custom group contains
click targets, tooltips, text inputs, or native Minecraft items/entities. This keeps the drawing,
input, and native overlay coordinates together.

```java
float lift = ui.animate("project-lift", ui.hovered("project"), 140) * 3;
ui.withTranslation(0, -lift, moved -> {
    moved.canvas().roundRect(card, x, y, width, height, 10);
    moved.nativeSlot("project-item", x + 24, y + 30, 64, 64);
    moved.hit("project", "open-project", x, y, width, height);
    moved.tooltip("project", "Open this project");
});
```

## Retained-surface quality

Choose the ceiling on the document:

```java
.renderSettings(UiRenderSettings.balanced())
// or highQuality(), lowMemory(), or new UiRenderSettings(maxWidth, maxHeight, maxScale)
```

This is a ceiling, not a forced allocation. PaneLib still targets the physical framebuffer and
uses the smallest surface that satisfies the current layout, display density, and configured cap.

Ordinary scroll animation does not upload that whole surface. PaneLib clips rasterization to the
affected viewport and uploads full-width scanline bands covering its affected rows. `virtualList` goes further for long,
fixed-height result sets: a bounded GPU row atlas moves independently from the page surface, and
only newly visible or explicitly invalidated rows are partially uploaded.

Call `screen.invalidate()` only when external mod data used by the page or many rows changes. For
one async list result, use `screen.invalidateVirtualItem(listId, index)`. Both are safe from an
asynchronous completion thread; `invalidateWhenComplete(stage)` wires a page request directly.
PaneLib already invalidates itself for its controls, navigation, overlays, and finite animations.
Do not call `invalidate()` every client tick. See [Minecraft integration](minecraft-integration.md)
for async server data and transparent panorama-backed screens.

### Animation state lifetime

Keep IDs stable while controls exist. PaneLib retains animation state for IDs used by the last
page paint and by cached virtual rows, including finished animations. Hidden/removed controls
and evicted rows release their entries; there is no idle cleanup timer. A reintroduced `animate`
ID adopts its first target immediately. `animateFrom` entrances and `sequence` tracks start
fresh after eviction, even if the sequence revision is unchanged. Keep business-level “played
once” flags in consumer state if an entrance must not replay after its control disappears.

Page changes and screen removal clear animation state. `screen.animationStateCount()` is a
client-thread diagnostic for the retained entry count, not a byte-memory measurement.

## Per-field appearance and custom controls

`UiInputStyle.appearance(...)` overrides individual paint values for text fields,
password fields and multiline editors. Unset values inherit the theme; typography,
caret placement and editing behavior stay shared. Existing six-argument styles and
existing field overloads remain available. Retain styles outside the paint loop.

```java
var whiteField = UiInputStyle.defaults().appearance(UiInputAppearance.defaults()
    .background(0xFFFFFFFF).text(0xFF202124).placeholder(0xFF5F6368)
    .radius(0).borderWidth(0).focus(0xFF0B57D0).focusWidth(1)
    .caret(0xFF0B57D0).selection(0x665588CC));
ui.textField("subject", "subject", "Subject", 20, 50, 300, 35, "", 256, whiteField);
```

`borderWidth(0)` removes the resting outline; `focusWidth(0)` separately removes
the focused outline. Keep a visible focus treatment for keyboard users. Custom
consumer dividers can be drawn after the field. Transparent backgrounds do not
paint an opaque surface over the content beneath them.

`UiIcon` now includes mail, inbox, archive, stars, send, clock, tag, file, pen,
settings and other commonly used toolbar symbols. `UiSymbol.vector` lets a
consumer author a reusable icon once in its own viewbox, with automatic aspect
ratio fitting and centering. It does not parse SVG files.
It also has `STOP`, `RECORD`, `FOLDER`, `TERMINAL`, `ARROW_LEFT`, `ARROW_DOWN` and `SHIELD`. Every icon
draws inside the square you give it.

```java
UiSymbol mark = UiSymbol.vector(24, 24, (g, color, stroke) ->
    g.path().moveTo(4, 12).lineTo(10, 18).lineTo(20, 6).stroke(color, stroke));
mark.draw(ui.canvas(), 0xFF202124, 20, 20, 18, 1.5F);
UiIcon.MAIL.draw(ui.canvas(), 0xFF202124, 50, 20, 18, 1.5F);

ui.paintedButton("archive", "Archive selected messages", "archive",
    20, 90, 36, 36, 18, canArchive, (g, state) -> {
        if (state.hovered() || state.pressed()) g.circle(0xFFE8EAED, 38, 108, 18);
        UiIcon.ARCHIVE.draw(g, 0xFF202124, 28, 98, 20, 1.5F);
    });
```

The helper registers pointer/Tab/Enter/Space behavior, draws the focus ring after
custom painting, and dims disabled controls while excluding them from activation
and focus traversal. The callback receives label, enabled, hovered, pressed and
focused state. Use stable IDs and repaint after changing enabled state, as with
other controls. Painting uses the surrounding layout coordinates.

Labels become tooltips and are available through `UiScreen.buttonState(id)` as
semantic metadata from the last paint, including retained virtual rows. This is
not an automatic narrator or screen-reader bridge. Pointer shape remains the
registered rectangle, including for circular artwork; use `shapedButton` when it should not.

### Custom-shaped buttons

`shapedButton` takes an outline built with `canvas().path()`, and that outline is the exact
pointer target: the empty corners of a hexagon, chevron or ring segment never take hover or
clicks. The focus ring follows the outline; keyboard, tooltip and disabled behaviour match
`paintedButton`. `UiPath.arc` builds ring segments, and `canvas.withClip(path, ...)` keeps
effects such as a hover sheen inside the shape.

```java
UiPath hex = ui.canvas().path();
for (int i = 0; i < 6; i++) {
    double a = Math.toRadians(60 * i - 90);
    hex.lineTo(cx + (float) Math.cos(a) * 24, cy + (float) Math.sin(a) * 24);
}
hex.close();
ui.shapedButton("map", "World map", "open-map", hex, true, (g, state) -> {
    hex.fill(state.hovered() ? 0xFF1D2A3F : 0xFF121C2B);
    UiIcon.COLUMNS.draw(g, 0xFFEAF0F8, cx - 9, cy - 9, 18, 1.7F);
});

// A 56-degree ring segment for a radial menu: outer arc forward, inner arc back.
UiPath wedge = ui.canvas().path().arc(cx, cy, 100, -118, 56).arc(cx, cy, 50, -62, -56).close();
```

PaneOS (open `runExamples`, then PaneOS) uses circular traffic lights, round calculator keys and
circular Control Center buttons whose empty corners never take the pointer.

## Game-style menus

Arcade and sport menus lean on a few shapes and treatments that are awkward to hand-build. Each is
one call. The demo's Skydrop lobby and Overdrive menu (`./gradlew :pane-demo:runExamples`) use all
of them.

```java
// A leaning tab whose pointer target follows its slanted edges.
ui.shapedButton("tab:shop", "Shop", "tab:shop", canvas.slantPath(x, 16, 118, 40, 14), true, (c, state) -> {
    c.slantRect(state.hovered() ? 0x70FFFFFF : 0x30FFFFFF, x, 16, 118, 40, 14);
    c.centeredText("SHOP", x + 59, 36, 15, 0xFFFFFFFF, Font.BOLD, family, UiTextEffect.lean(10));
});

// A panel with two corners cut off, and a title with a rim, a hard shadow and a lean.
canvas.chamferRect(0xC40B1030, 32, 104, 300, 150, 0, 14, 0, 14);
var title = UiTextEffect.outline(0xFF0B1030, 3).withShadow(0x90040824, 0, 3).withLean(10);
canvas.text("ITEM SHOP", 32, 100, 40, 0xFFFFFFFF, Font.BOLD, family, title);

// A Play button that breathes, over a sunburst that turns.
float turn = ui.loop(120_000, raysBounds) * 360;
canvas.rays(0x14FFFFFF, 20, turn, centerX, centerY, raysBounds.x(), raysBounds.y(), raysBounds.width(), raysBounds.height());
float glow = ui.pulse(1600, playBounds);
```

- `slantRect(color, x, y, w, h, slant)` fills a parallelogram inside its bounds; a positive slant
  leans it right like italics. `chamferRect` cuts corners diagonally, all four or each by its own
  amount. `slantPath` and `chamferPath` return the outline for a gradient, stroke, clip or
  `shapedButton`.
- `withSkew(degrees, pivotX, pivotY, painter)` leans everything drawn inside. Controls inside keep
  upright pointer targets, so give a slanted button its `slantPath`.
- `UiTextEffect` combines `outline`, `shadow`, `gradient` and `lean`. Effect text keeps the advance
  of plain text, so `textWidth` still measures it. It is meant for titles and short labels.
- `rays(color, count, degrees, centerX, centerY, x, y, w, h)` draws a sunburst clipped to its bounds.
- `fitTextSize(value, maxWidth, size, style, family)` returns the size at which a name fits.
- `ui.loop(periodMillis, bounds)` climbs from 0 to 1 and starts again; `ui.pulse` swells from 0 to 1
  and back. While a paint calls one, `bounds` repaints once per displayed frame, so keep the bounds
  tight. With motion off both stay at 0 and the screen is idle. Screens only.
- `UiDocument.builder(...).labelTooltips(false)` stops buttons that draw their own label from also
  raising it as a tooltip.
- A character a registered font lacks, such as an arrow, is drawn in the default sans in labels,
  titles, tracked text, rich text and effect text, and measured the same way. Text fields, text
  areas and text views still draw only what their font contains.

## Liquid glass

`canvas.liquidGlass(x, y, width, height, radius, UiGlass)` turns a rounded rectangle into glass over
whatever was painted before it. The rim refracts the backdrop along the edge normal, strongest at
the edge and with slight colour separation; the body is frosted and lifted toward a tint; a
specular edge catches light from above and an optional shadow falls only outside the shape.

```java
UiGlass dock = UiGlass.regular().withTint(0x40FFFFFF);   // refraction, rim, blur, tint, dispersion, highlight, shadow
g.liquidGlass(x, y, width, 70, 26, dock);
UiGlass control = UiGlass.clear();                       // thinner rim, almost no frost, for small controls
```

Paint glass after what it should bend. It reads the surface itself, so it costs work only when the
page repaints, and Pane keeps each lens between paints: a lens whose geometry, appearance and every
backdrop pixel are unchanged is reused instead of recomputed, and frost is blurred at half resolution.
`backdropBlur` gets the same reuse. A partial repaint that touches what a lens or blur reads grows to
cover all of it, so a hovered dock icon never leaves the glass sampling its own stale output.

Inside a `withLayer` group, glass sees the group composited over everything behind it, so a fading
panel keeps refracting the desktop. Inside `cachedLayer` and `gpuLayer` painting it sees only what
that layer drew first; put the backdrop in the same cache when both are static, as PaneOS does with
its wallpaper and widgets. Rotated or sheared drawing falls back to a blurred, tinted panel.

## Menu rows and context menus

Menu rows can show a right-aligned shortcut hint, be disabled, or start a new group with a divider:

```java
List.of(new UiMenuItem("new", "New Window", "new-window").shortcut("⌘N"),
    new UiMenuItem("undo", "Undo", "undo").shortcut("⌘Z").enabled(false),
    new UiMenuItem("close", "Close Window", "close").shortcut("⌘W").startsGroup());
```

Disabled rows are dimmed, take no pointer and are skipped by arrow keys. Shortcut text is a hint
only; handle the keys themselves in your key handler.

`ui.contextMenu(targetId, items, style)` attaches a menu to a control painted just before it, such
as a desktop background, a file icon or a dock tile. Right-clicking opens it where the pointer is,
sized to its rows; the topmost control under the pointer decides which context menu opens.

## Popup menu styling

Both `menuButton` and `dropdown` accept an optional final `UiMenuStyle` argument.
Existing overloads use `UiMenuStyle.defaults()`. Popup styling is separate from the
trigger button or dropdown field styling.

```java
var menuStyle = UiMenuStyle.builder()
    .fontFamily("my-font").textSize(14).rowHeight(34).padding(12, 6)
    .background(0xFF18191C).text(0xFFDCDDDE).highlight(0xFF5865F2)
    .borderWidth(0).radius(6).rowRadius(4).rowInset(3).build();
ui.menuButton("server", "Server", 20, 20, 180, 32,
    UiContext.ButtonStyle.GHOST, UiContext.Shape.ROUNDED,
    List.of(new UiMenuItem("settings", "Server Settings", "settings")), menuStyle);
```

Metrics are layout units. `paddingX` is the label's horizontal inset; `paddingY`
is the popup's top/bottom padding. Text is vertically centered in each row and
clipped to it. Null colors/font family inherit the document theme. Font style,
border width/color and row highlight geometry are also configurable. Use a row
height large enough for the font. Numeric metrics reject non-finite/negative values;
font size and row height must be positive.

Styled row heights also drive wheel distance, PageUp/PageDown, keyboard reveal,
content height and clipped pointer targets. Styles survive transformed triggers
and retained virtual rows, and compare by value for retained popup caching.
