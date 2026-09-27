# camera — the silly mirror (SPEC §3) and the camera + My photos (SPEC §4)

One package holds two tiles, `MirrorApp` and `CameraApp`, which share the camera core.

## Files

| File | What |
| ---- | ---- |
| `CameraPreview.kt` | **The camera core.** A Camera2 preview in a `TextureView`, centre-cropped to fill the screen, with the lifecycle rules below. |
| `MirrorApp.kt` | The mirror: preview, `StampLayer` (stickers), `EffectBar` (8 buttons, each drawn as a 🙂 through its effect). |
| `CameraApp.kt` | The camera: preview, flash, `ShutterBar` (thumbnail, shutter, flip). It's also the `BackNavigator` for My photos. |
| `MyPhotosView.kt` | The photo viewer: pager plus thumbnail strip. |
| `PhotoStore.kt` | The album on disk (`filesDir/photos/`), plus JPEG saving and decoding on one background thread. |
| `CameraBits.kt` | `CameraSounds` (`res/raw/camera_*.wav`, from `tools/gen-camera-sounds`) and the `SleepingCamera` face. |
| `PreviewSizing.kt`, `Effects.kt`, `StampPool.kt`, `PhotoAlbum.kt` (+ `SaveGate`), `Pager.kt` | Pure models. JVM-tested. |

## Camera lifecycle (`CameraPreview`)

- **When the camera is open.** Only while the view is attached, its window is visible, it's
  `active`, and it hasn't been released.
  - Screen off hides the window, which closes the camera. Screen on reopens it.
  - The camera app sets `active = false` while My photos shows.
  - There are no shell hooks, and the `MiniApp` contract is unchanged here.
- **Threading.** Camera2 calls back on a private `HandlerThread`.
  - Every callback hops to the main thread through a main-looper `Handler`, not
    `View.post`, which can hang forever on a detached view.
  - A generation counter drops callbacks from a camera that has since been closed.
  - A late "opened" after release closes the device on the spot.
  - The thread quits 1.5 s after `release()`, so in-flight callbacks can still land.
- **Permission.** It never shows the CAMERA permission dialog. Without the grant, without a
  camera, or on any camera error it reports a state, and the mini-app shows the 😴📷
  `SleepingCamera`. The mirror's stickers and My photos still work.
- **Preview size.** It asks for the smallest size that covers the view by ≥75% with the
  closest shape, capped at 1920×1080. If nothing covers, it takes the biggest closest shape.
  - The system's texture transform handles sensor rotation. `PreviewSizing.cropScale`
    fixes the shape.
  - The mirror's shape effects (stretch, upside-down) multiply into the same matrix.
- **Front camera.** Camera2 mirrors the front preview itself, like a selfie view, so there's
  no extra flip. The mirror falls back to the rear camera when there's no front one; so does
  the camera app, in reverse.

## Mirror

- **Colour effects** are the `TextureView`'s layer paint with a `ColorMatrixColorFilter`, so
  the GPU applies them with no per-frame CPU work.
- **Stickers:**
  - Each fades out over 400 ms, 5 s after it lands. When nothing is animating, the layer
    sleeps until the next sticker's time is up (`StampPool.nextFade`) instead of redrawing
    every frame.
  - Up to 12 show at once. The oldest fades early when the 13th lands, and 4 extra slots
    hold the fading ones.
  - A tap within about half a sticker of an existing one jiggles it instead of adding one.
  - Stickers pick at random, never the same one twice in a row.

## Camera and My photos

- **The photo is `TextureView.getBitmap()`**, i.e. exactly what was on screen, including the
  crop, at view resolution (1080×1920 on the reference phone). It's saved as JPEG at quality
  85, via a `.tmp` file and a rename.
- **Shutter.** It fires on touch-down with a flash, a sound and a haptic every time. Saves go
  through `SaveGate` (at most one per 400 ms), so mashing saves about 2.5 photos a second at
  most.
- **Album cap.** The newest 60 are kept, and each save deletes any beyond that. There's no
  delete UI. `tools/pull-photos` copies them to the computer, into `~/Pictures/Tinyphone` by
  default, incrementally.
- **Photo names** are `IMG_<13-digit millis>_<nn>.jpg`, so text order is time order. `nn`
  separates photos taken in the same millisecond.
- **My photos.**
  - Newest first. Only the current photo and its neighbours are decoded at full size (RGB_565,
    downsampled to the screen). Thumbnails decode once per visit, one after another.
  - A swipe settles on the nearest photo, or one photo in the flick's direction, never more
    than one away from where it started.
  - A tap on the photo gives it a little bounce and a pop.
  - The strip keeps the current thumbnail centred and outlined. Tapping a thumbnail jumps
    to it.
  - An empty album shows 📷, and tapping it goes back to the camera.

## Checked on the API 29 emulator

The emulator has an emulated rear camera and no front one.

- Without permission: the sleeping face shows, stickers work, and nothing crashes.
- With permission: a live preview, colour and upside-down effects, and the mirror falling
  back to the rear camera.
- The shutter, flash, fly-in and thumbnail all work, and the saved photo matches the screen.
- Mashing 20 taps saved 2 photos. 62 more saves kept the album at exactly 60, with no temp
  files left.
- My photos: swipe, strip, and ◀ back to the camera.
- Screen off and on brings the preview back. The camera service logs a disconnect after
  leaving.
- Memory stayed bounded flipping through all 60 photos both ways (82 → 93 → 85 MB PSS).
- `tools/pull-photos` copied 60 photos, then 0 on a second run.

## Still to check on the phone

- The real front camera's orientation and mirroring, in both the mirror and saved selfies.
- Frame rate with effects on old hardware.
- Behaviour on a LEGACY-level camera HAL.
- Shutter latency, since `getBitmap` runs on the UI thread.
- Photo quality from preview frames.
- Decode speed.
