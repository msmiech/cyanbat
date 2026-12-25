package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.GunComponent
import at.smiech.cyanbat.ecs.Volley
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.PlayerControlComponent
import at.smiech.engine.ecs.SpriteComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.VelocityComponent
import at.smiech.engine.ecs.WeaponComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.DEGREES_PER_RADIAN
import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import at.smiech.engine.math.normalizedDegrees
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

// What the boss brains share: where the bat they fight is, how a boss that places itself is moved
// and turned, and how one is made to fire.

/**
 * A weapon's interval for a boss whose brain says when it fires: too long to ever come round on its
 * own; see [pullTrigger].
 */
internal const val TRIGGERED_INTERVAL = 1_000_000f

/** The box of [id], or null once it is gone. */
internal fun World.rectOf(id: EntityId): Rect? = getComponent(id, TransformComponent::class)?.rect

/** The living bat's box, or null. */
internal fun World.livingBat(): Rect? {
    val transforms = mapper(TransformComponent::class)
    val healths = mapper(HealthComponent::class)
    forEach(mapper(PlayerControlComponent::class), transforms) { id ->
        if (healths[id]?.alive != false) return transforms.require(id).rect
    }
    return null
}

/** Has [id]'s weapon fire on the next tick, whatever its cadence. */
internal fun World.pullTrigger(id: EntityId) {
    getComponent(id, WeaponComponent::class)?.let { it.timeSinceLastShot = it.interval }
}

/**
 * Centers [id], a square of [size], on ([x], [y]) and sets its velocity to what it moved by, so
 * anything reading velocities (a forecast) sees where it goes. A jump further than its own size is
 * made only out of sight and is not movement, so it leaves the part at rest.
 */
internal fun World.placeCentered(id: EntityId, x: Float, y: Float, size: Float) {
    val transform = getComponent(id, TransformComponent::class) ?: return
    val old = transform.rect
    val rect = Rect.fromLTWH(x - size / 2f, y - size / 2f, size, size)
    transform.rect = rect
    val dx = rect.left - old.left
    val dy = rect.top - old.top
    getComponent(id, VelocityComponent::class)?.velocity =
        if (abs(dx) + abs(dy) > size) Vector2.Zero else Vector2(dx, dy)
}

/** The turn that has left-facing artwork face along ([dx], [dy]). */
internal fun leftFacingRotation(dx: Float, dy: Float): Float =
    normalizedDegrees(atan2(dy, dx) * DEGREES_PER_RADIAN - 180f)

/**
 * Puts [id], a part of a body, at ([x], [y]) as [placeCentered] does, turned to lie along the body
 * toward the point ahead of it. With nothing ahead to turn to, it keeps the way it lies.
 */
internal fun World.placeAlong(
    id: EntityId,
    x: Float,
    y: Float,
    aheadX: Float,
    aheadY: Float,
    size: Float,
) {
    placeCentered(id, x, y, size)
    if (aheadX != x || aheadY != y) {
        getComponent(id, SpriteComponent::class)?.rotationDegrees =
            leftFacingRotation(aheadX - x, aheadY - y)
    }
}

/**
 * The path a boss's head has flown, and the walk back along it that its body is laid by: by
 * distance rather than time, so a body neither bunches nor strings out as its head's speed changes.
 *
 * A ring buffer of points at least a pixel apart, since a path is as long as the body needs and no
 * longer, and it is added to every tick.
 *
 * @param capacity how many points it holds, the oldest giving way to the newest.
 * @param pastEnd which way the body runs on where the path has no more points.
 */
internal class BodyTrail(private val capacity: Int, private val pastEnd: PastEnd) {
    private val pathX = FloatArray(capacity)
    private val pathY = FloatArray(capacity)
    private var newest = -1
    private var points = 0

    /** Where the walk has got to, and the point it last walked on from; see [walkOn]. */
    var x = 0f
        private set
    var y = 0f
        private set
    var aheadX = 0f
        private set
    var aheadY = 0f
        private set

    // The point the walk is heading back to, how many are left from it on, and how far it has come.
    private var cursor = 0
    private var remaining = 0
    private var walked = 0f

    /** Adds a point to the path, unless it is within a pixel of the last one. */
    fun record(x: Float, y: Float) {
        if (points > 0 && hypot(x - pathX[newest], y - pathY[newest]) < 1f) return
        add(x, y)
    }

    /**
     * Starts the path afresh, as if the head had come [length] to ([x], [y]) in a straight line
     * from the way ([backX], [backY]) points, one step of 1 along an axis. For a head put down
     * somewhere out of sight, whose body has to hang back from it some way.
     */
    fun restart(x: Float, y: Float, length: Float, backX: Float, backY: Float) {
        points = 0
        newest = -1
        var back = length
        while (back >= 0f) {
            add(x + back * backX, y + back * backY)
            back -= FRESH_STEP
        }
    }

    /** Starts a walk at the head, at ([headX], [headY]), with the whole path behind it. */
    fun startWalk(headX: Float, headY: Float) {
        x = headX
        y = headY
        aheadX = headX
        aheadY = headY
        cursor = newest
        remaining = points
        walked = 0f
    }

    /** Walks on to [distance] behind the head; see [walkOn]. */
    fun walkTo(distance: Float) {
        walkOn(distance - walked)
        walked = distance
    }

    /** Walks [distance] further back, noting in [aheadX] and [aheadY] where it set out from. */
    fun walkOn(distance: Float) {
        aheadX = x
        aheadY = y
        var left = distance
        while (left > 0f) {
            if (remaining == 0) {
                runOn(left)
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
            cursor = (cursor - 1 + capacity) % capacity
            remaining--
        }
    }

    /** The last [left] of a stretch, past the end of the path. */
    private fun runOn(left: Float) {
        when (pastEnd) {
            PastEnd.DOWN -> y += left
            PastEnd.RIGHT -> x += left
            PastEnd.ONWARD -> {
                val dx = x - aheadX
                val dy = y - aheadY
                val length = hypot(dx, dy)
                if (length > EPSILON) {
                    x += dx / length * left
                    y += dy / length * left
                } else {
                    y -= left
                }
            }
        }
    }

    private fun add(x: Float, y: Float) {
        newest = (newest + 1) % capacity
        pathX[newest] = x
        pathY[newest] = y
        if (points < capacity) points++
    }

    /** Which way a body lies past the end of its path. */
    enum class PastEnd {
        /** Straight down, for one still hanging in the ground it came up out of. */
        DOWN,

        /** Off to the right, for one that swims in from that side. */
        RIGHT,

        /** The way the path last went, or up where it went nowhere, for one that flies. */
        ONWARD,
    }

    private companion object {
        /** How far apart a fresh path's points are. */
        const val FRESH_STEP = 4f
        const val EPSILON = 1e-3f
    }
}

/**
 * Volleys a boss's brain has asked for, fired one at a time and a little apart through
 * [shooterId]'s gun and ordinary weapon, whose cadence never comes round on its own; see
 * [TRIGGERED_INTERVAL].
 */
internal class VolleyQueue(private val world: World, private val shooterId: EntityId) {
    private val queued = ArrayDeque<Volley>()
    private var untilNext = 0f

    /** Queues [volley] to be fired. */
    fun add(volley: Volley) {
        queued.addLast(volley)
    }

    /** One tick of the fight: fires the next volley when it is time for it. */
    fun update(deltaTime: Float) {
        untilNext -= deltaTime
        if (untilNext > 0f || queued.isEmpty()) return
        untilNext = VOLLEY_GAP_SECONDS
        fire(queued.removeFirst())
    }

    /** Fires [volley] on the next tick, ahead of whatever is queued. */
    fun fire(volley: Volley) {
        world.getComponent(shooterId, GunComponent::class)?.apply {
            volleys = listOf(volley)
            next = 0
        }
        world.pullTrigger(shooterId)
    }
}

/** Seconds between two volleys fired one after the other. */
internal const val VOLLEY_GAP_SECONDS = 0.22f
