package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.GunComponent
import at.smiech.cyanbat.ecs.ShotPattern
import at.smiech.cyanbat.ecs.Volley
import at.smiech.cyanbat.util.SAND_WYRM_AFTER_PAIR_BURROW_SECONDS
import at.smiech.cyanbat.util.SAND_WYRM_BREACH_SPEED
import at.smiech.cyanbat.util.SAND_WYRM_BURROW_SECONDS
import at.smiech.cyanbat.util.SAND_WYRM_CHAINED_BURROW_SECONDS
import at.smiech.cyanbat.util.SAND_WYRM_ENRAGED_BREACH_SPEED
import at.smiech.cyanbat.util.SAND_WYRM_ENRAGED_BURROW_SECONDS
import at.smiech.cyanbat.util.SAND_WYRM_ERUPTION_SPEED
import at.smiech.cyanbat.util.SAND_WYRM_ERUPTION_TELL_SECONDS
import at.smiech.cyanbat.util.SAND_WYRM_FRAME
import at.smiech.cyanbat.util.SAND_WYRM_PHASE_2_AT
import at.smiech.cyanbat.util.SAND_WYRM_PHASE_3_AT
import at.smiech.cyanbat.util.SAND_WYRM_RING_DAMAGE
import at.smiech.cyanbat.util.SAND_WYRM_SKIM_SPEED
import at.smiech.cyanbat.util.SAND_WYRM_SPACING
import at.smiech.cyanbat.util.SAND_WYRM_SPIT_DAMAGE
import at.smiech.cyanbat.util.SAND_WYRM_TELL_SECONDS
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.EnemyBehaviorComponent
import at.smiech.engine.ecs.EnemyMovementType
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.PlayerControlComponent
import at.smiech.engine.ecs.SpriteComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.VelocityComponent
import at.smiech.engine.ecs.WeaponComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The Sand Wyrm's fight: breaches out of the dunes aimed at the player, diving back under between
 * them, in three phases marked by its health.
 *
 * 1. **Hunting.** While it is under, the sand boils where it is about to come up (the tell); then
 *    it breaches in an arc that tops out at the player's height, spits a fan of three from the top,
 *    and goes back under. Its first breach is a warning, topping out well ahead of the player,
 *    which shows that above an arc is out of reach.
 * 2. **The brood.** From two thirds it breaches in pairs: hardly under before it is up again, and
 *    then a longer rest. It spits a ring and an aimed bolt at the top of the first arc and the ring
 *    alone at the second's, and calls up a wyrmling with every pair.
 * 3. **Enraged.** From one third no two breaches running are alike; see [Breach]. It skims the
 *    whole width of the frame along the top of the sand, erupts straight up under the bat, and
 *    leaps faster than ever, with denser rings, wider fans and two wyrmlings at a time.
 *
 * The arc is the engine's own [EnemyMovementType.LEAP], aimed once and then left to gravity, so the
 * head flies exactly as its brood do and anything that forecasts a leap forecasts the wyrm. This
 * adds the body: each part is laid along the head's path a fixed distance behind the one in front,
 * so the whole wyrm pours out of one hole, over the arc and into the next. It always crosses right
 * to left, since its art faces that way.
 *
 * A hit that crosses both thresholds plays both entrances in order.
 *
 * @param parts the body, from the neck back to the tail. Only this brain moves them, and nothing
 *   culls or kills them, so their ids are safe to hold for the whole fight.
 * @param onSummon called with how many wyrmlings to call up; the generator is what knows how.
 * @param onPhaseChanged called with the phase it has just entered, 2 or 3, for the screen to announce.
 */
class SandWyrmBrain(
    private val world: World,
    private val factory: EntityFactory,
    private val sheet: Pixmap,
    private val headId: EntityId,
    private val parts: List<EntityId>,
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val onSummon: (count: Int) -> Unit = {},
    private val onPhaseChanged: (Int) -> Unit = {},
) : BossBrain {
    /** The phase it is in, 1 to 3. */
    var phase = 1
        private set

    /** Whether it is under the sand between breaches, or out and in the air. */
    var burrowed = true
        private set

    /** Counts down while it is under; it breaches at zero. The first wait lets its name be read. */
    private var untilBreach = ENTRANCE_SECONDS

    /** Where it will come up next, as the x of its head's center, once the tell has begun. */
    var breachX = Float.NaN
        private set

    /** The way up it is on, or will take next. */
    var breach = Breach.ARC
        private set

    /**
     * How many times it has come up in this phase, which picks the next way up; see [breachFor].
     */
    private var breachesThisPhase = 0

    /** How many times it has come up, so its first can be the warning. */
    private var breaches = 0

    /** Seconds until the tell throws up its next spray. */
    private var untilPlume = 0f

    /** Whether this breach has started climbing, and whether it has spat at its top yet. */
    private var sawRising = false
    private var spat = false

    /** Volleys still to spit at this arc's top, and the seconds until the next. */
    private var volleysLeft = 0
    private var untilVolley = 0f

    // The path the head has flown, as a ring buffer of points at least a pixel apart, as long as
    // the body needs: the parts are laid back along it by distance.
    private val pathX = FloatArray(PATH_POINTS)
    private val pathY = FloatArray(PATH_POINTS)
    private var newest = -1
    private var points = 0

    init {
        rectOf(headId)?.let { bury(it.centerX) }
        layBody()
    }

    override fun update(deltaTime: Float) {
        val health = world.getComponent(headId, HealthComponent::class) ?: return
        if (!health.alive) return

        val due = phaseFor(health.fraction)
        while (phase < due) enter(phase + 1)

        rectOf(headId)?.let { record(it.centerX, it.centerY) }
        layBody()

        if (burrowed) waitUnder(deltaTime) else fly(deltaTime)
    }

    /** A tick under the sand: the countdown, the tell, and the breach when it comes due. */
    private fun waitUnder(deltaTime: Float) {
        untilBreach -= deltaTime
        // The spot is picked as the tell starts, as late as possible, so the breach aims at where
        // the player is rather than where they were.
        if (breachX.isNaN() && untilBreach <= tellSeconds()) {
            breach = breachFor(phase, breachesThisPhase)
            breachX = chooseBreach()
            bury(breachX)
            untilPlume = 0f
        }
        if (!breachX.isNaN()) {
            untilPlume -= deltaTime
            if (untilPlume <= 0f) {
                untilPlume += PLUME_GAP_SECONDS
                // An eruption boils harder: it is coming up right here.
                val scale = if (breach == Breach.ERUPTION) ERUPTION_PLUME_SCALE else 1f
                factory.createSandPlume(breachX, frameHeight.toFloat(), sheet, scale = scale)
            }
        }
        if (untilBreach <= 0f) breach()
    }

    /** Comes up out of the sand where the tell was, calling up its brood from phase 2. */
    private fun breach() {
        breaches++
        breachesThisPhase++
        burrowed = false
        sawRising = false
        spat = false
        val top = rectOf(headId)?.top ?: return
        if (breach == Breach.SKIM) return startSkim()
        // A leap whose station is already behind it, so next tick the movement throws it at the
        // player's height and leaves it to gravity.
        world.addComponent(
            headId,
            EnemyBehaviorComponent(
                EnemyMovementType.LEAP,
                initialY = top,
                holdX = Float.MAX_VALUE,
                baseSpeedX = -breachSpeed(),
            ),
        )
        factory.createSandPlume(breachX, frameHeight.toFloat(), sheet, scale = BREACH_PLUME_SCALE)
        breachX = Float.NaN
        when {
            phase >= 3 -> onSummon(if (breach == Breach.ARC) 2 else 1)
            phase == 2 && breach == Breach.ARC -> onSummon(1)
        }
    }

    /**
     * Sets off along the top of the sand from the right edge, half out of it: a leap that never
     * reaches its station, so it cruises, which eases it up out of the ground to its depth.
     */
    private fun startSkim() {
        world.addComponent(
            headId,
            EnemyBehaviorComponent(
                EnemyMovementType.LEAP,
                initialY = frameHeight - SKIM_SHOWING,
                holdX = -Float.MAX_VALUE,
                baseSpeedX = -SAND_WYRM_SKIM_SPEED,
            ),
        )
        factory.createSandPlume(breachX, frameHeight.toFloat(), sheet, scale = BREACH_PLUME_SCALE)
        breachX = Float.NaN
        untilPlume = 0f
    }

    /**
     * A tick of skimming: throwing up sand where its head cuts through it, and spitting its fan
     * from the middle of the frame, until all of it is past the left edge.
     */
    private fun skim(deltaTime: Float) {
        val head = rectOf(headId) ?: return
        untilPlume -= deltaTime
        if (untilPlume <= 0f && head.left > 0f) {
            untilPlume += PLUME_GAP_SECONDS
            factory.createSandPlume(head.centerX, frameHeight.toFloat(), sheet)
        }
        if (!spat && head.centerX < frameWidth * SKIM_SPIT_AT) {
            spat = true
            // Its gun's second volley, the fan: a ring from down there would be half in the sand.
            world.getComponent(headId, GunComponent::class)?.next = 1
            pullTrigger()
        }
        if (isPast(headId) && parts.all { isPast(it) }) goUnder()
    }

    /**
     * A tick in the air: spitting at the top of the arc, and burrowing once the
     * whole body is under.
     */
    private fun fly(deltaTime: Float) {
        if (breach == Breach.SKIM) return skim(deltaTime)
        val vy = world.getComponent(headId, VelocityComponent::class)?.velocity?.y ?: return
        if (vy < 0f) sawRising = true

        // The top of the arc: its velocity has turned from climbing to falling.
        if (sawRising && !spat && vy >= 0f) {
            spat = true
            val gun = world.getComponent(headId, GunComponent::class)
            gun?.next = 0
            // The second of a pair and an eruption throw the ring alone.
            volleysLeft = if (breach == Breach.ARC) gun?.volleys?.size ?: 0 else 1
            untilVolley = 0f
        }
        if (volleysLeft > 0) {
            untilVolley -= deltaTime
            if (untilVolley <= 0f) {
                untilVolley += VOLLEY_GAP_SECONDS
                volleysLeft--
                pullTrigger()
            }
        }

        if (sawRising && vy > 0f && isUnder(headId) && parts.all { isUnder(it) }) {
            goUnder()
        }
    }

    /** Back under, to wait there for as long as the next way up calls for. */
    private fun goUnder() {
        burrowed = true
        untilBreach = when (breachFor(phase, breachesThisPhase)) {
            Breach.CHAINED -> SAND_WYRM_CHAINED_BURROW_SECONDS
            Breach.ERUPTION -> SAND_WYRM_ENRAGED_BURROW_SECONDS + ERUPTION_EXTRA_SECONDS
            else -> when {
                phase >= 3 -> SAND_WYRM_ENRAGED_BURROW_SECONDS
                phase == 2 -> SAND_WYRM_AFTER_PAIR_BURROW_SECONDS
                else -> SAND_WYRM_BURROW_SECONDS
            }
        }
        rectOf(headId)?.let { rest(it.top) }
    }

    /** How long the sand boils before its next way up. */
    private fun tellSeconds(): Float =
        if (breachFor(phase, breachesThisPhase) == Breach.ERUPTION) SAND_WYRM_ERUPTION_TELL_SECONDS
        else SAND_WYRM_TELL_SECONDS

    /**
     * Fires the head's gun on the next tick through its ordinary weapon, whose cadence is set too
     * long to come round on its own; see [TRIGGERED_INTERVAL].
     */
    private fun pullTrigger() {
        world.getComponent(headId, WeaponComponent::class)
            ?.let { it.timeSinceLastShot = it.interval }
    }

    /** Plays the entrance of phase [next]: its gun. */
    private fun enter(next: Int) {
        phase = next
        breachesThisPhase = 0
        val gun = gunFor(next)
        world.getComponent(headId, GunComponent::class)?.apply {
            volleys = gun.volleys
            this.next = 0
        }
        onPhaseChanged(next)
    }

    /** How fast a breach crosses the frame in this phase. */
    private fun breachSpeed(): Float = when {
        breach == Breach.ERUPTION -> SAND_WYRM_ERUPTION_SPEED
        phase >= 3 -> SAND_WYRM_ENRAGED_BREACH_SPEED
        else -> SAND_WYRM_BREACH_SPEED
    }

    /**
     * Where to come up so the arc's top lands on the bat: ahead of it by as far as the head travels
     * climbing. The first time, further ahead, so the arc passes in front of the bat. Kept off the
     * frame's edges, so the whole arc is seen.
     */
    private fun chooseBreach(): Float {
        if (breach == Breach.SKIM) return frameWidth - BREACH_EDGE_MARGIN
        val bat = batCenterX() ?: (frameWidth / 3f)
        val reach = breachSpeed() * LEAP_FORWARD * TICKS_TO_APEX
        val warning = if (breaches == 0) WARNING_LEAD else 0f
        // An eruption goes for a bat hugging the left edge too; an arc from there would not show.
        val least = if (breach == Breach.ERUPTION) ERUPTION_MIN_X else BREACH_MIN_X
        return (bat + reach + warning).coerceIn(least, frameWidth - BREACH_EDGE_MARGIN)
    }

    /** The living bat's center x, or null. */
    private fun batCenterX(): Float? {
        for (id in world.query(PlayerControlComponent::class, TransformComponent::class)) {
            if (world.getComponent(id, HealthComponent::class)?.alive == false) continue
            return world.getComponent(id, TransformComponent::class)?.rect?.centerX
        }
        return null
    }

    /**
     * Puts the head under the sand at [x], still, with the body hanging straight down beneath it,
     * so a breach pulls the body up through the same hole. Only done with the whole wyrm under,
     * where the jump cannot be seen.
     */
    private fun bury(x: Float) {
        val top = frameHeight + BURIED_DEPTH
        world.getComponent(headId, TransformComponent::class)?.rect =
            Rect.fromLTWH(x - HALF, top, FRAME, FRAME)
        world.getComponent(headId, VelocityComponent::class)?.velocity = Vector2.Zero
        rest(top)

        points = 0
        newest = -1
        val bodyLength = SAND_WYRM_SPACING * (parts.size + 1)
        var depth = bodyLength
        while (depth >= 0f) {
            record(x, top + HALF + depth, force = true)
            depth -= BURIED_STEP
        }
    }

    /** Holds the head where it is: a leap whose station is out of reach cruises, at no speed. */
    private fun rest(top: Float) {
        world.addComponent(
            headId,
            EnemyBehaviorComponent(
                EnemyMovementType.LEAP,
                initialY = top,
                holdX = -Float.MAX_VALUE
            ),
        )
    }

    /** Adds a point to the head's path, unless it is within a pixel of the last one. */
    private fun record(x: Float, y: Float, force: Boolean = false) {
        if (!force && points > 0 && hypot(x - pathX[newest], y - pathY[newest]) < 1f) return
        newest = (newest + 1) % PATH_POINTS
        pathX[newest] = x
        pathY[newest] = y
        if (points < PATH_POINTS) points++
    }

    /**
     * Lays each part along the head's path, [SAND_WYRM_SPACING] behind the one in
     * front, turned to lie along the path.
     *
     * By distance along the path rather than time: the head slows over the top of every arc, and a
     * body laid out by time would bunch up there.
     *
     * Each part is drawn from the head's wound row, since the plates have no health of their own.
     */
    private fun layBody() {
        val head = rectOf(headId) ?: return
        val woundRow = world.getComponent(headId, SpriteComponent::class)?.srcY ?: 0
        var x = head.centerX
        var y = head.centerY
        var aheadX = x
        var aheadY = y
        var cursor = newest
        var remaining = points
        for (part in parts) {
            // Walk SAND_WYRM_SPACING further back along the path.
            var left = SAND_WYRM_SPACING
            while (left > 0f) {
                if (remaining == 0) {
                    // Past the end of the path, the body still hangs straight down in the sand.
                    y += left
                    break
                }
                val toX = pathX[cursor]
                val toY = pathY[cursor]
                val step = hypot(toX - x, toY - y)
                if (step >= left) {
                    x += (toX - x) * left / step
                    y += (toY - y) * left / step
                    break
                }
                left -= step
                x = toX
                y = toY
                cursor = (cursor - 1 + PATH_POINTS) % PATH_POINTS
                remaining--
            }
            place(part, x, y, aheadX, aheadY)
            world.getComponent(part, SpriteComponent::class)?.srcY = woundRow
            aheadX = x
            aheadY = y
        }
    }

    /** Centers part [id] on [x], [y], turned toward the part ahead at [aheadX], [aheadY]. */
    private fun place(id: EntityId, x: Float, y: Float, aheadX: Float, aheadY: Float) {
        val transform = world.getComponent(id, TransformComponent::class) ?: return
        val old = transform.rect
        val rect = Rect.fromLTWH(x - HALF, y - HALF, FRAME, FRAME)
        transform.rect = rect
        // Its movement this tick, so anything reading velocities (a forecast) sees where it goes. A
        // jump under the sand is not movement and is left out.
        val dx = rect.left - old.left
        val dy = rect.top - old.top
        world.getComponent(id, VelocityComponent::class)?.velocity =
            if (abs(dx) + abs(dy) > FRAME) Vector2.Zero else Vector2(dx, dy)

        // Along the path toward the part in front, less the half turn the artwork already faces.
        if (aheadX != x || aheadY != y) {
            val heading = atan2(aheadY - y, aheadX - x) * DEGREES_PER_RADIAN
            world.getComponent(id, SpriteComponent::class)?.rotationDegrees =
                normalized(heading - 180f)
        }
    }

    /** [degrees] into -180..180. */
    private fun normalized(degrees: Float): Float {
        var turned = degrees % 360f
        if (turned > 180f) turned -= 360f
        if (turned <= -180f) turned += 360f
        return turned
    }

    /** Whether part [id] is wholly under the sand. */
    private fun isUnder(id: EntityId): Boolean =
        (rectOf(id)?.top ?: Float.MAX_VALUE) > frameHeight + UNDER_MARGIN

    /** Whether part [id] is wholly past the left edge, where a skim ends. */
    private fun isPast(id: EntityId): Boolean = (rectOf(id)?.right ?: -Float.MAX_VALUE) < 0f

    /** Part [id]'s box, or null once it is gone. */
    private fun rectOf(id: EntityId): Rect? =
        world.getComponent(id, TransformComponent::class)?.rect

    /** The ways it comes up out of the sand, which the phases tell apart; see [breachFor]. */
    enum class Breach {
        /** A leap over in an arc that tops out at the bat. */
        ARC,

        /** The second arc of a pair, almost on the heels of the first. */
        CHAINED,

        /** Along the top of the sand from one side of the frame to the other. */
        SKIM,

        /** Straight up under the bat, and straight back down. */
        ERUPTION,
    }

    companion object {
        private const val FRAME = SAND_WYRM_FRAME.toFloat()
        private const val HALF = FRAME / 2f

        /** How long it stays under when it first arrives, so the banner announcing it can be read. */
        private const val ENTRANCE_SECONDS = 2.4f

        /** How far below the bottom edge the head waits, so none of it shows. */
        private const val BURIED_DEPTH = 20f

        /** The spacing of the path points laid straight down under a buried head. */
        private const val BURIED_STEP = 4f

        /** How far below the bottom edge a part counts as under. */
        private const val UNDER_MARGIN = 2f

        /** Seconds between the sprays the tell throws up, and how much bigger the breach's own is. */
        private const val PLUME_GAP_SECONDS = 0.16f
        private const val BREACH_PLUME_SCALE = 1.5f
        private const val ERUPTION_PLUME_SCALE = 1.4f

        /** How much longer it is under before an eruption, whose tell is longer than its burrow. */
        private const val ERUPTION_EXTRA_SECONDS = 0.4f

        /** The furthest left an eruption comes up. */
        private const val ERUPTION_MIN_X = 40f

        /** How much of its head a skim shows above the bottom edge, and where in it, it spits. */
        private const val SKIM_SHOWING = 40f
        private const val SKIM_SPIT_AT = 0.62f

        /** Seconds between the volleys spat at the top of one arc. */
        private const val VOLLEY_GAP_SECONDS = 0.22f

        /**
         * The leap's forward push and roughly how many ticks a breach takes to reach its top, which
         * set how far ahead of the bat to come up. Rough on purpose: the apex is aimed exactly in
         * height but only near the bat across, so the answer is always to move.
         */
        private const val LEAP_FORWARD = 1.25f
        private const val TICKS_TO_APEX = 62f
        private const val BREACH_MIN_X = 130f

        /**
         * How much further ahead than an aimed breach the first one comes up: far enough that the
         * arc's way down is well below the bat by the time it gets there.
         */
        private const val WARNING_LEAD = 170f
        private const val BREACH_EDGE_MARGIN = 26f

        /** Enough path for the body at its most strung out, with points at least a pixel apart. */
        private const val PATH_POINTS = 512

        private const val DEGREES_PER_RADIAN = 57.29578f

        /** Longer than any fight: the brain fires the gun, never its cadence. */
        const val TRIGGERED_INTERVAL = 1_000_000f

        /** What it hunts with: a fan of three from the top of each arc. */
        val HUNTING_GUN = EnemyGun(
            TRIGGERED_INTERVAL,
            listOf(
                Volley(
                    ShotPattern.AIMED_FAN, count = 3, spreadDegrees = 12f, speed = 2.6f,
                    damageFactor = SAND_WYRM_SPIT_DAMAGE,
                ),
            ),
        )

        /** A ring to thread, and a bolt at the player so threading it in place is not enough. */
        private val BROOD_GUN = EnemyGun(
            TRIGGERED_INTERVAL,
            listOf(
                Volley(
                    ShotPattern.RADIAL,
                    count = 10,
                    speed = 2.0f,
                    damageFactor = SAND_WYRM_RING_DAMAGE
                ),
                Volley(ShotPattern.AIMED, speed = 2.8f, damageFactor = SAND_WYRM_SPIT_DAMAGE),
            ),
        )

        /** Denser and wider: the last third. */
        private val ENRAGED_GUN = EnemyGun(
            TRIGGERED_INTERVAL,
            listOf(
                Volley(
                    ShotPattern.RADIAL,
                    count = 14,
                    speed = 2.2f,
                    damageFactor = SAND_WYRM_RING_DAMAGE
                ),
                Volley(
                    ShotPattern.AIMED_FAN, count = 5, spreadDegrees = 11f, speed = 2.8f,
                    damageFactor = SAND_WYRM_SPIT_DAMAGE,
                ),
            ),
        )

        /**
         * The way it comes up in [phase], having come up [count] times in it: arcs alone, then arcs
         * in pairs, then a skim, an eruption and an arc by turns.
         */
        fun breachFor(phase: Int, count: Int): Breach = when {
            phase >= 3 -> ENRAGED_BREACHES[count % ENRAGED_BREACHES.size]
            phase == 2 && count % 2 == 1 -> Breach.CHAINED
            else -> Breach.ARC
        }

        private val ENRAGED_BREACHES = listOf(Breach.SKIM, Breach.ERUPTION, Breach.ARC)

        /** Its gun in [phase]. */
        fun gunFor(phase: Int): EnemyGun = when {
            phase >= 3 -> ENRAGED_GUN
            phase == 2 -> BROOD_GUN
            else -> HUNTING_GUN
        }

        /** The phase its health puts it in. */
        fun phaseFor(healthFraction: Float): Int = when {
            healthFraction <= SAND_WYRM_PHASE_3_AT -> 3
            healthFraction <= SAND_WYRM_PHASE_2_AT -> 2
            else -> 1
        }
    }
}
