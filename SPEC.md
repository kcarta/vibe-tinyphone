# Tinyphone — spec

The working doc for **open** work: the constraints that bind anything new, the items
argued out but not yet built, and a one-line ledger of what has shipped.

Everything already built is documented where it lives — the code and each app's
`NOTES.md`. This file keeps no design text for shipped work; the full sections are in git
history, and the ledger keeps every `§n` number resolvable for code comments that cite it.

**How to use it:** write a section here before building — what it is, why, the design, the
acceptance criteria, and the test split (JVM simulation vs. what only the phone can
answer) — and get it accepted. Once it ships and is verified, collapse it to a ledger row
and make sure anything durable landed in the app's `NOTES.md`.

---

## Global design constraints

These bind every section below and any future feature:

1. **House engineering rules hold.** No runtime dependencies, no network, `minSdk 26`
   with newer APIs behind `SDK_INT` checks. New logic is extracted as pure Kotlin and
   simulated in JVM tests (the `ExitGesture` / `LauncherGrid` pattern); only feel is
   validated on the phone.
2. **Old hardware is the budget.** Fixed pools and allocation-free frame paths; nothing
   that assumes a recent GPU, a big heap, or a recent emoji font.

The audience is one toddler (about 2) who can't read yet. These bind every mini-app:

3. **Every touch answers at once.** A visible change plus a sound or haptic within ~100 ms
   of touch-*down*, not on release. No dead zones and no "nothing happened" moments. The
   one exception is a surface that scrolls: it highlights on touch-down but commits on
   release, so that a drag can scroll instead of typing. Real keyboards do the same.
4. **Open-ended play only.** No goals, scores, failing, timers, text to read, or menus
   inside a mini-app. Any depth beyond one screen needs a strong reason, and it uses the
   shell's `BackNavigator`.
5. **Look like the real thing.** Most of the appeal is doing what the grown-ups do with
   *their* phone. Where a mini-app imitates something real (a keyboard, a camera, a call),
   copy the real one's look and feel instead of drawing a cartoon of it.
6. **Mashing is the normal input.** Palms, several fingers at once and rapid-fire taps are
   expected, not noise to filter out. Targets are generous, and a gap between targets maps
   to the nearest one. Every effect uses a fixed pool, so mashing can't pile up work.
7. **Keep it gentle and bounded.** No sudden loud sounds or harsh flashes. Anything a
   mini-app keeps on the phone (e.g. photos) is capped.
8. **Mind the shell's corners.** The 🏠 button covers the top-left (16 + 56 dp), so nothing
   a child aims at sits under it. The exit gesture's 96 dp corner boxes only observe
   touches, so content may live there. Still, a mini-app that invites a long hold in a
   corner makes accidental quit dialogs more likely.
9. **Personal and copyrighted media is side-loaded, never committed.** This is the same
   pattern as Tinypad. The media lives in a gitignored `content/<type>/` folder (only
   `content/README.md` is tracked). A `tools/sync-<type>` script pushes it over adb
   (`adb push --sync`) into the shell's app-private storage, and the mini-app rescans on
   every entry. That takes no rebuild, and a missing or empty folder is a normal state,
   not an error.

---

## In flight

**Status (§2–§4):** built on 2026-09-27 and verified on the API 29 emulator (`apps/busyboard/`
and `apps/camera/`, see their NOTES.md). Each collapses to a ledger row once its phone-only
checks pass on the real phone.

### §2 Busy board

**What.** One screen that looks like a real wooden busy board, with seven big, chunky
controls. Each one clicks, snaps, rolls or opens with a sound and a haptic, and two hands
can work two controls at once.

**Why.** It's pure cause and effect, which is what toddlers love about physical busy
boards. It needs no permissions and is all plain drawing.

**Revision (2026-09-27, after the first build).** The first build crowded twelve controls
onto a 3 × 5 grid, and the controls came out too small for toddler fingers.
- **Cut** the slide bolt, the bell, the spinner wheel and the colour button.
- **Cut the phone keypad as well.** Keys big enough for a toddler (~56 dp) need a panel
  about 240 dp tall, which is over a third of the board, and would shrink everything else
  back down.
- **Enlarged** the seven controls that remain, the switch and the knob most of all.

**Design.**

- *The board.* A warm wood background (a drawn gradient with a few grain lines, no
  bitmaps) below the 88 dp top band. There are four rows, each split evenly across the
  width. The two tall rows get about 200 dp each and the two short rows about 107 dp each:

  ```
  [ switch  ] [  knob   ]    tall row
  [      slider         ]    short row
  [zipper][ door ][roller]   tall row
  [      abacus         ]    short row
  ```

  Every panel is at least 100 dp on its short side, and the switch and the knob are the
  biggest, at about 200 dp square. Each panel is a slightly raised plate with a screw in
  each corner, like the real thing.
- *The seven controls.* All of them answer on touch-down. The ones you drag also answer
  continuously.
  1. **Light switch and bulb.** A wall rocker switch with a bulb above it. Touching the
     switch flips it with a chunky click, and the bulb glows warm or goes dark.
  2. **Knob.** A ridged dial with a pointer, turned by dragging around its centre. It
     has 12 detents, and each one crossed plays a ratchet tick and lights the matching
     dot in a ring of 12 around it. It turns forever in both directions.
  3. **Xylophone slider.** A knob on a track over 5 coloured bars. Crossing a bar plays
     its note (pentatonic: C D E G A). On release the knob snaps to the nearest bar.
     Tapping the track jumps the knob there and plays that note.
  4. **Zipper.** A vertical zipper with a pull. Dragging the pull down unzips it, with
     the teeth parting above the pull; dragging it up zips it closed. Every tooth passed
     plays a tiny ratchet tick, so a fast pull goes "zzzip".
  5. **Peekaboo door.** A little hinged door with a knob. A tap swings it open with a
     creak and a pop to show an animal behind it. Another tap closes it with a clunk.
     Each opening shows the next animal from a shuffled set (🐶 🐱 🐰 🐻 🐸 🐵 🐷 🦁 🐮
     🐔 🐟 🦉), with no repeats until all have been seen.
  6. **Picture roller.** A drum in a window, like a slot-machine reel, showing one
     picture at a time (🍎 🚗 🐶 🌙 ⭐ 🎈 🐟 🌈). Flicking it up or down rolls it. It
     ticks for each picture passing and lands squarely on one.
  7. **Abacus.** A rod with five coloured beads. Flicking a bead sends it sliding. Beads
     bump each other and the ends with a wooden clack, keep sliding a little, then
     settle.
- *Bare wood.* A tap on the board between panels knocks and ripples, so no touch is dead.
- *Multi-touch.* Each control is its own child view, so the framework's event splitting
  gives each finger its own control.
- *Sound.* Synthesized WAVs in `res/raw` from `tools/gen-busyboard-sounds`: the switch
  click, the tick, 5 xylophone notes, the creak, the pop, the clunk, the bead clack and the
  wood knock. They play through one `SoundPool` per entry, released in `stop()`. Every
  action also gets a haptic.
- *State.* None. Every entry starts with the light off, the door closed, the zipper
  zipped and the knob at zero.

**Performance.** Gradients and shaders are built on size change. A control redraws only
while it's moving or animating. The roller and abacus physics step once per frame
without allocating.

**Acceptance.**

1. A Busy board tile opens seven controls on the board, all below the top band, sized as
   laid out above.
2. Every control answers on touch-down with a sound, a haptic and a visible change.
3. The knob ticks exactly once per detent crossed, in either direction.
4. The slider plays each note it crosses, even on a fast drag, and snaps to a bar on
   release.
5. The zipper ticks per tooth in both directions.
6. The door shows a new animal each time it opens.
7. The roller lands squarely on a picture.
8. The abacus beads clack and settle.
9. Two fingers can work two different controls at once.
10. Leaving and re-entering resets everything, and `stop()` releases the `SoundPool`.
11. The two-corner exit still works.

**Test split.**

- *JVM:*
  - **`BoardLayout`:** the seven panels don't overlap, fill the reference phone below
    the top band, and none sits under the 🏠 button. Every panel is ≥ 100 dp on its
    short side, and the switch and knob are ≥ 190 dp and the biggest.
  - **`Knob`:** the angle from drag points, including wrapping past ±180°. Detent
    crossings are counted in both directions, and a finger jittering on a detent edge
    doesn't double-tick (hysteresis).
  - **`Slider`:** position to bar, every bar crossed during one big jump reported in
    order, and the snap target.
  - **Roller (`Flywheel`):** a flick rolls it and it always stops exactly on a picture,
    reporting one tick per picture passed, even at high speed.
  - **`Abacus`:** beads never overlap or leave the rod, a flicked bead pushes the ones
    in its way, clacks are reported once per contact, and everything comes to rest.
  - **Door animals:** no repeat until every animal has been shown.
- *Phone only:* how each control feels, sound levels, haptics, and how smoothly the roller
  and abacus move.

### §3 Silly mirror

**What.** The front camera as a full-screen mirror. Along the bottom is a row of effect
buttons, and tapping the mirror drops emoji stamps wherever the finger lands.

**Why.** Toddlers love their own faces, and the camera is already a favourite. This is
the first mini-app that uses the camera, so it also builds the camera core that §4
reuses.

**Design.**

- *Preview.*
  - Camera2 with the front camera, or the rear one if there's no front camera.
  - The preview shows in a `TextureView` that fills the screen (centre-crop, so nothing
    is squashed) and is flipped left-to-right so it behaves like a real mirror.
  - The preview size is the smallest supported size that covers the view with the
    closest shape, to spare old hardware (constraint 2).
- *Effects.* A bottom row of 8 round buttons, each drawn as a small picture of its
  effect: normal, black & white, sepia, negative, pink, upside-down 🙃, tall and wide.
  - The colour effects are a `ColorMatrix` set as the `TextureView`'s layer paint, so the
    GPU does them and there's no per-frame CPU work.
  - Upside-down, tall and wide are the `TextureView`'s transform matrix: a funhouse
    mirror for free.
  - A tap switches the effect instantly with a pop sound, and the current button gets a
    ring.
- *Stamps.* A tap on the mirror drops a big emoji at the finger from a shuffled set (⭐ ❤️
  🌈 👑 🎩 😎 🌸 🦋 🎈 🐶 🐱 🦄 ✨ 🍭), popping in with a springy overshoot.
  - Each stamp fades out 5 seconds after it lands.
  - At most 12 stamps show at once. The oldest fades out early when the 13th lands.
  - Tapping an existing stamp makes it jiggle instead of dropping a new one.
  - Stamps are stickers on the glass: they don't follow the face.
- *No shutter.* The mirror is only a mirror. Taking photos is §4's job, and §4 can use
  the front camera too.
- *Camera lifecycle.*
  - The camera opens when the view is showing. It closes in `stop()` and whenever the
    window stops being visible (screen off), and it reopens when the window is visible
    again.
  - All camera work runs on one background thread owned by the instance.
  - This keeps the `MiniApp` contract unchanged, with no pause or resume hooks.
- *Permission.*
  - `CAMERA` is declared in the manifest. It's a hardware permission, which the
    invariants allow.
  - The app never shows the system permission dialog, because a toddler would tap either
    button. Instead it's granted once at setup with
    `adb shell pm grant dev.kriscarta.vibe.tinyphone.shell android.permission.CAMERA`,
    documented in the README. Reinstalling with `installDebug` keeps the grant.
  - Without the grant, or on a phone with no camera, the mirror shows a sleeping camera
    (😴 📷) and stamps still work on a plain background.
- *One package, two tiles.* §3 and §4 share `apps/camera/` as two `MiniApp` objects
  sharing the camera core (open and close, preview sizing and transform, lifecycle), with
  one NOTES.md.

**Acceptance.**

1. A Silly mirror tile opens a mirrored front preview that fills the screen, undistorted.
2. Each effect button switches instantly, and "normal" goes back to plain.
3. Taps drop stamps, which fade out after 5 s, with at most 12 showing. Tapping a stamp
   jiggles it.
4. After screen off and on, and after leaving and re-entering, the preview comes back.
   After leaving, the camera is closed (the privacy indicator is off).
5. Without the permission there's a sleeping camera, no crash, and stamps still work.
6. The two-corner exit still works.

**Test split.**

- *JVM:*
  - **`PreviewSizing`:** picking a preview size from a list for a given view size, the
    centre-crop scale, and the mirror and sensor-rotation maths, all as plain float
    matrices.
  - **`Effects`:** "normal" is the identity matrix, negative swaps black and white, and
    black & white gives equal channels.
  - **Stamp pool:** the 5-second fade, the cap, and recycling of the oldest.
- *Phone only:* the front camera's real orientation and mirroring, frame rate with
  effects on old hardware, recovery after screen off and on, and behaviour on a
  basic (LEGACY-level) camera.

### §4 Camera + My photos

**What.** A camera that looks like the iPhone's: a full-screen preview, a big white
shutter, a flip button, and the last photo's thumbnail in the corner. Tapping the
thumbnail opens My photos, a full-screen viewer that swipes through the toddler's own
pictures.

**Why.** The camera is the other thing the toddler already loves on a grown-up's phone,
and looking at their own photos afterwards is half the fun.

**Design.**

- *Camera screen.* It uses the rear camera by default and fills the screen using §3's
  camera core. A black bottom bar holds the last photo's thumbnail on the left, the
  shutter ring in the middle and the flip-camera button on the right. The front camera
  is mirrored, as in §3.
- *Taking a photo.* The shutter fires on touch-down: a white flash, a shutter sound, a
  haptic, and a small copy of the picture flying into the thumbnail corner.
  - The photo is the frame on screen (`TextureView.getBitmap()`, at screen resolution),
    not a full-resolution still. That makes it instant and makes it work the same on
    every camera, including basic old ones.
  - It's saved as JPEG (about quality 85) on the background thread.
  - Mashing the shutter flashes every time but saves at most one photo every ~400 ms,
    so a burst doesn't wipe out the album.
- *Storage.* Photos go in `filesDir/photos/`, which is private to the app.
  - Files are named by timestamp, so name order is time order.
  - The album keeps the newest 60 (constraint 7). Each save deletes the oldest photo
    beyond that.
  - There's no delete button for the toddler.
  - A parent copies the photos off with a new `tools/pull-photos`, which uses adb
    `run-as` on the debug build.
- *My photos.* The thumbnail opens a viewer as a `BackNavigator` level: the corner button
  turns ◀ and goes back to the camera.
  - It opens on the newest photo, full screen and fitted, on black.
  - Swiping sideways moves to the next or previous photo with a snap.
  - A strip of small thumbnails runs along the bottom. Tapping one jumps to it, and the
    current one is outlined.
  - An empty album shows a big 📷, and tapping it goes back to the camera.
- *Decoding.* All decoding happens on the background thread, never the UI thread.
  - Full photos are decoded scaled down to the screen, in RGB_565. Only the current
    photo and its two neighbours are kept in memory.
  - Thumbnails are decoded tiny and cached for the visit.
- *Contract change.* This is the first mini-app whose data outlives a visit. `MiniApp`
  currently says mini-apps hold no persisted state. That changes to: nothing in memory
  carries between visits, but a mini-app may keep a bounded set of files in its own
  folder of the app's private storage and re-read them on each `start()`. CLAUDE.md and
  the README change to match.
- *Permission.* The same `CAMERA` grant and sleeping-camera fallback as §3. My photos
  still works without the camera.

**Acceptance.**

1. A Camera tile opens a preview that fills the screen, undistorted. Flip swaps between
   the rear and front cameras, and the front one is mirrored.
2. The shutter answers on touch-down with the flash, sound and haptic, the thumbnail
   updates, and the photo is on disk.
3. When mashing, every press flashes, saves are rate-limited, and the album never holds
   more than 60 (the oldest go first).
4. The thumbnail opens My photos on the newest picture. Swiping moves between photos with
   a snap, and tapping the strip jumps. ◀ goes back to the camera, and 🏠 from the camera
   leaves.
5. Photos survive leaving, re-entering and restarting the app. `tools/pull-photos` copies
   them to the computer.
6. Screen off and on keeps working. Nothing crashes without the permission or a camera.
7. Memory stays flat while flipping through all 60 photos.

**Test split.**

- *JVM:*
  - **`PhotoAlbum`:** naming and order, and picking which files to delete to keep 60,
    including photos taken in the same millisecond.
  - **Save rate limit.**
  - **`Pager`:** the snap target from the current offset and fling speed, stopping at
    both ends.
  - **Decode window:** which photos to hold and which to drop as the pager moves.
  - **Thumbnail strip geometry:** photo number ↔ position, and scrolling to keep the
    current one visible.
- *Phone only:* shutter speed, the quality of photos taken from the preview, decode speed
  on old hardware, and whether saved photos come out the right way round from both
  cameras.

---

## Pinned — ideas for later (not yet designed, not accepted)

Each gets a full numbered section before any work starts. The notes below only record
what's known to matter.

- **Pretend phone calls.** A dial pad rings, then "Grandma" answers with her photo and a
  clip recorded ahead of time. It's all local media, with no network. The family photos
  and voices are side-loaded through `content/` and `tools/sync-*` (constraint 9).
- **Tilt marbles.** Balls roll with the accelerometer (no permission), clack off the
  walls, and bump with a haptic. The physics is pure Kotlin, so it can be simulated on the
  JVM. The shell's portrait lock is fine here.
- **NFC character cards.** Tapping an NFC card or sticker on the phone shows that card's
  character (Ponyo, Totoro, WALL-E…) with a sound. Known so far:
  - Check that the phone has NFC.
  - The `NFC` permission is install-time and hardware-only, so it's fine.
  - Use `NfcAdapter.enableReaderMode` (API 19) so the OS doesn't route tags elsewhere
    while playing. It is per-`Activity`, though, so it's either kiosk plumbing in
    `MainActivity` or a new optional capability like `BackNavigator`. It must not become a
    mini-app casting its `Context`.
  - Cards map by tag UID. The character art and the UID → character mapping are
    side-loaded through `content/` and `tools/sync-*` (constraint 9).

---

## Shipped ledger

| §   | What | Where it's documented now |
| --- | ---- | ------------------------- |
| §1  | Keyboard — the emoji typewriter | `shell/.../apps/keyboard/NOTES.md` |
