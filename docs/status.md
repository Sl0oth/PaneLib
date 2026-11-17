# PaneLib source status — November 16, 2026

PaneLib `1.0.0-beta.5` is prepared as a release candidate and is not published yet. It lets every built-in
control take any shape and look in one call, and adds turned-off states, progress rings, a spinner, styled
badges, a modal panel and a search field. It ran on macOS ARM64, on the Windows 11 desktop and, for the first
time in a real game on Linux, on a Raspberry Pi 5 ([platform testing](platform-testing.md)). A move between
two monitors was run on Windows with both at 100% scale; monitors with different scaling are still untried.

[`1.0.0-beta.4`](https://github.com/Sl0oth/PaneLib/releases/tag/v1.0.0-beta.4), published on November 16,
2026, is the latest published beta and remains available unchanged.

[`1.0.0-beta.3`](https://github.com/Sl0oth/PaneLib/releases/tag/v1.0.0-beta.3), published on October 28,
2026, remains available unchanged.

[`1.0.0-beta.2`](https://github.com/Sl0oth/PaneLib/releases/tag/v1.0.0-beta.2), published on October 22,
2026, remains available unchanged.

[`1.0.0-beta.1`](https://github.com/Sl0oth/PaneLib/releases/tag/v1.0.0-beta.1), published on October 22, 2026,
remains available unchanged. All 25 of its Maven files downloaded anonymously over HTTPS matched the
verified candidate; file and public Maven consumers built against it, matched the nested runtime bytes
and passed their Minecraft smoke checks on macOS ARM64.

The previous beta, `0.9.9-beta.1`, is published on
[GitHub Releases](https://github.com/Sl0oth/PaneLib/releases/tag/v0.9.9-beta.1) and the
[anonymous Maven repository](public-maven.md). The preserved submitted `0.9.8` snapshot remains
unchanged. This release does not update Modrinth or establish its approval status.

A clean source rebuild reproduced all nine release files byte for byte. Public endpoint downloads
matched all 25 immutable version files. Independent file and public Maven consumers built, matched
the nested runtime bytes, and passed actual Minecraft smoke checks on macOS ARM64. This establishes
the published beta's consumption path; the remaining adoption limits below still apply.

1.0.0-beta.1 adds grapheme-safe editing, liquid glass, GPU-animated
groups and region-only repaints. The 0.9.9-beta.1 artifacts described above are unchanged. [Platform testing](platform-testing.md)
records hosted build/client checks and the Windows 11 desktop run, where every automated client check passed.

## Current public examples

`./gradlew :pane-demo:runExamples` opens the one showcase launcher at the title screen:

- PaneOS: a desktop in the spirit of a modern Mac, with liquid glass dock, widgets, Control Center,
  Spotlight and eleven working windowed apps, all drawn in code.
- Wayfarer: an authored game menu with a native player preview, plus a textured gameplay HUD.
- Pane Mail: a light, dense inbox with search, local message actions, and composition.
- Vanilla HUD: native Minecraft font labels, items, and vanilla texture treatment.

The launcher uses installed Java 25 and its own profile, and needs no private save, Python
launcher, or Mac-specific Java path. HUD examples wait for you to create or join a world. See the
[example index](../examples/README.md).

The independent [first-screen starter](../examples/first-screen/README.md) is the recommended
consumer entry point: five controls, persistent settings, parent restoration, optional single-player
pause, and an isolated packaged-JAR smoke test. The [migration guide](migrating-to-panelib.md)
explains how to replace one existing mod screen without rewriting its game logic.

Older showcases (YouTube, Gather, Briarkeep, Atlas/Studio, Design Lab and the style gallery) were
removed on October 22 so the demo module holds only the three examples above and their tests.

## Implemented in current source

- Retained screens and gameplay HUDs, with cached textures and bounded quality settings.
- Custom Java drawing, bundled fonts, images with fit/sampling options, procedural textures,
  shadows, gradients, clipping, and transforms.
- Restylable controls, custom control painters, menus, dialogs, toasts, and configurable input/
  dialog typography. Custom styling preserves the built-in interaction and focus contracts.
- Responsive layouts, document reference scaling, HUD placement policies, smooth scrolling,
  explicit end scrolling, follow-at-end behavior, and virtualized fixed-height lists.
- Keyboard focus/navigation, clipboard editing, pointer caret/selection, Unicode grapheme-safe
  editing since 1.0.0-beta.1 (0.9.9-beta.1 remains codepoint-safe), and bounded undo/redo. These do not imply complete narrator or IME support.
- Native item/entity/player slots, world-free player appearance/framing, and single-line Minecraft
  font labels. Resource-pack font/language changes refresh native text layout.
- Finite scalar/angle animations, sequences, bounded spring curves, and transformed drawing/button
  groups. Motion stops scheduling repaints when settled; reduced motion is available.
- HUD ownership and vanilla-element replacement/restoration, with world/session cleanup.
- Parent/backdrop integration, raw input callbacks, owner-aware typed screen events, and opt-in
  single-player pause. Multiplayer and LAN-shared worlds follow Minecraft's own pause rules.
- Completion-driven invalidation, targeted virtual-row updates, retained-state update rules,
  viewport resizing, and opt-in performance diagnostics.
- Runtime/source/Javadoc artifacts, artifact-boundary checks, and independent consumer builds.

## Evidence and its limits

[Platform testing](platform-testing.md) records which source and machines each check ran on. Do not
add check counts from different runs together and treat them as one test of the current binary.

## Limits to consider before adopting

- The public Maven beta is available; a final 1.0 API compatibility guarantee is not established.
- Narration and IME composition are tested with the events Minecraft delivers; real IME keyboards
  and a real narrator voice are not yet tested by hand.
- Native Minecraft text currently supports single-line labels, not editable or wrapped native-font
  paragraphs. There is no complete built-in vanilla widget theme.
- HUDs take the mouse only with `setInteractive`, and then only for buttons, toggles, checkboxes,
  steppers and sliders; text fields, dropdowns and key bindings need a `UiScreen`.
- Affine groups support drawing, buttons, sliders and text inputs, not rotated/scaled scroll
  containers or native slots. Document scaling and translation have separate supported paths.
- Large popup lists, arbitrary native-layer composition, and cross-mod HUD conflicts need their
  documented constraints respected; a showcase does not prove every combination.
- Real-client evidence is macOS ARM64 and one Windows 11 desktop (RTX 2080 SUPER). Linux GPU
  behavior, moving between monitors with different DPI, general performance guarantees, and broad automated
  visual-regression coverage remain unproven.
- Some internal historical fixtures still rely on private disposable saves or duplicated launcher
  helpers. That remaining developer-tooling debt does not affect the curated public launch tasks.

Test the packaged library with your own mod, target platforms, window sizes, and modpack before
making broader compatibility or performance promises.
