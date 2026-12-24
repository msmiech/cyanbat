package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.GunComponent
import at.smiech.cyanbat.ecs.ShotPattern
import at.smiech.cyanbat.ecs.Volley
import at.smiech.cyanbat.util.MOTH_QUEEN_ENRAGED_SUMMON_SECONDS
import at.smiech.cyanbat.util.MOTH_QUEEN_ENRAGED_TEMPO
import at.smiech.cyanbat.util.MOTH_QUEEN_FAN_DAMAGE
import at.smiech.cyanbat.util.MOTH_QUEEN_PERCH_SECONDS
import at.smiech.cyanbat.util.MOTH_QUEEN_PERCH_SPEED
import at.smiech.cyanbat.util.MOTH_QUEEN_PHASE_2_AT
import at.smiech.cyanbat.util.MOTH_QUEEN_PHASE_3_AT
import at.smiech.cyanbat.util.MOTH_QUEEN_RING_DAMAGE
import at.smiech.cyanbat.util.MOTH_QUEEN_SHIELD_FRACTION
import at.smiech.cyanbat.util.MOTH_QUEEN_SUMMON_SECONDS
import at.smiech.cyanbat.util.MOTH_QUEEN_SWEEP_REST_SECONDS
import at.smiech.cyanbat.util.MOTH_QUEEN_SWEEP_SPEED
import at.smiech.cyanbat.util.MOTH_QUEEN_SWEEP_TELL_SECONDS
import at.smiech.cyanbat.util.MOTH_QUEEN_SWEEP_TINT
import at.smiech.engine.EngineColors
import at.smiech.engine.ecs.EnemyBehaviorComponent
import at.smiech.engine.ecs.EnemyMovementType
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.PlayerControlComponent
import at.smiech.engine.ecs.ShieldComponent
import at.smiech.engine.ecs.TintComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.WeaponComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The Moth Queen's fight, in three phases marked by her health.
 *
 * 1. **Courting.** She traces her figure eight and fires fans of three at the player.
 * 2. **The swarm.** At two thirds she raises a shield and leaves her figure eight to glide from
 *    perch to perch, high, low and forward. She holds her fire on the wing, throws a ring with
 *    lanes to thread as she settles and a bolt at the player after it, and calls in a wasp swarm
 *    every few seconds.
 * 3. **Enraged.** At one third the shield rises again, she flies her figure eight faster, and
 *    alternates a wide five-way fan with a denser ring, with the swarms coming quicker. Every few
 *    seconds she sweeps the frame: she comes level with the bat, shaking and turning gold, and
 *    then flies out through where it was and back over or under it, shedding slow dust.
 *
 * Phases follow her health rather than a clock, so hitting hard moves the fight on
 * and dodging is not punished. A hit that drops her past both thresholds plays both
 * entrances in order, so no shield is skipped.
 *
 * Like every [BossBrain], this only changes state on her components. Her flying is all engine
 * movement, so anything that forecasts an enemy's forecasts hers.
 *
 * @param onSummon called when she calls in a swarm; the generator is what knows how to spawn one.
 * @param onPhaseChanged called with the phase she has just entered, 2 or 3, for the screen to
 *   announce.
 */
class MothQueenBrain(
    private val world: World,
    private val bossId: EntityId,
    private val onSummon: () -> Unit = {},
    private val onPhaseChanged: (Int) -> Unit = {},
) : BossBrain {
    /** The phase she is in, 1 to 3. */
    var phase = 1
        private set

    /** Seconds until the next swarm, from phase 2 on. */
    private var summonTimer = 0f

    /** What she is doing; see [Move]. */
    var move = Move.EIGHT
        private set

    /** Seconds into the current [move]. */
    private var moveTime = 0f

    /** Which perch she is at or bound for, counting on from her first. */
    private var perch = 0

    /** Where her figure eight is flown about, as her box's corner, read where it first is. */
    private var stationX = Float.NaN
    private var stationY = 0f

    /** How far her shaking has her off her path, up or down, in frame pixels. */
    private var shaken = 0f

    override fun update(deltaTime: Float) {
        val health = world.getComponent(bossId, HealthComponent::class) ?: return
        if (!health.alive) return
        if (stationX.isNaN()) {
            val behavior = world.getComponent(bossId, EnemyBehaviorComponent::class) ?: return
            stationX = behavior.holdX
            stationY = behavior.initialY
        }

        val due = phaseFor(health.fraction)
        while (phase < due) enter(phase + 1, health)

        if (phase < 2) return
        fly(deltaTime)
        summonTimer -= deltaTime
        if (summonTimer <= 0f) {
            summonTimer += summonInterval()
            onSummon()
        }
    }

    /**
     * Plays the entrance of phase [next]: a fresh shield, the phase's gun, and its way of flying.
     */
    private fun enter(next: Int, health: HealthComponent) {
        phase = next

        world.getComponent(bossId, ShieldComponent::class)
            ?.raise(
                (health.maxHitPoints * MOTH_QUEEN_SHIELD_FRACTION).roundToInt().coerceAtLeast(1)
            )

        arm(gunFor(next))
        if (next == 2) glideToPerch() else circle()

        // The phase's first swarm comes a moment after its shield, so the two land as separate
        // events.
        summonTimer = FIRST_SUMMON_DELAY
        onPhaseChanged(next)
    }

    /** Hands her weapon [gun], to fire from the top of its volleys. */
    private fun arm(gun: EnemyGun) {
        world.getComponent(bossId, GunComponent::class)?.apply {
            volleys = gun.volleys
            next = 0
        }
        world.getComponent(bossId, WeaponComponent::class)?.interval = gun.interval
    }

    // region how she flies

    /** One tick of the way she flies in this phase; see [Move]. */
    private fun fly(deltaTime: Float) {
        moveTime += deltaTime
        val weapon = world.getComponent(bossId, WeaponComponent::class)
        when (move) {
            Move.EIGHT -> if (moveTime >= MOTH_QUEEN_SWEEP_REST_SECONDS) gather()

            Move.GLIDING -> {
                weapon?.timeSinceLastShot = 0f
                val rect = rectOf() ?: return
                val behavior = world.getComponent(bossId, EnemyBehaviorComponent::class) ?: return
                val there = abs(rect.left - behavior.holdX) + abs(rect.top - behavior.initialY)
                if (there > SETTLED_WITHIN && moveTime < LONGEST_GLIDE_SECONDS) return
                // Her ring goes off as she settles, always from the top of the phase's volleys.
                world.getComponent(bossId, GunComponent::class)?.next = 0
                weapon?.let { it.timeSinceLastShot = it.interval }
                step(Move.PERCHED)
            }

            Move.PERCHED -> if (moveTime >= MOTH_QUEEN_PERCH_SECONDS) {
                perch++
                glideToPerch()
            }

            Move.GATHERING -> {
                weapon?.timeSinceLastShot = 0f
                shake()
                if (moveTime >= MOTH_QUEEN_SWEEP_TELL_SECONDS) sweep()
            }

            Move.SWEEPING -> {
                val behavior = world.getComponent(bossId, EnemyBehaviorComponent::class)
                if (behavior?.state != 0) {
                    arm(gunFor(phase))
                    weapon?.timeSinceLastShot = 0f
                    circle()
                }
            }
        }
    }

    /** Takes up her figure eight about her station, at the phase's tempo. */
    private fun circle() {
        steer(
            EnemyBehaviorComponent(
                EnemyMovementType.BOSS_FIGURE_EIGHT,
                initialY = stationY,
                holdX = stationX,
                tempo = if (phase >= 3) MOTH_QUEEN_ENRAGED_TEMPO else 1f,
            ),
        )
        world.getComponent(bossId, TintComponent::class)?.color = 0
        step(Move.EIGHT)
    }

    /** Sets off for the perch whose turn it is. */
    private fun glideToPerch() {
        val (forward, off) = PERCHES[perch % PERCHES.size]
        steer(
            EnemyBehaviorComponent(
                EnemyMovementType.GLIDE,
                initialY = stationY + stationY * PERCH_REACH * off,
                holdX = stationX - forward,
                baseSpeedX = MOTH_QUEEN_PERCH_SPEED,
            ),
        )
        world.getComponent(bossId, WeaponComponent::class)?.timeSinceLastShot = 0f
        step(Move.GLIDING)
    }

    /** Draws back and comes level with the bat: from here she sweeps, wherever the bat goes. */
    private fun gather() {
        val rect = rectOf() ?: return
        val level = batCenterY()?.let { it - rect.height / 2f } ?: rect.top
        steer(
            EnemyBehaviorComponent(
                EnemyMovementType.GLIDE,
                // Her station is the middle of the frame, so this keeps her whole inside it.
                initialY = level.coerceIn(EDGE, (2f * stationY - EDGE).coerceAtLeast(EDGE)),
                holdX = stationX + DRAW_BACK,
                baseSpeedX = GATHER_SPEED,
            ),
        )
        shaken = 0f
        step(Move.GATHERING)
    }

    /**
     * Shakes her where she hangs, harder as the sweep nears, and turns her gold: both, since either
     * alone can be lost in her hit flashes. Taken off again by the last tick of it.
     */
    private fun shake() {
        val t = (moveTime / MOTH_QUEEN_SWEEP_TELL_SECONDS).coerceAtMost(1f)
        val side = if ((moveTime / SHAKE_SECONDS).toInt() % 2 == 0) 1f else -1f
        val next = if (t >= 1f) 0f else side * SHAKE * (0.3f + 0.7f * t)
        world.getComponent(bossId, TransformComponent::class)?.let {
            it.rect = it.rect.offset(0f, next - shaken)
        }
        shaken = next
        world.getComponent(bossId, TintComponent::class)?.color =
            EngineColors.withAlpha(MOTH_QUEEN_SWEEP_TINT, SWEEP_TINT_ALPHA * t)
    }

    /** Off through where the bat was, and back by whichever side of it has more room. */
    private fun sweep() {
        val rect = rectOf() ?: return
        val back = if (rect.top > stationY) -SWEEP_BACK else SWEEP_BACK
        steer(
            EnemyBehaviorComponent(
                EnemyMovementType.SWEEP,
                initialY = rect.top,
                baseSpeedX = MOTH_QUEEN_SWEEP_SPEED,
                offsetY = back,
                aimX = rect.left - SWEEP_LEFTMOST,
            ),
        )
        arm(DUST_GUN)
        step(Move.SWEEPING)
    }

    private fun steer(behavior: EnemyBehaviorComponent) = world.addComponent(bossId, behavior)

    private fun step(next: Move) {
        move = next
        moveTime = 0f
    }

    /** Her own box, or null once she is gone. */
    private fun rectOf(): Rect? = world.getComponent(bossId, TransformComponent::class)?.rect

    /** The living bat's height in the frame, or null. */
    private fun batCenterY(): Float? {
        for (id in world.query(PlayerControlComponent::class, TransformComponent::class)) {
            if (world.getComponent(id, HealthComponent::class)?.alive == false) continue
            return world.getComponent(id, TransformComponent::class)?.rect?.centerY
        }
        return null
    }

    // endregion

    /**
     * How she is flying: her figure [EIGHT]; [GLIDING] to a perch and [PERCHED] on it, in the
     * second phase; and in the last, [GATHERING] for a sweep and [SWEEPING].
     */
    enum class Move { EIGHT, GLIDING, PERCHED, GATHERING, SWEEPING }

    private fun summonInterval(): Float =
        if (phase >= 3) MOTH_QUEEN_ENRAGED_SUMMON_SECONDS else MOTH_QUEEN_SUMMON_SECONDS

    companion object {
        /** Seconds from a phase's shield to its first swarm. */
        private const val FIRST_SUMMON_DELAY = 2.5f

        /**
         * Her perches, round and round: how far forward of her station, in frame pixels, and how
         * far up or down from it, as a share of [PERCH_REACH] of the room there is.
         */
        private val PERCHES = listOf(0f to -1f, 0f to 1f, 80f to 0f)
        private const val PERCH_REACH = 0.8f

        /** How near a perch counts as settled on it, and the longest she can take to get there. */
        private const val SETTLED_WITHIN = 6f
        private const val LONGEST_GLIDE_SECONDS = 3f

        /**
         * How far she draws back to gather for a sweep, how fast, and how near an edge she goes.
         */
        private const val DRAW_BACK = 26f
        private const val GATHER_SPEED = 4f
        private const val EDGE = 12f

        /** Her shaking at its hardest, how long each way, and how strongly she turns gold. */
        private const val SHAKE = 2f
        private const val SHAKE_SECONDS = 0.04f
        private const val SWEEP_TINT_ALPHA = 0.55f

        /**
         * How far left a sweep takes her, and how far above or below the way out she comes back.
         */
        private const val SWEEP_LEFTMOST = 24f
        private const val SWEEP_BACK = 140f

        /** What she opens the fight with: fans of three, at a pace the player can learn. */
        val OPENING_GUN = EnemyGun(
            1.5f,
            listOf(
                Volley(
                    ShotPattern.AIMED_FAN, count = 3, spreadDegrees = 16f, speed = 2.6f,
                    damageFactor = MOTH_QUEEN_FAN_DAMAGE,
                ),
            ),
        )

        /** Rings to thread, and a single aimed shot between them so standing still is not safe. */
        private val SWARM_GUN = EnemyGun(
            1.2f,
            listOf(
                Volley(
                    ShotPattern.RADIAL,
                    count = 12,
                    speed = 2.0f,
                    damageFactor = MOTH_QUEEN_RING_DAMAGE
                ),
                Volley(ShotPattern.AIMED, speed = 2.8f, damageFactor = MOTH_QUEEN_FAN_DAMAGE),
            ),
        )

        /** Faster, wider and denser: the fight's last minute. */
        private val ENRAGED_GUN = EnemyGun(
            1.1f,
            listOf(
                Volley(
                    ShotPattern.AIMED_FAN, count = 5, spreadDegrees = 13f, speed = 2.9f,
                    damageFactor = MOTH_QUEEN_FAN_DAMAGE,
                ),
                Volley(
                    ShotPattern.RADIAL,
                    count = 14,
                    speed = 2.2f,
                    damageFactor = MOTH_QUEEN_RING_DAMAGE
                ),
            ),
        )

        /** The dust she sheds on a sweep: a few slow motes at a time, hanging where she passed. */
        private val DUST_GUN = EnemyGun(
            0.55f,
            listOf(
                Volley(
                    ShotPattern.RADIAL,
                    count = 3,
                    speed = 1.1f,
                    damageFactor = MOTH_QUEEN_RING_DAMAGE
                ),
            ),
        )

        /** Her gun in [phase]. */
        fun gunFor(phase: Int): EnemyGun = when {
            phase >= 3 -> ENRAGED_GUN
            phase == 2 -> SWARM_GUN
            else -> OPENING_GUN
        }

        /** The phase her health puts her in. */
        fun phaseFor(healthFraction: Float): Int = when {
            healthFraction <= MOTH_QUEEN_PHASE_3_AT -> 3
            healthFraction <= MOTH_QUEEN_PHASE_2_AT -> 2
            else -> 1
        }
    }
}
