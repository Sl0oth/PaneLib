# PaneLib {{version}} — local beta candidate

Client-side Fabric UI library for Minecraft 26.2, Java 25, Fabric Loader 0.19.3+ and Fabric API.
The runtime installs no standalone screen or hotkey; a consuming mod supplies those.

This beta lets every built-in control take any shape and look in one call, and adds the controls
that mods were still painting by hand.

- Shapes: `UiShape` is an outline fitted to any bounds: `rounded`, `pill`, `circle`, `chamfer`,
  `slant`, `polygon`, `squircle`, or a lambda of your own. `UiButtonStyle.builder().shape(...)` gives
  a button that shape, and its border, shadow, focus ring and pointer target follow it.
- One call restyles a page: `UiDocument.builder(...).controlShape(shape)` gives every built-in control
  that shape; `ui.withControlShape` and `ui.withTheme` do the same for one part of a page.
- Button styles gain gradients, hover text and border colours, and underlines; `ui.tabs` takes styles,
  for pill, cut, slanted or underlined tabs.
- Painted choices: `paintedToggle`, `paintedCheckbox`, `paintedRadio` and `paintedTabs` let you draw
  the control while PaneLib keeps the click, keyboard, focus, narration and value.
- Turned-off states for toggles, checkboxes, radios, tabs, sliders, steppers, key bindings and text
  fields.
- New controls: progress bars with your own colours and shape, `ui.progressRing`, `ui.spinner`, a
  styled `ui.badge`, `ui.modal` (a panel over a dimmed page that blocks everything beneath) and
  `ui.searchField`.
- More to draw: ellipses, arcs, pies, clipping to any shape, shaped shadows and glows, inner shadow,
  and gradient and dashed strokes on any path.
- The demo adds a Looks gallery: the same controls in five looks side by side.
- Fixed: an image given no room to draw no longer throws, which crashed the game when a window was
  caught halfway through a resize on Linux.

Everything from 1.0.0-beta.4 is included, and nothing public was removed: a mod built against
1.0.0-beta.4 runs on this version. See CHANGELOG.md for the full list.

The starter ZIP includes its exact runtime JAR, build wrapper, source, license and version descriptor.
Unpack it, install Java 25, then use its README. Runtime, source and Javadoc JARs have different roles;
only the runtime belongs in Minecraft mods. The API ZIP opens as an offline reference.
The demo JAR is a separate mod: install it next to the runtime and Fabric API; it opens on the
title screen and H reopens it.
The Maven ZIP is a candidate repository payload, not proof of public hosting or release publication.

Real-client checks for this beta ran on macOS ARM64, on a Windows 11 desktop and on a Raspberry Pi 5
(Linux ARM64): 1,430 unit tests and 23 in-game fixtures on each. The Windows run moved a screen between
two monitors that were both at 100% scale; monitors with different scaling, a 144 Hz display, a real IME
keyboard and the narrator's voice were not tried there. On the Pi, Minecraft's bundled ARM64 sound
library crashes when the game quits, so those runs used the system's OpenAL; that is not PaneLib code.
Linux on desktop PCs and universal performance are not certified by these files. Existing tests
cover bounded behaviors, not every modpack combination. See the candidate manifest for exact evidence.

Prepared locally only. Publication requires a separate release decision; never overwrite a published
version with different bytes. Keep the existing submitted snapshot unchanged.
