package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.util.ORB_RADIUS
import at.smiech.cyanbat.util.ORB_SECONDS_PER_TURN
import at.smiech.cyanbat.util.ORB_SETTLE_SECONDS
import at.smiech.cyanbat.util.ORB_TAIL_COLOR
import at.smiech.cyanbat.util.ORB_TAIL_HOT_COLOR
import at.smiech.cyanbat.util.ORB_TAIL_SECONDS
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.Component
import at.smiech.engine.ecs.ComponentMapper
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * One of the orbs circling the bat; see [OrbitSystem].
 *
 * @param offset where on the ring it sits, in radians clockwise from the ring's own turn. Eased by
 *   [OrbitSystem] toward its share of the circle, which changes as orbs are added.
 */
class OrbComponent(var offset: Float = 0f) : Component {
    /**
     * How the ring is swinging it, in frame pixels a tick: with its weight, how hard it lands and
     * which way. The bat's own flight is left out of it, or a drag of the finger would make a
     * wrecking ball of it.
     */
    var velocityX = 0f
        internal set
    var velocityY = 0f
        internal set
}

/**
 * Carries every [OrbComponent] clockwise round the box [center] returns (the bat's), [radius] out,
 * once every [secondsPerTurn].
 *
 * The orbs share the circle evenly in creation order. A new orb is placed at its share ([shareOf]),
 * and the others ease to their new shares over about [ORB_SETTLE_SECONDS], so the ring spreads out
 * rather than every orb jumping at once. A wider ring eases out over the same.
 *
 * Add it after the movement that carries the bat, so the ring follows the bat this tick, and before
 * the collisions, so an orb hits what it is drawn over.
 *
 * @param radius how far out from its center the ring is meant to be, read every tick.
 * @param secondsPerTurn how long the ring takes to go round once, read every tick.
 * @param center the box the orbs go round, or null to hold them where they are.
 */
class OrbitSystem(
    private val radius: () -> Float = { ORB_RADIUS },
    private val secondsPerTurn: () -> Float = { ORB_SECONDS_PER_TURN },
    private val center: () -> Rect?,
) : GameSystem() {
    private lateinit var orbs: ComponentMapper<OrbComponent>
    private lateinit var transforms: ComponentMapper<TransformComponent>

    /** How far round the ring has turned, in radians, clockwise. */
    var turn = 0f
        private set

    /** How far out the ring is now, easing toward [radius]; NaN until it is first placed. */
    var ringRadius = Float.NaN
        private set

    /** How far the last tick turned the ring, in radians. */
    private var turned = 0f

    /** The tails as painted for the ring and the orbs as they are, one for all of them. */
    private var painted: Tails? = null

    /**
     * The orbs' tails: light streaming off each along the ring behind it, longer the faster it is
     * swung. It only draws; add it under the pass that draws the orbs.
     */
    val tails: GameSystem = object : GameSystem() {
        override fun update(world: World, deltaTime: Float, input: Input?) = Unit
        override fun draw(world: World, graphics: Graphics) {
            if (ringRadius.isNaN()) return
            world.forEach(orbs, transforms) { drawTail(world, graphics, it) }
        }
    }

    override fun onAttach(world: World) {
        orbs = world.mapper(OrbComponent::class)
        transforms = world.mapper(TransformComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        if (center() == null) return
        turned = TWO_PI * deltaTime / secondsPerTurn()
        turn = (turn + turned) % TWO_PI
        arrange(world, settle = (deltaTime / ORB_SETTLE_SECONDS).coerceAtMost(1f))
    }

    /**
     * Puts every orb in place on the ring without turning it, for an orb just made, which would
     * otherwise sit on the bat until the next tick.
     *
     * @param settle how far of the way to its share each orb eases, as 0..1.
     */
    fun arrange(world: World, settle: Float = 0f) {
        val around = center() ?: return
        val count = world.count(orbs, transforms)
        if (count == 0) return
        // The first ring is put where it belongs; a ring already up eases out with the orbs.
        val target = radius()
        ringRadius = if (ringRadius.isNaN()) target else ringRadius + (target - ringRadius) * settle
        var index = 0
        world.forEach(orbs, transforms) { id ->
            val orb = orbs.require(id)
            orb.offset += towards(shareOf(index++, count) - orb.offset) * settle

            // Clockwise, because the frame's y runs down.
            val angle = turn + orb.offset
            val transform = transforms.require(id)
            val rect = transform.rect
            orb.velocityX = -sin(angle) * ringRadius * turned
            orb.velocityY = cos(angle) * ringRadius * turned
            transform.rect = Rect.fromLTWH(
                around.centerX + ringRadius * cos(angle) - rect.width / 2f,
                around.centerY + ringRadius * sin(angle) - rect.height / 2f,
                rect.width,
                rect.height,
            )
        }
    }

    /**
     * Drawn as a picture painted once for each of the [TAIL_TURNS] ways an orb can lie on the ring,
     * and only blitted after that. Worked out afresh each frame, out of circles, a tail cost the
     * render thread as much as the rest of the bat's weapons; and one picture turned to its orb, as
     * a shot is, would be turned again on the CPU for every orb in every frame.
     */
    private fun drawTail(world: World, graphics: Graphics, id: EntityId) {
        val orb = orbs.require(id)
        val transform = transforms.require(id)
        val interpolation = world.interpolation
        val angle = turn + orb.offset - turned * (1f - interpolation)
        val sweep = (TWO_PI * ORB_TAIL_SECONDS / secondsPerTurn()).coerceAtMost(LONGEST_TAIL)
        val tail = tailsFor(ringRadius.roundToInt(), sweep, transform.rect.width.roundToInt())
            .at(graphics, (angle / TWO_PI * TAIL_TURNS).roundToInt().mod(TAIL_TURNS))
        val x = transform.rect.centerX + transform.drawOffsetX(interpolation)
        val y = transform.rect.centerY + transform.drawOffsetY(interpolation)
        graphics.drawPixmap(tail.picture, x.roundToInt() + tail.left, y.roundToInt() + tail.top)
    }

    /**
     * The tails for a ring and orbs of this size, kept until either changes. Asked for in whole
     * pixels: a box's width is its right less its left, and is a hair different wherever it is.
     */
    private fun tailsFor(radius: Int, sweep: Float, width: Int): Tails {
        painted?.let {
            if (it.radius == radius && it.sweep == sweep && it.width == width) return it
        }
        return Tails(radius, sweep, width).also { painted = it }
    }

    /**
     * The tail of an orb [width] across on a ring of [radius], [sweep] radians long, at each of
     * [TAIL_TURNS] places round it. Each is painted the first time an orb comes by.
     */
    private class Tails(val radius: Int, val sweep: Float, val width: Int) {
        private val byTurn = arrayOfNulls<Tail>(TAIL_TURNS)

        fun at(graphics: Graphics, turn: Int): Tail =
            byTurn[turn] ?: paint(graphics, TWO_PI * turn / TAIL_TURNS).also { byTurn[turn] = it }

        /**
         * The tail of an orb at [angle], which runs back along the ring from it: it thins, dims and
         * cools toward its end, and a thread of hot light down the front of it gives it an edge at
         * speed.
         */
        private fun paint(graphics: Graphics, angle: Float): Tail {
            val thickest = width * 0.33f
            // Where the ring's middle lies from the orb's, and the box round the tail from there.
            val middleX = -radius * cos(angle)
            val middleY = -radius * sin(angle)
            var left = 0f
            var top = 0f
            var right = 0f
            var bottom = 0f
            for (step in 0..BOX_STEPS) {
                val along = angle - sweep * step / BOX_STEPS
                val x = middleX + radius * cos(along)
                val y = middleY + radius * sin(along)
                left = minOf(left, x)
                top = minOf(top, y)
                right = maxOf(right, x)
                bottom = maxOf(bottom, y)
            }
            val fromColumn = floor(left - thickest).toInt() - 1
            val fromRow = floor(top - thickest).toInt() - 1
            // One over, for the last column and row a blit leaves out.
            val across = ceil(right + thickest).toInt() + 2 - fromColumn
            val down = ceil(bottom + thickest).toInt() + 2 - fromRow
            val pixels = IntArray(across * down)
            for (row in 0 until down) {
                for (column in 0 until across) {
                    val x = fromColumn + column - middleX
                    val y = fromRow + row - middleY
                    val off = abs(hypot(x, y) - radius)
                    if (off > thickest) continue
                    val back = (angle - atan2(y, x)).mod(TWO_PI) / sweep
                    if (back <= 1f) pixels[row * across + column] = colorAt(back, off, thickest)
                }
            }
            return Tail(graphics.newPixmap(across, down, pixels), fromColumn, fromRow)
        }

        /** Its color [back] of the way down it, 0..1, and [off] the ring; clear outside it. */
        private fun colorAt(back: Float, off: Float, thickest: Float): Int {
            val thick = thickest * (1f - back * 0.8f)
            return when {
                off > thick -> 0
                off < 0.5f && back < THREAD_TO -> EngineColors.withAlpha(
                    ORB_TAIL_HOT_COLOR,
                    TAIL_STRENGTH + (1f - TAIL_STRENGTH) * (1f - back / THREAD_TO)
                )

                else -> EngineColors.withAlpha(
                    EngineColors.lerp(ORB_TAIL_HOT_COLOR, ORB_TAIL_COLOR, back),
                    TAIL_STRENGTH * (1f - back) * (1f - 0.4f * off / thick)
                )
            }
        }
    }

    /** A tail as painted, and where its corner lies from the middle of its orb. */
    private class Tail(val picture: Pixmap, val left: Int, val top: Int)

    companion object {
        /** How strong a tail is at the orb, how much of it the thread runs over, its longest. */
        private const val TAIL_STRENGTH = 0.65f
        private const val THREAD_TO = 0.55f
        private const val LONGEST_TAIL = 1.1f

        /**
         * How many ways round the ring a tail is painted for: about as far apart as a tick carries
         * the orbs, so the far end of a tail is never more than a pixel or two out.
         */
        private const val TAIL_TURNS = 128

        /** How finely the box round a tail is found; what falls between is inside its margin. */
        private const val BOX_STEPS = 12
        private const val PI_F = 3.1415927f
        private const val TWO_PI = 6.2831855f

        /** Where orb [index] of [count] belongs on the ring: an even share of it, in radians. */
        fun shareOf(index: Int, count: Int): Float = TWO_PI * index / count

        /**
         * [radians] the short way round, into -pi..pi, so an orb easing to a share just past the
         * top of the ring does not go all the way back round.
         */
        private fun towards(radians: Float): Float {
            var turned = radians % TWO_PI
            if (turned > PI_F) turned -= TWO_PI
            if (turned <= -PI_F) turned += TWO_PI
            return turned
        }
    }
}
