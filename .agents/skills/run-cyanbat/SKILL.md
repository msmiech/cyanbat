---
name: run-cyanbat
description: Build, install, launch, drive and screenshot the CyanBat game - on an Android emulator, or as the Compose Desktop build with no emulator at all. Use when asked to run, start, launch, play, or screenshot the app, to verify a gameplay or rendering change on a real device, or to test pause/resume and highscore persistence. Covers adb, uiautomator, and the emulator.
---

# Running CyanBat

CyanBat is a landscape game sharing one Kotlin Multiplatform codebase between Android and desktop.
On Android a Compose menu (`MainActivity`) launches the game activity (`CyanBatGameActivity`), which
draws the game's 640x360 frame through a Compose Canvas; on desktop a single Compose window swaps
between the two.

Unit tests cover the ECS, math and spawn pacing, but nothing covers rendering, input or the activity
lifecycle - for those, run it.

Everything is driven by `.agents/skills/run-cyanbat/driver.sh`. All paths below are relative to the
repo root; run the driver from there.

## Prerequisites

Android SDK with `platform-tools` and `emulator`, plus one AVD, for the Android commands.
`uv` is used for the HUD crop (it resolves Pillow itself); without it `hud` still takes the
screenshot and just skips the crop. The `desktop` command needs neither.

The driver finds the SDK via `$ANDROID_HOME`, `$ANDROID_SDK_ROOT`, or
`%LOCALAPPDATA%\Android\Sdk`, and picks the first AVD from `emulator -list-avds` (override with
`$CYANBAT_AVD`).

A git worktree (e.g. under `.claude/worktrees/`) has no `local.properties`, since it is gitignored,
so Gradle has no `sdk.dir`; `install` passes it the SDK it found as `ANDROID_HOME`
instead. A bare `./gradlew` on an Android task there still fails with "SDK location not found":
set `ANDROID_HOME`, or copy `local.properties` over from the main checkout.

Verified on Windows 11 + Git Bash against `Medium_Phone` (API 37, 1080x2400). Nothing in the driver
is Windows-specific. JDK 25 comes from the Gradle toolchain; no separate install needed.

```bash
emulator -list-avds
```

## Run (agent path)

One command does the whole loop — boot, install, launch, screenshot, pause/resume, read persisted
state, check for crashes:

```bash
.agents/skills/run-cyanbat/driver.sh smoke
```

It exits non-zero on a crash or a failed launch, and drops artifacts in
`.artifacts/run-cyanbat/` (gitignored). Expect ~30s warm; a cold boot added ~20s here.

Individual commands, for iterating:

```bash
.agents/skills/run-cyanbat/driver.sh boot          # start emulator, wait for boot
.agents/skills/run-cyanbat/driver.sh install       # ./gradlew :app:installDebug
.agents/skills/run-cyanbat/driver.sh start         # menu -> "Start Game" -> its dialogs -> in game
.agents/skills/run-cyanbat/driver.sh start Easy    # the same, on Easy or Normal rather than Hard
.agents/skills/run-cyanbat/driver.sh shot g1       # full screenshot -> .artifacts/run-cyanbat/g1.png
.agents/skills/run-cyanbat/driver.sh hud g1        # screenshot + cropped, readable HUD
.agents/skills/run-cyanbat/driver.sh play 45       # drive the bat with swipes for 45s
.agents/skills/run-cyanbat/driver.sh pause-resume  # real onPause/onResume, HUD before+after
.agents/skills/run-cyanbat/driver.sh highscore     # decode each stage's persisted highscore
.agents/skills/run-cyanbat/driver.sh focus         # which activity is foreground
.agents/skills/run-cyanbat/driver.sh logs          # crash buffer + runtime errors
.agents/skills/run-cyanbat/driver.sh stop
.agents/skills/run-cyanbat/driver.sh desktop     # Compose Desktop build - no emulator
```

**Always look at the screenshots.** `shot` only asserts the PNG is non-trivial in size; it cannot
tell gameplay from a black frame.

Use `hud` rather than `shot` whenever you need to read the HUD - score, wave and combo down the
left, the stage timer in the middle, the level top right. The highscore is not on it: the game over
screen, the stage complete overlay and the stage select show that. The game draws a 640x360 frame
scaled up to the window; the HUD's text is drawn smooth at the screen's resolution, but it is small
in a full-size capture. How it is scaled is the player's choice, under Settings > Display (see the
gotcha on `input swipe` below).

`tap` finds nodes by label through the accessibility tree, so it survives a different screen size —
never hardcode coordinates:

```bash
.agents/skills/run-cyanbat/driver.sh tap "Settings"
```

## Run (human path)

Open in Android Studio and hit Run, or:

```bash
./gradlew :app:installDebug
adb shell am start -n at.smiech.cyanbat/.MainActivity
```

Then tap Start Game on the emulator window. Useless without a display.

## Build / check

```bash
./gradlew build
```

Assembles debug + release, runs lint, and runs the unit tests. Those live in
`engine/src/commonTest`, `engine/src/jvmTest`, `game/src/commonTest` and `desktop/src/test` and run
on the JVM only; on their own:

```bash
./gradlew :engine:jvmTest :game:jvmTest :desktop:test
```

They exercise game logic headlessly - ECS systems, math, spawning, stage progression, scoring - so a
green build still says nothing about rendering, touch input on a device, or the activity lifecycle,
and there are no instrumentation tests. Verify those on the emulator.

## Gotchas

- **`CyanBatGameActivity` is not exported.**
  `am start -n at.smiech.cyanbat/.activity.CyanBatGameActivity`
  fails with `SecurityException: Permission Denial ... not exported from uid`. Tapping "Start Game"
  on the menu is the only way in — which is why `start`
  goes through `uiautomator`.

- **Start Game asks before it starts.** First how hard the run is to be ("Choose a difficulty":
  `Easy`, `Normal`, `Hard`), then on a touch screen, until it has been answered once, how a finger
  is to fly the bat ("How do you want to fly?": `Drag`, `Stick`). Both are dialogs inside
  `MainActivity`, so `focus` does not move until the last is answered. `start` answers them with
  the difficulty it is given, or Hard, and `Drag`; Settings changes the steering later.

- **`monkey -c android.intent.category.LAUNCHER` destroys the game activity.**
  The usual "bring the app back to front" trick delivers a launcher intent, which resets the task to
  `MainActivity` and finishes the game activity. It looks like the app crashed. `pause-resume`
  covers the game with the Settings window and presses BACK instead, which keeps the same window
  ID — check that the driver prints `same window`, otherwise you measured an activity recreation,
  not a resume.

- **A configuration change the game activity does not declare restarts the run.**
  `adb logcat -b events -d | grep relaunch` shows each relaunch as `wm_relaunch_resume_activity`,
  ending in the mask of what changed, in hex (`200` uiMode, `1000` density, `40000000` fontScale).
  The emulator makes them mid-run with `cmd uimode night yes`, `wm density 360`, `wm size 900x2000`,
  `settings put system font_scale 1.3` and
  `cmd locale set-app-locales at.smiech.cyanbat --user 0 --locales ar-EG`; put each back after
  (`night no`, `wm density reset`, `wm size reset`, `font_scale 1.0`, `--locales ''`). A pad or a
  keyboard connecting changes nothing on `Medium_Phone`, which already has a keyboard and a d-pad.

- **`adb shell cat` corrupts binary output.** It rewrites every `0x0a` as `0d 0a`, so the DataStore
  protobuf decodes to a wrong number (a stored 1350 reads back as 1734). Use `adb exec-out` for
  anything binary, screenshots included.

- **The game comes back from a pause still paused.** `onPause` sets the run's own pause flag, and
  `onResume` deliberately does not clear it, so `pause-resume`
  leaves `pr_after` showing the PAUSED overlay with the score frozen where it was. That is correct,
  not a hang: tap the screen (or press BACK twice to quit) to get moving again. Score and health do
  not advance across the pause any more.

- **An unattended bat dies within seconds.** It holds position with no finger on it and takes hits
  standing still, scoring a few hundred before game over. Capture what you need immediately after
  `start`, or use `play`.

- **The bat is dragged, so `input swipe` places it precisely.** It ends the swipe centered on the
  release point when the swipe started away from it, or offset by wherever on the sprite it was
  grabbed. A press and hold (`input swipe x y x y
  1200`) also works: one `TOUCH_DOWN` is enough, and the bat flies over to it. That makes
  screenshots of a chosen position repeatable - see
  `PlayerInputSystem`. Where screen pixels land depends on Settings > Display (`DisplayMode`, stored
  as `display_mode` in the DataStore). In the default, Ambient bars, and in Black bars, the frame is
  scaled evenly to the screen's full height and centered (`FrameFit`): on a 2400x1080 capture it
  spans x 240-2160 with the bars either side, and screen pixels map to it at (x - 240) / 3 and y /
    3. A touch on a bar still steers, toward that edge. In Stretch to fit screen it fills the
       capture instead, at x / 3.75 and y / 3, and `hud` crops the wrong corner. `pm clear` puts the
       default back.

- **`play` finishes runs, it does not survive them.** Once the bat dies, the next swipe's `TOUCH_UP`
  dismisses `GameOverScreen` back to the menu. That is the way to exercise the highscore write path,
  not a way to reach late-game state.

- **Highscores are per stage, and persist on death, on clearing the stage, or on quitting from the
  pause screen.** `saveHighscore()` runs at each of those, so
  `highscore` reads stale until one happens. They are stored as
  `highscore_stage_<id>`. A bare `highscore` key is the single score from before they were per
  stage; the app moves it onto stage 1 the first time it opens its DataStore, so seeing one means
  that build has not been launched yet.

- **BACK no longer finishes the game activity; it pauses.** A second BACK on the paused screen quits
  to the menu. So `input keyevent KEYCODE_BACK` once looks like nothing happened to `focus` — assert
  on a screenshot. `adb shell input
  keyevent 111` (ESCAPE) toggles pause too, and `input keyevent 51/29/47/32`
  (W/A/S/D) steers the bat, which is a far cheaper way to move it than swiping.

- **Screenshots are 2400x1080** (landscape) even though `adb shell wm size` reports
  `1080x2400`. The app is locked to landscape; `uiautomator` bounds are already in the rotated
  frame, so they match `input tap` directly.

- **Once stage 1 has been cleared, Start Game opens the stage select.** The unlock is persisted
  (DataStore key `highest_stage_unlocked`), so on a device that has ever beaten the jungle, `start`
  stops on the stage select, finding no difficulty to tap - follow it with
  `tap "Stage 1: The Jungle"`, `tap "Stage 2: The Cave"` or `tap "Stage 3: The Desert"`, and then
  `tap "Hard"`.
  `adb shell pm clear at.smiech.cyanbat`
  resets it (and the highscores). The stage is handed to the game activity as the
  `at.smiech.cyanbat.STAGE_ID` extra.

- **Stages 2 and 3 cannot be reached quickly by playing.** Each opens only after the boss of the one
  before it, five minutes in. To look at the cave or the desert, unlock it (clear the stage before
  it once) and pick it from the stage select; there is no debug shortcut. The desert changes with
  its clock - noon at the start, sunset in the fourth minute, night at the boss - so a screenshot of
  it is only a screenshot of that hour.

- **Menu navigation does not change the foreground activity.** Settings and Credits are Navigation3
  destinations inside `MainActivity`, so `focus` still reports
  `MainActivity` after `tap "Settings"`. Only `Start Game` crosses an activity boundary. Assert on a
  screenshot, not on `focus`, for in-menu navigation.

## Controllers and rumble without a controller

The emulator can plug in a virtual DualSense or Xbox Series pad that goes through the real kernel
drivers (`hid-playstation`, `hid-microsoft`), so the game sees a pad with motors, and whatever the
driver sends back to it - rumble included - can be read. `adb shell hid -` reads JSON commands on
stdin: a `register` with the pad's HID descriptor, then `report`s of its buttons. It prints each
output report the driver sends as `{"eventId":6,...,"reportData":[...]}`.

- Take the descriptors and reports from CTS, which tests these pads the same way:
  `platform/cts/tests/tests/hardware/res/raw/` has `sony_dualsense_bluetooth_register.json`,
  `microsoft_xbox2020_register.json` (the Series pad, `045e:0b13` over Bluetooth) and their
  `_keyeventtests.json` and `_motioneventtests.json`. Strip their `//` comments, write the hex as
  decimal, and send one command per line.
- **Stream the commands, with the pauses on the host**:
  `(cat register.jsonl; sleep 5; cat press_a.jsonl; sleep 40) | adb shell hid -`. A `delay` inside a
  file also holds back hid's answers to the driver's probe, which then times out after 5 s and
  leaves the device with no driver and no input node.
- In Git Bash, set `MSYS_NO_PATHCONV=1`, or it turns `/data/local/tmp` into a Windows path.
- The pad has to be what the player is using: press A on it, or steer with its d-pad, and a touch
  hands vibration back to the phone. Flying the bat right into the enemies gets it hit within
  seconds. Press A now and then too: a bat that kills levels up, and the offer holds the run until A
  picks a card.
- A DualSense rumble is report `0x31` with `0x03` at index 3 and the motors at 5 and 6; an Xbox one
  is report `0x03` with the motors at 4 and 5, in percent. The phone's own vibrations are in
  `adb shell dumpsys vibrator_manager`, under "Recent vibrations".

## Troubleshooting

| Symptom                                         | Cause / fix                                                                                          |
|-------------------------------------------------|------------------------------------------------------------------------------------------------------|
| `no UI node with text "Start Game"`             | Not on the menu. Run `menu` first, or check `focus`.                                                 |
| Successive screenshots are byte-identical       | The game is not rendering — usually the app fell back to `MainActivity`. Check `focus`.              |
| `pause-resume` prints `WARNING: window changed` | Something reset the task (see the `monkey` gotcha). The resume was not measured.                     |
| `highscore` says "no datastore file yet"        | No run has ended. `play 45`, then re-check.                                                          |
| `no AVD found`                                  | `emulator -list-avds` is empty; create one in Android Studio or set `$CYANBAT_AVD`.                  |
| Driver hangs at boot                            | Boot took ~20s here but varies by host. Emulator output is in `.artifacts/run-cyanbat/emulator.log`. |
