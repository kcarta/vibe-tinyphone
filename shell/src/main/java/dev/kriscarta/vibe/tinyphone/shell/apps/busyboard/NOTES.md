# busyboard — the busy board (SPEC §2)

Seven big, chunky controls on a wooden board.

## Layout

`BoardLayout` stacks four rows below the 88 dp top band, each split evenly across the
width. Row heights are weighted 3 : 1.6 : 3 : 1.6, which comes to about 200 / 107 / 200 /
107 dp on the reference phone:

```
[ switch  ] [  knob   ]
[      slider         ]
[zipper][ door ][roller]
[      abacus         ]
```

Every panel is at least 100 dp on its short side. The switch and the knob are the biggest,
at about 200 dp square. `BoardLayoutTest` checks both.

The first build had twelve controls on a 3 × 5 grid, and they were too small for toddler
fingers. The slide bolt, bell, spinner wheel, colour button and phone keypad were cut.
Keypad keys big enough for a toddler would need about 240 dp of height; SPEC §2 has the
reasoning.

## Files

| File | What |
| ---- | ---- |
| `BusyBoardApp.kt` | The `MiniApp` object and `BusyBoardView`, the wood plus the layout. A tap on bare wood knocks and ripples, so no touch is dead. |
| `BoardControl.kt` | Base view for every control: the plate, the screws, the face rect, and haptic and frame-timing helpers. |
| `BoardKit.kt` | One `SoundPool` (`res/raw/busy_*.wav`, from `tools/gen-busyboard-sounds`), released in `stop()`. |
| `PressControls.kt` | Light switch and bulb, peekaboo door. |
| `SlideControls.kt` | Xylophone slider, zipper. |
| `SpinControls.kt` | Knob, picture roller, abacus. |
| `BoardLayout.kt`, `Detents.kt`, `Rotation.kt`, `Flywheel.kt`, `Abacus.kt`, `Shuffle.kt` | Pure models. JVM-tested. |

## Behaviour

- **Each control is its own child view.** Framework event splitting gives every finger its
  own control. The switch and the door treat each new finger as a press. Drag controls
  follow the first finger to land and ignore the rest.
- **Detents** (knob, slider, zipper) use hysteresis of 0.15–0.2 of a detent, so a finger
  resting on a boundary doesn't chatter.
  - The slider replays every bar it crossed, in order, so a fast swipe plays a glissando.
  - The zipper has 18 teeth running the full height of its panel. The pull's tab tucks
    away when it's pulled all the way down. It plays one tick per move event, louder the
    more teeth it crossed, so a big jump doesn't pile up sounds.
- **Flicks** (roller, abacus) take their speed from a smoothed finger velocity.
  - The lift position counts as a final move, so a very quick flick still moves.
  - A finger that stopped for more than 80 ms before lifting doesn't fling.
- **The roller** is a snapping `Flywheel`: once it's slower than 1.5 pictures/s it eases onto
  the next picture in its direction and stops exactly there. `Flywheel` also has a
  coast-to-a-stop mode without snapping, which is unused since the spinner was cut.
- **The abacus** units are bead widths: 5 beads on a 9-bead rod.
  - Contacts trade momentum with restitution 0.55.
  - Only contacts faster than 0.6 beads/s clack, so gentle nudges are silent.
  - A held bead pushes its neighbours, clamped so the others always fit.
- **The door** shuffles its animals: no repeat until all 12 have shown, and never the same
  one twice in a row. Tapping mid-swing reverses the swing from where it is. It creaks on
  opening, pops when fully open, and clunks when shut.
- **No state.** Every entry starts with the light off, the zipper up, the door shut, and the
  knob and slider at zero.

## Checked on the API 29 emulator

- The new layout renders at the tested sizes.
- The switch, knob, zipper, door, slider, roller and abacus all respond.
- The two-corner exit worked on the earlier layout. The shell observes it above any
  mini-app view, so a layout change doesn't affect it.

## Still to check on the phone

- The feel of each control, especially the abacus and roller physics constants.
- Sound levels.
- Haptic strength.
- Smoothness with several controls animating at once.
