package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.util.BURST_DRIFT
import at.smiech.cyanbat.util.WAKE_ARC_SECONDS
import at.smiech.cyanbat.util.WAKE_BOLT_COLOR
import at.smiech.cyanbat.util.WAKE_CORE_COLOR
import at.smiech.cyanbat.util.WAKE_HARMLESS_FROM
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import at.smiech.engine.ecs.Component
import at.smiech.engine.ecs.ComponentMapper
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.TrailComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The shock leaping off the wake into what it struck, a jagged bolt from ([fromX], [fromY]) to
 * ([toX], [toY]) for [WAKE_ARC_SECONDS]. Drawn, drifted with the scenery and removed by
 * [ChargedWakeSystem]; purely visual.
 */
class WakeArcComponent(var fromX: Float, val fromY: Float, var toX: Float, val toY: Float) :
    Component {
    var elapsed = 0f
}

/**
 * Draws the charge in a wake Charged Trail has armed, over the glow
 * [at.smiech.engine.ecs.TrailSystem] draws its segments as: a hot, uneven core, bolts running down
 * it, more of them the higher its [level], and forks spitting off its edges. All of it only where
 * the wake still shocks, so where the lightning stops is where the harm does.
 *
 * The lightning jumps [STRIKES_PER_SECOND] times a second on the run's own clock and is worked out
 * from it, so a paused wake holds still and nothing is kept from frame to frame.
 *
 * It draws a wake its segments are shed into in order, oldest first, as the world keeps them. Add
 * it straight after the [at.smiech.engine.ecs.TrailSystem].
 */
class ChargedWakeSystem(private val level: () -> Int) : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var trails: ComponentMapper<TrailComponent>
    private lateinit var weapons: ComponentMapper<ContactWeaponComponent>
    private lateinit var arcs: ComponentMapper<WakeArcComponent>

    private var clock = 0f

    /** The wake as this frame draws it, a segment each: its middle, its height and its strength. */
    private var x = FloatArray(INITIAL_SEGMENTS)
    private var y = FloatArray(INITIAL_SEGMENTS)
    private var height = FloatArray(INITIAL_SEGMENTS)
    private var strength = FloatArray(INITIAL_SEGMENTS)
    private var count = 0

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        trails = world.mapper(TrailComponent::class)
        weapons = world.mapper(ContactWeaponComponent::class)
        arcs = world.mapper(WakeArcComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        clock += deltaTime
        world.forEach(arcs) { id ->
            val arc = arcs.require(id)
            arc.elapsed += deltaTime
            arc.fromX += BURST_DRIFT
            arc.toX += BURST_DRIFT
            if (arc.elapsed >= WAKE_ARC_SECONDS) world.removeEntity(id)
        }
    }

    override fun draw(world: World, graphics: Graphics) {
        val strike = (clock * STRIKES_PER_SECOND).toInt()
        gather(world)
        if (count > 0) {
            drawCore(graphics, strike)
            repeat(level()) { drawBolt(graphics, strike, it) }
            repeat(1 + level()) { drawFork(graphics, strike, it) }
        }
        world.forEach(arcs) { id ->
            val arc = arcs.require(id)
            val left = 1f - arc.elapsed / WAKE_ARC_SECONDS
            if (left <= 0f) return@forEach
            val seed = strike * 31 + id
            // Two over each other, so it reads as one thick bolt with a split in it.
            jagged(graphics, arc, seed, EngineColors.withAlpha(WAKE_BOLT_COLOR, left))
            jagged(graphics, arc, seed + 7, EngineColors.withAlpha(WAKE_CORE_COLOR, left))
        }
    }

    private fun gather(world: World) {
        count = 0
        val interpolation = world.interpolation
        world.forEach(transforms, trails, weapons) { id ->
            val trail = trails.require(id)
            val spent = trail.elapsed / trail.duration
            if (spent >= WAKE_HARMLESS_FROM) return@forEach
            if (count == x.size) grow()
            val transform = transforms.require(id)
            x[count] = transform.rect.centerX + transform.drawOffsetX(interpolation)
            y[count] = transform.rect.centerY + transform.drawOffsetY(interpolation)
            height[count] = transform.rect.height * (1f - spent * (1f - trail.minScale))
            strength[count] = 1f - spent / WAKE_HARMLESS_FROM
            count++
        }
    }

    /** A bright thread down the middle, swelling and pinching as the charge runs through it. */
    private fun drawCore(graphics: Graphics, strike: Int) {
        for (i in 2 until count step 2) {
            if (!joined(i - 2, i)) continue
            val thick = (height[i] * (0.2f + 0.25f * noise(i, strike, 3))).roundToInt()
                .coerceAtLeast(1)
            val left = x[i - 2].roundToInt()
            graphics.drawRect(
                left,
                (y[i] - thick / 2f).roundToInt(),
                (x[i].roundToInt() - left).coerceAtLeast(1),
                thick,
                EngineColors.withAlpha(WAKE_CORE_COLOR, 0.35f + 0.65f * strength[i]),
            )
        }
    }

    /**
     * One of the bolts down its length, thrown from edge to edge of it and a little past. It bends
     * every [BOLT_STRIDE] segments, since at every one it was a fuzz and no lightning, and is drawn
     * from the bat back, so its near end stays put while the far end gives out.
     */
    private fun drawBolt(graphics: Graphics, strike: Int, bolt: Int) {
        var i = count - 1 - bolt % BOLT_STRIDE
        while (i >= BOLT_STRIDE) {
            val next = i - BOLT_STRIDE
            if (joined(next, i)) {
                graphics.drawLine(
                    x[next].roundToInt(), (y[next] + stray(next, strike, bolt)).roundToInt(),
                    x[i].roundToInt(), (y[i] + stray(i, strike, bolt)).roundToInt(),
                    EngineColors.withAlpha(WAKE_BOLT_COLOR, 0.25f + 0.75f * strength[i]),
                )
            }
            i = next
        }
    }

    private fun stray(i: Int, strike: Int, bolt: Int): Float =
        (noise(i, strike, 11 + bolt) - 0.5f) * height[i] * BOLT_SPREAD

    /** A fork off its edge, gone by the next strike. */
    private fun drawFork(graphics: Graphics, strike: Int, fork: Int) {
        val i = (noise(fork, strike, 41) * count).toInt().coerceAtMost(count - 1)
        val up = if (noise(fork, strike, 43) < 0.5f) -1f else 1f
        val reach = (5f + 9f * noise(fork, strike, 47)) * (0.4f + 0.6f * strength[i])
        val back = 6f * noise(fork, strike, 53)
        val bendX = x[i] - back
        val bendY = y[i] + up * (height[i] / 2f + reach * 0.45f)
        val color = EngineColors.withAlpha(WAKE_BOLT_COLOR, 0.3f + 0.7f * strength[i])
        graphics.drawLine(
            x[i].roundToInt(), (y[i] + up * height[i] / 2f).roundToInt(),
            bendX.roundToInt(), bendY.roundToInt(), color
        )
        graphics.drawLine(
            bendX.roundToInt(), bendY.roundToInt(),
            (bendX + 4f - back).roundToInt(),
            (y[i] + up * (height[i] / 2f + reach)).roundToInt(), color
        )
    }

    private fun jagged(graphics: Graphics, arc: WakeArcComponent, seed: Int, color: Int) {
        val dx = arc.toX - arc.fromX
        val dy = arc.toY - arc.fromY
        val length = hypot(dx, dy).coerceAtLeast(1f)
        var px = arc.fromX
        var py = arc.fromY
        for (joint in 1..ARC_JOINTS) {
            val along = joint / ARC_JOINTS.toFloat()
            val off = if (joint == ARC_JOINTS) 0f else (noise(joint, seed, 59) - 0.5f) * ARC_STRAY
            val nx = arc.fromX + dx * along - dy / length * off
            val ny = arc.fromY + dy * along + dx / length * off
            graphics.drawLine(
                px.roundToInt(), py.roundToInt(), nx.roundToInt(), ny.roundToInt(), color
            )
            px = nx
            py = ny
        }
    }

    /** Whether segment [i] does not follow on from the one before: the bat was thrown across. */
    private fun apart(i: Int): Boolean = hypot(x[i] - x[i - 1], y[i] - y[i - 1]) > FURTHEST_APART

    /** Whether the wake runs unbroken from segment [from] to segment [to]. */
    private fun joined(from: Int, to: Int): Boolean {
        for (i in from + 1..to) if (apart(i)) return false
        return true
    }

    private fun grow() {
        val size = x.size * 2
        x = x.copyOf(size)
        y = y.copyOf(size)
        height = height.copyOf(size)
        strength = strength.copyOf(size)
    }

    private companion object {
        const val INITIAL_SEGMENTS = 64
        const val STRIKES_PER_SECOND = 22f

        /** How far a bolt is thrown about, against the wake's height. */
        const val BOLT_SPREAD = 1.7f

        /** How many segments a bolt runs straight for. */
        const val BOLT_STRIDE = 3
        const val ARC_JOINTS = 4
        const val ARC_STRAY = 12f

        /** Further than the bat at full tilt sheds two segments; past it they are two wakes. */
        const val FURTHEST_APART = 40f

        /** A number in 0..1 that is the same for the same three, and nothing like its neighbors'. */
        fun noise(a: Int, b: Int, c: Int): Float {
            var h = a * 374761393 + b * 668265263 + c * 1274126177
            h = (h xor (h ushr 13)) * 1274126177
            return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
        }
    }
}
