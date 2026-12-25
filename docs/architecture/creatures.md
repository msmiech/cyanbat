# Bosses, wounds and elites

Part of the notes for coding agents; [AGENTS.md](../../AGENTS.md) has the rules that hold everywhere
and the list of these files.

## How enemies move

**How enemies move.** Each `EnemySpecies` names an `EnemyMovementType`, and `EnemyBehaviorSystem`
(`:engine`) flies it. No two species of a stage share one, so a kind can be told by how it comes.

- Whatever comes at the bat warns first - it slows, backs off, shudders, masses or sinks - and then
  commits to where the bat was at that moment. Nothing is steered once it has committed, so a player
  who has seen the warning can always step aside.
- Everything a pattern goes by is in its `EnemyBehaviorComponent` (`state`, `stateTime`, `aimX`,
  `aimY`, `turns`), never in the system or anywhere else: the recorder's autopilot copies the
  component and flies the copy ahead to see where the enemy will be.
- Every timer runs on the enemy's own clock (`PaceComponent`), so a wounded one flies the same
  shape, slower.
- A swarm's members are told apart by their `phase` and `offsetY` alone. None looks at another.
- A pattern that changes lanes keeps inside the frame (`EnemyBehaviorSystem.frameHeight`).

`EnemyBehaviorSystemTest` holds every pattern to these. A change to a pattern changes the game's
balance as much as a change to a number does: fly the stage on Hard before and after.

**How bosses move.** Each phase of a boss is told from the last by how it flies, not only by its
gun:

- `MothQueenBrain`: a figure eight; then from perch to perch, holding her fire on the wing; then the
  eight again, faster, and every few seconds a sweep across the frame, for which she comes level
  with the bat, shaking and turning gold.
- `CacoImpBrain`: see The Caco Imp's fight in [rendering.md](rendering.md).
- `SandWyrmBrain` (`Breach`, picked by `breachFor`): single arcs; arcs in pairs; then by turns a
  skim along the top of the sand, an eruption straight up under the bat, its sand boiling for longer
  first, and an arc.
- `NagaBrain`: in its third phase and its last it also sprays (`spraysOn`): it draws itself up,
  shivering, and brings its head down spitting a curtain of bolts with one gap in it, never at the
  edge.
- `SkyViperBrain`: swoops and weaves; then rain and a climb, a swoop from below; then all of them
  faster.

## Bosses with a body

**Bosses with a body.** The Sand Wyrm is a head plus nine plates, each an entity, laid by
`SandWyrmBrain` along the path the head has flown. The Naga is a hooded head plus twelve parts, laid
by `NagaBrain` along a curve from where it came up out of the water to its head while it rears and
strikes, and along its head's path while it swims; it changes between the two only under the water.
Every part carries a `BossPartComponent`: a shot that hits a part lands on the head, which carries
the health (a plate passes on only its `share` of it). A shot lands on the boss once and spends one
pierce on it, however many parts it meets (`GameScreen.hasAlreadyStruck`); one that meets the head
lands there, whole. What the brains share is in `BossBody.kt`: `BodyTrail`, the head's path and the
walk back along it that a body is laid by; `placeAlong`, which puts a part down turned to lie toward
the one ahead; and `VolleyQueue`, which fires what a brain asks for through its boss's gun.
Nothing but the bat's weapons wears down any boss, these or the others: the bat
flying into one lands nothing. The brain holds the plates' ids for the whole fight, which is safe
only because nothing else moves, culls or kills them; `GameScreen` removes them when the boss dies.
Its health bar is pinned to the screen (`HealthBarComponent.pinnedTo`), because the head spends half
the fight under the sand. The Naga's is pinned for the same reason, and its fight is five phases, at
fifths of its health (`NAGA_PHASE_*_AT`), where every other boss changes phase at its wounds' marks.
The Sky Viper is a head, a pair of wings and ten parts, all laid by `SkyViperBrain` back along the
path its head has flown, the wings on a walk of their own since they sit among the parts. Its art
faces left like every hostile's, and nothing flips a sprite, so it only ever flies leftward, or as
near straight up or down as a dive needs (`STEEPEST`); a head turned past straight up would fly
upside down. It goes out of sight after every pass and starts the next from out of sight, so its
body is never seen to jump.

## Wounds

**Wounds.** Every creature's sheet - the bat's, the enemy sheets, the boss sheets - stacks each
frame three times, top to bottom: unhurt, wounded, battered (`WOUND_ROWS`). `WoundSystem`
moves a sprite down a row as its health falls past `WOUND_MARKS`, read off the health every tick, so
healing undoes it. The bosses change phase at the same marks.

- A creature's pixmap is three pictures tall. Its sprite must set `srcHeight` to one row - the
  default is the whole pixmap - and anything sized off the sheet divides by `WOUND_ROWS`.
- The Sand Wyrm's plates and the Naga's parts have no health; their brains draw them from the head's
  row. The sand plume and the Naga's splash are drawn on the top row only.
- The dead are left alone: the bat falls on its one-row death sheet, which is drawn battered.
- A wound also slows an ordinary enemy: `GameScreen` sets its `PaceComponent` from the row
  (`WOUNDED_PACE`, `WOUNDED_FIRE_RATE`) through `WoundSystem`'s callback. A pace is a clock of the
  entity's own, read by the movement, behavior, animation and weapon systems, so a slowed pattern
  keeps its shape and only takes longer. Bosses carry no pace and are never slowed. The recorder's
  forecast copies the pace, or it would dodge a wounded enemy where it is not going to be.
- A generator draws each wound from the creature's own parts (`pa.notch`, `pa.crack`, `pa.ring`,
  `pa.tear`) so it stays put through the animation, and writes the rows with `pa.save_rows`.
  `SpriteSheetTest` checks that every wounded frame differs from the one above it.
- The rows are how badly it is hurt; where it was hit is a `ScarSystem` mark, burnt into the sprite
  at the pixel the shot met. Crossing into a row also sheds bits of it (`Wreckage.tear`), and a
  wounded creature smokes, a battered one with sparks.

## Coming apart

- What a creature breaks into is its `Anatomy`, on it from its spawn as an `AnatomyComponent`: a
  `Section` for each part - head, wing, claw, the halves of a shell - with the line down the middle
  of it in each frame, in pixels of the frame. The outline is not given; `cutUp` finds it in the
  art, so the lines only have to be on the right part.
- A section's `Tissue` is how it flies: a shell skips along the ground, a wing comes down last, from
  side to side, a wisp's fire goes up. All of them stay under a stage's dark, as the creature did,
  the wisp's included. A battered creature may have lost a part already, and then throws one fewer.
- A new creature, or one drawn in a new pose, needs its lines measured on the unhurt row, which do
  for the wounded two as well. `AnatomyTest` finds a line with nothing under it; whether the parts
  look like parts has to be looked at.
- `Blood` is what it bleeds: green or lime for insects and the like, violet for imps and the Naga,
  red for beasts and fish, amber for worms and the crab, nothing for the wisp and the djinn. None is
  the bat's cyan. Without blood (Settings) it comes apart the same, its cut edges outlined instead.

## Elites

**Elites.** From a stage's second minute, a group can arrive with an elite in it: a loner, one of a
swarm, or a formation's leader.

- `WaveDesign.eliteChance` is rolled once per group in `EnemyGenerator.spawnGroup`. Boss summons
  skip that roll, so a boss never calls up an elite.
- An elite has `ELITE_HIT_POINT_FACTOR` its kind's health (not its shield), and fires its kind's
  gun - or the issued one, for a kind that carries none, aimed for one that comes from behind - at
  `ELITE_FIRE_INTERVAL_FACTOR` the interval. Its `ElitePalette` is the color of its `AuraComponent`
  and of its `shot.png` colorway.
  `SpriteSheetTest` holds each colorway's body to its palette's rim.
- `GameScreen` reads its `EliteComponent` as it dies, to pay `ELITE_SCORE_FACTOR` and
  `ELITE_EXPERIENCE_FACTOR` kills' worth; it is still one kill to the streak.
- Shot down by the bat's weapons, it also drops a power-up (`GameScreen.dropPowerUp`): a silver plus
  spinning on the spot, drifting with the scenery from inside the frame. It collides as
  `CollisionGroup.PICKUP`, which meets the bat and nothing else, and holds nothing: flying into it
  draws `PowerUp.roll` from what the run can still use, then and there, and takes it as a pick is
  taken (`takePowerUp`), banner and all, with a chime of its own (`SoundEffect.POWER_UP`), but with
  no dialog and so no grace. In the dark it is a light, at z 16 over the dark. Nothing drops once
  the stage is won, and nothing is taken.
- An aura's halo is drawn between two `RenderSystem` passes: the scenery strip (below z 0), then
  every other sprite. In one pass the strip covered every halo in the jungle and the cave.
