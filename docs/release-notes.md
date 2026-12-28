# PaneLib {{version}} — local beta candidate

Client-side Fabric UI library for Minecraft 26.2, Java 25, Fabric Loader 0.19.3+ and Fabric API.
The runtime installs no standalone screen or hotkey; a consuming mod supplies those.

This beta makes PaneLib simpler to start with: clearer names, a whole settings screen from one
declaration, and HUDs that repaint only what changed.

- Clearer names: `UiButtonRole` and `UiCorners` for the built-in button looks, `ui.list` for every kind of
  list, `ui.clickArea`, one `UiEventHandler`, and profiling counters moved to `screen.diagnostics()`.
- Shorter calls: `ui.button("save", "Save", x, y, 88, 32)` and `UiScreen.create(document, handler)`.
- Settings: `UiSettings` declares your options once and gives you a searchable screen, saving and a
  `UiConfig` to read anywhere. `UiHotkey.register` adds a key to Minecraft's Controls in one call.
- HUDs repaint only the area that changed, and `loop`, `pulse` and `spinner` run on them.
- `UiChat` replaces Minecraft's chat screen, and `UiHud.DEBUG_OVERLAY` its F3 overlay.
- `playerPreview` can wear armour.
- Lighter: drawing uses at most six cores, and the glass cache takes at most 48 MB instead of 96.

A mod built against an older beta needs a few renames and a rebuild; docs/migrating-to-panelib.md lists
every old and new name. See CHANGELOG.md for the full list.

The starter ZIP includes its exact runtime JAR, build wrapper, source, license and version descriptor.
Unpack it, install Java 25, then use its README. Runtime, source and Javadoc JARs have different roles;
only the runtime belongs in Minecraft mods. The API ZIP opens as an offline reference.
The demo JAR is a separate mod: install it next to the runtime and Fabric API; it opens on the
title screen and H reopens it.
The Maven ZIP is a candidate repository payload, not proof of public hosting or release publication.

Real-client checks for this beta ran on macOS ARM64 and on a Windows 11 desktop: 1,473 unit tests on each,
21 in-game fixtures on the Mac and 18 on Windows. Linux last ran in a real game on 1.0.0-beta.5, on a Raspberry Pi 5.
Monitors with different scaling, a 144 Hz display and a real IME keyboard were not tried.
Linux on desktop PCs and universal performance are not certified by these files. Existing tests
cover bounded behaviors, not every modpack combination. See the candidate manifest for exact evidence.

Prepared locally only. Publication requires a separate release decision; never overwrite a published
version with different bytes. Keep the existing submitted snapshot unchanged.
