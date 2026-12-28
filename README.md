# PaneLib

PaneLib is a client-side Fabric library for building desktop-quality Minecraft screens and HUDs
in plain Java. It draws natively: no browser, HTML, CSS or MCEF. A screen paints only when
something changes and is otherwise one reused GPU texture, so idle screens cost almost nothing.

**Latest:** [`1.0.0-beta.6`](https://github.com/Sl0oth/PaneLib/releases/tag/v1.0.0-beta.6) (beta)
· Minecraft 26.2 · Fabric Loader 0.19.3+ · Fabric API · Java 25

**Full documentation:** [sl0oth.github.io/PaneLib](https://sl0oth.github.io/PaneLib/)

## Features and roadmap

| Area | What you get | Status |
|---|---|---|
| Drawing | Rounded shapes, paths, gradients, shadows, glow, backdrop blur, textures, clipping, transforms | ✅ 0.9.x |
| Liquid glass | `UiCanvas.liquidGlass`: refraction, dispersion, frost, tint and specular edges | ✅ 1.0.0-beta.1 |
| Text | Bundled fonts, multi-style text, Minecraft colour and formatting codes (`UiRichText`) | ✅ 0.9.8 |
| Controls | Buttons, toggles, sliders, checkboxes, radios, tabs, tags, progress bars, dropdowns | ✅ 0.9.x |
| Text input | Fields, text areas, passwords; undo/redo, clipboard, Unicode-safe editing | ✅ 0.9.x |
| Text views | Read-only text that scrolls, selects and copies, with coloured runs, clickable links and log-style follow-the-end | ✅ 1.0.0-beta.3 |
| Popups | Menus, dropdowns, dialogs, toasts and tooltips | ✅ 0.9.x |
| Menu extras | Shortcut hints, disabled rows, dividers and right-click menus | ✅ 1.0.0-beta.1 |
| Tooltips | Default tooltips pick readable text on any theme | ✅ 1.0.0-beta.2 |
| Layout | Grids, stacks, smooth scrolling, lists that handle 10,000+ rows | ✅ 0.9.2 |
| Motion | Timelines, springs and per-control animations | ✅ 0.9.x |
| GPU motion | GPU-animated groups of controls and drag layers | ✅ 1.0.0-beta.1 |
| Repaints | Region-only repaints; a static screen paints once and stays idle | ✅ 1.0.0-beta.1 |
| Keyboard | Focus, Tab and Shift-Tab, Enter/Space, Escape and back navigation, raw key callbacks | ✅ 0.9.1 |
| Minecraft content | Native items, entities, player skins and textures inside your UI | ✅ 0.9.x |
| Backgrounds | Title panorama, in-world, the parent screen or full-screen | ✅ 0.9.1 |
| HUDs | In-game HUDs that can replace vanilla elements and put them back | ✅ 0.9.x |
| HUD editor | A ready-made screen where players drag HUDs into place; HUDs can scale with GUI Scale | ✅ 1.0.0-beta.3 |
| Settings in one go | `UiSettings` declares your options once and gives you the screen, search, saving and values; `UiHotkey` adds the key | ✅ 1.0.0-beta.6 |
| Chat and F3 | Replace Minecraft's chat screen or its F3 overlay with your own | ✅ 1.0.0-beta.6 |
| HUD repaints | A HUD repaints only what changed, and can loop, pulse and spin | ✅ 1.0.0-beta.6 |
| Any shape, any look | `UiShape` (pill, circle, cut, slanted, polygon, squircle or your own) on any button, and one `controlShape` or scoped theme restyles every built-in control | ✅ 1.0.0-beta.5 |
| Controls, round two | Turned-off states, progress bars with your colours, progress ring, spinner, styled badge, modal panel, search field | ✅ 1.0.0-beta.5 |
| More to draw | Ellipses, arcs, pies, clipping to any shape, shaped shadows and glows, inner shadow, gradient and dashed strokes | ✅ 1.0.0-beta.5 |
| One-call screens | `UiScreen.open(title, painter)`, `onAction`, `onChange`, and settings saved to a file in one call | ✅ 1.0.0-beta.4 |
| Settings forms | `ui.form` lays out labelled rows: toggles, sliders, text, dropdowns, steppers, key bindings, colours | ✅ 1.0.0-beta.4 |
| More controls | Key binding (keys and mouse buttons), colour picker, stepper | ✅ 1.0.0-beta.4 |
| More layouts | Sideways scrolling, lists with rows of different heights, sliders and text fields in rotated or scaled groups | ✅ 1.0.0-beta.4 |
| Game-style menus | Slanted and cut-corner shapes, skew, outlined and leaning display text, sunbursts, looping animation | ✅ 1.0.0-beta.4 |
| Clickable HUDs | HUD buttons, toggles and sliders that work while chat is open | ✅ 1.0.0-beta.4 |
| High refresh rate | Animation at the display's refresh rate (144 Hz and up), with an optional cap | ✅ 1.0.0-beta.4 |
| Demo mod | PaneOS (a Mac-like desktop), Wayfarer menu and HUD, Pane Mail inbox | ✅ 1.0.0-beta.2 |
| Game menu demos | Skydrop, a battle-royale lobby, and Overdrive, a car-sports menu with a code-drawn car | ✅ 1.0.0-beta.4 |
| Looks gallery | The same controls in five looks side by side, each changing only a theme, a control shape and a few styles | ✅ 1.0.0-beta.5 |
| World snapshot | A screen can paint the game frame behind it, so glass and blur bend the world (PaneOS's Overworld wallpaper) | ✅ 1.0.0-beta.3 |
| In-world demo | Field kit: a panel over the running world with the live player model and real items | ✅ 1.0.0-beta.3 |
| Speed | Draws on several cores with identical pixels: full PaneOS repaints 13–18 ms, clicks 8–13 ms (were 33 and 26) | ✅ 1.0.0-beta.3 |
| IME input | Chinese, Japanese and Korean composition at the caret; a committed word undoes in one step | ✅ 1.0.0-beta.3 |
| Narrator | Minecraft's narrator reads controls, their state, dialogs, toasts and list rows | ✅ 1.0.0-beta.3 |
| Multiple monitors | Stays sharp, laid out and clickable when moved between monitors and left across two (run on Windows with both at 100% scale) | ✅ 1.0.0-beta.5 |
| Linux | Tested in game on a Raspberry Pi 5 (ARM64), not only in CI | ✅ 1.0.0-beta.5 |
| Monitors with different scaling | A run moving between, say, a 100% and a 150% monitor | 🔜 Later |
| Linux on a desktop PC | An x86-64 desktop with a desktop GPU | 🔜 Later |
| Stable API | Public API frozen, with a compatibility policy for 1.x ([draft](docs/compatibility.md)) | 🔜 1.0.0 |
| Newer Minecraft | Versions after 26.2 | 💭 Undecided |

✅ done · 🔜 planned · 💭 being considered

## Tested on

| Platform | Result |
|---|---|
| macOS (Apple silicon) | 1,473 unit tests and 21 in-game tests pass on 1.0.0-beta.6 ([details](docs/platform-testing.md)) |
| Windows 11 (RTX 2080 SUPER) | 1,473 unit tests and 18 in-game tests pass on 1.0.0-beta.6; moving between two monitors last ran on beta.5. Not yet tried on Windows: monitors with different scaling, 144 Hz, a real IME keyboard and the narrator's voice |
| Linux ARM64 (Raspberry Pi 5, Raspberry Pi OS, Xwayland) | 1,430 unit tests and all 23 in-game tests pass on 1.0.0-beta.5 on the Pi's own GPU driver. Minecraft's bundled ARM64 sound library crashes when the game quits on this system, after the tests have finished, so the runs used the system's OpenAL ([details](docs/platform-testing.md)) |
| Linux x86-64 | Builds and unit tests pass in CI; not yet tested in game on a desktop |

## Known limits

- Beta: the API may still change before 1.0.0.
- Minecraft 26.2 only.
- Input methods are tested with the events Minecraft delivers, not yet with real IME keyboards.
- Not yet tested: moving between monitors with different scaling. On Windows and Linux the interface
  stays sharp on a scaled monitor but, like Minecraft's own menus, is not drawn bigger there.
- Full repaints are costly: a full PaneOS repaint takes 13–18 ms on an RTX 2080 SUPER (about 33 ms
  before 1.0.0-beta.3). Partial repaints and idle screens are much cheaper.

## Try it (players)

1. Download `panelib-1.0.0-beta.6.jar` and `panelib-demo-1.0.0-beta.6.jar` from the
   [release page](https://github.com/Sl0oth/PaneLib/releases/tag/v1.0.0-beta.6).
2. Put both in your Minecraft 26.2 `mods` folder with [Fabric API](https://modrinth.com/mod/fabric-api).
3. Start the game. The demo opens on the title screen; **H** reopens it, **J** toggles the
   selected HUD in a world.

The library on its own adds no screens or keys. You only need it when a mod you use depends on it.

<details>
<summary><b>Use it (modders) and building from source</b></summary>

```groovy
repositories {
    maven { url = uri('https://sl0oth.github.io/PaneLib/maven/') }
}
dependencies {
    implementation 'dev.pane:panelib:1.0.0-beta.6'
}
```

Coordinate: `dev.pane:panelib:1.0.0-beta.6`. The repository needs no login or token.

The quickest start is the [first-screen starter](examples/first-screen/README.md): a complete
Fabric mod with five controls, an opening key and real Save/Cancel.

```java
var home = new UiPage("home", "Home", "H", 0xFF1BD96A, ui -> {
    UiRect body = ui.content().inset(24);
    ui.canvas().textMedium("My mod", body.x(), body.y(), 24, ui.theme().text());
    ui.button("save", "Save", new UiRect(body.x(), body.y() + 44, 92, 32), UiButtonRole.PRIMARY);
});

var document = UiDocument.builder("My mod")
    .theme(UiTheme.dark())
    .page(home)
    .build();

UiScreen.create(document, UiScreenOptions.defaults())
    .onAction("save", screen -> saveConfig())
    .open();
```

### Building from source

```sh
./gradlew build
./gradlew :pane-demo:runExamples
```

`pane/` is the library and `pane-demo/` is the demo mod. Both need Java 25.

</details>

## License

See [LICENSE](LICENSE).
