# Platform testing

The build workflow runs Windows, macOS and Ubuntu jobs. The automated build gate passed on
October 21, 2026 at source commit `e9fbc41d3d0fcf17a5a9eeec5d9f2619203847df`:
[Unicode/platform run 39665812338](https://github.com/Sl0oth/PaneLib/actions/runs/39665812338).
The preceding portability-only [run 39664808951](https://github.com/Sl0oth/PaneLib/actions/runs/39664808951)
also passed. No release or Modrinth upload was performed then; that beta.2 development line was later
released as 1.0.0-beta.1.

| Hosted runner | Java unit tests | Release tooling | Fixture tooling | Independent consumer |
| --- | --- | --- | --- | --- |
| macOS 26 ARM64 | 1,265 passed | 61 passed | 21 passed | Built |
| Windows Server 2025 x64 | 1,265 passed | 57 passed, 4 skipped | 21 passed | Built |
| Ubuntu 24 x64 | 1,265 passed | 61 passed | 21 passed | Built and Minecraft smoke passed |

The four Windows skips are explicitly POSIX process-group integration tests. Mocked Windows
process handling is a separate check; these skips do not prove real Windows client-process cleanup.
All ten Ubuntu Minecraft fixture steps passed under Xvfb/software rendering, including the expanded
84-check Unicode editing fixture. Local macOS checks also passed that editing fixture and the
independent binary consumer's editing, Save/persistence, Cancel, resize and reopen flow.

The tested beta.2 runtime SHA-256 is `7f246d3e08d3df526873f99b4a506fcf3e551ca31ec5ee6f1d2c3ef753ff2938`
on macOS/Linux and `4fae8c52b0980f5f5bbc898a6134d35b0ddb53b15850058781e97238fb86dc3a` on Windows.
Those hashes predate `.gitattributes`; since it, the Windows desktop run below built the published runtime byte for byte. Still, do not claim byte parity for every archive or toolchain. A detailed comparison of the preceding beta.1
baseline found all 159 compiled classes identical; only CRLF endings in LICENSE and mixin JSON
changed the runtime archive. Source/Javadoc archives also had line-ending differences. The current
matrix retains each platform's own hashes; release-byte reproducibility is a separate concern.

## Automated scope

Every platform uses Java 25, Python 3.12 and the repository's Gradle wrapper to:

- Build the library and demo, execute library unit tests, and check the library artifact boundary.
- Run the offline release and fixture tooling suites; their platform-specific skips remain visible.
- Compile the independent starter against that job's exact runtime JAR, without project-source linkage.
- Retain command logs, JUnit reports, source revision, runner OS/architecture/image, Java/Python
  versions and SHA-256 hashes of produced library, demo and starter JARs.

Artifacts are named `panelib-platform-<runner>` and `panelib-build-<runner>`. Compare the recorded
revision and runtime hashes when combining evidence; merely recording hashes does not establish
byte parity between operating systems. Failed jobs also preserve available diagnostics. Matrix
fail-fast is disabled so one failure does not hide the other platforms' results.

Only the Ubuntu job runs the existing graphical Minecraft suite and starter smoke test, using
software rendering under Xvfb. Its display init script is installed only in that ephemeral job;
Windows and macOS build jobs do not launch Minecraft. Linux reuses its nonvisual build outputs.
Software-rendered checks establish the exercised behavior, not desktop GPU performance or visual
quality on other systems. Offline process/path mocks are not real Windows client evidence.

The workflow supports manual dispatch as well as pushes and pull requests. Actual runner details
are recorded because `*-latest` labels can change. The matrix and cross-platform Python shell use
[GitHub's workflow syntax](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax).

## Windows desktop checks

On October 22, 2026, a real Windows desktop ran the automated client suite at source commits
`a1e1667` to `03aba39`: Windows 11 Pro x64, AMD Ryzen 7 3700X, NVIDIA GeForce RTX 2080 SUPER (driver
32.0.15.9649), 3440x1440 at 100% display scale, Temurin Java 25.0.4.1, Minecraft 26.2 and Fabric
Loader 0.19.3. Clients ran in the signed-in desktop session, not a hosted runner.

| Check | Result |
| --- | --- |
| Library unit tests | 1,310 passed |
| Release tooling, `prepareRelease verifyRelease`, as an ordinary (non-elevated) user | 56 passed, 7 skipped (4 POSIX-only, 3 needing symlink rights); candidate staged and verified |
| Published 1.0.0-beta.1 runtime and demo JARs in a clean production client | PaneOS 38 and launcher 33 checks passed |
| Development fixtures (16, from `exampleTest` to `adoptionTest`) | All passed, including the 84-check editing fixture with Ctrl shortcuts |
| Independent starter consumers, bundled JAR and unpacked Maven | Both built; Minecraft smoke passed; nested JAR matched |
| Window and in-world HUD fixture (`windowHudTest`) | 71 checks passed: maximize, restore, fullscreen and GUI scale 2, then a HUD in a fresh survival world |

PaneOS on this machine at 1512x945: a full repaint averaged 31.7 ms, a scoped click 25.1 ms, window
drag 27.3 ms per step with no full repaints, opening and closing windows 9.3 and 11.8 ms per frame,
and dark mode 141.6 ms.

The run found and fixed three Windows problems:

- Git for Windows checked text out with CRLF line endings, so the runtime's `fabric.mod.json`
  differed from its processed copy and packaging failed. `.gitattributes` now keeps LF everywhere.
- Candidates were staged with `mkdtemp`, whose owner-only ACL hid a candidate made from an elevated
  shell from the same user's ordinary processes. Candidates are now ordinary folders.
- Three packaging tests created symlinks, which ordinary Windows accounts may not do without Developer
  Mode. They now skip with that reason, as the POSIX-only tests do.

Built on Windows, the runtime JAR is byte-identical to the published `1.0.0-beta.1` runtime
(`eba50cad…5d68`), and the sources and demo JARs match the macOS build. Javadoc differed only
because the machines had different Java 25 updates.

`windowHudTest` keeps the launcher open while it maximizes, restores, enters and leaves fullscreen and
changes GUI scale. After each change it checks that the surface is drawn at the GUI area's full
resolution, every target is on screen, and a click sent through Minecraft's own mouse handler opens
Pane Mail. In a fresh survival world it counts vanilla's hotbar, health, food and crosshair renderers:
they draw without a PaneLib HUD, stop while the Wayfarer HUD replaces them, and return when it is
toggled off with J or removed. The HUD stays on screen across a GUI-scale change and hides with F1.
The PC was reached through Parsec, so the active display was Parsec's virtual 1920x1200 monitor; it
passes the same way on macOS ARM64.

### 150% display scale

With Windows display scale at 150% (GLFW content scale 1.50), every fixture above passed again: the 16
development fixtures and `windowHudTest`, with no failed check. Windows reports the window in physical
pixels, so the framebuffer matched the window and Minecraft chose GUI scale 3 automatically; PaneLib's
surfaces stayed at full resolution at every size. PaneOS timings matched 100% within a few
milliseconds (full repaint 33.6 ms, scoped click 25.8 ms, window drag 28.1 ms).

Screenshots from that run showed a library bug on both platforms: default tooltips on a light theme
drew the theme's dark text on their near-black plate, so the launcher's card tips were empty pills.
Unset tooltip text now switches to a readable colour; `windowHudTest` hovers a card and captures it.

## 1.0.0-beta.3 branch (October 23, 2026)

The `overnight/beta3` branch at `99e4318` ran every development fixture on the Mac (macOS ARM64,
3024×1890 surface) and on the Windows 11 desktop above (100% display scale), 19 fixtures each,
including the new `narrationTest` (16 checks) and `imeTest` (15 checks).

| Check | Mac | Windows |
| --- | --- | --- |
| Library unit tests | 1,325 passed | (CI) |
| 19 development fixtures | 18 passed in the batch; `windowHudTest` missed "hovering a card shows its tooltip" once, then passed 72/72 alone | 18 passed in the batch; `exampleTest` missed "idle gallery does not repaint" once, as the first fixture after a fresh build, then passed 33/33 three times alone |
| Pixel comparison (`-PperfCompare`) | Six PaneOS scenes identical with raster shortcuts on and off; GPU texture matches | Not run |
| Release dry run as 1.0.0-beta.3, in a separate worktree at `19eda34` (Javadoc-only change) | `prepareRelease verifyRelease` staged and verified; both starter consumers passed their Minecraft smoke | Not run |

Both single misses moved or depended on the real pointer or the first frames after a build and did
not repeat; neither is root-caused, so treat them as intermittent rather than fixed. The dry run
first failed because the Javadoc no longer listed the mixin and internal types; they are listed again,
marked internal.

PaneOS speed on this branch, standard perf fixture: Windows full repaint 17.9 ms (was 33.6), note
click 13.4 ms (was 25.8); Mac full repaint 16.8 ms (was 33.2), click 10.0 ms (was 22.2).

Narration and input-method composition are tested with the events Minecraft delivers, not with a
real screen reader voice or a real Chinese, Japanese or Korean keyboard.

## 1.0.0-beta.4 (November 14–16, 2026)

The release source, `03aa767`, ran on the Mac (macOS ARM64). On November 16 the Windows 11 desktop
above ran the same commit with the exact candidate files. Its display was a 49 Hz virtual monitor, so
a 144 Hz display and 150% display scale were not tried on Windows for this beta.

| Check | Mac | Windows |
| --- | --- | --- |
| Library unit tests | 1,406 passed | 1,406 passed |
| Development fixtures | All 20 passed in one batch, including the new `easeTest` (46 checks) for forms, key bindings, the colour picker, sideways scrolling and variable-height lists, and `menuTest` (36 checks) for the Skydrop and Overdrive menus | All 21 passed |
| `prepareRelease verifyRelease` | Candidate staged and verified | Passed |
| Both starter consumers (bundled JAR and unpacked Maven), Minecraft smoke | Passed | Passed |
| Release files in a clean production client | Passed | 5 of 5 passed |
| Runtime, demo and sources JARs built on each machine | — | Byte-identical to the Mac's |
| Public API compared with the published 1.0.0-beta.3 jar (`javap -protected`) | No public or protected type or member removed; `UiColor`, `UiForm` and `UiKeyNames` added | Same jar |

## 1.0.0-beta.5 (November 16, 2026)

The release source (`df62eef` plus the version change) ran on the Mac, on the Windows 11 desktop above and
on a Raspberry Pi 5.

| Check | Mac | Windows | Raspberry Pi 5 |
| --- | --- | --- | --- |
| Library unit tests | 1,430 passed | 1,430 passed | 1,430 passed |
| Development fixtures | All 23 passed, including the new `looksTest` (42 checks) for shaped controls, turned-off states, the modal and the search field | All 23 passed; `monitorTest` ran its 42 checks across two monitors | All 23 passed; `monitorTest` had one display and skipped its moves |
| `prepareRelease verifyRelease` | Candidate staged and verified | Passed | Not run |
| Both starter consumers (bundled JAR and unpacked Maven), Minecraft smoke | Passed | Passed | Not run |
| Release files in a clean production client | 5 of 5 passed | 5 of 5 passed, with the Mac-built files | Not run |
| Runtime, demo and sources JARs built on each machine | — | Byte-identical to the Mac's | Not built |
| Public API compared with the published 1.0.0-beta.4 jar (`javap -protected`) | No public or protected type or member removed; `UiShape` and `UiChoiceState` added | Same source | Same source |

The Pi 5 (8 GB, Raspberry Pi OS bookworm ARM64, labwc with Xwayland, a 1920x1080 virtual display at scale
1.0) ran Minecraft on its own GPU driver with no graphics workaround: OpenGL 4.3 core on Mesa 24.2 V3D 7.1;
Minecraft tried Vulkan first and turned the GPU down. It held 60 frames a second in the performance fixture.
Minecraft's bundled ARM64 OpenAL crashed in native code as the process exited on every run, after the
fixture had finished, so every run used Debian's OpenAL with
`JAVA_TOOL_OPTIONS=-Dorg.lwjgl.openal.libname=/usr/lib/aarch64-linux-gnu/libopenal.so.1`. PaneLib has no
sound code; a client without PaneLib was not run there to confirm it, so that is not proven.

The first Pi run, on `8e481a5`, found two problems that are fixed in this beta:

- Under X11 a window resize can land a frame late, so for one frame a page is laid out much smaller than
  it will be. A demo card's image box collapsed to nothing and `UiCanvas.image` threw, which crashed the
  game in `windowHudTest` and `exampleTest`. An image with no room now draws nothing.
- One unit test looked for a link's underline where the Mac's monospaced font puts it; it now follows the
  platform's font.

A Raspberry Pi is not a desktop PC: this says nothing about x86-64 Linux, desktop GPUs or native Wayland.

## 1.0.0-beta.6 (December 28, 2026)

| Check | Mac | Windows |
| --- | --- | --- |
| Library unit tests | 1,473 passed | 1,473 passed |
| Development fixtures | 21 passed | 18 passed |
| PaneOS performance, before and after the core and cache limits | No change beyond noise | Full repaint 16.7 ms before, 16.4 ms after |

Not run for this beta: the narrator fixture (it speaks aloud), the two-monitor fixture, and Linux. On Windows the
examples, player preview and input-method fixtures were left out too. Public names changed on purpose in this
beta; the [migration table](migrating-to-panelib.md) lists them.

Still to try by hand: moving between monitors with different DPI, a real IME keyboard, and listening to the narrator.
macOS and Linux desktop/GPU combinations also need their own recorded runs; an automated build or
Ubuntu Xvfb pass cannot substitute for them.

## 1.0.0-beta.5 branch: two monitors (November 16, 2026)

The `monitorTest` fixture (`-PmonitorTest`) logs every monitor's position, size and scale, opens the
looks gallery at 1440x810, moves the window wholly onto a second monitor, leaves it across the edge
between them and moves it back. After each move it checks the framebuffer and the window's scale,
that the screen's surface is drawn at the GUI area's full resolution and matches the framebuffer,
that every control in all five looks is on screen, and on Windows that the window is per-monitor DPI
aware, so Windows never stretches it. On the second monitor and across the edge it puts the real
cursor on a control with `glfwSetCursorPos` and checks the screen hovers it, then clicks a toggle,
a dropdown, an item in its menu and a checkbox through Minecraft's own mouse handler. The dropdown
menu and a toast, which have their own surfaces, are opened after a move. On Windows each screenshot
is paired with a copy of the same area of the real desktop.

The Windows 11 desktop above ran it at `d2de523` with two monitors side by side: Parsec's virtual
3440x1440 display (primary, 50 Hz as GLFW reports it) and a real 1920x1080 display at 60 Hz to its
right. **Both were at 100% display scale**: GLFW reported content scale 1.00 for each and Windows 96
DPI for each. So this run moved between monitors of different size and refresh rate, not different
scaling, and it finished as `complete PASS skipped=single-scale` with all 42 checks passed. No move
changed anything: the framebuffer stayed 1440x810, the GUI scale 3 and the surface 1440x810 at 1.125x,
and the screen did not repaint. The desktop copies matched the framebuffer screenshots pixel for pixel
on the second monitor and across the edge, apart from the window's rounded bottom corners; on the
primary monitor another app's window covered part of the copy, and the uncovered part matched.

Moving between monitors with **different** scaling has still not been run. What the code and the
150% run above show: on Windows, Minecraft does not ask GLFW to resize its window when the monitor's
scale changes, so the window keeps its pixel size and framebuffer and PaneLib keeps drawing at full
resolution; the Java 25 launcher used here declares per-monitor DPI awareness, so Windows does not
stretch the window either. The interface stays sharp on a 150% monitor but is not drawn larger there,
the same as vanilla Minecraft's own GUI. On macOS, moving between a Retina and a non-Retina display
changes the framebuffer; Minecraft then resizes the open screen, which repaints at the new resolution.
That path has not been run on two real monitors either.
