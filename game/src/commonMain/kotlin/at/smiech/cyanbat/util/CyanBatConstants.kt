package at.smiech.cyanbat.util

import kotlin.math.roundToInt

/**
 * The frame every screen draws, in framebuffer pixels: 16:9, the shape of most
 * phones held sideways and most monitors. It is also the playfield, the same on
 * every device, which spawn points, boss stations, the overlays and the desert's
 * sky are laid out against. Each host hands it to the engine.
 */
const val FRAME_BUFFER_WIDTH = 640
const val FRAME_BUFFER_HEIGHT = 360

/** The fixed simulation tick, in seconds. */
const val TICK_INITIAL = 0.019f

/** Seconds between the bat's automatic shots. */
const val SHOT_INTERVAL_SECONDS = 1f

/** Shot travel per tick, in framebuffer pixels. Enemies close at 1.2-2.5, so this outruns them. */
const val SHOT_SPEED = 4f

/** Length of the vibration when the bat takes a hit, in milliseconds. */
const val HIT_VIBRATION_MILLIS = 250L

/**
 * The pause overlay's dimming. It dims rather than hides the run, so the player can still see what
 * they are about to fly back into.
 */
const val PAUSE_DIM = 0xB4000000.toInt()

/**
 * How long the pause overlay ignores a tap: long enough to outlast the finger lift at the end of
 * the Android back gesture that paused the game, short enough to go unnoticed.
 */
const val RESUME_ARMING_SECONDS = 0.35f

/**
 * The knob of the stick a thumb puts down (see VirtualStick), in frame pixels. The disc round it is
 * as wide as the player's sensitivity, `StickSensitivity.radius`.
 */
const val STICK_KNOB_RADIUS = 20

/**
 * The stick's colors: cool and see-through, as the bat it flies under. The disc's outermost ring is
 * dark and the one inside it light, so it reads over any stage. The stick is only drawn held; the
 * pause button, drawn in its colors, uses the dimmer [STICK_RIM_COLOR] while no finger is on it.
 */
const val STICK_BASE_COLOR = 0x46000000
const val STICK_SHADOW_COLOR = 0x70000000
const val STICK_RIM_COLOR = 0x80B8F4FF.toInt()
const val STICK_RIM_HELD_COLOR = 0xD0C8F8FF.toInt()
const val STICK_KNOB_HELD_COLOR = 0xC000D8F8.toInt()

/**
 * The pause button of a platform with no Back to pause with (iOS), in frame pixels: a disc at the
 * top right, under the bat's level, drawn in the stick's colors. It takes a touch well beyond what
 * is drawn - the frame's corner left to [PAUSE_BUTTON_TOUCH_LEFT] and down to
 * [PAUSE_BUTTON_TOUCH_BOTTOM], and the bars beside and above it - since a fingertip covers far more
 * of the frame than the disc does. Only a finger put down there presses it; one steering the bat
 * into the corner does not.
 */
const val PAUSE_BUTTON_RADIUS = 11
const val PAUSE_BUTTON_X = FRAME_BUFFER_WIDTH - 5 - PAUSE_BUTTON_RADIUS
const val PAUSE_BUTTON_Y = 28 + PAUSE_BUTTON_RADIUS
const val PAUSE_BUTTON_TOUCH_LEFT = FRAME_BUFFER_WIDTH - 56
const val PAUSE_BUTTON_TOUCH_BOTTOM = 64

/**
 * The pause button's disc, darker than the stick's since it sits among the scenery hanging from the
 * top of the frame, and its sign, nearly opaque, so it reads over any stage at a glance.
 */
const val PAUSE_BUTTON_FILL = 0x80000000.toInt()
const val PAUSE_BUTTON_SIGN_COLOR = 0xE8E8FCFF.toInt()

/**
 * The pause screen's Quit button, where there is no Back to quit with, in frame pixels: centered
 * under the line that says how to resume. A tap within [QUIT_BUTTON_SLOP] of it counts, so the
 * target is about as tall as a fingertip.
 */
const val QUIT_BUTTON_WIDTH = 180
const val QUIT_BUTTON_HEIGHT = 30
const val QUIT_BUTTON_TOP = 212
const val QUIT_BUTTON_SLOP = 8

/**
 * How long the game over screen ignores a tap. Longer than the other overlays: a player steering
 * with a finger down tends to lift it only once the screen has changed.
 */
const val GAME_OVER_ARMING_SECONDS = 0.8f

/**
 * Scoring. Only kills score, and every unbroken run of [HITS_PER_MULTIPLIER_STEP]
 * kills raises the multiplier by one, with no ceiling: thirty kills pays x11 a
 * kill, a hundred x34. Raise the step to make combos rarer.
 */
const val POINTS_PER_HIT = 50
const val HITS_PER_MULTIPLIER_STEP = 3

/**
 * The combo readout; see ComboMeter and ComboHeat. Cold, it is a line at the HUD's size. Burning,
 * its count grows by [COMBO_COUNT_GROWTH] per doubling of the multiplier, up to
 * [COMBO_COUNT_MAX_SIZE], the most it can grow without crowding the wave readout above it, and its
 * title is set small beside it at [COMBO_TITLE_SIZE].
 */
const val COMBO_FONT_SIZE = 15
const val COMBO_TITLE_SIZE = 12
const val COMBO_COUNT_GROWTH = 3.4f
const val COMBO_COUNT_MAX_SIZE = 32

/**
 * How much the count swells when it steps up, and the title on a new rung, easing back over
 * [COMBO_POP_SECONDS]: long enough to catch the eye, over before the next kill.
 */
const val COMBO_POP_SECONDS = 0.35f
const val COMBO_POP_GROWTH = 0.5f
const val COMBO_TITLE_POP_GROWTH = 0.3f

/**
 * The readout's fire, as the heat of the letters it burns off; flames stand about as many cells
 * tall as their heat, a cell being two pixels square. The first step gets the least, a lick of
 * flame; SUPERNOVA the most, reaching up behind the wave readout and the score.
 *
 * How far the fire spreads from the letters on every side, in cells, grows the same way, from
 * [COMBO_FLAME_MIN_REACH] to [COMBO_FLAME_MAX_REACH], and a flare adds [COMBO_FLARE_REACH].
 */
const val COMBO_FLAME_MIN_HEAT = 4
const val COMBO_FLAME_MAX_HEAT = 26
const val COMBO_MIN_FLAME_STRENGTH = 0.15f
const val COMBO_FLAME_MIN_REACH = 1f
const val COMBO_FLAME_MAX_REACH = 3f
const val COMBO_FLARE_REACH = 1.6f

/**
 * A step flares the fire by [COMBO_FLARE_HEAT] of its own heat, a kill by [COMBO_KILL_FLARE] of
 * that, and either dies back over [COMBO_FLARE_SECONDS].
 */
const val COMBO_FLARE_HEAT = 0.5f
const val COMBO_KILL_FLARE = 0.4f
const val COMBO_FLARE_SECONDS = 0.5f

/**
 * Past the last named rung the fire cycles through every color on the ladder and back, this many
 * times a second at SUPERNOVA's multiplier, and as many again for every doubling of it.
 */
const val COMBO_SUPERNOVA_CYCLES_PER_SECOND = 0.35f

/**
 * The bat's health, and what a hit or one of the bat's shots deals: three hits and the bat is done.
 */
const val PLAYER_MAX_HIT_POINTS = 100
const val DAMAGE_PER_HIT = 34

/**
 * Wounds. Every creature's sheet stacks it three times, top to bottom (unhurt, wounded, battered),
 * and a row takes over as its health falls to each of these marks; see WoundComponent. The bosses
 * change phase at the same marks, so every creature looks hurt at the same point of its bar, and a
 * boss looks as far through its fight as it is.
 */
const val WOUNDED_AT = 0.66f
const val BATTERED_AT = 0.33f
val WOUND_MARKS = floatArrayOf(WOUNDED_AT, BATTERED_AT)
const val WOUND_ROWS = 3

/**
 * What a wound costs an ordinary enemy, per row of [WOUND_MARKS]: its pace (flight, pattern and
 * wingbeat) and its rate of fire, as fractions of its own. A hurt enemy straggles behind its group,
 * rewarding the player for finishing what they started. Bosses keep full pace: their fights
 * escalate as they are hurt.
 */
val WOUNDED_PACE = floatArrayOf(1f, 0.8f, 0.6f)
val WOUNDED_FIRE_RATE = floatArrayOf(1f, 0.75f, 0.5f)

/**
 * Obstacles are scenery a shot clears rather than targets that soak hits: one shot destroys one.
 */
const val DESTRUCTIBLE_HIT_POINTS = DAMAGE_PER_HIT

/**
 * A shot is spent by whatever it touches, whether or not that dies. A single point, since enemies
 * deal less than a hit's worth and a shot with more would punch through them.
 */
const val SHOT_HIT_POINTS = 1

/**
 * The bat's health bar, in framebuffer pixels: thick enough to read on a phone,
 * clear of the sprite.
 */
const val HEALTH_BAR_HEIGHT = 3f
const val HEALTH_BAR_OFFSET_Y = 2f

/**
 * Damage numbers over a hit enemy. They rise a little under a pixel per tick (about 31 px a second)
 * and are gone within a second, so a busy screen does not fill up with them.
 */
const val DAMAGE_TEXT_FONT_SIZE = 12
const val DAMAGE_TEXT_DURATION_SECONDS = 0.7f
const val DAMAGE_TEXT_RISE_PER_TICK = 0.6f

/**
 * The cyan wake behind the bat. Segments drift at the scenery's speed, so the wake hangs in the
 * world rather than being towed behind the sprite. The cadence is set by the bat's top speed: at
 * full tilt it covers about 12 px between segments, so they still touch.
 */
const val TRAIL_DRIFT_PER_TICK = -2f
const val TRAIL_INTERVAL_SECONDS = 0.03f

/** How long a wake segment lives: half a second of drift is roughly a bat-length of wake. */
const val TRAIL_DURATION_SECONDS = 0.5f

/** What a segment shrinks to by the end, so the wake tapers rather than ending square. */
const val TRAIL_MIN_SCALE = 0.15f

/**
 * A segment's size relative to the bat's frame: a quarter of its width, and the height of the tail
 * that sheds it.
 */
const val TRAIL_SEGMENT_WIDTH_FRACTION = 0.25f
const val TRAIL_SEGMENT_HEIGHT_FRACTION = 0.25f

// --- Stage progression -------------------------------------------------------------------------
//
// A stage is a stack of one-minute waves ending in a boss. These numbers are the whole difficulty
// curve; StageProgression only reads them against the clock. Which species each wave sends is part
// of a stage's design, in StageDesign.

/** A wave lasts a minute, the unit players already count a run in. */
const val WAVE_DURATION_SECONDS = 60f

/** The wave index the boss arrives on: stage 1's boss arrives at five minutes. */
const val BOSS_WAVE = 5

/** What each stage adds over the one before: everything scaled, spawn gaps included. */
const val STAGE_DIFFICULTY_STEP = 0.35f

/**
 * Spawn density, in seconds between arrivals. The opening is sparse, giving the player room to
 * breathe; the floor is set by the bat's one-second fire rate, since any tighter and enemies arrive
 * faster than they can be shot.
 */
const val OPENING_SPAWN_INTERVAL_SECONDS = 2.6f
const val MINIMUM_SPAWN_INTERVAL_SECONDS = 0.9f

/**
 * How far either side of the interval a spawn may land, as a fraction of it, so spawns do not fall
 * into a memorizable rhythm.
 */
const val SPAWN_INTERVAL_JITTER = 0.3f

/**
 * Enemy health per wave, in units of the bat's 34-damage shot: the opening wave dies to one shot,
 * the wave before the boss takes three.
 */
const val ENEMY_BASE_HIT_POINTS = 34
const val ENEMY_HIT_POINTS_PER_WAVE = 17

/**
 * What an enemy takes off the bat's 100-point bar: the opening wave can hit it
 * eight times, the last wave three.
 */
const val ENEMY_BASE_DAMAGE = 12
const val ENEMY_DAMAGE_PER_WAVE = 6

/**
 * Closing speed, as a fraction added per wave. Small on purpose: enemies that outran the bat's
 * shots could only be dodged, not fought.
 */
const val ENEMY_SPEED_PER_WAVE = 0.1f

/**
 * The boss's health and contact damage at stage 1's difficulty. The health is a fight length
 * against the bat that reaches it, which by then is many power-ups strong: a damage build takes
 * about half a minute, others a minute or more, leaving every phase room to play out. Its contact
 * damage is deliberately worse than anything else in the stage.
 */
const val BOSS_HIT_POINTS_PER_STAGE = 10240
const val BOSS_DAMAGE_PER_STAGE = 50

/**
 * How much bigger the Caco Imp is drawn than the sheet's enemies; its collision box grows with it.
 */
const val BOSS_SPRITE_SCALE = 3f

/**
 * The health bar of a boss that spends part of its fight out of sight (the Sand Wyrm under the
 * sand, the Caco Imp in the dark), pinned under the stage timer rather than hung under the boss.
 * The Moth Queen is always in sight and wears hers under her.
 */
const val BOSS_BAR_WIDTH = 200
const val BOSS_BAR_TOP = 25
const val BOSS_BAR_HEIGHT = 4

/** Banked for clearing the stage, on top of what the run scored. */
const val STAGE_COMPLETE_BONUS = 10_000

/** How long the wave and boss announcements stay up, in seconds. */
const val WAVE_BANNER_SECONDS = 2.2f

/** Font size of the wave and boss announcements. */
const val BANNER_FONT_SIZE = 26

/** How long an achievement just earned is named along the bottom of the frame, in seconds. */
const val ACHIEVEMENT_NOTICE_SECONDS = 3f

/** Font size of an achievement's notice. */
const val ACHIEVEMENT_NOTICE_FONT_SIZE = 14

/**
 * The baseline of an achievement's notice: along the bottom of the frame, under the stage complete
 * overlay's last line and clear of the edge for the letters that hang below it.
 */
const val ACHIEVEMENT_NOTICE_Y = 346

/** Font size of the stage timer, top center. */
const val STAGE_TIMER_FONT_SIZE = 18

/**
 * How long the victory overlay ignores input, in seconds. Longer than the pause overlay's, since
 * the player may still be steering when it comes up, and the fanfare's drop deserves a moment.
 */
const val STAGE_COMPLETE_ARMING_SECONDS = 1.2f

/**
 * When the victory fanfare comes in after the boss goes down, in seconds: after the boss's blast
 * and its aftershocks, so the two are heard one after the other.
 */
const val VICTORY_FANFARE_DELAY_SECONDS = 0.8f

/**
 * Where the fanfare's drop lands, from its first note: six beats at 120 BPM. Set by
 * tools/generate_victory_music.py (LANDING_BEAT); change the two together.
 */
const val VICTORY_FANFARE_LANDING_SECONDS = 3f

/**
 * How long the run plays on after its boss goes down before the stage complete overlay comes up, so
 * the overlay lands on the fanfare's drop. The player can keep flying meanwhile.
 */
const val STAGE_COMPLETE_DELAY_SECONDS =
    VICTORY_FANFARE_DELAY_SECONDS + VICTORY_FANFARE_LANDING_SECONDS

/**
 * How far a blast or a break drifts each tick, in framebuffer pixels: left with the scenery, so it
 * stays where the thing was in the world.
 */
const val BURST_DRIFT = -1f

/**
 * When the boss's wreck bursts again after its first blast, in seconds: the blasts in
 * bossDeath.wav, from tools/generate_combat_sounds.py (AFTERSHOCKS). Change the two together, or
 * the blasts heard and seen drift apart.
 */
val BOSS_AFTERSHOCK_SECONDS = floatArrayOf(0.2f, 0.42f, 0.66f)

/**
 * The first aftershock's size against the part of the boss it goes off on, and how much smaller
 * each later one is. Nearly the boss's own blast, since a fireball fills only the middle of its
 * frame; dying away, so it reads as the wreck bursting rather than more bosses dying.
 */
const val BOSS_AFTERSHOCK_SCALE = 0.9f
const val BOSS_AFTERSHOCK_FALLOFF = 0.85f


// --- Enemy groups, shields and fire ------------------------------------------------------------
//
// What each species does is in EnemySpecies and which wave sends what in StageDesign; these are the
// numbers underneath.

/**
 * A shield handed out by a wave's shieldChance, as a fraction of the enemy's own health: under one,
 * so a shielded enemy takes an extra shot rather than twice as many.
 */
const val WAVE_SHIELD_FRACTION = 0.6f

/**
 * A swarm's size: [SWARM_SIZE], plus [SWARM_SIZE_PER_TWO_WAVES] every two waves, up to
 * [SWARM_SIZE_MAX], which keeps a late swarm from being a wall.
 */
const val SWARM_SIZE = 5
const val SWARM_SIZE_PER_TWO_WAVES = 1
const val SWARM_SIZE_MAX = 7

/** How loosely a swarm is packed around its path, in framebuffer pixels either way. */
const val SWARM_SPREAD_X = 40f
const val SWARM_SPREAD_Y = 22f

/** A V formation: how far each rank sits behind the one in front and out to either side. */
const val FORMATION_RANK_SPACING_X = 22f
const val FORMATION_RANK_SPACING_Y = 17f
const val FORMATION_RANKS = 2

/**
 * How much room a group needs from the top and bottom edges, so its path never
 * carries its outer members off screen: a sway of up to about 40 px, plus the
 * widest rank or scatter, plus half a sprite.
 */
const val GROUP_EDGE_MARGIN = 85f

/**
 * Where a hovering or diving enemy stops, as a fraction of the framebuffer width, picked per enemy:
 * on screen and in reach, while leaving the bat room to get out of the way.
 */
const val HOLD_X_MIN_FRACTION = 0.5f
const val HOLD_X_MAX_FRACTION = 0.82f

/**
 * The most of an armed enemy's first interval it waits before its first volley, as a fraction, so a
 * formation spawned on one tick does not fire as one.
 */
const val FIRST_SHOT_JITTER = 0.6f


// --- The Moth Queen ----------------------------------------------------------------------------
//
// Stage 1's boss. Three phases marked by her health: each raises her shield, and she speeds up and
// calls in wasps as she goes.

/** Her sheet: four frames of wingbeat, 96 by 80, the footprint of the Caco Imp. */
const val MOTH_QUEEN_FRAME_WIDTH = 96
const val MOTH_QUEEN_FRAME_COUNT = 4
const val MOTH_QUEEN_FRAME_SECONDS = 0.11f

/**
 * How far inside her frame her hit box sits; much of a moth's frame is the air between its wings.
 */
const val MOTH_QUEEN_COLLISION_TOLERANCE = 14f

/** The colorway of shot.png her bolts are drawn in: rose, like her wings. */
const val MOTH_QUEEN_SHOT_VARIANT = 6

/** The health fractions at which she changes phase; see [WOUND_MARKS]. */
const val MOTH_QUEEN_PHASE_2_AT = WOUNDED_AT
const val MOTH_QUEEN_PHASE_3_AT = BATTERED_AT

/**
 * The shield she raises at each change of phase, as a fraction of her full health. It does not
 * recharge: a wall to break through once per phase.
 */
const val MOTH_QUEEN_SHIELD_FRACTION = 0.12f

/** Seconds between the wasp swarms she calls in from phase two on, and once she is enraged. */
const val MOTH_QUEEN_SUMMON_SECONDS = 9f
const val MOTH_QUEEN_ENRAGED_SUMMON_SECONDS = 7f

/** How much faster she flies her figure eight in the last phase. */
const val MOTH_QUEEN_ENRAGED_TEMPO = 1.6f

/**
 * Her perches, in the second phase: how fast she glides from one to the next, and how long she
 * hangs at each, long enough for a ring as she settles and a bolt after it.
 */
const val MOTH_QUEEN_PERCH_SPEED = 2.6f
const val MOTH_QUEEN_PERCH_SECONDS = 1.8f

/**
 * Her sweep, in the last phase: how long she flies between two, how long she gathers for one,
 * coming level with the bat and shaking the dust off her wings (the tell), and how fast she comes.
 */
const val MOTH_QUEEN_SWEEP_REST_SECONDS = 6.5f
const val MOTH_QUEEN_SWEEP_TELL_SECONDS = 1.1f
const val MOTH_QUEEN_SWEEP_SPEED = 6.2f

/** The wash on her as she gathers for a sweep: the gold of her own dust. */
const val MOTH_QUEEN_SWEEP_TINT = 0xFFFFE6A0.toInt()

/**
 * What one of her bolts deals, as a share of her contact damage (about 67, since
 * she is fought at the strength she had as stage 2's boss; see StageDesign.JUNGLE).
 * A ring bolt costs about a fifth of the bat's bar and an aimed one a little under
 * a third, since her rings put a dozen bolts on screen.
 */
const val MOTH_QUEEN_RING_DAMAGE = 0.3f
const val MOTH_QUEEN_FAN_DAMAGE = 0.45f


// --- Experience and power-ups ------------------------------------------------------------------
//
// A second curve running against the stage's: the stage gets harder on a clock, the bat stronger on
// kills, and a run is the race between them. Experience is per run and never persisted.

/**
 * What a kill is worth, scaled by its wave so pressing on beats farming the opening minute, where
 * enemies die to a single shot.
 */
const val XP_PER_KILL = 10
const val XP_PER_KILL_PER_WAVE = 6

/** What killing the stage's boss is worth: roughly a late level on its own. */
const val XP_PER_BOSS = 250

/**
 * What the first level up costs, and what each later one adds: often enough that picks matter,
 * rarely enough that the dialog is an event rather than an interruption.
 */
const val XP_FIRST_LEVEL = 50
const val XP_LEVEL_STEP = 35

/** How many power-ups each level up offers. */
const val POWER_UP_CHOICES = 3

/**
 * Rapid Fire, as a multiplier on the gap between shots. The floor is a little over three shots a
 * second: past that the bat is a wall of bullets and dodging stops mattering.
 */
const val RAPID_FIRE_FACTOR = 0.82f
const val MIN_SHOT_INTERVAL_SECONDS = 0.3f

/**
 * Spread Shot: each pick adds one shot to the fan, which stays centered on straight ahead. The cap
 * keeps the spread readable.
 */
const val MAX_EXTRA_SHOTS = 4
const val SPREAD_ANGLE_DEGREES = 9f

/** Vitality and Heavy Rounds, which have no ceiling. */
const val VITALITY_HIT_POINTS = 25
const val HEAVY_ROUNDS_DAMAGE = 12

/**
 * Heavy Rounds makes the bat's shots bigger with their damage: each pick draws the shots and orbs a
 * share bigger, and their boxes with them, and widens the orbs' ring by the same share so the bigger
 * orbs stay clear of the bat. The size stops growing after [MAX_SHOT_SIZE_LEVEL] picks, where a fan
 * of bolts still reads as bolts rather than as a wall; the damage never does.
 */
const val SHOT_SCALE_PER_LEVEL = 0.2f
const val MAX_SHOT_SIZE_LEVEL = 3

/**
 * How heavy the bat's weapons land. What a blow throws about, and whether what it strikes is
 * bounced back, goes by its force: its weight times its speed, against the plain shot's, which is
 * 1. A shot weighs its area, so Heavy Rounds' picks take it to 1.4, 2 and 2.6, and a critical half
 * as much again. An orb is solid: heavier than a shot at the same size and slower with it, until
 * Rapid Fire turns the ring faster. The wake has no weight to speak of; its shock only jolts.
 * Nothing counts for more than [MOST_FORCE].
 */
const val CRITICAL_WEIGHT = 1.5f
const val ORB_WEIGHT = 1.5f
const val WAKE_FORCE = 0.6f
const val MOST_FORCE = 5f

/**
 * A blow harder than [RECOIL_FROM] bounces an ordinary enemy back for real, box and all: by
 * [RECOIL_PIXELS] for each plain shot's worth of force past it, and never by more than
 * [RECOIL_MOST]. The line is where a plain critical lands, so nothing bounces anything until Heavy
 * Rounds or Rapid Fire has built it up. An elite gives half as much, and what is frozen, with
 * nothing to hold on by, twice; a boss gives nothing.
 */
const val RECOIL_FROM = 1.5f
const val RECOIL_PIXELS = 4f
const val RECOIL_MOST = 14f
const val ELITE_RECOIL = 0.5f
const val FROZEN_RECOIL = 2f

/** How far the gun kicks what is drawn of the bat back, for each size Heavy Rounds has given it. */
const val GUN_KICK_PIXELS = 1f

/** The ring off a blow that bounces: how far out it runs per unit of force, and how briefly. */
const val BLOW_RING_REACH = 9f
const val BLOW_RING_SECONDS = 0.2f

/** How much bigger than its art a bolt or an orb is drawn after [level] Heavy Rounds picks. */
fun shotScaleAt(level: Int): Float = 1f + level * SHOT_SCALE_PER_LEVEL

/**
 * Armor Plating, as a multiplier on incoming damage, floored well above zero: a bat that cannot be
 * hurt has no run left to play.
 */
const val ARMOR_FACTOR = 0.85f
const val ARMOR_FLOOR = 0.4f

/**
 * Mercy invulnerability after a hit, without which one obstacle would strip the whole bar while the
 * sprites overlap; Second Wind lengthens it, up to the cap.
 */
const val PLAYER_HIT_COOLDOWN_SECONDS = 0.5f
const val SECOND_WIND_SECONDS = 0.3f
const val MAX_HIT_COOLDOWN_SECONDS = 1.5f

/**
 * The grace after a level-up pick, when nothing can hurt the bat: the run comes back with whatever
 * was bearing down on it still there, and the finger that tapped a card has to find the bat again.
 */
const val POWER_UP_GRACE_SECONDS = 1f

/**
 * How the bat shows it cannot be hurt: see-through, a dither pulsing between the faintest and the
 * strongest share of its pixels once every [INVULNERABLE_PULSE_SECONDS]. Never whole while it lasts,
 * so the bat coming back whole is the moment it can be hurt again; never fainter than six pixels in
 * sixteen, below which it thins to a scatter of dots the player loses against the jungle.
 */
const val INVULNERABLE_PULSE_SECONDS = 0.3f
const val INVULNERABLE_FAINTEST = 0.375f
const val INVULNERABLE_STRONGEST = 0.75f

/**
 * The level-up dialog's cards, against the 640x360 frame: three in a row with a gutter between
 * them, centered horizontally, just below the middle of the screen.
 */
const val POWER_UP_CARD_WIDTH = 140
const val POWER_UP_CARD_HEIGHT = 96
const val POWER_UP_CARD_GAP = 10
const val POWER_UP_CARD_TOP = 150

/** The room between a card's edges and its text, on either side. */
const val POWER_UP_CARD_PADDING = 8

/**
 * How long the dialog ignores input: the player was steering when the level up landed, and the lift
 * that follows is not a choice.
 */
const val POWER_UP_ARMING_SECONDS = 0.35f

/** The experience bar's height, drawn across the very top edge. */
const val XP_BAR_HEIGHT = 3

/**
 * Regeneration, in health per second: an Int so the card prints it without a decimal point, and
 * small against the 12-36 damage of a hit, so it helps a careful run recover between waves without
 * carrying one through a wave it is losing.
 */
const val REGEN_PER_SECOND = 2
const val MAX_HEALTH_REGEN_PER_SECOND = 10f

/**
 * Fast Learner and Bounty Hunter, as fractions added to their multipliers. Uncapped but small, so
 * they pay off over a whole run, which makes taking one over an immediate upgrade a real decision.
 */
const val XP_BONUS = 0.05f
const val SCORE_BONUS = 0.10f

/**
 * Second Life: the bat comes back at half a bar, so a free death keeps a run alive without undoing
 * the damage that ended it, and it stacks only so far.
 */
const val REVIVE_HEALTH_FRACTION = 0.5f
const val MAX_REVIVES = 3

/**
 * Counterweight: a flat cut off every hit, paid for with a share more damage dealt. Flat, so it is
 * worth most against swarms of weak enemies. Incoming damage still floors at 1.
 */
const val COUNTERWEIGHT_REDUCTION = 1
const val COUNTERWEIGHT_BONUS = 0.10f
const val MAX_FLAT_DAMAGE_REDUCTION = 20

/**
 * Piercing Shot and Ricochet, in targets and reflections per shot. Capped, since a shot that passed
 * through everything or never left the frame would make the frame unreadable.
 */
const val MAX_SHOT_PIERCE = 4
const val MAX_SHOT_BOUNCE = 3

// The standalone weapons, each working on its own (an orb circling the bat, the wake, a beam on a
// clock) so it keeps fighting while the player dodges. Their damage is a share of the shot's,
// rounded up, so Heavy Rounds and Counterweight keep paying into them.

/**
 * Guardian Orb: each pick adds an orb, and the orbs share the circle evenly, going round clockwise
 * once every [ORB_SECONDS_PER_TURN] at [ORB_RADIUS], clear of the bat's wings. Capped where the
 * ring is nearly closed. A new orb spreads the ring out over about [ORB_SETTLE_SECONDS], and a
 * wider ring settles out over the same.
 *
 * Rapid Fire turns the ring faster too, by [ORB_RAPID_FIRE_SHARE] of the gun's speed-up as a power:
 * at half, the gun's floor of a shot every 0.3 s turns the ring in about 0.9 s, where the whole
 * speed-up would whirl it round in under half a second, too fast to read as orbs.
 */
const val MAX_ORBS = 5
const val ORB_RADIUS = 44f
const val ORB_SECONDS_PER_TURN = 1.6f
const val ORB_RAPID_FIRE_SHARE = 0.5f
const val ORB_SETTLE_SECONDS = 0.35f
const val ORB_DAMAGE_FRACTION = 0.6f

/**
 * The orb's sheet: six 14x14 frames of a sphere of energy swirling, from
 * tools/generate_orb_sprite.py. It hits with the sphere, not the haze round it, and gives
 * off no light, since it is always inside the bat's.
 */
const val ORB_FRAME = 14
const val ORB_FRAME_COUNT = 6
const val ORB_FRAME_SECONDS = 0.08f
const val ORB_COLLISION_TOLERANCE = 2f

/** An orb's tail: how far back in time it reaches, and its color at the orb and at its end. */
const val ORB_TAIL_SECONDS = 0.17f
const val ORB_TAIL_HOT_COLOR = 0xFF8CF0FF.toInt()
const val ORB_TAIL_COLOR = 0xFF0078E0.toInt()

// `orbHeavy.png` is the orb again at every size Heavy Rounds gives it past the first, drawn at that
// size rather than stretched, as the bat's bolts are: a band of its frames per size, top to bottom,
// each frame as wide as the orb's box at that size.

/** The orb's box, square, after [level] Heavy Rounds picks, in whole pixels: drawn and collided. */
fun orbFrameSize(level: Int): Int = (ORB_FRAME * shotScaleAt(level)).roundToInt()

/** How far down `orbHeavy.png` the band of the orb after [level] Heavy Rounds picks is. */
fun heavyOrbTop(level: Int): Int = (1 until level).sumOf { orbFrameSize(it) }

/**
 * How soon one orb may hit the same target again, in seconds: longer than an orb takes to sweep
 * through an enemy, shorter than the gap between two orbs of a full ring. A faster ring shortens it
 * in step ([at.smiech.cyanbat.progress.PlayerLoadout.orbRehitSeconds]), so both still hold.
 */
const val ORB_REHIT_SECONDS = 0.3f

/**
 * Charged Trail, by level: each pick lengthens the wake and strengthens its shock. Level 0 is the
 * plain, harmless wake every run starts with.
 */
const val MAX_WAKE_LEVEL = 3
val WAKE_SECONDS = floatArrayOf(TRAIL_DURATION_SECONDS, 1.0f, 1.3f, 1.6f)
val WAKE_DAMAGE_FRACTION = floatArrayOf(0f, 0.3f, 0.45f, 0.6f)

/**
 * How soon the wake may shock the same target again. An enemy flies about as fast
 * as the wake drifts, so one can stay in it for a long time; this, not the touch,
 * sets how much it is hurt there.
 */
const val WAKE_REHIT_SECONDS = 0.4f

/**
 * The shock leaps on once from what it strikes, to the nearest other enemy within [LEAP_REACH]
 * frame pixels, middle to middle, and lands there for [LEAP_SHARE] of itself. Far enough to cross
 * a formation, and not the frame.
 */
const val LEAP_REACH = 110f
const val LEAP_SHARE = 0.5f

/**
 * A charged segment keeps more of its size as it fades, and stops shocking once past
 * [WAKE_HARMLESS_FROM] of its life, so what hurts is always visible.
 */
const val WAKE_MIN_SCALE = 0.45f
const val WAKE_HARMLESS_FROM = 0.8f
const val WAKE_COLOR = 0xFF0092DC.toInt()
const val WAKE_CORE_COLOR = 0xFFE6FFFF.toInt()

/**
 * The lightning in it, paler than the glow it runs in, so it reads against it; and how long the
 * bolt it leaps to what it shocks shows.
 */
const val WAKE_BOLT_COLOR = 0xFF7CF2FF.toInt()
const val WAKE_ARC_SECONDS = 0.16f

/**
 * Frost Beam: a beam from the bat at a random ordinary enemy on screen and on across the frame,
 * freezing every ordinary enemy along it. Bosses and elites are never frozen (a boss's fight would
 * stop dead, and an elite is a prize to chase). Each pick fires more often and freezes longer, to a
 * cap. It never deals damage itself, but what is frozen is brittle: every hit of the bat's takes
 * [FROST_BRITTLE] times as much off it.
 */
const val MAX_FROST_LEVEL = 4
const val FROST_BRITTLE = 1.5f
const val FROST_BEAM_INTERVAL_SECONDS = 3.5f
const val FROST_BEAM_INTERVAL_FACTOR = 0.8f
const val FROST_SECONDS = 1.8f
const val FROST_SECONDS_PER_LEVEL = 0.5f

/**
 * How far either side of its line the beam freezes, and is drawn at its widest, and how briefly it
 * shows. A white core in a pale glow, edged in deep blue as every sprite is outlined,
 * without which it vanished into bright skies.
 */
const val FROST_BEAM_HALF_WIDTH = 4f
const val FROST_BEAM_SHOW_SECONDS = 0.4f
const val FROST_BEAM_CORE_COLOR = 0xFFF0FCFF.toInt()
const val FROST_BEAM_GLOW_COLOR = 0xFF8ED8FF.toInt()
const val FROST_BEAM_EDGE_COLOR = 0xFF2C6CC0.toInt()

/**
 * A frozen enemy is washed in a strong ice blue (a pale one turned warm sprites grey) that thins
 * over the last [FROST_THAW_SECONDS] so the player sees the thaw coming. It drifts with the scenery
 * meanwhile, and is harmless to the bat while the bat's weapons still hurt it.
 */
const val FROST_TINT = 0xB8489CF0.toInt()
const val FROST_THAW_SECONDS = 0.5f
const val FROST_DRIFT = BURST_DRIFT
const val FROST_LIGHT_COLOR = 0xFFB4E6FF.toInt()

/** What a hit on something brittle takes off it, deep enough to tell from a plain hit's white. */
const val FROST_NUMBER_COLOR = 0xFF7CD0FF.toInt()

/** In the dark, the brief flash of cold light the beam leaves on each thing it froze. */
const val FROST_FLASH_RADIUS = 40
const val FROST_FLASH_SECONDS = 0.2f


// --- The aura ----------------------------------------------------------------------------------
//
// The bat's level, shown on the bat itself: the experience bar says how close the next power-up is,
// the aura how far the run has come.

/**
 * The level at which the glow is brightest; high enough that it keeps growing
 * through a typical run.
 */
const val AURA_FULL_INTENSITY_LEVEL = 24

/**
 * Levels per tier: every tenth level adds sparks and an arc of lightning, with a sound, at the
 * round numbers a player notices reaching.
 */
const val AURA_LEVELS_PER_TIER = 10


// --- Hit feedback ------------------------------------------------------------------------------

/**
 * How long an enemy stays lit after a hit: long enough to register, short enough that a tough enemy
 * under rapid fire looks hit repeatedly rather than glowing continuously.
 */
const val HIT_FLASH_SECONDS = 0.08f

/**
 * The hit flash's color: near-white, which reads against every sprite, cyan ones included. The
 * alpha is short of solid, so the enemy stays recognizable under it.
 */
const val HIT_FLASH_COLOR = 0xE6FFFFFF.toInt()


// --- Critical hits -----------------------------------------------------------------------------
//
// A rare, loud payoff on an otherwise even stream of shots. The chance and the multiplier are a
// pair: at one in a hundred, a modest multiplier would go unnoticed, so the rarity buys the size.

/**
 * How often a shot leaves the gun critical, 0..1. Rolled per projectile, so a spread build gets
 * more rolls per volley.
 */
const val CRITICAL_CHANCE = 0.01f

/**
 * What a critical is worth, as a multiplier on the run's shot damage, so Heavy
 * Rounds keeps paying into it. At four, a crit removes anything short of the final
 * waves in one hit, which makes it read as an event.
 */
const val CRITICAL_DAMAGE_MULTIPLIER = 4f

/** The damage number a crit puts up: bigger than the ordinary 12, and held longer. */
const val CRITICAL_TEXT_FONT_SIZE = 22
const val CRITICAL_TEXT_DURATION_SECONDS = 1.0f

/**
 * Sharpshooter, in chance added per pick. Added rather than multiplied, since scaling 1% by any
 * sane factor stays near 1%. At a 4x crit each pick is worth about 12% more damage: a third of the
 * first Heavy Rounds, but it compounds with every point of shot damage instead of thinning out.
 */
const val CRITICAL_CHANCE_BONUS = 0.04f

/**
 * Sharpshooter's ceiling, reachable only by spending nearly every pick on it; a critical that lands
 * more often than not is no longer a critical.
 */
const val MAX_CRITICAL_CHANCE = 0.5f


// --- Shot colorways ----------------------------------------------------------------------------
//
// `shot.png` is four frames of a shot, fourteen times over: the player's lance in cyan, and then
// the fireball everything hostile throws, in the cave's three enemy palettes in the order the enemy
// sheet lays them out, then the jungle's shooters, the Sand Wyrm's, one per ElitePalette, and the
// Naga's. A shot is the color of whatever fired it, so whose fire is whose can be told by color.
// `impact.png`, the hit a shot leaves, comes in the same colorways in the same order.

/** Width of one bolt frame, which positions a shot on its sheet. */
const val SHOT_FRAME_WIDTH = 24

/** Height of one bolt frame, and so of `shot.png`. */
const val SHOT_FRAME_HEIGHT = 12

// `shotHeavy.png` is the bat's bolt again at every size Heavy Rounds gives it past the first, drawn
// at that size rather than stretched, which made it lumpy: a band of its frames per size, top to
// bottom, each frame as wide as the bolt's box at that size.

/** The bat's bolt's box after [level] Heavy Rounds picks, in whole pixels: drawn and collided. */
fun shotFrameWidth(level: Int): Int = (SHOT_FRAME_WIDTH * shotScaleAt(level)).roundToInt()
fun shotFrameHeight(level: Int): Int = (SHOT_FRAME_HEIGHT * shotScaleAt(level)).roundToInt()

/** How far down `shotHeavy.png` the band of the bat's bolt after [level] Heavy Rounds picks is. */
fun heavyShotTop(level: Int): Int = (1 until level).sumOf { shotFrameHeight(it) }

/**
 * The bolt's frames, side by side within its colorway: its core throbs and sends a ripple down its
 * body. Quick, since a slower throb looks like a light blinking on something solid.
 */
const val SHOT_FRAME_COUNT = 4
const val SHOT_FRAME_SECONDS = 0.05f

/**
 * A hit: a star of light opening into a ring and a spray of sparks, played once in about a quarter
 * of a second. Smaller than a death's blast, since a tough enemy takes a stream of hits and must
 * still be visible under them.
 */
const val IMPACT_FRAME = 21
const val IMPACT_FRAME_COUNT = 6
const val IMPACT_FRAME_SECONDS = 0.04f

/** How far ahead of a shot's middle its hit goes off: about at its nose, where it struck. */
const val IMPACT_LEAD = 9f

/**
 * The player's colorway, and the offset from an enemy type to its own: the enemy strips are indexed
 * 0..2 after the player's, so a type-2 boss fires the fourth bolt.
 */
const val PLAYER_SHOT_VARIANT = 0
const val ENEMY_SHOT_VARIANT_OFFSET = 1

/**
 * The body color of each colorway's bolt, in sheet order: the color of light a shot gives off in
 * the dark. From `generate_shot_sprite.py`, which SpriteSheetTest holds them to.
 */
val SHOT_BODY_COLORS = intArrayOf(
    0xFF00E5FF.toInt(), // the bat's cyan
    0xFFB05CE8.toInt(), // violet
    0xFFE8942C.toInt(), // amber
    0xFFDC4250.toInt(), // crimson
    0xFFE45ACC.toInt(), // magenta
    0xFFFC8C28.toInt(), // flame
    0xFFF080AA.toInt(), // rose
    0xFFFFCC40.toInt(), // molten gold
    0xFFFF3848.toInt(), // scarlet
    0xFFFF7A1E.toInt(), // ember
    0xFF74EE3C.toInt(), // venom
    0xFFA458FF.toInt(), // ultraviolet
    0xFFFF40C4.toInt(), // fuchsia
    0xFFFF3D8E.toInt(), // neon pink, the Naga's
)


// --- The dark ----------------------------------------------------------------------------------
//
// The bat carries its own light, every shot and blast is one, and whatever stands in a light's way
// casts a shadow; see LightingSystem. These set how dark each stage is and how far each light
// reaches. The cave is flown in the dark throughout and the jungle in the shade under its canopy;
// the desert, the lagoon and the endless stage are as dark as the hour makes them, and by day are
// flown in daylight.

/**
 * The light where no other reaches: the color the cave is multiplied by, about a quarter and a
 * little bluer than gray. The walls sink into the dark, while an imp outside the bat's light is
 * still a warm shape the player can see coming: the dark sets the mood rather than hiding threats.
 */
const val CAVE_AMBIENT = 0xFF3C4258.toInt()

/**
 * How much of the light shows in the air as well as on surfaces. Multiplying alone barely lights
 * the navy walls with a warm light; much more than this reads as fog.
 */
const val CAVE_GLOW = 0.08f

/**
 * The bat's light: near white with a breath of cyan, so what it falls on keeps its colors, and wide
 * enough to light most of the frame's height. It fades over [BAT_LIGHT_FADE_SECONDS] as the bat
 * falls, about the length of the fall.
 */
const val BAT_LIGHT_COLOR = 0xFFDCF8FF.toInt()
const val BAT_LIGHT_RADIUS = 160
const val BAT_LIGHT_FADE_SECONDS = 1.2f

/**
 * A shot's light, in its bolt's color lifted part of the way to white so it lights more than its
 * own hue. The bat's shots light a little further than enemy fire.
 */
const val PLAYER_SHOT_LIGHT_RADIUS = 50
const val ENEMY_SHOT_LIGHT_RADIUS = 44
const val SHOT_LIGHT_INTENSITY = 0.85f
const val SHOT_LIGHT_PALENESS = 0.3f

/**
 * A hit's flare, lighting what was hit at the moment it most needs to be seen:
 * wider than the shot's light, so it lights the surroundings too, and paler. The
 * bat's reach further. It dies with the spark.
 */
const val PLAYER_IMPACT_LIGHT_RADIUS = 80
const val ENEMY_IMPACT_LIGHT_RADIUS = 70
const val IMPACT_LIGHT_PALENESS = 0.5f
const val IMPACT_LIGHT_SECONDS = IMPACT_FRAME_COUNT * IMPACT_FRAME_SECONDS

/**
 * A blast's light: fire-colored, [BLAST_LIGHT_RADIUS] for a blast at its own size and in step with
 * bigger ones, dying with the fireball. The radius is rounded to [BLAST_LIGHT_STEP], since every
 * light radius is rendered once and cached.
 */
const val BLAST_LIGHT_COLOR = 0xFFFFB464.toInt()
const val BLAST_LIGHT_RADIUS = 56
const val BLAST_LIGHT_STEP = 8
const val BLAST_LIGHT_MAX_RADIUS = 160

/** The light an elite gives off in its glow's color, so it is seen across the dark. */
const val ELITE_LIGHT_RADIUS = 60

/**
 * How strongly a light glints off a creature's or a rock's edge on the lit side; see Gloss. Enough
 * to show which way the light falls and lift outlines off the dark, without making the cave look
 * wet. Rock slightly more than hide, as the limestone is damp.
 */
const val CREATURE_SHINE = 0.7f
const val ROCK_SHINE = 0.75f


/**
 * The jungle's shade: a green dusk under the canopy, light enough that everything coming is plain
 * to see, and dark enough that the bat's light, a shot and a blast each show on the ruins.
 */
const val JUNGLE_AMBIENT = 0xFF9EBCA8.toInt()
const val JUNGLE_GLOW = 0.07f

/**
 * The desert's night and the lagoon's, at their darkest: moonlight, blue over the sand and violet
 * over the sea. Over art already painted for the night, so far lighter than the cave's dark.
 */
const val DESERT_NIGHT_AMBIENT = 0xFF8C92C4.toInt()
const val LAGOON_NIGHT_AMBIENT = 0xFF9A90CC.toInt()
const val NIGHT_GLOW = 0.035f

/** How much of the glow round every light shows: in the dark, and against a bright sky. */
const val GLOW_BY_NIGHT = 0.8f
const val GLOW_BY_DAY = 0.3f

/** The flash at a gun's muzzle as it fires, in its bolt's color. */
const val MUZZLE_FLASH_RADIUS = 44
const val MUZZLE_FLASH_SECONDS = 0.08f

/** How much of its glow shows: little, so a volley at close range does not hide what fired it. */
const val MUZZLE_FLASH_BLOOM = 0.5f


// --- The wreckage ------------------------------------------------------------------------------
//
// What blows knock loose and how the picture takes them; see Wreckage and CameraShake. None of it
// touches the run: no number here changes what a hit does. The recoil that does is with the
// power-ups, at RECOIL_FROM.

/** Fire as it is thrown and as it goes out, and the smoke off it as it thins. */
const val EMBER_HOT_COLOR = 0xFFFFE9A8.toInt()
const val EMBER_WARM_COLOR = 0xFFE8501C.toInt()
const val SMOKE_COLOR = 0xFF4A4248.toInt()
const val SMOKE_THIN_COLOR = 0xFF7A727A.toInt()

/** How often the wounded give off a puff of smoke. */
const val SMOLDER_SECONDS = 0.14f

/** How far round an ordinary creature's blast loose rubble is thrown, and how fast beside it. */
const val WRECK_BLAST_RADIUS = 70f
const val WRECK_BLAST_SPEED = 130f

/**
 * How far a blow knocks what is drawn of a creature back off its place, in frame pixels: an
 * ordinary one is thrown, a boss barely gives.
 */
const val KNOCK_PIXELS = 3f
const val BOSS_KNOCK_PIXELS = 1.5f

/** The least and most a blow's force counts for in that. */
const val LEAST_KNOCK = 0.5f
const val MOST_KNOCK = 2f

/** The furthest the picture is thrown, how quickly it settles, and how fast it swings meanwhile. */
const val SHAKE_PIXELS = 5f
const val SHAKE_SETTLE_PER_SECOND = 1.9f
const val SHAKE_SWINGS_PER_SECOND = 11f

/** How hard each blow shakes it, of 1: the picture moves by the square, so half is a quarter. */
const val SHAKE_KILL = 0.35f
const val SHAKE_KILL_PER_FORCE = 0.06f
const val SHAKE_ROCK = 0.5f
const val SHAKE_BAT_HIT = 0.65f
const val SHAKE_AFTERSHOCK = 0.7f
const val SHAKE_BOSS_FALLS = 1f

/** The ring running out from a blast: an elite's, or a boss's, whose is wider and slower. */
const val SHOCKWAVE_COLOR = 0xFFFFE2B0.toInt()
const val SHOCKWAVE_REACH = 60f
const val SHOCKWAVE_SECONDS = 0.35f
const val BOSS_SHOCKWAVE_REACH = 210f
const val BOSS_SHOCKWAVE_SECONDS = 0.7f


// --- The bat's death ---------------------------------------------------------------------------

/** Width of one bat frame, shared because the screen addresses the death sheet with it too. */
const val BAT_FRAME_WIDTH = 45

/**
 * The five frames of cyanBatDeath.png, played once and then held. Faster than the wingbeat, so
 * dying finishes well before the fall carries the bat off screen.
 */
const val BAT_DEATH_FRAME_COUNT = 5
const val BAT_DEATH_FRAME_SECONDS = 0.08f

/**
 * The fall, in pixels per tick added per second, and its top speed: a drop from mid-screen takes a
 * little under a second, long enough to watch without making the player wait.
 */
const val DEATH_GRAVITY = 7.5f
const val DEATH_TERMINAL_VELOCITY = 6f

/** The tumble as it falls. Cosmetic, like every rotation. */
const val DEATH_SPIN_DEGREES_PER_SECOND = 210f

/**
 * Seconds between the blasts thrown off on the way down: three or four over a typical fall, enough
 * to read as the bat coming apart without becoming a firework.
 */
const val DEATH_PUFF_INTERVAL_SECONDS = 0.22f

/**
 * Those blasts' size against an enemy's full blast: small, so they do not bury the falling sprite.
 */
const val DEATH_PUFF_SCALE = 0.55f


// --- The desert --------------------------------------------------------------------------------
//
// Stage 3 is flown from noon to nightfall; the sky is in Daylight. Its enemies loop, leap out of
// the sand and regrow their shells.

/**
 * How long a regrowing shell must go untouched before it starts to: long enough that sustained fire
 * never sees it happen, short enough that one left alone does.
 */
const val SHIELD_REGROWTH_DELAY_SECONDS = 2.5f

/**
 * How much of something coming in under the sand shows above the bottom edge: its back, visible the
 * whole way in without looking like it flies.
 */
const val BURROW_SHOWING = 11f


// --- Elites ------------------------------------------------------------------------------------
//
// Now and then an ordinary enemy arrives as an elite: wreathed in a glow of its own color, tougher,
// quicker on the trigger, and worth more. How often is per wave, in StageDesign; the colors are
// ElitePalette's. An elite is a prize to chase, so it pays a little more than it costs.

/** Its health against an ordinary one of its kind: a chase across the frame rather than a tap. */
const val ELITE_HIT_POINT_FACTOR = 2.5f

/**
 * The gap between its volleys against its kind's. One without a gun of its own is issued one, so an
 * elite always shoots: its colored shots are half of how it is told apart.
 */
const val ELITE_FIRE_INTERVAL_FACTOR = 0.6f

/**
 * What killing one pays, in ordinary kills of its wave, in experience and points alike. It still
 * counts as one kill to the streak.
 */
const val ELITE_EXPERIENCE_FACTOR = 3
const val ELITE_SCORE_FACTOR = 3

/**
 * Its glow, in the terms of the bat's aura: the bat's brightest, with the first tier of sparks and
 * lightning. Full brightness because an enemy is smaller than the bat and covers its halo's
 * brightest part; anything less was easy to miss.
 */
const val ELITE_AURA_INTENSITY = 1f
const val ELITE_AURA_TIER = 1

/**
 * What one leaves where it is shot down: a power-up, taken by flying into it, and drawn at random
 * from those the run can still use as it is taken. Eight 19x19 frames of a silver plus spinning half
 * a turn, from tools/generate_power_up_drop_sprite.py, at the orb's pace. It drifts with the
 * scenery, as the blast it comes out of does, so one left alone goes off the left edge.
 */
const val POWER_UP_DROP_FRAME = 19
const val POWER_UP_DROP_FRAME_COUNT = 8
const val POWER_UP_DROP_FRAME_SECONDS = 0.08f

/**
 * In the dark it is a light, a cool white like its steel, so it is seen from across the cave and
 * glints off the rock it passes. A little short of an elite's, since it is half the size.
 */
const val POWER_UP_DROP_LIGHT_COLOR = 0xFFE4ECFF.toInt()
const val POWER_UP_DROP_LIGHT_RADIUS = 52


// --- The Sand Wyrm -----------------------------------------------------------------------------
//
// Stage 3's boss: ten armored parts, head first, that breach out of the dunes in
// arcs and dive back under. Every part is its own entity, and what lands on the
// body lands on the head, which carries the health.

/**
 * The square frame every part is drawn in on its sheet, as is the sand it throws
 * up. The parts shrink toward the tail within their frames rather than being
 * scaled, which would make their pixels uneven.
 */
const val SAND_WYRM_FRAME = 48

/** Its jaws working, two frames on a slow beat. */
const val SAND_WYRM_HEAD_FRAMES = 2
const val SAND_WYRM_HEAD_FRAME_SECONDS = 0.16f

/** The spray of sand a breach throws up, four frames from the sheet's seventh. */
const val SAND_WYRM_PLUME_FRAME = 6
const val SAND_WYRM_PLUME_FRAMES = 4
const val SAND_WYRM_PLUME_FRAME_SECONDS = 0.07f

/**
 * How far apart its parts sit along the head's path, in framebuffer pixels: a little under a part's
 * width, so the plates overlap and read as one body.
 */
const val SAND_WYRM_SPACING = 19f

/**
 * How long it stays under between breaches, less when enraged, and how much of that the sand spends
 * boiling where it will come up: the warning, which is never shorter than this.
 */
const val SAND_WYRM_BURROW_SECONDS = 2.1f
const val SAND_WYRM_ENRAGED_BURROW_SECONDS = 1.3f
const val SAND_WYRM_TELL_SECONDS = 1.1f

/** How fast it crosses the frame on a breach, before the leap's forward push; faster enraged. */
const val SAND_WYRM_BREACH_SPEED = 1.5f
const val SAND_WYRM_ENRAGED_BREACH_SPEED = 1.9f

/**
 * Its second phase breaches in pairs: how long it is under before the second of a pair, nearly all
 * of it the warning, and before the first of the next, longer than it hunts at to make up for it.
 */
const val SAND_WYRM_CHAINED_BURROW_SECONDS = 1.15f
const val SAND_WYRM_AFTER_PAIR_BURROW_SECONDS = 2.7f

/**
 * Its last phase's other two ways up. An eruption comes straight up under the bat, so the sand
 * boils for longer first; it drifts forward only this fast. A skim runs the width of the frame
 * along the top of the sand at this speed, its back out of it.
 */
const val SAND_WYRM_ERUPTION_TELL_SECONDS = 1.5f
const val SAND_WYRM_ERUPTION_SPEED = 0.4f
const val SAND_WYRM_SKIM_SPEED = 4.2f

/** The health fractions at which it calls up its brood and becomes enraged; see [WOUND_MARKS]. */
const val SAND_WYRM_PHASE_2_AT = WOUNDED_AT
const val SAND_WYRM_PHASE_3_AT = BATTERED_AT

/**
 * What its head and body deal on contact, as shares of its stage's boss damage (85
 * at stage 3). The head, about 64, matches the Moth Queen's 67: the wyrm is harder
 * for its health, armor and movement, not for hitting harder. The body is lower
 * again: it takes a second to pour past a point, and the bat's mercy window runs
 * out twice in that, so one undodged pass lands the head and two plates.
 */
const val SAND_WYRM_HEAD_DAMAGE = 0.75f
const val SAND_WYRM_BODY_DAMAGE = 0.3f

/**
 * How much of a shot into a plate carries through to the head, which takes all of what hits it. At
 * full weight a spread or piercing shot landed on many plates at once and the wyrm went down in
 * seconds; at half, the head is worth aiming for and the body still worth hitting.
 */
const val SAND_WYRM_PLATE_SHARE = 0.5f

/**
 * What its spit deals, as a share of the head's contact damage: an aimed bolt a little under a
 * third of the bat's bar, a ring bolt about a fifth, as for the Moth Queen.
 */
const val SAND_WYRM_SPIT_DAMAGE = 0.45f
const val SAND_WYRM_RING_DAMAGE = 0.3f

/** The colorway of shot.png its spit is drawn in: molten gold, like the glow in its throat. */
const val SAND_WYRM_SHOT_VARIANT = 7


// --- The Caco Imp ------------------------------------------------------------------------------
//
// Stage 2's boss: the cave's crimson imp drawn three times over, alight in the dark. Five phases at
// fifths of its health: it smoulders on station, then charges the bat, then spits embers that hang
// and burst, then wreathes itself in a fire shield it has to be shot out of, and ends ablaze with
// all of it at once. See CacoImpBrain.

/**
 * The health fractions at which it enters its second to fifth phases: a fifth apiece, as the
 * Naga's, where most bosses change phase at their wounds' marks. Its wounds still show at
 * [WOUND_MARKS].
 */
const val CACO_IMP_PHASE_2_AT = 0.8f
const val CACO_IMP_PHASE_3_AT = 0.6f
const val CACO_IMP_PHASE_4_AT = 0.4f
const val CACO_IMP_PHASE_5_AT = 0.2f

/**
 * Its extra health over its stage's boss health, for a fight of five phases rather than three. Kept
 * under what would outlast the Sand Wyrm, the next stage's boss: the fight is made longer more by
 * what it does than by its health - the seconds it spends charging out of the frame and back, the
 * fire shields of its fourth phase, the embers that want shooting rather than the imp.
 */
const val CACO_IMP_VITALITY = 1.25f

/**
 * Its light: a smouldering crimson glow, breathing slowly about its strength, that shows it from
 * across the cave. In daylight, as on the endless stage by day, it has none, and every tell below
 * is also drawn on its sprite.
 */
const val CACO_IMP_LIGHT_COLOR = 0xFFFF6A50.toInt()
const val CACO_IMP_LIGHT_RADIUS = 130
const val CACO_IMP_SMOULDER_INTENSITY = 0.75f
const val CACO_IMP_BREATH = 0.1f
const val CACO_IMP_BREATHS_PER_SECOND = 0.6f

/** How bright its light flares as it winds up a charge, and holds through it. */
const val CACO_IMP_FLARE_INTENSITY = 1f

/**
 * Its charge: it rears back for the wind-up, burning white-hot (the tell, on its sprite and in its
 * light), then rushes along the line through the bat as it was at the wind-up's end, out of the
 * left edge, and slides back in from the right. Aimed once and never steered, so moving dodges it.
 * The rush, about 340 pixels a second, crosses the frame in under two seconds; the wind-up gives a
 * bat at its top speed time to clear the imp's height twice over.
 */
const val CACO_IMP_WINDUP_SECONDS = 0.9f
const val CACO_IMP_CHARGE_SPEED = 6.5f

/**
 * How long it holds station between charges: in the second phase, cold in the fourth (when charging
 * is all it does), and ablaze in the fifth.
 */
const val CACO_IMP_CHARGE_REST_SECONDS = 3.5f
const val CACO_IMP_COLD_CHARGE_REST_SECONDS = 1.2f
const val CACO_IMP_ABLAZE_CHARGE_REST_SECONDS = 6f

/**
 * Ablaze it charges twice over: how soon after coming round it winds up again, and for how long,
 * less than the first time since the player has just seen one.
 */
const val CACO_IMP_SECOND_CHARGE_REST_SECONDS = 0.5f
const val CACO_IMP_SECOND_WINDUP_SECONDS = 0.95f

/**
 * Its hops, in the third phase, between a station high in the frame and one low: how fast it goes,
 * and how long it stays, long enough for the embers it lands with and a fan after them.
 */
const val CACO_IMP_HOP_SPEED = 3.4f
const val CACO_IMP_HOP_REST_SECONDS = 2.2f

/** How far forward of its station it presses while it burns in its shield, in frame pixels. */
const val CACO_IMP_PRESS = 60f

/**
 * The wash on its sprite as it winds up and charges, a white-hot yellow, and as it goes cold in the
 * fourth phase, an ashen blue-grey: the tells that read in daylight and in a frame full of the
 * bat's lights alike. Their alpha is set as they are drawn.
 */
const val CACO_IMP_WINDUP_TINT = 0xFFFFE6A0.toInt()
const val CACO_IMP_COLD_TINT = 0xFF8C9CB4.toInt()

/**
 * Its embers, from the third phase on: coals spat in pairs either side of the bat that slow to a
 * stop, hang a moment, flashing quicker as they go, and burst into a ring of bolts where they hang,
 * about 150 pixels out (what the drag leaves of the throw). Shot down first, one goes out without
 * its ring. What one deals on contact, as a share of the imp's contact damage, is an aimed bolt's;
 * its ring's bolts deal [CACO_IMP_EMBER_RING_SHARE] of that, about what a ring bolt does.
 */
const val CACO_IMP_EMBER_DAMAGE = 0.45f
const val CACO_IMP_EMBER_FUSE_SECONDS = 1.7f
const val CACO_IMP_EMBER_DRAG = 1.4f
const val CACO_IMP_EMBER_RING_COUNT = 8
const val CACO_IMP_EMBER_RING_SPEED = 1.6f
const val CACO_IMP_EMBER_RING_SHARE = 0.6f

/**
 * An ember's sheet: a coal, throbbing, four 18x18 frames from tools/generate_ember_sprite.py. In
 * the dark it is a small light of its own, so every ember hanging in the cave is a warning in
 * sight.
 */
const val EMBER_FRAME = 18
const val EMBER_FRAME_COUNT = 4
const val EMBER_FRAME_SECONDS = 0.08f
const val EMBER_LIGHT_COLOR = 0xFFFF8A40.toInt()
const val EMBER_LIGHT_RADIUS = 40

/** The flash an ember gives as its fuse runs down: a white-hot wash, pulsing quicker to the end. */
const val EMBER_FLASH_TINT = 0xFFFFF0C0.toInt()

/**
 * Its fourth phase, by turns burning and cold. Burning, it holds station inside a fire shield worth
 * [CACO_IMP_SHIELD_FRACTION] of its health and fires rings; it burns until the shield is shot down
 * or [CACO_IMP_BURN_SECONDS] are up. Then it goes cold for [CACO_IMP_COLD_SECONDS]: no shield, no
 * light, no gun, only charges, and every shot lands. The shield is the light here, not the dark: in
 * daylight it is the same bubble.
 */
const val CACO_IMP_SHIELD_FRACTION = 0.06f
const val CACO_IMP_SHIELD_COLOR = 0xFFFFA040.toInt()
const val CACO_IMP_BURN_SECONDS = 7f
const val CACO_IMP_COLD_SECONDS = 5f

/**
 * Its last phase: a brighter, wider light guttering like a fire, a quicker weave, and two of its
 * kind called in every few seconds.
 */
const val CACO_IMP_BLAZE_COLOR = 0xFFFF9A4C.toInt()
const val CACO_IMP_BLAZE_RADIUS = 170
const val CACO_IMP_BLAZE_INTENSITY = 0.95f
const val CACO_IMP_FLICKER = 0.15f
const val CACO_IMP_BLAZE_TEMPO = 1.6f
const val CACO_IMP_SUMMON_SECONDS = 8f

/**
 * What one of its bolts deals, as a share of its contact damage (about 67 at stage
 * 2), set as the Moth Queen's are: an aimed bolt a little under a third of the
 * bat's bar, a ring bolt about a fifth.
 */
const val CACO_IMP_BOLT_DAMAGE = 0.45f
const val CACO_IMP_RING_DAMAGE = 0.3f


// --- The lagoon --------------------------------------------------------------------------------
//
// Stage 4 is flown from night to noon across a bay of limestone islands, toward a temple standing
// in the water; the sky is in Daybreak. Its enemies school, scuttle, throw rings of spines, and
// come at the bat from behind.

/**
 * Where something coming from behind leaps from, as a fraction of the frame's width, picked per
 * shark: behind where the bat usually flies, so its forward arc tops out near the bat.
 */
const val BEHIND_HOLD_X_MIN_FRACTION = 0.06f
const val BEHIND_HOLD_X_MAX_FRACTION = 0.28f


// --- The Naga ----------------------------------------------------------------------------------
//
// Stage 4's boss and the longest fight in the game: a hooded serpent of a head and twelve parts
// that rears out of the water, sways, spits and strikes, and dives to surface elsewhere. Five
// phases at fifths of its health; see NagaBrain. As with the Sand Wyrm, every part is its own
// entity and what lands on the body lands on the head.

/** The square frame every part is drawn in on its sheet, as is the water it throws up. */
const val NAGA_FRAME = 64

/** Its jaws working, two frames on a slow beat. */
const val NAGA_HEAD_FRAMES = 2
const val NAGA_HEAD_FRAME_SECONDS = 0.18f

/** The water a rise throws up, four frames from the sheet's eighth. */
const val NAGA_SPLASH_FRAME = 7
const val NAGA_SPLASH_FRAMES = 4
const val NAGA_SPLASH_FRAME_SECONDS = 0.07f

/**
 * How far apart its parts sit: along the head's path while it swims, and the least and most they
 * stretch to while it rears, when the body spans however far the head has risen.
 */
const val NAGA_SPACING = 21f
const val NAGA_SPACING_LEAST = 15f
const val NAGA_SPACING_MOST = 27f

/**
 * The health fractions at which it enters its second to fifth phases: a fifth apiece, where every
 * other boss changes phase at its wounds' marks. Its wounds still show at [WOUND_MARKS].
 */
const val NAGA_PHASE_2_AT = 0.8f
const val NAGA_PHASE_3_AT = 0.6f
const val NAGA_PHASE_4_AT = 0.4f
const val NAGA_PHASE_5_AT = 0.2f

/** Its extra health over its stage's boss health, for a fight of five phases rather than three. */
const val NAGA_VITALITY = 1.8f

/**
 * What its head and body deal on contact, as shares of its stage's boss damage, set like the Sand
 * Wyrm's: its strike makes the head its attack, and the body is a long thing to brush.
 */
const val NAGA_HEAD_DAMAGE = 0.75f
const val NAGA_BODY_DAMAGE = 0.3f

/** How much of a shot into its body carries through to the head, as with the Sand Wyrm's plates. */
const val NAGA_PLATE_SHARE = 0.5f

/**
 * What its spit deals, as a share of the head's contact damage: an aimed bolt about a third of the
 * bat's bar, a ring bolt about a fifth.
 */
const val NAGA_SPIT_DAMAGE = 0.42f
const val NAGA_RING_DAMAGE = 0.28f

/** The colorway of shot.png its spit is drawn in: neon pink, like the light in its hood. */
const val NAGA_SHOT_VARIANT = 13

/**
 * The shield its hood raises entering its fourth and fifth phases, as a fraction of its full
 * health. Like the Moth Queen's, it does not recharge.
 */
const val NAGA_SHIELD_FRACTION = 0.08f

/**
 * Its round, in seconds: under the water between rises (less when enraged), of
 * which the water boils where it will come up for the tell; rising and sinking; and
 * how long it rears while it only spits.
 */
const val NAGA_SUBMERGED_SECONDS = 1.9f
const val NAGA_ENRAGED_SUBMERGED_SECONDS = 1.2f
const val NAGA_TELL_SECONDS = 1.1f
const val NAGA_RISE_SECONDS = 0.8f
const val NAGA_SINK_SECONDS = 0.7f
const val NAGA_REAR_SECONDS = 3.4f

/** Seconds between its spits while it rears, and once it is enraged. */
const val NAGA_SPIT_SECONDS = 1.1f
const val NAGA_ENRAGED_SPIT_SECONDS = 0.8f

/**
 * Its strike, from phase two: it coils back as a warning (shorter enraged), lunges at where the bat
 * was at this many pixels a tick, as far as it can reach from where it came up, and draws back.
 */
const val NAGA_COIL_SECONDS = 0.55f
const val NAGA_ENRAGED_COIL_SECONDS = 0.4f
const val NAGA_STRIKE_SPEED = 8f
const val NAGA_STRIKE_REACH = 280f
const val NAGA_RECOIL_SECONDS = 0.5f

/**
 * Its swim, from phase four: in from the right low over the water, its body following in humps, at
 * this many pixels a tick, faster enraged.
 */
const val NAGA_SWIM_SPEED = 2.3f
const val NAGA_ENRAGED_SWIM_SPEED = 2.9f

/**
 * Its spray, from the third phase: it draws itself up as high as it goes for
 * [NAGA_DRAW_UP_SECONDS], shivering (the tell), and sweeps its head down to the water over
 * [NAGA_SPRAY_SECONDS], spitting [NAGA_SPRAY_BOLTS] bolts straight ahead as it goes: a slanting
 * curtain, with [NAGA_SPRAY_GAP] left out of it for the bat to slip through.
 */
const val NAGA_DRAW_UP_SECONDS = 0.9f
const val NAGA_SPRAY_SECONDS = 1.5f
const val NAGA_SPRAY_BOLTS = 13
const val NAGA_SPRAY_GAP = 5


// --- The Sky Viper -----------------------------------------------------------------------------
//
// Stage 4's second boss, which nothing before it gives away: once the Naga falls, a winged serpent
// comes down out of the sky, bites the bat and poisons it, and the stage is won only when it falls
// too. A head, a pair of wings and ten parts, laid along the path the head flies, as the Sand Wyrm's
// are; what lands on the body lands on the head. See SkyViperBrain.

/** The square frame every part is drawn in on its sheet, its wings and its venom included. */
const val SKY_VIPER_FRAME = 80

/** Its jaws working, two frames on a slow beat. */
const val SKY_VIPER_HEAD_FRAMES = 2
const val SKY_VIPER_HEAD_FRAME_SECONDS = 0.2f

/** Its wings beating, four frames from the sheet's third: quick, as a flyer's are. */
const val SKY_VIPER_WINGS_FRAME = 2
const val SKY_VIPER_WING_FRAMES = 4
const val SKY_VIPER_WING_FRAME_SECONDS = 0.09f

/** The venom its bite bursts into, four frames from the sheet's twelfth. */
const val SKY_VIPER_VENOM_FRAME = 11
const val SKY_VIPER_VENOM_FRAMES = 4
const val SKY_VIPER_VENOM_FRAME_SECONDS = 0.08f

/**
 * How far behind its head, along the path it flies, its neck lies and its wings beat, and how far
 * apart the parts behind the neck are: a little under a part's length, so they overlap and read as
 * one body. The wings are set back past the head's frill, which would cover them.
 */
const val SKY_VIPER_WING_BACK = 30f
const val SKY_VIPER_NECK_BACK = 20f
const val SKY_VIPER_SPACING = 16f

/** The health fractions at which it starts to rain venom and becomes enraged; see [WOUND_MARKS]. */
const val SKY_VIPER_PHASE_2_AT = WOUNDED_AT
const val SKY_VIPER_PHASE_3_AT = BATTERED_AT

/**
 * Its health against its stage's boss health: barely more than any single boss's, and well short of
 * the Naga's, since it is fought straight after the Naga, by a bat that has just won the longest
 * fight in the game.
 */
const val SKY_VIPER_VITALITY = 1.1f

/**
 * What its head and body deal on contact, and how much of a shot into its body or wings carries
 * through to its head, all as the Naga's are.
 */
const val SKY_VIPER_HEAD_DAMAGE = 0.75f
const val SKY_VIPER_BODY_DAMAGE = 0.3f
const val SKY_VIPER_PLATE_SHARE = 0.5f

/**
 * What its venom deals, as a share of the head's contact damage: a spat bolt about a third of the
 * bat's bar, as the Naga's spit is, and a drop of its rain or a bolt of its ring about a fifth.
 */
const val SKY_VIPER_SPIT_DAMAGE = 0.42f
const val SKY_VIPER_DROP_DAMAGE = 0.28f
const val SKY_VIPER_RING_DAMAGE = 0.28f

/**
 * The colorway of shot.png its venom is drawn in: the venom elites' green, which no elite of its
 * fight shares, since nothing elite flies with a boss.
 */
const val SKY_VIPER_SHOT_VARIANT = 10

/**
 * Its swoop: it comes in from above to hover ahead of the bat, rears for [SKY_VIPER_TELL_SECONDS]
 * (less enraged), the last of it shivering, as the warning, and dives at where the bat was at this
 * many pixels a tick, faster enraged, and on out of the frame.
 */
const val SKY_VIPER_TELL_SECONDS = 1.1f
const val SKY_VIPER_ENRAGED_TELL_SECONDS = 0.75f
const val SKY_VIPER_SWOOP_SPEED = 6.2f
const val SKY_VIPER_ENRAGED_SWOOP_SPEED = 7.4f

/** Its weave: in from the right across the frame, round the bat's height, spitting as it goes. */
const val SKY_VIPER_WEAVE_SPEED = 3f
const val SKY_VIPER_ENRAGED_WEAVE_SPEED = 3.6f

/**
 * Its rain, from its second phase: along the top of the frame, a drop of venom falling from it every
 * [SKY_VIPER_DROP_SECONDS]: far enough apart for the bat to slip between two.
 */
const val SKY_VIPER_RAIN_SPEED = 2.6f
const val SKY_VIPER_DROP_SECONDS = 0.42f

/** How long it is out of sight between passes, less enraged. */
const val SKY_VIPER_AWAY_SECONDS = 0.7f
const val SKY_VIPER_ENRAGED_AWAY_SECONDS = 0.35f


// --- The interlude -----------------------------------------------------------------------------
//
// Between the Naga going down and the Sky Viper's fight, the run plays a cutscene: the Naga's wreck
// goes up, black bars come in over the frame, the bat is taken to a mark, the viper comes down out
// of the sky and bites it, and the fight begins as it sweeps back into sight. See GameScreen's
// playInterlude, and SkyViperBrain for the viper's part.

/**
 * When, after the Naga goes down, a level up it bought is offered: once its wreck has gone up. And
 * when the black bars come in and the bat is taken, a moment after, or after the pick. The viper
 * comes once the bars are in, which hide its health bar until then.
 */
const val INTERLUDE_OFFER_SECONDS = 0.9f
const val INTERLUDE_HOLD_SECONDS = 1.3f

/** How tall the black bars are, top and bottom, and how long they take to slide in or out. */
const val LETTERBOX_HEIGHT = 30
const val LETTERBOX_SECONDS = 0.5f

/**
 * Where the bat is taken for the bite, how long it takes to get there, and how far the bite throws it
 * back and down, and how quickly.
 */
const val INTERLUDE_MARK_X = 170f
const val INTERLUDE_MARK_Y = 210f
const val INTERLUDE_GLIDE_SECONDS = 0.9f
const val INTERLUDE_RECOIL_X = -34f
const val INTERLUDE_RECOIL_Y = 20f
const val INTERLUDE_RECOIL_SECONDS = 0.35f

/** The green the bite flashes the bat, and how long it lasts. */
const val VENOM_FLASH_COLOR = 0xD08CF050.toInt()
const val VENOM_FLASH_SECONDS = 0.5f

/**
 * The bat's grace as the fight begins: it was out of the player's hands until then, and the finger
 * that steered before has to find it again.
 */
const val ENCORE_GRACE_SECONDS = 1.5f


// --- Poison ------------------------------------------------------------------------------------
//
// The Sky Viper's bite poisons the bat until the viper falls: the run's frame swims, rows of it
// rippling sideways, and is washed green - a little all fight long, and more for a moment at every
// blow the bat takes. It costs no health; what it takes is a clear view. See Poison.

/** How strongly it shows as it takes hold, how strongly it settles to, and what a blow adds. */
const val POISON_ONSET = 1f
const val POISON_REST = 0.4f
const val POISON_SURGE = 0.45f

/** How fast it settles back to its rest, and lifts once the viper falls, in strength a second. */
const val POISON_SETTLE_PER_SECOND = 0.35f
const val POISON_CURE_PER_SECOND = 0.7f

/**
 * Its ripple at full strength: the most a row is shifted, in frame pixels, which at its rest rounds
 * to a pixel either way; how many rows one wave spans; and how many waves a second roll up the frame.
 * A second, shorter wave rolls down against it, so the ripple never settles into a pattern.
 */
const val POISON_RIPPLE_PIXELS = 3.2f
const val POISON_RIPPLE_ROWS = 72f
const val POISON_RIPPLE_PER_SECOND = 0.55f
const val POISON_CHOP_ROWS = 23f
const val POISON_CHOP_PER_SECOND = 1.3f
const val POISON_CHOP_SHARE = 0.3f

/**
 * Its wash: the green the frame is washed in, how much of it at full strength, and how much more
 * gathers at the frame's edges, in [POISON_EDGE_BANDS] bands of [POISON_EDGE_BAND] pixels, fading
 * inward. Slow to breathe in and out, so it reads as sickness rather than a light.
 */
const val POISON_GREEN = 0xFF46D23C.toInt()
const val POISON_WASH = 0.22f
const val POISON_EDGE = 0.3f
const val POISON_EDGE_BANDS = 3
const val POISON_EDGE_BAND = 6
const val POISON_BREATH = 0.15f
const val POISON_BREATHS_PER_SECOND = 0.4f

// --- The endless stage ---------------------------------------------------------------------------
//
// Opened by clearing the last stage: round after round of waves from every stage and a boss from
// every stage's, until the bat goes down. See EndlessCourse for what a round is made of, and
// EndlessScenery for the country it is flown over.

/** The endless stage's id, after the last stage's. */
const val ENDLESS_STAGE_ID = 5

/** The waves of a round before its boss: shorter than a stage's five, so bosses come oftener. */
const val ENDLESS_ROUND_WAVES = 3

/** The first round's strength against stage 1's: the cave's. */
const val ENDLESS_OPENING_DIFFICULTY = 1f + STAGE_DIFFICULTY_STEP

/** What each round adds to the one before's strength, on top of its waves numbering on. */
const val ENDLESS_DIFFICULTY_PER_ROUND = 0.15f

/**
 * The breather after a round's boss falls, before the next round's first wave: its wreck goes up,
 * the fanfare plays, and the next round's music comes in at its end.
 */
const val ENDLESS_ROUND_BREAK_SECONDS = 7f

/**
 * The endless stage's night: the light where no other reaches at the dead of night, which the dusk
 * brings down from daylight and the dawn lifts. Far brighter than the cave's, since the stars and
 * the moon are out: the night is moonlit blue, and the bat's light, the shots and the blasts still
 * stand out in it. The glow is the cave's, so a light reads the same in both.
 */
const val ENDLESS_NIGHT_AMBIENT = 0xFF7480A8.toInt()
const val ENDLESS_NIGHT_GLOW = CAVE_GLOW

/**
 * How far the endless stage's lights reach as its dusk begins, as a share of their radius; they
 * grow from here to all of it as the dark deepens, and shrink back to it through the dawn. A light
 * shows only as far out as it is brighter than the land round it, which under a sky still pale is
 * close in. Not from nothing: a light is faint for the first of the dusk anyway, and one that was
 * small as well would be a speck on its shot until the dark had half fallen.
 */
const val ENDLESS_DUSK_LIGHT_REACH = 0.3f

/**
 * How long the endless stage stays over one land before it turns into the next: long enough to be
 * a place, short enough that a round sees two.
 */
const val ENDLESS_BIOME_SECONDS = 100f
