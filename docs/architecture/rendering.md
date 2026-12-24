# Rendering and light

Part of the notes for coding agents; [AGENTS.md](../../AGENTS.md) has the rules that hold everywhere
and the list of these files.

## Rendering

**Rendering.** One `Graphics` for every platform: `ComposeGraphics`, in the engine's common code,
drawn through Compose's Canvas - HWUI, and so the GPU, on Android; Skia on the desktop, in the
browser and on iOS. There is no framebuffer bitmap.

- `present` is recorded, call by call, and the host draws the recording in Compose's draw phase with
  `drawGameFrame`: scaled from frame pixels to the `FrameFit` rectangle in one transform, and
  clipped to it. A frame is drawn more than once: `AmbientBars` draws its edges again into a small
  picture of its own to read them, and `drawInto` draws it at frame size, on the CPU, for the
  recorder and the tests (`DesktopGame.capture`).
- Every screen clears first, and the clear is what starts the recording over.
- Everything but text is pixel art on a grid, at any screen size: drawn aliased and
  nearest-neighbor, in frame pixels under one scale. Lines, ovals and oval outlines are worked out
  in common code (`Raster`) and filled as rectangles or as polygons with pixel corners - never as
  Skia's own shapes, whose edges are not the grid's. A turned sprite is turned on the grid first,
  into a picture of its own, and then drawn upright: turned at the screen's resolution its pixels
  would come out as squares tilted against the grid and finer than it. `ComposeGraphicsTest` holds
  this to the pixel: at three times the frame's size, every frame pixel is a solid block.
- The grid is the frame's own pixels by default, and ready to be made finer: `gridScale` on
  `ComposeGraphics` is grid pixels to a frame pixel, taken up at the next frame. On a finer grid,
  sprites and rectangles keep their frame pixels, ovals and outlines are worked out on the grid with
  their weight kept, and turned sprites turn on it. Lines stay on the frame's grid, since
  `Raster` only draws them one grid pixel wide. A setting for it would be wired up the way the
  `DisplayMode` is, from the host.
- The deliberate `- 1` in `drawPixmap` paints a column and a row short, and is why background tiles
  overlap by one column. A "fix" would shift every sprite by a pixel. Art drawn out to a frame's
  last column or row is cut off there, so a sprite leaves both clear, as the shots do.
- Text is the exception, by choice: laid out in frame pixels, so the game places it as before, but
  drawn at the screen's resolution and antialiased. An outline is a stroke around the glyphs
  (`drawOutlinedString`), not the string stamped around itself. Each platform draws its own
  sans-serif face (Roboto on Android, Arial on Windows, usually DejaVu Sans on Linux), and the same
  string comes out at different widths. Right-align, center or wrap text by
  `Graphics.measureString`, never by a count of characters.
- A translucent blend can round a step apart on the GPU, on the CPU and between scales; the tests
  allow a step a channel and no more.
- A warp (`Graphics.drawWarped`, the poison's ripple) shifts rows of whatever it draws sideways by
  whole frame pixels, wrapping at the edges, so it stays on the grid. It is no offscreen picture:
  the recording groups rows that shift alike into runs, and draws the warp's commands once a run,
  clipped to its rows and moved, skipping those outside them, plus the strip a shift leaves bare,
  from the far edge. A gentle ripple is a few dozen runs; its cost grows with how many.
- A see-through sprite is dithered rather than blended (`DitherComponent`, `drawPixmapDithered`):
  only the share of its pixels that `Dither`, a four by four ordered pattern in the sprite's own
  pixels, keeps is drawn, so the art stays whole pixels on the grid. Each frame is dithered once per
  level, on the CPU, and kept.
- The desktop decodes assets with Skia and marks them immutable (`DesktopGame.loadImage`). Compose's
  desktop canvas wraps a bitmap in a new Skia image every time it draws it, and copies one that
  could still change: the desert's ground was a copy of its whole sheet for every strip.
- On the desktop, Compose draws images, canvases and text through a backend that a window registers
  as it opens, and nothing registers before. What draws with no window open - the tests, the
  recorder - calls `registerComposeBackend` (the engine's JVM code) first. Registering directly is
  internal API, so it makes a scene of one pixel and closes it, for what the scene's start does.
  `DesktopGame` calls it before it builds anything, so what builds one needs nothing more; a test
  that draws on its own does, as `ComposeGraphicsTest` does.
- A picture can be made from pixels as the game runs (`Graphics.newPixmap(width, height, pixels)`),
  as the endless stage's land is. Each host hands `ComposeGraphics` its platform's own way of
  wrapping pixels in an immutable bitmap (`makeImage`); without one, `paintImage` paints them in run
  by run on the CPU, and a test double keeps them as a `PixelPixmap`.
- A new `Graphics` primitive needs a default implementation or a `ComposeGraphics` override, and the
  test fakes need updating.

## The cave's dark

**The cave's dark.** Every stage has a dark of its own (`Stage.lighting`, a `StageLighting`). The
cave's is the deepest and the jungle's a green dusk under its canopy, both the same throughout. The
desert, the lagoon and the endless stage are flown in it by night only: `GameScreen.followHour` sets
the ambient and the lights' strength and reach every tick as the day goes round (`Day.ambient`,
`EndlessScenery.ambient`), and at `LightingSystem.DAYLIGHT` nothing of it is computed or drawn. The
desert's and the lagoon's nights are light darks, as their art is already painted for the night, and
their `glow` is kept low, since it lifts the black of a night sky.

- `LightingSystem` sits between two `RenderSystem` passes split at `LIGHTS_FROM` (z 15). Under it
  are the scenery, the halos, the obstacles and everything hostile, as lit as whatever reaches them;
  over it the shots, the bat and the blasts, which are lights and are drawn as bright as they are.
  In daylight the two passes draw what one did.
- What gives off light (`LightComponent`: the bat, each shot in its bolt's color -
  `SHOT_BODY_COLORS`, which `SpriteSheetTest` holds to the sheet - blasts, a shot's hit, which
  flares wider than the shot's own light, elites, the cave's boss) and what throws shadows
  (`OccluderComponent`: obstacles and creatures) is set in `EntityFactory`, and only when its `lit`
  is set. The numbers are under "The dark" in `CyanBatConstants`.
- The light is worked out into a `Lighting` where the frame draws everything, part of the way
  between two ticks (see Between ticks under The frame and its timing), so a light keeps to its
  bearer and a glint to its sprite, and drawn by `Graphics.drawLighting`. It is worked out again
  after a tick and for every frame drawn at another point between two, which while the run moves is
  every frame. `ComposeGraphics` turns it into a picture on the CPU, a pixel of it to each 2x2 cell
  of frame pixels (`LIGHT_CELL`): each light a cached sprite of banded rings in its color
  (`Lighting.rings`, laid down with `Raster.oval`), laid over the dark with its shadows erased from a
  scratch copy first. The frame takes that picture in one GPU draw, multiplied (`Modulate`), with a
  little of it added back as `glow`. A light no frame has moved (`Lighting.version`), a paused
  run's, is not drawn again.
- It is built for old phones, and measured on the emulator before and after: the light costs the UI
  thread about 0.2 ms a frame. Keep it that way. Following the frame, it is built on every frame the
  run moves, where once it was built only on frames after a tick (88% of them at 60 Hz, 44% at 120
  Hz): never more than once a frame, so no dearer a frame, but that much more of it a second. On the
  CPU only plain copies (`Src`) and `SrcOver` are fast in Skia - adding light (`Plus`) or tinting it
  as it is drawn costs several times as much a pixel - which is why lights are laid over rather than
  added, and why each color of light is its own cached sprite. The first light, the bat's, lands on
  nothing but the dark, so it is copied down whole with the dark already in it and its shadows
  painted on in the dark's color (`layFirst`), which comes out the same pixel for pixel. Half the
  frame's resolution is a quarter of the pixels to fill, light and upload each time; the cost is a
  shadow's edge stepping two pixels at a time.
- A shadow is cast from the convex hull of the sprite's current frame (`Silhouettes`), out from its
  far side, so whatever throws one stays lit, and a creature's shadow beats its wings. Every light
  throws them, the shots' included; a light inside an outline (an elite's glow) throws none from it.
- Glints (`Gloss`): each frame's outline is taken as a rounded bevel, and every light reaching
  something with a `shine` adds a thin rim on the side it comes from, in its color - unless that
  thing stands in another's shadow. Sixteen directions, three steps, masks cached per frame and
  direction (`FrameCache`) and added after the light. They are meant to stay subtle and to help the
  player read which way the light falls and where things are; past the frame's edge the art counts
  as carrying on, so a rock's cut base never glints.
- Silhouettes and glints read the art through `Pixmap.readPixels`. A test double reads nothing and
  counts as its whole frame.
- `GlowSystem` is apart from all this: a small disc of each light's color added in the air over it
  (`Graphics.drawGlow`), after the second pass, by day too. It thins from the very middle
  (`Lighting.glowFalloff`), where a light holds and then falls, which drawn as a glow is a disc with
  an edge. Its strength goes with the hour, `GLOW_BY_NIGHT` to `GLOW_BY_DAY`, because a colored disc
  round every shot in a bright land reads as a balloon. `LightComponent.bloom` turns one light's
  down; the bat's is off, as a haze would only blur it. Every radius and color of a glow is a
  picture that is kept, so whatever animates one does it in steps, as the sun's bloom does.

## The wreckage

What blows knock loose is there to give things weight, and is for the eye alone: `Wreckage` reads
the run and never changes it, so a stage plays the same with all of it left out. Keep it so. What a
heavy blow does change, bouncing an enemy back, is not part of it; see How hard a blow lands in
[run.md](run.md).

- Everything a blow knocks loose goes the way the blow went, as far as its force carries it: chips
  out of the far side, the parts of what it kills, the blood, the fire and the smoke. A piece's own
  scatter is added to that, so a plain shot's wreck still opens out and a heavy shot's is swept off
  in a cone. A blast nothing flew into (`Blow.NONE`) goes evenly round.
- An orb's tail and the ice on the frozen are painted once into pictures and kept
  (`OrbitSystem.Tails`, one for each of 128 ways round the ring; `FrostSystem.paintIce`), then
  blitted. Drawn each frame out of ovals the tails alone took a third of the frame on Android, where
  every oval is a path of its own to the render thread, which the UI thread's time does not show.
  What picks a kept picture is in whole pixels: a box's width is its right less its left, a hair
  different wherever it is, and picked by that the tails were painted anew every frame.
- A heavy shot sheds sparks as it flies (`Wreckage.shed`), the frost beam flakes along its line
  (`snow`), and a thaw chips of ice (`thaw`).

- `DebrisSystem` flies the pieces: chips, tumbling rubble, dust, sparks, drops, and pieces cut from
  the sprite itself. They fall by their `DebrisMatter`, bounce, come to rest on the stage's `Ground`
  or on an obstacle's own outline, scroll off with it, and fall again if it is shot from under them;
  the lagoon's water swallows them with a splash. They are arrays, not entities, 480 at most, and
  the oldest gives way. Plain rubble is turned a row at a time.
- A piece of the art is a `Fragment`, cut by `cutUp` along the art's own edges: each section grows
  out from a line until it meets the next, and crosses from one color to another, or into an
  outline, only at a cost. A creature's lines are its `Anatomy`, a part each (see Coming apart in
  [creatures.md](creatures.md)); a rock's are points strewn over it as it breaks. A fragment turns
  by eighths, each a picture made the first time it is drawn and kept, and comes to rest on its
  longer side. A creature's frame is cut once a run and kept; a rock is cut as it breaks, since
  the endless stage never shows the same one for long. The Moth Queen's frame, the biggest, takes
  under a millisecond on a desktop.
- A `liquid` matter is blood: a drop drawn out along its flight, a stain where it lands, on the
  ground or on a rock, that dries from its ends, and a cloud in the lagoon's water. All blood goes
  through `Wreckage.bloodOf`, which is where the player's setting (`BloodSettings`) stops it.
- `ScarSystem` marks a blow where it struck, on the pixel of the frame it met, and keeps the last
  eight; see Wounds in [creatures.md](creatures.md). Both draw over the sprites and under the dark,
  which lights them with the rest. What glows - sparks, coals, a heavy blast's ring
  (`ShockwaveSystem`) - is drawn over it.
- A blow knocks what is drawn of a creature back (`TransformComponent.knock`), through the same
  offset that draws it between ticks, further the harder it lands. Its box never moves by it, so
  the next shot hits where it would have; only `RecoilSystem` moves the box, for a heavy blow. The
  gun's kick is a knock as well, on the bat.
- `CameraShake` jolts the picture by whole frame pixels, five at the most, through
  `Graphics.drawShifted`, which draws the run a second time, unmoved, in the few columns and rows
  the shift leaves bare. The HUD is outside it. Blows do not add up past the hardest of them.
- All of it runs on the run's ticks, the victory's and the interlude's included
  (`GameScreen.settle`), so a pause holds a cloud of dust where it hangs.

## Shots

**Shots.** `shot.png` holds two shapes, so that which shots hurt can be told without telling colors
apart: the bat's is a lance, slim and pointed, and everything hostile throws a fireball, round, in a
near-black rim that stands it out from the desert's noon as well as from the cave. Both are drawn by
`tools/generate_shot_sprite.py`. A shot lights the dark in its body's color (`SHOT_BODY_COLORS`),
which `SpriteSheetTest` holds to the sheet.

## The combo readout

**The combo readout** (`ComboMeter`) is the multiplier, its rung's title and a pip per kill toward
the next step, burning in a fire that comes off the letters themselves.

- `ComboHeat` is the ladder: which multiplier has which title, colors, size and strength of fire.
- `Graphics.textShape` gives the pixels a glyph is inked on, in the platform's own face.
  `ComboMeter` hands them to `ComboFire` where it is about to draw them, and only when the layout
  has changed.
- `ComboFire` works out how far each of its cells is from the nearest ink and burns every cell in
  reach, the edges licking in and out, so flames come off every side of a letter and through its
  holes. Its strength, its reach and the sparks off it (`ComboSparks`) grow with the ladder and
  flare on a step.
- The letters are kept brighter than any flame (`BRIGHTEST_FLAME`): a fire as bright as they are
  swallows them. The score and the wave are drawn over it.
- Only the lit part of the grid is ticked and drawn. It ticks with the run, so a pause freezes it.

## The Caco Imp's fight

**The Caco Imp's fight.** The cave's boss is fought in five phases at fifths of its health
(`CACO_IMP_PHASE_*_AT`, as the Naga's), with `CACO_IMP_VITALITY` its extra health. By the time a
player reaches it their shots, orbs and wake light the cave from end to end, so nothing in the fight
rests on the dark: it is fought the same by day, as an endless round's boss.

- `CacoImpBrain` runs it: it smoulders on station; then charges (`CacoImpBrain.Move`: rest, wind up,
  rush, return); then hops between the top of the cave and the bottom, spitting embers as it lands;
  then by turns burns inside a fire shield, pressing forward, and goes cold and charges; and ends
  ablaze, charging in pairs, the second wound up faster, spitting and calling in strikers.
- The charge: a wind-up of `CACO_IMP_WINDUP_SECONDS` - rearing back, shuddering, washed white-hot
  (`TintComponent`), its light flaring and `SoundEffect.IMP_WINDUP` playing - then a rush along the
  line through where the bat was, aimed once, out of whichever edge it crosses, and back in from the
  right. A run's every tell must survive a frame lit by the bat: the boss is drawn under the dark,
  so the bat's cyan light tints its wash, and its hit flash would bury it, which is why the brain
  swaps in a colorless `HitFlashComponent` through the wind-up and the rush. The sound and the
  shudder are what nothing on screen can hide. It fires only on station.
- Embers (`ShotPattern.EMBER`, `EmberComponent`, `EmberSystem`) are enemy shots fanned wide of the
  bat, so its own gun, firing ahead, does not put them out by the way; they slow to a hang, flash,
  and burst into a ring where they hang. One shot down or spent on the bat goes without its ring.
  The system holds no ember across ticks, and the run fires the ring (`burstEmber`).
- The fire shield is the factory's `ShieldComponent`, down until the brain raises it, in the shield's
  ordinary bubble; shot down or burnt out, the imp goes cold - light out, washed ashen, silent - and
  only charges, every shot landing.
- Its health bar is pinned under the timer (`BOSS_BAR_*`, shared with the Sand Wyrm), since it
  charges out of the frame. Its light is the factory's `LightComponent`, changed in place: only its
  intensity moves tick to tick, between two radii and colors, since a light's sprite is cached by
  radius and color, never by strength.

## The frame and its timing

**Timing.** The shared `GameLoop` clamps a frame's delta to 50 ms, so a resume cannot fast-forward
the run. `GameScreen` steps `world.update` in fixed 19 ms ticks (`TICK_INITIAL`), and everything
that paces gameplay - `EnemyGenerator`, `ObstacleGenerator`, the stage clock - is fed that tick.
Never pace gameplay with the wall clock or a coroutine: a paused game has to be a paused stage. On
Android the loop marks each frame's `Screen.update` and `Screen.present` in the system trace
(`FrameTrace`), and the activity marks the frame's drawing (`Frame.draw`), so a Perfetto or Android
Studio trace shows what a slow frame spent its time on.

**Between ticks.** The ticks come 52.6 times a second, which no screen's refresh divides into: drawn
as the ticks left it, the run repeated a picture about seven times a second at 60 Hz and went two
frames and three by turns at 120 Hz. So a frame is drawn part of the way between two ticks, by
`World.interpolation`, the share of a tick the frame has run past the last one, which
`GameScreen.present` sets. The run is drawn a tick behind where it stands, and only drawn so:
collisions, spawns and every rule read `TransformComponent.rect`, and nothing of the simulation
changed with it.

- `InterpolationSystem`, first in `GameScreen`'s order, remembers each box's corner before the tick
  moves it. Whatever draws at a box adds its `drawOffsetX` and `drawOffsetY` at the frame's
  interpolation and then rounds to the pixel as it always has, so a sprite and its bar, bubble,
  halo, sparks, light, shadow, glints and weather marks move on the grid together: `RenderSystem`,
  `HealthBarSystem`, `ShieldSystem`, `AuraSystem`, `TrailSystem`, `FloatingTextSystem`,
  `LightingSystem` and the `WeatherSystem`'s marks. A new system that draws at a box does the same,
  or what it draws trembles against the rest.
- Something made since the last tick is drawn where it is, a recycled id included, since a new
  component remembers nothing. A box moved further in a tick than anything flies (32 frame pixels;
  the fastest flies 8) is drawn where it landed, not slid across the frame. A shot or a wake segment
  made off something that moves starts from where that is drawn (`TransformComponent.startFrom`), or
  it would leave a tick's flight ahead of its gun, or show over the bat's back.
- The scrolling ground is drawn the same share of a tick short of where the tick scrolled it
  (`SkySystem.drawGround`, `EndlessScenerySystem.drawnScroll`), so what stands on it keeps its
  footing. The endless land keeps a chunk until it is a column past the frame's left edge, which is
  as far back as the frame ever draws it.
- A run held still - paused, or under the level-up dialog or "stage complete" - is drawn at 1, where
  everything stands, and so is the run that carries on, until a tick has moved it on. What was moved
  in between, outside a tick (the orbs a pick places under its dialog), the next tick remembers
  where it was put, so it is never slid there. At 1 everything is drawn just as it was before there
  was interpolation, and so it is in a world nobody sets it on, as in the tests.
- Still drawn as the tick leaves it: the weather's particles, the frost beam, a sprite's turn, the
  sky's meteor, stars, sun and moon. The bat follows a finger a tick later than it did.

**The frame's shape is part of the game design.** It is 16:9, 640x360 - `FRAME_BUFFER_WIDTH` and
`FRAME_BUFFER_HEIGHT` in `:game`, which both hosts and the recorder hand the engine - and spawn
points, boss stations, the overlays' rows and the desert's sky are laid out against it. Speeds are
in frame pixels, so a wider frame shows more of a stage at once rather than a faster one.
`gameover.png`, from artwork hand-drawn for the 480x320 frame the game had before, is centered on
it.
`FrameFit` fits it to the screen according to the player's `DisplayMode` (stretch, black bars, or
the default ambient bars) and maps touches back through the same rectangle. Do not widen the
playfield for wide screens; it would change difficulty by device.
