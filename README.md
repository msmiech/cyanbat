# CyanBat

CyanBat is a side-scrolling 2D action game, inspired by retro classics like *Gradius*, modern arcade
staples like *Flappy Bird*, and, of course, *NyanCat*. It runs on **Android**, on **iPhone and
iPad**, on the **desktop** (Windows, macOS and Linux) and in the **browser** from a single shared
codebase.

<p align="center">
  <img src="docs/gameplay.gif" alt="Stage 1, the jungle, grown over pale ancient ruins: the bat fans its fire through wasp swarms, wisp formations and shielded beetles past hanging chains and fallen walls, picks Spread Shot at a level up and brings down the Moth Queen. Then glimpses of stage 2, the cave, flown in the dark by the bat's own light, up to the moment the Caco Imp arrives, of stage 3, the desert, at noon and as the sun goes down, and of stage 4, the lagoon, at night and as the sun comes up out of the sea between limestone islands">
</p>
<p align="center">
  <sub><b>The Jungle</b> from start to boss, then glimpses of <b>The Cave</b>, <b>The Desert</b> and <b>The Lagoon</b>, from real runs of the game; see <a href="#-gameplay-footage">how it is recorded</a>.</sub>
</p>

## 🚀 Architecture

- **Kotlin Multiplatform**: the engine and the whole game — rules, screens, rendering and menu UI —
  are common code. The platform modules only supply platform pieces: asset decoding, input, audio,
  haptics and persistence.
- **Compose Multiplatform**: one set of menu, settings and credits screens renders on Android, iOS,
  the desktop and the web, from shared string and drawable resources. The game itself is drawn
  through Compose's Canvas too — on the GPU through HWUI on Android, through Skia on iOS, on the
  desktop and in the browser, where Kotlin/Wasm runs it — as pixel art on a 640x360 grid at any
  screen size, with the HUD's text smooth over it.
- **Entity Component System**: `:engine`'s ECS decouples game logic from data, so behavior is
  composed from components rather than an inheritance hierarchy.
- **2D lighting**: the cave, the jungle's shade and every night are lit by point lights - the bat,
  its shots and the flare of every hit, the blasts - with hard shadows cast from each sprite's own
  outline, and a glint of each light along the edge of whatever it falls on. The light is worked out
  on the CPU at half the frame's resolution, a few native blits a light, and laid over the frame in
  one GPU draw, so it stays on the pixel grid and cheap on old phones.
- **Weight and wreckage**: a shot burns its mark where it struck and knocks chips off, rocks and
  creatures come apart at the joints - wings, claws, the halves of a shell - and the pieces fall,
  bounce and pile up on whatever is under them, or splash into the sea. What bleeds, bleeds in its
  own color, green for a beetle, red for a shark, violet for an imp; Settings → Blood turns it off.
  All of it is for the eye: nothing in it changes a run.
- **Value class optimization**: `Vector2` is a bit-packed value class, so movement math allocates
  nothing in the game loop.
- **Sub-pixel precision**: geometry is float-based, and the frame loop clamps its delta so a resume
  cannot fast-forward the simulation.
- **Adaptive music**: each stage's music is eight stems mixed live. The waves raise a floor and the
  combo's fire builds on it, every rung it climbs from SPARK to SUPERNOVA bringing more of the piece
  in on the beat: past the tune, a trap beat grows under the stage's own instruments - 808s, then
  rolling hi-hats, then chopped voices - and a streak gone SUPERNOVA brings in the boss's own layer
  as well. A hit knocks the music back with a thud, the level-up dialog holds it under a muffle, and
  the boss arrives on a break, the drums' weight dropping out under the tune, and a slam back in on
  the downbeat. The stems are IMA ADPCM, decoded by the shared engine, so they line up to the sample
  on every platform.

## 📁 Project structure

| Module     | What it is                                                                                                                                                                                                                                                    |
|------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `:engine`  | Platform-agnostic engine: `Game`/`Screen`/`Graphics`/`Audio` interfaces, the ECS (`at.smiech.engine.ecs`), math (`at.smiech.engine.math`), and the shared `GameLoop`. `androidMain`, `jvmMain`, `wasmJsMain` and `iosMain` hold the platform implementations. |
| `:game`    | CyanBat itself: game screens, entity factory, spawners, and the shared Compose UI, for Android, the JVM, the browser and iOS.                                                                                                                                 |
| `:app`     | Android application — activities, DataStore, and Android asset wiring.                                                                                                                                                                                        |
| `:desktop` | Compose Desktop application — window, JVM asset wiring, and preferences-backed storage.                                                                                                                                                                       |
| `:web`     | The browser's page — Kotlin/Wasm and Compose, assets fetched beside the page, and storage in the browser's local storage.                                                                                                                                     |
| `:ios`     | The iPhone and iPad app's Kotlin half — the view controller that shows the menu and the runs, and storage in the app's user defaults — built into the framework the Xcode project in `iosApp/` links.                                                         |

Game assets live once at the repo root in `assets/`, packaged as Android assets by `:app`, as
classpath resources by `:desktop`, served beside the page by `:web`, and copied into the iOS app's
bundle by `iosApp/`.

## ▶️ Running it

Desktop, no emulator needed:

```bash
./gradlew :desktop:run
```

Android:

```bash
./gradlew :app:installDebug
```

In the browser, served from Gradle on `localhost:8080`:

```bash
./gradlew :web:wasmJsBrowserDevelopmentRun
```

`./gradlew :web:wasmJsBrowserDistribution` builds the optimized site into
`web/build/dist/wasmJs/productionExecutable`, which any static web server can host;
[Hosting the browser build](#hosting-the-browser-build) has the one set up here. It needs a browser
with WebAssembly garbage collection: Chrome or Edge 119, Firefox 120, or Safari 18.2, or later.

iPhone and iPad, on a Mac with Xcode 26 and [XcodeGen](https://github.com/yonaskolb/XcodeGen):

```bash
cd iosApp && xcodegen generate && open CyanBat.xcodeproj
```

then run it on a simulator or a device from Xcode. [docs/ios-release.md](docs/ios-release.md)
covers setting it up, signing it, and taking it to the App Store.

There is also a `/run-cyanbat` skill that drives the Android build end to end on an emulator —
build, install, launch, screenshot, and check persistence. See
[.agents/skills/run-cyanbat/SKILL.md](.agents/skills/run-cyanbat/SKILL.md).

## 🗺 Stages

| Stage         | What it throws at you                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
|---------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1. The Jungle | A sunlit rainforest grown over pale ancient ruins - stepped terraces, trapezoidal doorways, towers and broken bridges in the haze. Wasp swarms, wisp formations, diving owls, hovering spitters that aim at you, and beetles behind shield bubbles, each met on its own before they come together, ending in the three-phase Moth Queen.                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 2. The Cave   | Flown in the dark, by the bat's own light: every shot lights its way and flares up where it hits, every blast lights up the rock, and whatever stands in the light throws a shadow. Five one-minute waves of imps, tougher and faster than the jungle's, then the Caco Imp, alight in the dark: it charges through the cave, spits embers that hang and burst, burns behind a shield of fire it has to be shot out of, and ends ablaze, calling in its kind.                                                                                                                                                                                                                                                                                                |
| 3. The Desert | Flown from noon into nightfall: the sun sets as the waves go by and the stars come out for the boss. Locust clouds, looping hawks, djinn throwing fans of fire, scarabs whose shells grow back, and wyrmlings that cruise in under the sand and leap at you - ending in the Sand Wyrm, which breaches out of the dunes in arcs, skims along the sand and erupts from under you, and can be hit anywhere along its body.                                                                                                                                                                                                                                                                                                                                                                                      |
| 4. The Lagoon | The hardest stage, flown from night into noon across a bay of limestone islands: the moon goes down behind you, the dawn comes up pink and violet, and the sun rises out of the sea ahead, banded by the haze, until the sky is cyan. Piranha schools, crabs whose shells grow back, puffers that throw rings of spines, and sharks that come from behind, fins cutting the water, and leap forward at you. A temple comes into sight as the boss nears, its towers on the horizon and its stones in the water, where the Naga lies: a hooded serpent that rears up out of the moat to sway, spit and strike at you, and dives to come up somewhere else, over five phases and twice the health of any boss before it.                                      |

Beating a stage unlocks the next, and from then on Start Game opens a stage select. Every stage is
flown from a standing start: score, experience and power-ups reset when it begins. Each stage keeps
its own highscore, shown on its card in the stage select and at the end of every run.

Beating the lagoon opens **Endless Mode**, under the four stages on the stage select. It never ends:
round after round of three waves and a boss, the waves mixed afresh from every stage's enemies and
the bosses drawn from every stage's, in a new order every run, and every wave harder than the last.
It is flown over country the game makes up as it scrolls in - snowy peaks, volcanoes, swamps and
foggy forests, and a jungle, a desert and a coast - under a sky that goes round the clock, dark at
night but for the bat's own light, with rain, snow, ash and blowing dust that settle on the bat and
everything it fights, and storms that flash with lightning. Its music is a theme of its own, a
Mediterranean dance number, taking turns with faster, brighter remixes of the stages' pieces, and it
builds with every wave as well as with the combo. Score and power-ups carry on from round to round,
and the run ends on how far it got.

Starting a stage from the menu asks how hard to fly it. Hard is the game as it was tuned, with no
power-ups until the bat earns them. Normal sends 15% fewer enemies, pays a quarter more experience a
kill, and starts the bat with a quarter more health, 15% more damage to its shot and Regeneration;
Easy sends 30% fewer, pays half as much again, and gives the bat half as much health again, 30% more
damage, Regeneration and a Second Life. The enemies and the bosses are as tough on every difficulty,
and a stage won flies on to the next one on the same. Each stage's card shows the hardest difficulty
it has been beaten on: one star for Easy, two for Normal, three for Hard.

The game keeps **achievements** of its own, since most of the platforms it runs on have none to
report to: levels 10, 20, 30, 40 and 50 reached, the jungle beaten on each difficulty (Hard counts
for Easy and Normal too) and every other stage beaten, a stage beaten without a hit or without
letting a single enemy get away, a power-up maxed out, and the first fall. Each is named along the
bottom of the frame as it is earned, and kept with a picture of that moment, which its card on the
main screen's Achievements list opens full size. Stages beaten before there were achievements count,
pictured by their stage's card.

The art and the music for all of them are generated by the scripts in `tools/`; the desert's and the
lagoon's skies are drawn by the game itself, from the stage clock. Each stage has a score of its
own - wooden drums and a bamboo flute in the jungle, a campfire guitar in the cave, an oud and a ney
in the desert, a gong circle, a reed, tribal toms and whooping voices in the lagoon - that starts
out quiet and builds as the fight does. The Naga is fought to a piece of its own, faster and wilder,
which the lagoon's music stops dead for as it rises. The menu has a theme of its own, a warm marimba
that gives way to a slow trap beat, a music box and a choir as night falls, and a lost run gets a
lament. A won one gets a fanfare: the boss goes up and takes everything it called in with it, the
stage's music stops dead for the blast, and a choir climbs to a drop that lands with the stage
complete screen. Every shot, hit, kill and broken rock has a sound of its own, generated like the
music and leveled against it.

Everything that can be hurt shows it. The bat and every hostile are drawn three ways - unhurt,
wounded once a third of their health is gone and battered once two thirds are - with torn wings,
cracked shells, snapped horns and narrowed eyes, and a boss looks as far through its fight as its
phases say it is. A wounded enemy is a straggler, too: it flies slower and fires less often the
worse it is hurt, falling behind its swarm. The bosses alone are never slowed by their wounds.

From a stage's second minute on, now and then an enemy arrives as an elite, wreathed in a glow of
its own - scarlet, ember, venom green, ultraviolet or fuchsia. It takes two and a half times the
punishment, fires faster and in the color of its glow - even if its kind never shoots at all - and
pays out three times the points and experience. Shot down, it leaves a spinning silver plus where it
fell, which shines in the dark of the cave: fly into it before it drifts away, and the bat takes a
power-up at random, there and then. Elites are rare early on, and in the escort that brings in the
boss there is one every six or seven seconds.

Kills earn experience, and every level up offers three power-ups to pick from. Most sharpen the
bat's gun or toughen its hide; three give it weapons of its own, each working while you dodge.
Guardian Orbs circle the bat and strike whatever they meet, one more with every pick; Rapid Fire
turns them faster, and Heavy Rounds, which makes the bat's shots bigger as well as harder, makes the
orbs bigger too and widens their ring. The heavier and faster a hit, the further it throws the
pieces, and once built up it bounces an enemy back. A Charged Trail draws the bat's wake out longer
and shocks whatever flies into it, and the shock leaps on to a second enemy nearby. A Frost Beam
goes off every few seconds at a random enemy and freezes every ordinary one along its line, turning
them blue, harmless and brittle, so every hit takes more off them, until they thaw - though never a
boss or an elite.

## 🎮 Controls

|            | Move                                   | Pause / resume  | Quit to menu |
|------------|----------------------------------------|-----------------|--------------|
| Touch      | Drag the bat, or tap where you want it | — (tap resumes) | Back, twice  |
| Touch      | Or a stick wherever your thumb goes    | — (tap resumes) | Back, twice  |
| iOS touch  | As on Android                          | ⏸ at top right  | Pause screen |
| Keyboard   | `WASD` or the arrow keys               | `Q`             | `Q`, twice   |
| Controller | Left stick or d-pad                    | `Start` or `B`  | `B`, twice   |

Dragging pins the bat under your finger and keeps the offset you grabbed it by, so it never snaps
out from under the fingertip; the hit box is padded well past the sprite so it is catchable without
aiming. A touch landing away from the bat flies it over instead, which is how the game played before
it was draggable. Holding a key or pushing a stick overrides a drag for as long as it lasts.

On a touch screen the game asks before your first run whether to drag the bat or fly it with a
stick, which keeps your thumb off the bat; Settings → On-screen stick changes it. There is no stick
on the screen until you touch it: wherever your thumb goes down, a stick comes up under it, and
lifting the thumb takes it away. It is analog, half pushed is half speed, and Settings → Stick
sensitivity sets how far it has to be pushed for full speed.

An iPhone or iPad has no Back, so there a run draws a pause button at the top right, and the pause
screen a button back to the menu.

The game is in English, German and Polish. It follows the language the device or computer is set to,
unless you pick one under Settings → Language. On Android 13 and later, and on iOS, that is the same
setting as the game's entry in the system settings' app languages.

Backgrounding the app — or, on desktop, the window losing focus, or in a browser, switching to
another tab or window — pauses the run, and it stays paused until you resume it rather than dropping
you straight back into a dodge.

In a browser the game fills the page, and the browser's own full screen (`F11`) takes it from there;
Settings offers no window modes, and the main screen has no Exit, since a page cannot close its own
tab. The page fetches the pictures and sounds a run is built from while you are in the menu, and
each piece of music as it is first played. Settings, highscores, the stages you have opened and your
achievements, pictures and all, are kept in the browser's storage for the site.

On desktop, Settings → Display → Screen puts the game in a window, in full screen, or borderless:
a window without a frame over the whole screen, which other windows can come over and which stays
put when you switch away, where full screen on Windows minimizes. `F11` or `Alt+Enter` switches
between the window and whichever full screen you chose last, in the menus and in a run alike, as
does `Ctrl+Cmd+F` on a Mac (which has no borderless mode: its own full screen already works that
way). The game opens the way you left it. On a Steam Deck it starts in full screen until you choose
otherwise.

The menus need no touch screen or mouse either. The arrow keys, `WASD`, a d-pad or a stick move a
cursor between the buttons, `Enter`, `Space` or `A` takes the one it is on, and `Esc`, `Backspace`
or `B` goes back a screen. The cursor starts on each screen's first choice, and comes back to the
button you left from.

A controller works on Android and on desktop: an Xbox pad, a DualSense or DualShock, or most others.
Android reports pads to the game itself; the desktop reads them through SDL. `A` (Cross on a
PlayStation pad) takes what is offered, `B` (Circle) goes back or says no, and the d-pad or the left
stick flies the bat - and on the level up, moves a cursor between the cards. The browser build does
not read the browser's pads yet.

The prompts the game shows follow whatever you last played with. Pick up a pad and the pause screen,
the level up, the stage complete and game over screens draw its buttons, an Xbox pad's letters or a
PlayStation pad's shapes; press a key or move the mouse and they show the keys instead; touch the
screen and they say it in words. The help's controls follow along.

A hit buzzes whatever you are playing with. That is the controller, if it can rumble: a DualSense, a
DualShock 4, or an Xbox One or Series pad over Bluetooth. Android's own kernels carry the drivers
that rumble those, so a phone that came out with Android 12 or later has them; an older one may not.
Otherwise it is the phone, and that includes pads with no motors of their own, such as many of the
ones a phone clips into. Touching the screen hands it back to the phone. On desktop the pad you are
playing with rumbles, and nothing does while you play with the keys or the mouse. Settings →
Vibration turns it off; it is on by default.

## 🧪 Building and testing

```bash
./gradlew build
```

Assembles every module, runs lint, and runs the unit tests — ECS, math, spawn pacing, the music
mixer's timing, a check that every stage's music stems fit the grid the game plays them on, and one
that every sound effect is a plain PCM WAV that each platform plays without a codec of its own.

`build` also compiles the shared code for the browser and builds the web site. The tests are not run
in a browser: they run on the JVM, and on iOS as below.

`:engine`, `:game` and `:ios` are built for iOS only on a Mac: there `build` also compiles the
shared code for iOS and runs its tests on the simulator, as CI's `ios` job does, which also builds
the whole app for the simulator. Elsewhere they are skipped, which spares Linux and Windows builds
the Kotlin/Native toolchain.

## 🎬 Gameplay footage

The GIF at the top of this page is recorded rather than staged:

```bash
./gradlew :desktop:recordGameplay
```

This flies each stage on an autopilot — a virtual game pad that reads the run's world and dodges
whatever is coming — through the desktop build's own renderer, headless and faster than real time.
Each run is then cut down to a few short clips, and the stages are strung together into one reel,
`docs/gameplay.gif`. Each stage gives away less than the one before, so the footage leaves the later
stages to be discovered: the jungle from its title through a level up and its busiest wave to the
boss going down; the cave in glimpses, up to the moment its boss arrives; the desert in fewer still,
and never its boss; and the lagoon only as its sun comes up. Every recording is a different run,
because the game rolls its spawns fresh each time, and a run the autopilot loses is flown again.
Re-record after changing anything that shows on screen.
`--args="--stages=3 --out=build/desert.gif --frames=build/frames"` records just the desert's part,
away from the README's copy, and also writes its frames out as PNGs to look through.

## 📦 Cutting a release

Every artifact takes its version from `cyanbat.version` in `gradle.properties`. The release workflow
overrides it with the tag being built, so tagging is what sets the version — the property is only
what an untagged build stamps.

Pushing a version tag builds and publishes everything. Tag the commit `main` is on, once CI has
passed on it:

```bash
git tag 3.6.1 && git push origin 3.6.1
```

That produces a signed Android APK, Windows, macOS and Linux desktop installers, and an unsigned
iPhone and iPad app (`ios-arm64.ipa`) for sideloading, and attaches them to a GitHub release. A tag
is `major.minor` or `major.minor.patch`: the patch counts into the Android `versionCode` (3.6.1 is
30601, one past 3.6), so a patch release installs over the one before it. Tags work with or without
a leading `v`; a suffixed tag such as `2.1-rc1` publishes as a pre-release. To rehearse without
spending a tag, run the **Release** workflow manually from the Actions tab — it builds and uploads
the same artifacts to the run, and publishes nothing.

The APK and the `.ipa` are named after the tag as it is (`cyanBat-release-3.6.1.apk`). The desktop
installers always carry three numbers, the only form jpackage takes, so a `3.6` tag ships
`CyanBat-3.6.0.msi`. The release's notes are GitHub's own, listing the pull requests merged since
the release before, by title: those titles are what players read of a release.

Once it is out, a "Stamp untagged builds" pull request brings `cyanbat.version` up to the new tag,
so that local and untagged builds stamp the newest release's version.

The `.ipa` is unsigned, since signing needs an Apple developer certificate: a sideloading tool such
as AltStore, SideStore or Sideloadly signs it with your own Apple ID as it installs it. The App
Store build goes from a Mac rather than from the workflow: see
[docs/ios-release.md](docs/ios-release.md).

### Signing secrets

The APK is signed with a keystore supplied through repository secrets, so nothing sensitive lives in
the repository.

2.0 is signed with a **new** keystore. The one the 1.x releases used is gone, and Android identifies
an app by its signature, so 2.0 is a fresh install rather than an update — anything still running a
1.x build has to be uninstalled first. That break is a one-off; from 2.0 onwards the same keystore
has to keep being used, because losing it again would force the same break on whoever is running 2.x
by then.

Create it once, and back it up somewhere you will still have in a few years:

```bash
keytool -genkeypair -v -keystore cyanbat-release.jks -storetype PKCS12 \
  -alias cyanbat -keyalg RSA -keysize 4096 -validity 10000
```

Then add four repository secrets, under **Settings → Secrets and variables → Actions**:

| Secret                      | What it is                                                     |
|-----------------------------|----------------------------------------------------------------|
| `ANDROID_KEYSTORE_BASE64`   | The keystore file, base64-encoded                              |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password                                              |
| `ANDROID_KEY_ALIAS`         | Alias of the signing key inside the keystore — `cyanbat` above |
| `ANDROID_KEY_PASSWORD`      | Password for the key. **Optional on PKCS12**, see below        |

A PKCS12 keystore has only one password. `keytool` refuses to give the key its own — *"Different
store and key passwords not supported for PKCS12 KeyStores"* — and the store password is what
unlocks the key. So a keystore whose key appears to have no password is normal, not broken: leave
`ANDROID_KEY_PASSWORD` unset and the build uses the store password. Set it only for an older JKS
keystore that genuinely carries a separate one.

Encode the keystore with:

```bash
base64 -w0 cyanbat-release.jks
```

Without these the release job fails rather than publishing an APK nobody can install. Local builds
and pull requests need no keystore at all — `assembleRelease` simply produces an unsigned APK, as it
always has.

Desktop installers are unsigned, so Windows SmartScreen and macOS Gatekeeper will warn on first run.
Fixing that needs a paid code-signing certificate and an Apple developer account.

### Hosting the browser build

A version tag also puts the browser version online: the **Deploy web** workflow builds the site and
deploys it to Cloudflare Workers, as static files that no code of ours stands in front of. A
suffixed tag, a pre-release, leaves the site as it is. Run by hand from the Actions tab, the workflow
deploys the branch it is run on, for real: it has no rehearsal.

[web/wrangler.jsonc](web/wrangler.jsonc) says where the site goes: `cyanbat` on the account's
`workers.dev` subdomain, or a domain of your own. Settle on the address before sharing it, since a
browser keeps the highscores by address and a move leaves them behind.

It needs a free Cloudflare account that has its `workers.dev` subdomain, which the dashboard sets up
under **Workers & Pages**, and two more repository secrets:

| Secret                  | What it is                                                               |
|-------------------------|--------------------------------------------------------------------------|
| `CLOUDFLARE_API_TOKEN`  | An API token made from Cloudflare's **Edit Cloudflare Workers** template |
| `CLOUDFLARE_ACCOUNT_ID` | The account's ID, shown under **Workers & Pages**                        |

Without them the workflow fails before it builds anything, and the release is not affected.

## 🛠 Tech stack

- **Language**: Kotlin 2.x, Kotlin Multiplatform
- **UI**: Compose Multiplatform
- **Persistence**: Jetpack DataStore (Android), user defaults (iOS), `java.util.prefs` (desktop),
  local storage (browser)
- **Audio**: a shared stem mixer for all of the music, played through `AudioTrack` on Android, an
  `AVAudioEngine` on iOS, a `javax.sound.sampled` line on the desktop and the Web Audio API in the
  browser; sound effects through `SoundPool`, `AVAudioPlayer`, `javax.sound.sampled` clips and Web
  Audio; every sound and every piece of music is generated by the scripts in `tools/`
- **CI/CD**: GitHub Actions

## 📜 History

This project originated as an academic project in 2012. The initial implementation based on the
principles from *Beginning Android Games* by Mario Zechner and Robert Green. The original
implementation of the game framework was provided by DI Robert Grüneis. In 2026 it was rewritten
from legacy OOP to a completely new data-driven ECS architecture, and then from an Android-only app
to Kotlin Multiplatform with a desktop target, and later a web target and an iOS app.

---
*Developed with ❤️ using Kotlin.*
