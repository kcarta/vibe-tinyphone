# CLAUDE.md

Guidance for working in this repo. Read `README.md` first for the full picture.

## What this is

One offline kiosk **shell** app for a dedicated legacy Android phone, plus a device-owner
companion. The shell opens to a launcher grid; each tile enters a focused **mini-app**.
Not a store app — built locally and sideloaded onto your own device.

Sibling of Tinypad (the same frame for a tablet). The frames started identical; the
mini-apps are unrelated. Nothing is shared between the two repos — port a frame fix by
hand if it applies to both.

## Modules

- `shell/` — the kiosk app (`dev.kriscarta.vibe.tinyphone.shell`). Everything the child sees.
- `owner/` — "Tinyphone Owner" (`dev.kriscarta.vibe.tinyphone.owner`). Device owner; silent,
  escape-proof lock task. Rarely touched.
- `tools/` — dev-machine scripts (Python): generators for committed assets (emoji roster,
  synthesized sounds) and `pull-photos`. Never run by the app.

## Shell layout

```
shell/src/main/java/dev/kriscarta/vibe/tinyphone/shell/
  MainActivity.kt   # kiosk plumbing + launcher/mini-app swapping + corner button + exit gesture + SDK_INT branches
  MiniApp.kt        # the mini-app contract (title, tile look, start() -> Instance{view, stop()}) + optional BackNavigator capability
  Registry.kt       # APPS list — the only place mini-apps are wired in
  LauncherView.kt   # the launcher grid of tiles
  LauncherGrid.kt   # pure column-fit math for the grid (JVM-tested)
  ExitGesture.kt    # pure corner geometry for the parent exit (JVM-tested)
  apps/<name>/      # one package per mini-app; see each app's NOTES.md
```

Mini-apps are Kotlin `object`s implementing `MiniApp`. **Nothing in memory carries between
visits**: entering calls `start()`, leaving calls `Instance.stop()` and drops it. A mini-app
may keep a bounded set of files in its own folder of the app's private storage, re-read on
each `start()` (only the camera's photo album does). All kiosk concerns live in
`MainActivity` only — a mini-app is just a `View` plus a teardown hook. To add one:
new `apps/<name>/` package + one line in `Registry.APPS`.

## Build & verify

Run from this directory (the project root):

```sh
./gradlew clean assembleDebug lint     # both modules
./gradlew :shell:testDebugUnitTest     # JVM unit tests (fast, no device)
./gradlew :shell:installDebug          # onto a connected device/emulator
```

The build JVM is pinned to Java 21 by `gradle/gradle-daemon-jvm.properties`. `./gradlew`
still needs *a* JDK on PATH to launch — set `JAVA_HOME` once (see README). Gradle 8.13 /
AGP 8.13.2. Lint warnings are OK; errors fail the build. For a lint error that's a
Play-Store-policy check irrelevant to a sideloaded personal app, suppress it narrowly with
`tools:ignore` plus a comment (see `owner/src/main/AndroidManifest.xml`).

**Tests** live in `shell/src/test/` and run on the plain JVM. The pattern: kiosk and
mini-app *logic* is extracted into plain Kotlin (no `android.*` imports beyond data-only
types) and simulated deterministically — exit-gesture geometry, launcher grid fit. Prefer
extending these simulations over screenshot comparison. What genuinely needs hardware
(pinning, audio, touch feel, emoji rendering) is checked by hand on the phone.

The first target phone runs Android 10 (API 29). The frame's legacy branches (API < 30
immersive flags, API < 33 Back) only run on a device or emulator at that level — an API 35
emulator exercises the modern branches only. A matching emulator: API 29 `google_apis`
image with avdmanager's `pixel` profile (1080×1920 @ 420dpi). `adb shell input` can't
multi-touch, so drive the two-corner exit with raw events after `adb root` — protocol-B
`sendevent` to the touchscreen node (`getevent -pl`; coordinates scaled to 0–32767):
slot/tracking-id/x/y per finger, hold ≥3s, then tracking-id -1 to lift.

## Invariants (don't break these)

- **No network permissions, ever.** No `INTERNET` is the offline guarantee. Hardware
  permissions (e.g. `CAMERA`) are allowed if a mini-app truly needs one — granted once over
  adb at setup, never via the in-app permission dialog.
- **No runtime dependencies.** Raw framework; `Activity`, not AppCompat. Nothing but
  `testImplementation` (test-only, never in the APK) may appear in `dependencies {}`.
- **`minSdk = 26`.** Any API newer than 26 goes behind `Build.VERSION.SDK_INT` with the
  legacy spelling in the `else`; lint's `NewApi` is an error, so an unguarded call fails the
  build. Keep the shell's own branches in `MainActivity`'s kiosk plumbing. Use
  `Build.VERSION_CODES` names (`R`, `TIRAMISU`), not bare numbers.
- **The diagonal-corner exit gesture in `MainActivity` must keep working** regardless of
  what a mini-app draws — hold two opposite corners 3s → confirm → quit. It's the only way
  off the pinned phone.
- **Portrait.** The shell activity is locked portrait; the launcher's grid fit and the
  corner-box size assume a phone held upright.

## Per-app notes

Each mini-app package has a `NOTES.md` with its specifics. Read the relevant one before
changing an app. **How a feature works today is documented there and in the code — never
in `SPEC.md`.**

## SPEC.md

Design doc for **open** work only: the global design constraints, the items still
unbuilt, and a one-line ledger of what shipped (which keeps `SPEC §n` citations in code
comments resolvable). Nothing in it describes shipped behavior.

Kris wants a section written and **accepted before it is implemented** — an observation or
a sketch is not a change order. Write the section, get the go-ahead, build it, then collapse
it to a ledger row and make sure anything durable landed in the app's `NOTES.md`.
