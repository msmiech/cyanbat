package at.smiech.engine.ecs

import at.smiech.engine.Input
import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

// Every speed here is in frame pixels per tick, every time in seconds on the entity's own clock,
// and every rate in radians per second of it.

/** How a [EnemyMovementType.BOSS] enters. */
private const val BOSS_APPROACH_SPEED = -1.1f

/**
 * Its weave on station: slow and wide enough that the player has to follow it, never so fast that a
 * thumb cannot track it.
 */
private const val BOSS_WEAVE_AMPLITUDE = 60f
private const val BOSS_WEAVE_FREQUENCY = 0.9f
private const val BOSS_WEAVE_TRACKING = 0.06f

/**
 * The figure eight a [EnemyMovementType.BOSS_FIGURE_EIGHT] traces on station, and how it chases it.
 */
private const val FIGURE_EIGHT_X = 36f
private const val FIGURE_EIGHT_Y = 64f
private const val FIGURE_EIGHT_FREQUENCY = 0.7f
private const val FIGURE_EIGHT_TRACKING = 0.06f

/**
 * A bolt: how long it slides over into the player's lane, slowed to [BOLT_LINE_UP_PACE] of its
 * cruise, which is the warning; how far it can slide; and how fast it comes once it bolts,
 * gathering that speed over [BOLT_GATHER_SECONDS] so it is seen to set off.
 */
private const val BOLT_LINE_UP_SECONDS = 0.75f
private const val BOLT_LINE_UP_PACE = 0.45f
private const val BOLT_SLIDE = 3f
private const val BOLT_FACTOR = 1.9f
private const val BOLT_GATHER_SECONDS = 0.35f

/** A corkscrew's coils: how wide and how tall, and how fast they turn. */
private const val CORKSCREW_X = 27f
private const val CORKSCREW_Y = 42f
private const val CORKSCREW_TURN = 3.4f

/**
 * A slash: how long it hangs at each corner, how long the slash takes, how far past the player's
 * lane it is aimed, and how much of its closing speed it has in each.
 */
private const val SLASH_HANG_SECONDS = 0.6f
private const val SLASH_SECONDS = 0.7f
private const val SLASH_PAST = 64f
private const val SLASH_HANG_PACE = 0.3f
private const val SLASH_PACE = 1.7f
private const val SLASH_FASTEST = 5.4f

/** A swarm's shared path: a slow, wide sway the whole flock follows. */
private const val SWARM_SWAY_AMPLITUDE = 42f
private const val SWARM_SWAY_RATE = 1.7f

/**
 * Each member's buzz about its place in the flock: small, fast, and never in step with the rest.
 */
private const val SWARM_BUZZ_RADIUS = 6f
private const val SWARM_BUZZ_RATE = 7f
private const val SWARM_BUZZ_DRIFT = 0.45f
private const val SWARM_TRACKING = 0.2f

/**
 * A stinging swarm: how long it sways before it masses, how long and how tight it masses (the
 * warning), over how long its members peel off one by one, and how fast each comes.
 */
private const val STING_AFTER_SECONDS = 2.5f
private const val STING_MASS_SECONDS = 0.7f
private const val STING_MASS_TIGHTNESS = 0.45f
private const val STING_MASS_PACE = 0.2f
private const val STING_STREAM_SECONDS = 0.9f
private const val STING_SPEED = 3.5f

/**
 * A rolling cloud: the wheel its members circle in, how fast it turns, how small it draws in to and
 * how often, and how its middle sways.
 */
private const val CLOUD_X = 30f
private const val CLOUD_Y = 34f
private const val CLOUD_TURN = 2.1f
private const val CLOUD_CLOSED = 0.3f
private const val CLOUD_BREATH_RATE = 1.6f
private const val CLOUD_SWAY = 30f
private const val CLOUD_SWAY_RATE = 1.1f

/**
 * A school's bounds: how high each arc is, how long it takes, and how long after the first of the
 * school the last of it follows.
 */
private const val SCHOOL_RISE = 66f
private const val SCHOOL_BOUND_SECONDS = 1.35f
private const val SCHOOL_LAG_SECONDS = 1f
private const val SCHOOL_TRACKING = 0.25f

/** A surge: how fast the lurches come, and how much of its speed it keeps between them. */
private const val SURGE_RATE = 2.4f
private const val SURGE_FLOOR = 0.3f
private const val SURGE_GAIN = 1.4f

/** How hard a lumbering thing bobs in time with its surges: it dips as it lunges. */
private const val SURGE_BOB = 0.35f

/**
 * A ram: how fast its lane creeps toward the player's on the way in, how long it backs off and
 * shudders for (the warning), and how fast and how long it charges.
 */
private const val RAM_LANE_CREEP = 0.3f
private const val RAM_TELL_SECONDS = 0.85f
private const val RAM_BACKOFF = 0.5f
private const val RAM_SPEED = 4.4f
private const val RAM_SECONDS = 1.1f

/**
 * Sheltering: how fast it backs off and out of the player's lane, how far back past its station it
 * goes, how whole its shield has to be for it to come on again, how long it waits for that, and how
 * many times it runs before it stands its ground.
 */
private const val SHELTER_BACKOFF = 1f
private const val SHELTER_SIDESTEP = 0.9f
private const val SHELTER_ROOM = 50f
private const val SHELTER_RESTORED = 0.6f
private const val SHELTER_SECONDS = 5f
private const val SHELTER_TIMES = 1

/** Sidling: how long a scuttle and a march each take, how far a scuttle goes, and their paces. */
private const val SIDLE_SCUTTLE_SECONDS = 0.55f
private const val SIDLE_MARCH_SECONDS = 0.6f
private const val SIDLE_REACH = 50f
private const val SIDLE_SCUTTLE_PACE = 0.3f
private const val SIDLE_MARCH_PACE = 1.55f

/**
 * Skirmishing: how long a hop takes, how long it holds still after one, how far above or below the
 * player's lane and either side of its station its perches are, and how many hops it makes.
 */
private const val SKIRMISH_HOP_SECONDS = 0.6f
private const val SKIRMISH_REST_SECONDS = 1.3f
private const val SKIRMISH_OFF_LANE = 58f
private const val SKIRMISH_ACROSS = 24f
private const val SKIRMISH_HOPS = 2
private const val SKIRMISH_FASTEST = 5f

/** How a thing that hangs in the air bobs there, and how quickly it leaves once it does. */
private const val HANG_BOB = 10f
private const val HANG_BOB_RATE = 2.2f
private const val HANG_TRACKING = 0.08f
private const val LEAVE_FACTOR = 1.3f

/**
 * Blinking: how long it hangs between blinks, how long a fade each way takes, how faint it gets,
 * how far off the player's lane and to either side of its station it comes back, how much room it
 * leaves the player, and how many times it does it.
 */
private const val BLINK_HANG_SECONDS = 1.5f
private const val BLINK_FADE_SECONDS = 0.35f
private const val BLINK_FAINTEST = 0.12f
private const val BLINK_OFF_LANE = 74f
private const val BLINK_ACROSS = 34f
private const val BLINK_ROOM = 170f
private const val BLINKS = 2

/**
 * How quickly something on station drifts into the player's lane: it loses one who keeps moving.
 */
private const val LANE_DRIFT = 0.35f

/**
 * Puffing: how far it floats up and down and how fast, how slowly it closes on station, how long
 * before its shot it stops dead (the warning), how hard the shot kicks it back, and how long it
 * stays.
 */
private const val PUFF_FLOAT = 30f
private const val PUFF_FLOAT_RATE = 1.2f
private const val PUFF_STATION_PACE = 0.12f
private const val PUFF_BRACE_SECONDS = 0.6f
private const val PUFF_KICK = 2.6f
private const val PUFF_KICK_SECONDS = 0.5f
private const val PUFF_SECONDS = 5f

/**
 * A swoop: how far over the player it climbs on the way in and how fast, how long it checks its
 * swing for (the warning), how fast it crosses, and how fast it may drop.
 */
private const val SWOOP_OVER = 96f
private const val SWOOP_CLIMB = 1.3f
private const val SWOOP_TELL_SECONDS = 0.5f
private const val SWOOP_BACKOFF = 0.6f
private const val SWOOP_SPEED = 3.3f
private const val SWOOP_STEEPEST = 5.4f
private const val SWOOP_LEAST_ACROSS = 90f
private const val SWOOP_LEAST_DEPTH = 40f

/**
 * A formation's path: a wide sweep, with the whole shape surging forward and easing off in time;
 * and how often it folds, how far past open it is held so that it stays open between folds, and how
 * much wider than it was spawned it opens.
 */
private const val FORMATION_AMPLITUDE = 36f
private const val FORMATION_RATE = 1.3f
private const val FORMATION_SURGE = 0.7f
private const val FORMATION_TRACKING = 0.15f
private const val FORMATION_FOLD_RATE = 1.35f
private const val FORMATION_HELD_OPEN = 1.7f
private const val FORMATION_SPAN = 1.3f

/**
 * A loop: how much faster than its cruise it flies the circle, and how long one turn takes, which
 * at the desert's speeds is a radius of about forty pixels: big enough to read as a loop, small
 * enough to stay on screen from any lane. And the stoop out of it: how steep, how fast, and how
 * long it takes to pull out of the loop onto its line.
 */
private const val LOOP_SPEED_FACTOR = 1.6f
private const val LOOP_SECONDS = 1.8f
private const val STOOP_STEEPEST = 0.6f
private const val STOOP_FACTOR = 1.9f
private const val STOOP_TURN_SECONDS = 0.35f

/**
 * A leap. Gravity is in pixels per tick, per second, like [DeathThroesComponent.gravity],
 * set so a leap from the sand to mid-frame and back takes about two and a half seconds,
 * long enough to see it coming down. The apex stays at least [LEAP_HIGHEST_TOP] below the
 * top of the frame, so hugging the ceiling is not a safe spot, and at least
 * [LEAP_LEAST_RISE] above the start, so a player near the ground still faces a leap
 * rather than a hop. With no player to aim at it rises [LEAP_BLIND_RISE].
 */
private const val LEAP_GRAVITY = 4.8f
private const val LEAP_HIGHEST_TOP = 48f
private const val LEAP_LEAST_RISE = 70f
private const val LEAP_BLIND_RISE = 150f
private const val LEAP_FORWARD_FACTOR = 1.25f

/**
 * A porpoise's leaps: how far forward it throws itself against its cruise, short enough that both
 * fit across the frame; how long it runs under between the two, its back showing; and how far in it
 * must still be for another to be worth making.
 */
private const val PORPOISE_FORWARD_FACTOR = 0.9f
private const val PORPOISE_RUN_SECONDS = 0.6f
private const val PORPOISE_LEAPS = 2
private const val PORPOISE_LEAST_X = 120f

/**
 * A stalk: how far behind the player it shadows, how fast it can, how long for, and how the fin
 * goes under at the end of it, the warning, before it leaps.
 */
private const val STALK_BEHIND = 105f
private const val STALK_SPEED = 2.2f
private const val STALK_SECONDS = 1.7f
private const val STALK_SINK_SECONDS = 0.45f
private const val STALK_SINK = 7f
private const val STALK_LEFTMOST = 4f

/**
 * A narrowing S: its swing from far off and from near, and how far off each of those is; and how
 * fast it swings and its lane creeps.
 */
private const val SERPENTINE_WIDE = 82f
private const val SERPENTINE_NARROW = 34f
private const val SERPENTINE_FAR = 380f
private const val SERPENTINE_NEAR = 130f
private const val SERPENTINE_RATE = 3f
private const val SERPENTINE_CREEP = 0.6f
private const val SERPENTINE_TRACKING = 0.1f

/**
 * A glide eases in over its last stretch: near its station it covers [GLIDE_EASING] of the
 * remaining distance per tick, but never less than [GLIDE_SLOWEST] of a pixel, so it settles rather
 * than creeping up on the last pixel forever.
 */
private const val GLIDE_EASING = 0.05f
private const val GLIDE_SLOWEST = 0.3f

/** How near its station a glide counts as arrived; its last step always lands well inside this. */
private const val GLIDE_ARRIVED = 0.01f

/** The shudder a commitment is warned of with: how far each way, and how fast. */
private const val SHUDDER = 1.5f
private const val SHUDDER_RATE = 46f

/** How near the top and bottom of the frame a pattern takes its enemy. */
private const val LANE_MARGIN = 14f

private const val PI_F = PI.toFloat()
private const val TWO_PI_F = 2f * PI_F

/** Stages of the patterns that have them; see [EnemyBehaviorComponent.state]. */
private const val STAGE_APPROACH = 0
private const val STAGE_HOLD = 1
private const val STAGE_COMMITTED = 2
private const val STAGE_SPENT = 3

/**
 * Runs enemy flight patterns; see [EnemyMovementType].
 *
 * Some patterns aim at the player, looked up once per update as the first living entity carrying a
 * [PlayerControlComponent]. With none (a test world, or a dead bat) they fly on as if nobody were
 * there.
 *
 * A [PaceComponent] slows an enemy's own clock: every timer here runs on its time, and
 * [MovementSystem] scales its velocity, so a slowed pattern is the same pattern played slower.
 *
 * @param frameHeight the height of the frame, which the patterns that change lanes keep inside.
 */
class EnemyBehaviorSystem(private val frameHeight: Float = 360f) : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var velocities: ComponentMapper<VelocityComponent>
    private lateinit var behaviors: ComponentMapper<EnemyBehaviorComponent>
    private lateinit var players: ComponentMapper<PlayerControlComponent>
    private lateinit var healths: ComponentMapper<HealthComponent>
    private lateinit var paces: ComponentMapper<PaceComponent>
    private lateinit var shields: ComponentMapper<ShieldComponent>
    private lateinit var weapons: ComponentMapper<WeaponComponent>
    private lateinit var dithers: ComponentMapper<DitherComponent>

    /** The player's center this update, or NaN when there is no living player to aim at. */
    private var targetX = Float.NaN
    private var targetY = Float.NaN

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        velocities = world.mapper(VelocityComponent::class)
        behaviors = world.mapper(EnemyBehaviorComponent::class)
        players = world.mapper(PlayerControlComponent::class)
        healths = world.mapper(HealthComponent::class)
        paces = world.mapper(PaceComponent::class)
        shields = world.mapper(ShieldComponent::class)
        weapons = world.mapper(WeaponComponent::class)
        dithers = world.mapper(DitherComponent::class)
    }

    private fun findTarget(world: World) {
        targetX = Float.NaN
        targetY = Float.NaN
        world.forEach(transforms, players) { id ->
            if (!targetX.isNaN()) return@forEach
            if (healths[id]?.alive == false) return@forEach
            val rect = transforms.require(id).rect
            targetX = rect.centerX
            targetY = rect.centerY
        }
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        findTarget(world)

        world.forEach(transforms, velocities, behaviors) { id ->
            val transform = transforms.require(id)
            val rect = transform.rect
            val behavior = behaviors.require(id)
            val pace = paces[id]?.motion ?: 1f

            behavior.elapsedTime += deltaTime * pace * behavior.tempo
            behavior.stateTime += deltaTime * pace

            val velocity = velocities.require(id)
            velocity.velocity = when (behavior.type) {
                EnemyMovementType.BOLT -> bolt(rect, behavior)
                EnemyMovementType.CORKSCREW -> corkscrew(rect, behavior, deltaTime)
                EnemyMovementType.SLASH -> slash(rect, behavior, deltaTime)
                EnemyMovementType.STING -> sting(rect, behavior, velocity.velocity)
                EnemyMovementType.CLOUD -> cloud(rect, behavior, pace)
                EnemyMovementType.SCHOOL -> school(rect, behavior)
                EnemyMovementType.RAM -> ram(rect, behavior, pace)
                EnemyMovementType.SHELTER -> shelter(rect, behavior, shields[id], weapons[id])
                EnemyMovementType.SIDLE -> sidle(rect, behavior, deltaTime)
                EnemyMovementType.SKIRMISH -> skirmish(rect, behavior, deltaTime)
                EnemyMovementType.BLINK -> blink(transform, behavior, pace, dithers[id])
                EnemyMovementType.PUFF -> puff(rect, behavior, pace, weapons[id])
                EnemyMovementType.SWOOP -> swoop(rect, behavior, velocity.velocity, pace)
                EnemyMovementType.FORMATION -> formation(rect, behavior)
                EnemyMovementType.LOOP -> loop(rect, behavior)
                EnemyMovementType.LEAP, EnemyMovementType.PORPOISE ->
                    leap(rect, behavior, velocity.velocity, deltaTime, pace)

                EnemyMovementType.STALK ->
                    stalk(rect, behavior, velocity.velocity, deltaTime, pace)

                EnemyMovementType.SERPENTINE -> serpentine(rect, behavior, pace)
                EnemyMovementType.BOSS -> weave(rect, behavior)
                EnemyMovementType.BOSS_FIGURE_EIGHT -> figureEight(rect, behavior)
                EnemyMovementType.GLIDE -> glide(rect, behavior)
                EnemyMovementType.SWEEP -> sweep(behavior, deltaTime)
            }
        }
    }

    // region the cave's

    private fun bolt(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        if (behavior.state == STAGE_APPROACH && rect.left <= behavior.holdX) {
            enter(behavior, STAGE_HOLD)
            behavior.aimY = playerLane(rect) ?: behavior.initialY
        }
        if (behavior.state == STAGE_HOLD && behavior.stateTime >= BOLT_LINE_UP_SECONDS) {
            enter(behavior, STAGE_COMMITTED)
        }
        return when (behavior.state) {
            STAGE_APPROACH -> Vector2(
                behavior.baseSpeedX,
                sin(behavior.elapsedTime * 2f + behavior.phase) * 0.3f,
            )

            STAGE_HOLD -> Vector2(
                behavior.baseSpeedX * BOLT_LINE_UP_PACE,
                ((behavior.aimY - rect.top) * 0.14f).coerceIn(-BOLT_SLIDE, BOLT_SLIDE),
            )

            else -> {
                val gathered = (behavior.stateTime / BOLT_GATHER_SECONDS).coerceAtMost(1f)
                val factor = BOLT_LINE_UP_PACE + (BOLT_FACTOR - BOLT_LINE_UP_PACE) * gathered
                Vector2(behavior.baseSpeedX * factor, 0f)
            }
        }
    }

    private fun corkscrew(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        deltaTime: Float,
    ): Vector2 {
        val turn = behavior.elapsedTime * CORKSCREW_TURN + behavior.phase
        val wanted = kept(behavior.initialY, rect) + sin(turn) * CORKSCREW_Y
        return Vector2(
            // Going backward over the top of a coil and forward under it.
            behavior.baseSpeedX - sin(turn) * CORKSCREW_X * CORKSCREW_TURN * deltaTime,
            (wanted - rect.top) * 0.18f,
        )
    }

    private fun slash(rect: Rect, behavior: EnemyBehaviorComponent, deltaTime: Float): Vector2 {
        when (behavior.state) {
            STAGE_APPROACH -> if (behavior.stateTime >= SLASH_HANG_SECONDS) {
                enter(behavior, STAGE_HOLD)
            }

            STAGE_HOLD -> if (behavior.stateTime >= SLASH_HANG_SECONDS) {
                // Across the player's lane to the far side of it. With nobody there, up and down.
                val lane = playerLane(rect) ?: behavior.initialY
                val side = when {
                    rect.top < lane - 1f -> 1f
                    rect.top > lane + 1f -> -1f
                    else -> startingSide(behavior)
                }
                behavior.aimX = rect.top
                behavior.aimY = kept(lane + side * SLASH_PAST, rect)
                enter(behavior, STAGE_COMMITTED)
            }

            else -> if (behavior.stateTime >= SLASH_SECONDS) enter(behavior, STAGE_HOLD)
        }
        return when (behavior.state) {
            STAGE_APPROACH -> Vector2(behavior.baseSpeedX, 0f)
            STAGE_HOLD -> Vector2(behavior.baseSpeedX * SLASH_HANG_PACE, shudder(behavior))
            else -> Vector2(
                behavior.baseSpeedX * SLASH_PACE,
                easedStep(
                    behavior.aimX, behavior.aimY, rect.top, behavior.stateTime, SLASH_SECONDS,
                    deltaTime,
                ).coerceIn(-SLASH_FASTEST, SLASH_FASTEST),
            )
        }
    }

    // endregion

    // region groups

    private fun sting(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        velocity: Vector2,
    ): Vector2 {
        when (behavior.state) {
            STAGE_APPROACH -> if (behavior.elapsedTime >= STING_AFTER_SECONDS) {
                enter(behavior, STAGE_HOLD)
            }

            STAGE_HOLD -> if (behavior.stateTime >= STING_MASS_SECONDS && behavior.turns == 0) {
                // The whole swarm aims on one tick, so the stream is one line through one place.
                behavior.turns = 1
                behavior.aimX = targetX
                behavior.aimY = targetY
            }

            else -> return velocity
        }
        val massing = behavior.state == STAGE_HOLD
        val leaves = STING_MASS_SECONDS + STING_STREAM_SECONDS * turnOf(behavior.phase)
        if (massing && behavior.stateTime >= leaves) {
            enter(behavior, STAGE_COMMITTED)
            return headingTo(rect, behavior.aimX, behavior.aimY, STING_SPEED)
        }

        val buzz = behavior.elapsedTime * SWARM_BUZZ_RATE + behavior.phase
        val spread = if (massing) STING_MASS_TIGHTNESS else 1f
        // The sway stops where it was as they mass, so the ball hangs still.
        val swayTime = behavior.elapsedTime.coerceAtMost(STING_AFTER_SECONDS)
        val wanted = behavior.initialY + behavior.offsetY * spread +
                sin(swayTime * SWARM_SWAY_RATE) * SWARM_SWAY_AMPLITUDE +
                sin(buzz) * SWARM_BUZZ_RADIUS
        return Vector2(
            behavior.baseSpeedX * (if (massing) STING_MASS_PACE else 1f) +
                    cos(buzz) * SWARM_BUZZ_DRIFT,
            (wanted - rect.top) * SWARM_TRACKING,
        )
    }

    private fun cloud(rect: Rect, behavior: EnemyBehaviorComponent, pace: Float): Vector2 {
        // The middle it circles is its own to carry along: where it was spawned, moving at its
        // speed.
        if (behavior.state == STAGE_APPROACH) {
            enter(behavior, STAGE_HOLD)
            behavior.aimX = rect.left
        }
        behavior.aimX += behavior.baseSpeedX * pace
        val t = behavior.elapsedTime
        val turn = t * CLOUD_TURN + behavior.phase
        val open = 0.5f + 0.5f * cos(t * CLOUD_BREATH_RATE)
        val size = CLOUD_CLOSED + (1f - CLOUD_CLOSED) * open
        val wantedX = behavior.aimX + cos(turn) * CLOUD_X * size
        val wantedY = behavior.initialY + behavior.offsetY * 0.3f +
                sin(t * CLOUD_SWAY_RATE) * CLOUD_SWAY + sin(turn) * CLOUD_Y * size
        return Vector2(
            behavior.baseSpeedX + (wantedX - rect.left) * SWARM_TRACKING,
            (wantedY - rect.top) * SWARM_TRACKING,
        )
    }

    private fun school(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        val t = behavior.elapsedTime - turnOf(behavior.phase) * SCHOOL_LAG_SECONDS
        // Each bound an arc under gravity, turning sharply at the bottom, as something leaping
        // does.
        val bound = t / SCHOOL_BOUND_SECONDS
        val along = bound - floor(bound)
        val height = 4f * along * (1f - along)
        val wanted = kept(behavior.initialY, rect) + behavior.offsetY * 0.4f +
                SCHOOL_RISE * (0.5f - height)
        return Vector2(behavior.baseSpeedX, (wanted - rect.top) * SCHOOL_TRACKING)
    }

    private fun formation(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        val t = behavior.elapsedTime * FORMATION_RATE
        val fold = (cos(behavior.elapsedTime * FORMATION_FOLD_RATE) * FORMATION_HELD_OPEN)
            .coerceIn(-1f, 1f)
        val wanted = behavior.initialY + behavior.offsetY * FORMATION_SPAN * fold +
                sin(t) * FORMATION_AMPLITUDE
        return Vector2(
            behavior.baseSpeedX + cos(t) * FORMATION_SURGE,
            (wanted - rect.top) * FORMATION_TRACKING,
        )
    }

    // endregion

    // region the heavy ones

    /** The surges both heavies come in by, [behavior]'s closing speed coming and going. */
    private fun surge(behavior: EnemyBehaviorComponent): Vector2 {
        val t = behavior.elapsedTime * SURGE_RATE + behavior.phase
        val thrust = SURGE_FLOOR + SURGE_GAIN * sin(t).coerceAtLeast(0f)
        return Vector2(behavior.baseSpeedX * thrust, cos(t) * SURGE_BOB)
    }

    private fun ram(rect: Rect, behavior: EnemyBehaviorComponent, pace: Float): Vector2 {
        when (behavior.state) {
            STAGE_APPROACH -> if (rect.left <= behavior.holdX) enter(behavior, STAGE_HOLD)
            STAGE_HOLD ->
                if (behavior.stateTime >= RAM_TELL_SECONDS) enter(behavior, STAGE_COMMITTED)

            STAGE_COMMITTED ->
                if (behavior.stateTime >= RAM_SECONDS) enter(behavior, STAGE_SPENT)
        }
        return when (behavior.state) {
            STAGE_APPROACH -> {
                val lane = playerLane(rect)
                val creep = if (lane == null) 0f else {
                    (lane - rect.top).coerceIn(-RAM_LANE_CREEP, RAM_LANE_CREEP)
                }
                val surge = surge(behavior)
                Vector2(surge.x, surge.y + creep * pace)
            }

            STAGE_HOLD -> Vector2(RAM_BACKOFF, shudder(behavior))
            // Slower to stop than to start, so it is seen to have spent itself.
            STAGE_COMMITTED -> {
                val left = ((RAM_SECONDS - behavior.stateTime) / RAM_SECONDS * 3f).coerceAtMost(1f)
                Vector2(-RAM_SPEED * left + behavior.baseSpeedX * (1f - left), 0f)
            }

            else -> surge(behavior)
        }
    }

    private fun shelter(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        shield: ShieldComponent?,
        weapon: WeaponComponent?,
    ): Vector2 {
        val runs = shield != null && shield.regenPerSecond > 0f
        when (behavior.state) {
            STAGE_APPROACH -> if (runs && !shield.isUp && behavior.turns < SHELTER_TIMES) {
                behavior.turns++
                // Out of the player's lane, whichever way it is nearer to being already.
                val lane = playerLane(rect) ?: rect.top
                behavior.aimY = if (rect.top >= lane) 1f else -1f
                enter(behavior, STAGE_HOLD)
            }

            STAGE_HOLD -> {
                val restored = shield != null && shield.fraction >= SHELTER_RESTORED
                if (restored || behavior.stateTime >= SHELTER_SECONDS) {
                    enter(behavior, STAGE_APPROACH)
                }
            }
        }
        if (behavior.state != STAGE_HOLD) return surge(behavior)
        // It does not fight while it hides.
        weapon?.timeSinceLastShot = 0f
        // Easing to a stop at the back of its room, where it waits, still bobbing.
        val room = behavior.holdX + SHELTER_ROOM - rect.left
        val back = (room * 0.05f).coerceIn(0f, SHELTER_BACKOFF)
        val next = rect.top + behavior.aimY * SHELTER_SIDESTEP
        val aside = if (kept(next, rect) == next && back > 0.1f) behavior.aimY * SHELTER_SIDESTEP
        else sin(behavior.elapsedTime * HANG_BOB_RATE) * SURGE_BOB
        return Vector2(back, aside)
    }

    private fun sidle(rect: Rect, behavior: EnemyBehaviorComponent, deltaTime: Float): Vector2 {
        val scuttling = behavior.state == STAGE_COMMITTED
        val due = if (scuttling) SIDLE_SCUTTLE_SECONDS else SIDLE_MARCH_SECONDS
        if (behavior.stateTime >= due) {
            if (scuttling) {
                enter(behavior, STAGE_HOLD)
            } else {
                // Toward the player's lane and on across it, however near it is, so it is never
                // still. With nobody there it goes back and forth.
                val lane = playerLane(rect)
                val side = when {
                    lane != null && rect.top < lane -> 1f
                    lane != null -> -1f
                    else -> startingSide(behavior) * if (behavior.turns % 2 == 0) 1f else -1f
                }
                behavior.turns++
                behavior.aimX = rect.top
                behavior.aimY = kept(rect.top + side * SIDLE_REACH, rect)
                enter(behavior, STAGE_COMMITTED)
            }
        }
        if (behavior.state != STAGE_COMMITTED) {
            return Vector2(behavior.baseSpeedX * SIDLE_MARCH_PACE, 0f)
        }
        return Vector2(
            behavior.baseSpeedX * SIDLE_SCUTTLE_PACE,
            easedStep(
                behavior.aimX, behavior.aimY, rect.top, behavior.stateTime, SIDLE_SCUTTLE_SECONDS,
                deltaTime,
            ),
        )
    }

    // endregion

    // region the ones that stop to shoot

    private fun skirmish(rect: Rect, behavior: EnemyBehaviorComponent, deltaTime: Float): Vector2 {
        when (behavior.state) {
            STAGE_APPROACH -> if (rect.left <= behavior.holdX) {
                enter(behavior, STAGE_HOLD)
            }

            STAGE_HOLD -> if (behavior.stateTime >= SKIRMISH_REST_SECONDS) {
                if (behavior.turns >= SKIRMISH_HOPS) {
                    enter(behavior, STAGE_SPENT)
                } else {
                    // Above the player's lane and below it by turns.
                    val side = startingSide(behavior) * if (behavior.turns % 2 == 0) 1f else -1f
                    val lane = playerLane(rect) ?: behavior.initialY
                    behavior.turns++
                    behavior.aimX = rect.top
                    behavior.aimY = kept(lane + side * SKIRMISH_OFF_LANE, rect)
                    enter(behavior, STAGE_COMMITTED)
                }
            }

            STAGE_COMMITTED -> if (behavior.stateTime >= SKIRMISH_HOP_SECONDS) {
                behavior.initialY = behavior.aimY
                enter(behavior, STAGE_HOLD)
            }
        }
        return when (behavior.state) {
            STAGE_COMMITTED -> {
                // A little across as well, so each hop is a curve: back on one, forward on the
                // next.
                val across = if (behavior.turns % 2 == 0) SKIRMISH_ACROSS else -SKIRMISH_ACROSS
                val ticks = SKIRMISH_HOP_SECONDS / deltaTime
                Vector2(
                    across / ticks,
                    easedStep(
                        behavior.aimX, behavior.aimY, rect.top, behavior.stateTime,
                        SKIRMISH_HOP_SECONDS, deltaTime,
                    ).coerceIn(-SKIRMISH_FASTEST, SKIRMISH_FASTEST),
                )
            }

            STAGE_HOLD -> Vector2(0f, hang(rect, behavior, HANG_BOB * 0.4f))
            STAGE_APPROACH -> Vector2(behavior.baseSpeedX, hang(rect, behavior, HANG_BOB))
            else -> Vector2(behavior.baseSpeedX * LEAVE_FACTOR, hang(rect, behavior, HANG_BOB))
        }
    }

    private fun blink(
        transform: TransformComponent,
        behavior: EnemyBehaviorComponent,
        pace: Float,
        dither: DitherComponent?,
    ): Vector2 {
        val rect = transform.rect
        when (behavior.state) {
            STAGE_APPROACH -> if (rect.left <= behavior.holdX) enter(behavior, STAGE_HOLD)
            STAGE_HOLD -> if (behavior.stateTime >= BLINK_HANG_SECONDS) {
                enter(behavior, if (behavior.turns >= BLINKS) STAGE_SPENT else STAGE_COMMITTED)
            }

            STAGE_COMMITTED -> {
                val gone = behavior.stateTime >= BLINK_FADE_SECONDS
                // aimX says whether this blink has moved it yet.
                if (gone && behavior.aimX == 0f) {
                    behavior.aimX = 1f
                    transform.rect = blinkTo(rect, behavior)
                    behavior.initialY = transform.rect.top
                    behavior.turns++
                } else if (behavior.stateTime >= 2f * BLINK_FADE_SECONDS) {
                    behavior.aimX = 0f
                    enter(behavior, STAGE_HOLD)
                }
            }
        }
        // Out over the first half of a blink and in again over the second.
        dither?.coverage = if (behavior.state == STAGE_COMMITTED) {
            val out = abs(behavior.stateTime / BLINK_FADE_SECONDS - 1f).coerceIn(0f, 1f)
            BLINK_FAINTEST + (1f - BLINK_FAINTEST) * out
        } else {
            1f
        }
        val now = transform.rect
        return when (behavior.state) {
            STAGE_APPROACH -> Vector2(behavior.baseSpeedX, hang(now, behavior, HANG_BOB))
            STAGE_HOLD -> {
                driftLane(now, behavior, LANE_DRIFT * pace)
                Vector2(0f, hang(now, behavior, HANG_BOB))
            }

            STAGE_COMMITTED -> Vector2.Zero
            else -> Vector2(
                behavior.baseSpeedX * LEAVE_FACTOR,
                hang(now, behavior, HANG_BOB),
            )
        }
    }

    /**
     * Where [rect] comes back in: the player's other side, near its station, never close to them.
     */
    private fun blinkTo(rect: Rect, behavior: EnemyBehaviorComponent): Rect {
        val lane = playerLane(rect) ?: behavior.initialY
        val side = if (rect.top <= lane) 1f else -1f
        val across = if (behavior.turns % 2 == 0) BLINK_ACROSS else -BLINK_ACROSS
        var left = behavior.holdX + across
        // Room to the right of its station is short, so a player that far forward is only given the
        // other lane.
        if (!targetX.isNaN()) {
            val farthest = behavior.holdX + 2f * BLINK_ACROSS
            left = left.coerceAtLeast(minOf(targetX + BLINK_ROOM, farthest))
        }
        return Rect.fromLTWH(
            left, kept(lane + side * BLINK_OFF_LANE, rect), rect.width, rect.height,
        )
    }

    private fun puff(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        pace: Float,
        weapon: WeaponComponent?,
    ): Vector2 {
        when (behavior.state) {
            STAGE_APPROACH -> if (rect.left <= behavior.holdX) enter(behavior, STAGE_HOLD)
            STAGE_HOLD -> if (behavior.stateTime >= PUFF_SECONDS) enter(behavior, STAGE_SPENT)
        }
        val wanted = kept(behavior.initialY, rect) +
                sin(behavior.elapsedTime * PUFF_FLOAT_RATE + behavior.phase) * PUFF_FLOAT
        val afloat = (wanted - rect.top) * 0.05f
        if (behavior.state == STAGE_HOLD) driftLane(rect, behavior, LANE_DRIFT * pace)

        if (weapon != null && behavior.state != STAGE_APPROACH) {
            val since = weapon.timeSinceLastShot
            if (weapon.interval - since < PUFF_BRACE_SECONDS) {
                behavior.turns = 1
                return Vector2(0f, shudder(behavior))
            }
            // Only for a shot it was seen to brace for: a new weapon counts up from nothing as
            // well.
            if (behavior.turns > 0 && since in 0f..PUFF_KICK_SECONDS) {
                val left = 1f - since / PUFF_KICK_SECONDS
                return Vector2(PUFF_KICK * left * left, afloat * 0.3f)
            }
        }
        val closing = when (behavior.state) {
            STAGE_APPROACH -> 1f
            STAGE_HOLD -> PUFF_STATION_PACE
            else -> LEAVE_FACTOR
        }
        return Vector2(behavior.baseSpeedX * closing, afloat)
    }

    // endregion

    // region the ones that dive

    private fun swoop(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        velocity: Vector2,
        pace: Float,
    ): Vector2 {
        // Checked first, so the warning starts on the very tick it reaches its station.
        if (behavior.state == STAGE_APPROACH && rect.left <= behavior.holdX) {
            enter(behavior, STAGE_HOLD)
        }
        return when (behavior.state) {
            STAGE_APPROACH -> {
                val lane = playerLane(rect)
                val over = if (lane == null) behavior.initialY
                else minOf(behavior.initialY, kept(lane - SWOOP_OVER, rect))
                Vector2(
                    behavior.baseSpeedX,
                    ((over - rect.top) * 0.05f).coerceIn(-SWOOP_CLIMB, SWOOP_CLIMB),
                )
            }

            STAGE_HOLD -> {
                if (behavior.stateTime < SWOOP_TELL_SECONDS) {
                    // It checks its swing and lifts back a touch before it commits.
                    return Vector2(SWOOP_BACKOFF, -SWOOP_BACKOFF * 0.7f)
                }
                enter(behavior, STAGE_COMMITTED)
                launchSwoop(rect, behavior)
            }

            // Committed: the arc was thrown once, and only its own lift shapes it from here.
            else -> velocity.copy(y = velocity.y - behavior.aimY * pace)
        }
    }

    /**
     * The start of an arc whose lowest point is where the player is now, with the lift that brings
     * it there and up again kept in [EnemyBehaviorComponent.aimY]. Slower across where it would
     * have to drop faster than [SWOOP_STEEPEST].
     */
    private fun launchSwoop(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        val across = if (targetX.isNaN()) SWOOP_LEAST_ACROSS * 2f
        else (rect.centerX - targetX).coerceAtLeast(SWOOP_LEAST_ACROSS)
        val depth = if (targetY.isNaN()) SWOOP_LEAST_DEPTH
        else (targetY - rect.centerY).coerceAtLeast(SWOOP_LEAST_DEPTH)
        val ticks = maxOf(across / SWOOP_SPEED, 2f * depth / SWOOP_STEEPEST)
        behavior.aimY = 2f * depth / (ticks * ticks)
        return Vector2(-across / ticks, behavior.aimY * ticks)
    }

    private fun loop(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        when (behavior.state) {
            STAGE_APPROACH -> if (rect.left <= behavior.holdX) enter(behavior, STAGE_HOLD)
            STAGE_HOLD -> if (behavior.stateTime >= LOOP_SECONDS) {
                enter(behavior, STAGE_COMMITTED)
                // How far down or up of due left the player is, as the slope it stoops along.
                val across = rect.centerX - targetX
                behavior.aimY = if (targetX.isNaN() || across < 1f) 0f
                else ((targetY - rect.centerY) / across).coerceIn(-STOOP_STEEPEST, STOOP_STEEPEST)
            }
        }

        return when (behavior.state) {
            STAGE_APPROACH -> Vector2(
                behavior.baseSpeedX,
                sin(behavior.elapsedTime * 2.5f + behavior.phase) * 0.3f
            )

            STAGE_HOLD -> {
                // Heading round from due left, climbing first, so it leaves the loop on the line it
                // entered on.
                val heading = PI_F + TWO_PI_F * behavior.stateTime / LOOP_SECONDS
                val speed = -behavior.baseSpeedX * LOOP_SPEED_FACTOR
                Vector2(speed * cos(heading), speed * sin(heading))
            }

            else -> {
                val turned = (behavior.stateTime / STOOP_TURN_SECONDS).coerceAtMost(1f)
                val slope = behavior.aimY * turned
                val factor = LOOP_SPEED_FACTOR + (STOOP_FACTOR - LOOP_SPEED_FACTOR) * turned
                val speed = -behavior.baseSpeedX * factor / sqrt(1f + slope * slope)
                Vector2(-speed, speed * slope)
            }
        }
    }

    // endregion

    // region the ones out of the ground

    /**
     * A slowed leaper is thrown as hard as ever and falls on its own time, so a slowed leap keeps
     * its height; only the climb and the fall take longer.
     */
    private fun leap(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        velocity: Vector2,
        deltaTime: Float,
        pace: Float,
    ): Vector2 {
        if (behavior.state == STAGE_APPROACH) {
            if (rect.left > behavior.holdX) return cruise(rect, behavior)
            return throwUp(rect, behavior, deltaTime)
        }
        if (behavior.state == STAGE_HOLD) {
            // Under again between two leaps, its back showing as it did on the way in.
            if (behavior.stateTime < PORPOISE_RUN_SECONDS) return cruise(rect, behavior)
            return throwUp(rect, behavior, deltaTime)
        }
        val backUnder = velocity.y > 0f && rect.top >= behavior.initialY
        if (behavior.type == EnemyMovementType.PORPOISE && backUnder &&
            behavior.turns < PORPOISE_LEAPS && rect.left > PORPOISE_LEAST_X
        ) {
            enter(behavior, STAGE_HOLD)
            return cruise(rect, behavior)
        }
        return fall(velocity, deltaTime, pace)
    }

    private fun stalk(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        velocity: Vector2,
        deltaTime: Float,
        pace: Float,
    ): Vector2 {
        if (behavior.state == STAGE_APPROACH) {
            if (rect.left < behavior.holdX) return cruise(rect, behavior)
            enter(behavior, STAGE_HOLD)
        }
        if (behavior.state != STAGE_HOLD) return fall(velocity, deltaTime, pace)
        if (behavior.stateTime >= STALK_SECONDS) return throwUp(rect, behavior, deltaTime)

        val sinking = behavior.stateTime >= STALK_SECONDS - STALK_SINK_SECONDS
        val wanted = if (targetX.isNaN()) rect.left
        else (targetX - STALK_BEHIND - rect.width / 2f).coerceAtLeast(STALK_LEFTMOST)
        val depth = behavior.initialY + if (sinking) STALK_SINK else 0f
        return Vector2(
            // Under for the last of it, it holds where it is: that is where it will come up.
            if (sinking) 0f else ((wanted - rect.left) * 0.08f).coerceIn(-STALK_SPEED, STALK_SPEED),
            (depth - rect.top) * 0.2f,
        )
    }

    /**
     * Along the ground at its speed, held to its lane rather than left to drift, so the back
     * showing above the sand stays the same height all the way in: that sliver is the only warning.
     */
    private fun cruise(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 =
        Vector2(behavior.baseSpeedX, (behavior.initialY - rect.top) * 0.2f)

    /** The throw of a leap, forward and up to the player's height. */
    private fun throwUp(
        rect: Rect,
        behavior: EnemyBehaviorComponent,
        deltaTime: Float,
    ): Vector2 {
        enter(behavior, STAGE_COMMITTED)
        behavior.turns++
        val forward = if (behavior.type == EnemyMovementType.PORPOISE) PORPOISE_FORWARD_FACTOR
        else LEAP_FORWARD_FACTOR
        return Vector2(behavior.baseSpeedX * forward, launchSpeed(rect, deltaTime))
    }

    /** Thrown: from here gravity alone shapes the arc. */
    private fun fall(velocity: Vector2, deltaTime: Float, pace: Float): Vector2 =
        velocity.copy(y = velocity.y + LEAP_GRAVITY * deltaTime * pace)

    /**
     * The upward speed that tops out with the enemy's middle at the player's, under [LEAP_GRAVITY]
     * applied once per tick. Computed for discrete ticks rather than a continuous throw, because
     * that is how it actually flies.
     */
    private fun launchSpeed(rect: Rect, deltaTime: Float): Float {
        val gravityPerTick = LEAP_GRAVITY * deltaTime
        val wanted = if (targetY.isNaN()) LEAP_BLIND_RISE else rect.centerY - targetY
        val rise = wanted.coerceIn(
            LEAP_LEAST_RISE,
            (rect.top - LEAP_HIGHEST_TOP).coerceAtLeast(LEAP_LEAST_RISE)
        )
        // A throw of v per tick, slowing by g per tick, climbs v + (v - g) + ..., which comes to
        // v²/2g + v/2. Solved for v.
        val half = gravityPerTick / 2f
        return half - sqrt(half * half + 2f * gravityPerTick * rise)
    }

    // endregion

    private fun serpentine(rect: Rect, behavior: EnemyBehaviorComponent, pace: Float): Vector2 {
        val far = if (targetX.isNaN()) 0.5f else {
            ((rect.centerX - targetX - SERPENTINE_NEAR) / (SERPENTINE_FAR - SERPENTINE_NEAR))
                .coerceIn(0f, 1f)
        }
        // Its lane stops creeping once it is past, or it would turn back on the player's.
        if (far > 0f) driftLane(rect, behavior, SERPENTINE_CREEP * pace)
        val swing = SERPENTINE_NARROW + (SERPENTINE_WIDE - SERPENTINE_NARROW) * far
        val wanted = behavior.initialY +
                sin(behavior.elapsedTime * SERPENTINE_RATE + behavior.phase) * swing
        return Vector2(behavior.baseSpeedX, (kept(wanted, rect) - rect.top) * SERPENTINE_TRACKING)
    }

    // region bosses

    /**
     * Closes from the edge it entered on, then stops dead at its station and weaves. Its x velocity
     * is overwritten rather than decayed, so the entrance reads as one deliberate move instead of a
     * drift.
     */
    private fun weave(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        val wanted = behavior.initialY +
                sin(behavior.elapsedTime * BOSS_WEAVE_FREQUENCY) * BOSS_WEAVE_AMPLITUDE
        return Vector2(
            x = if (rect.left > behavior.holdX) BOSS_APPROACH_SPEED else 0f,
            // Chased rather than set outright, so the boss eases into the turns of its weave
            // instead of snapping between them.
            y = (wanted - rect.top) * BOSS_WEAVE_TRACKING,
        )
    }

    private fun figureEight(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        val t = behavior.elapsedTime * FIGURE_EIGHT_FREQUENCY
        if (behavior.state == STAGE_APPROACH) {
            // Enters the way the cave's boss does, weaving as it closes.
            if (rect.left > behavior.holdX) return weave(rect, behavior)
            enter(behavior, STAGE_HOLD)
        }
        // Across at one frequency and up and down at twice it: a figure eight lying on its side.
        val wantedX = behavior.holdX + sin(t) * FIGURE_EIGHT_X
        val wantedY = behavior.initialY + sin(t * 2f) * FIGURE_EIGHT_Y
        return Vector2(
            x = (wantedX - rect.left) * FIGURE_EIGHT_TRACKING * behavior.tempo,
            y = (wantedY - rect.top) * FIGURE_EIGHT_TRACKING * behavior.tempo,
        )
    }

    /**
     * Straight at the station, at full speed until the last stretch and easing in from there, so it
     * settles rather than stopping dead. Nothing else steers it on the way.
     */
    private fun glide(rect: Rect, behavior: EnemyBehaviorComponent): Vector2 {
        val dx = behavior.holdX - rect.left
        val dy = behavior.initialY - rect.top
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < GLIDE_ARRIVED) {
            if (behavior.state == STAGE_APPROACH) enter(behavior, STAGE_HOLD)
            return Vector2.Zero
        }
        // Never more than what is left, so the last step lands on the station rather than past it.
        val speed = minOf(abs(behavior.baseSpeedX), distance * GLIDE_EASING)
            .coerceAtLeast(GLIDE_SLOWEST)
            .coerceAtMost(distance)
        return Vector2(dx / distance * speed, dy / distance * speed)
    }

    private fun sweep(behavior: EnemyBehaviorComponent, deltaTime: Float): Vector2 {
        val reach = behavior.aimX
        if (behavior.state != STAGE_APPROACH || reach <= 0f) return Vector2.Zero
        val turnPerTick = abs(behavior.baseSpeedX) / reach
        val turned = behavior.stateTime / deltaTime * turnPerTick
        if (turned >= PI_F) {
            enter(behavior, STAGE_SPENT)
            return Vector2.Zero
        }
        // Along (reach * sin, offsetY * (1 - cos) / 2), out and back: this is a tick of it.
        return Vector2(
            -reach * cos(turned) * turnPerTick,
            behavior.offsetY / 2f * sin(turned) * turnPerTick,
        )
    }

    // endregion

    // region what the patterns share

    private fun enter(behavior: EnemyBehaviorComponent, state: Int) {
        behavior.state = state
        behavior.stateTime = 0f
    }

    /**
     * Where [rect]'s top would be to put its middle level with the player's, or null with nobody.
     */
    private fun playerLane(rect: Rect): Float? =
        if (targetY.isNaN()) null else kept(targetY - rect.height / 2f, rect)

    /** [top] kept far enough inside the frame for all of [rect] to show. */
    private fun kept(top: Float, rect: Rect): Float =
        top.coerceIn(LANE_MARGIN, frameHeight - rect.height - LANE_MARGIN)

    /** Moves the lane toward the player's by no more than [most]. */
    private fun driftLane(rect: Rect, behavior: EnemyBehaviorComponent, most: Float) {
        val lane = playerLane(rect) ?: return
        behavior.initialY += (lane - behavior.initialY).coerceIn(-most, most)
    }

    /** The bob of something hanging in the air about its lane, as a velocity. */
    private fun hang(rect: Rect, behavior: EnemyBehaviorComponent, bob: Float): Float {
        val wanted =
            behavior.initialY + sin(behavior.elapsedTime * HANG_BOB_RATE + behavior.phase) * bob
        return (wanted - rect.top) * HANG_TRACKING
    }

    /** A shudder in place, as a velocity: the warning before something commits. */
    private fun shudder(behavior: EnemyBehaviorComponent): Float =
        cos(behavior.stateTime * SHUDDER_RATE) * SHUDDER

    /**
     * This tick's step of an eased move from [from] to [to] over [seconds], [time] into it, from
     * where it actually is, so nothing that knocks it off the curve carries on to the end.
     */
    private fun easedStep(
        from: Float,
        to: Float,
        now: Float,
        time: Float,
        seconds: Float,
        deltaTime: Float,
    ): Float {
        val t = ((time + deltaTime) / seconds).coerceAtMost(1f)
        return from + (to - from) * t * t * (3f - 2f * t) - now
    }

    /** Straight at ([x], [y]) at [speed], always closing at a third of it at least, or left. */
    private fun headingTo(rect: Rect, x: Float, y: Float, speed: Float): Vector2 {
        if (x.isNaN()) return Vector2(-speed, 0f)
        val dx = x - rect.centerX
        val dy = y - rect.centerY
        val length = sqrt(dx * dx + dy * dy)
        if (length < 1f) return Vector2(-speed, 0f)
        return Vector2((dx / length * speed).coerceAtMost(-speed / 3f), dy / length * speed)
    }

    /** How far round its cycle [phase] is, 0..1: a member's place in the order of its group. */
    private fun turnOf(phase: Float): Float = (phase / TWO_PI_F).coerceIn(0f, 1f)

    /**
     * Which side a lone enemy starts from: below for one half of the phases, above for the other.
     */
    private fun startingSide(behavior: EnemyBehaviorComponent): Float =
        if (behavior.phase < PI_F) 1f else -1f

    // endregion
}
