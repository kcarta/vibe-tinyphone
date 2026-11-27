*Disclaimer: heavily vibe-coded - hence the inclusion of "vibe" in the package name*

# Tinyphone

Fully-offline kiosk app for an old Android phone — anything on Android 8.0 (API 26) or newer. Build it and sideload it onto your own device.
The app is a **shell**: it opens to a launcher grid, and each tile enters a focused mini-app.
The shell can be locked down so a child can't escape it; getting back to the launcher from a mini-app is one tap.

Two Gradle modules:

- **`shell/`** — the kiosk app. Hosts every mini-app in one APK, one package.
- **`owner/`** — an optional device-owner companion. Installed once; makes the shell's lockdown silent and escape-proof (see "Optional: escape-proof lockdown").

## Apps

Mini-apps live under `shell/src/main/java/dev/kriscarta/vibe/tinyphone/shell/apps/` and are listed in `Registry.kt`:

| Mini-app   | What it is                                                                                  |
| ---------- | ------------------------------------------------------------------------------------------- |
| `keyboard` | Emoji typewriter: a realistic phone keyboard (letters, 123, ~1,200 scrolling emoji) typing into a big page. |
| `busyboard` | Busy board: seven big, chunky controls on a wooden board — light switch, knob, xylophone slider, zipper, peekaboo door, picture roller, abacus. |
| `camera` | Two tiles. **Silly mirror**: the front camera as a mirror, with funhouse effects and emoji stickers. **Camera**: an iPhone-style camera whose thumbnail opens **My photos**. Needs the camera permission (see setup). |

Dev-machine scripts in `tools/` (Python 3) regenerate committed assets — `gen-emoji-roster`, `gen-keyboard-sounds`, `gen-busyboard-sounds`, `gen-camera-sounds` — and `pull-photos` copies the toddler's photos off the phone (below).

## How the lockdown works

The shell calls `startLockTask()` on resume. What that does depends on the phone:

- **Out of the box:** ordinary Android screen pinning — the OS asks for confirmation when the shell opens, and the system unpin gesture (hold Back + Overview, or the gesture-nav equivalent) gets out. Enough to keep a small child inside the app; not proof against a determined one.
- **With the optional owner app active:** the shell opens pinned with **no dialog and no toast**. Home, Recents, Back, gesture nav, and the notification shade are all dead. See "Optional: escape-proof lockdown" below.

### Two ways out

- **Parent → quit the shell:** hold **two opposite corners** (top-left + bottom-right, or top-right + bottom-left) for **3 seconds** to get a confirmation; OK quits the app. A two-thumb grip along one edge never triggers it (it needs a diagonal pair held).
- **Child → back to launcher:** a translucent corner button, top-left, visible only inside a mini-app. It's 🏠 at the mini-app's own root (tap → back to the grid); in a mini-app with internal levels it's ◀ and pops one level at a time, becoming 🏠 at the top.

Power and volume buttons still work; screen-off returns straight into the shell.

Nothing in memory carries between visits — every entry starts fresh and leaving tears everything down. The one thing that lasts is the Camera's photo album (the newest 60, in the shell's private storage).

## Device setup

1. `./gradlew :shell:installDebug` with the phone connected (USB debugging on). That's the whole install — the shell runs with plain screen pinning.
2. If the pin confirmation never appears, turn screen pinning on: Settings → Security → Advanced → **Screen pinning** (the exact path varies by Android version and manufacturer).
3. On Android 10+, switch to **gesture navigation** so an edge swipe can't reveal the 3-button nav bar inside the kiosk (Settings → System → Gestures → System navigation, or):

   ```sh
   adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural
   ```

4. Consider airplane mode (or no SIM): the app needs no network, and it keeps calls from interrupting play.
5. Grant the camera once, for the Silly mirror and the Camera. The app never shows the permission dialog itself (a toddler would answer it); without the grant both show a sleeping camera. Reinstalls with `installDebug` keep the grant.

   ```sh
   adb shell pm grant dev.kriscarta.vibe.tinyphone.shell android.permission.CAMERA
   ```

### The toddler's photos

The Camera keeps the newest **60** photos in the shell's private storage — older ones are deleted as new ones arrive, and there's no delete button for the child. Copy them off whenever you like (only new ones are copied; the phone is untouched):

```sh
tools/pull-photos                  # into ~/Pictures/Tinyphone
tools/pull-photos ~/some/folder
```

It reads the album with `adb run-as`, so it needs the debug build (the one `installDebug` puts on).

### Optional: escape-proof lockdown

Install the `owner/` module as the **device owner** to make the lockdown silent and escape-proof. Because everything the child touches is one package, this is a once-ever step — new mini-apps never need it redone.

1. The phone must have **no accounts** (Google or otherwise) — remove them in Settings if present.
2. `./gradlew :owner:installDebug`
3. `adb shell dpm set-device-owner dev.kriscarta.vibe.tinyphone.owner/.AdminReceiver`
4. Open the owner app (labeled "Tinyphone Owner") on the phone — it should say "Device owner active" and list `dev.kriscarta.vibe.tinyphone.shell`.

To undo later: the "Release device owner" button in the owner app (or factory reset, if the app is ever lost).

## Creating a new mini-app

No new module, no new APK, no lockdown changes. Just:

1. Add a package under `shell/src/main/java/dev/kriscarta/vibe/tinyphone/shell/apps/<name>/`.
2. Implement `MiniApp` (see `MiniApp.kt`) as a Kotlin `object`: give it a title, tile emoji, tile color, and a `start(context)` that returns an `Instance` (a `View` plus a `stop()` that releases whatever the view holds — audio, TTS, threads).
3. Add it to the `APPS` list in `Registry.kt`.
4. `./gradlew :shell:installDebug`.

The shell handles the launcher tile, the kiosk plumbing, the home button, and the fresh-start-on-every-entry lifecycle. A mini-app never touches any of that.

Two things to know about old phones:

- **APIs:** anything newer than API 26 must sit behind a `Build.VERSION.SDK_INT` check. Lint enforces this — `./gradlew lint` fails the build on an unguarded call.
- **Emoji:** the system emoji font is as old as the phone's Android version (Android 10 ships Emoji 12.0, 2019). A newer emoji renders as an empty box, so check tile and in-app emoji on the device.

## Build & run

```sh
./gradlew :shell:installDebug     # build + install the shell
./gradlew installDebug            # build + install both modules
./gradlew lint                    # Android Lint (errors fail the build)
./gradlew :shell:testDebugUnitTest  # JVM unit tests, no device needed
```

Gradle 9.4.1 (wrapper checked in) / AGP 9.2.1 / Kotlin 2.2.10, `minSdk = 26`, `targetSdk = compileSdk = 35`. `local.properties` (git-ignored) must point at your Android SDK: `sdk.dir=/path/to/Android/sdk`. Android Studio generates it on first open.

### The JVM

`gradle/gradle-daemon-jvm.properties` pins the **build** JVM to Java 21. Android Studio honors it with no setup. On the command line, `./gradlew` (or `gradlew.bat`) needs *a* JDK just to launch — point `JAVA_HOME` at Android Studio's bundled one once and forget it:

- **macOS**: `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` in `~/.zshrc`.
- **Windows**: set `JAVA_HOME` to `C:\Program Files\Android\Android Studio\jbr` (System Properties → Environment Variables, or `setx JAVA_HOME "..."` once).

## Invariants

- **Offline is enforced by the manifest.** The shell declares **no network permissions**, ever — without `INTERNET` the OS forbids networking entirely. A mini-app may need a *hardware* permission (e.g. `CAMERA`); that's allowed. Network permissions are not.
- **No dependencies.** Raw Android framework only; `MainActivity` extends `android.app.Activity`, not AppCompat. Nothing but test-only libraries in `dependencies {}`.
- **`minSdk = 26`.** Newer APIs go behind `SDK_INT` checks; the shell's own version branches live in `MainActivity`'s kiosk plumbing.
- **The exit gesture stays.** Whatever a mini-app draws in the corners, `dispatchTouchEvent` in the shell's `MainActivity` must keep observing the diagonal-corner hold — it is the only escape on the pinned phone.
