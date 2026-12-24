package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.util.FROST_BEAM_CORE_COLOR
import at.smiech.cyanbat.util.FROST_BEAM_EDGE_COLOR
import at.smiech.cyanbat.util.FROST_BEAM_GLOW_COLOR
import at.smiech.cyanbat.util.FROST_BEAM_HALF_WIDTH
import at.smiech.cyanbat.util.FROST_BEAM_SHOW_SECONDS
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import at.smiech.engine.ecs.CollisionComponent
import at.smiech.engine.ecs.CollisionGroup
import at.smiech.engine.ecs.Component
import at.smiech.engine.ecs.ComponentMapper
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * A frost beam as it shows briefly after firing, from where it leaves the bat to
 * where it leaves the frame. Drawn and removed by [FrostBeamSystem]. Purely visual:
 * it has done its work by the time it is seen.
 */
class FrostBeamComponent(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float) :
    Component {
    /** How long it has been showing, advanced by [FrostBeamSystem]. */
    var elapsed = 0f
}

/**
 * The bat's frost beam. Every [intervalSeconds] it picks a random enemy on screen, fires from the
 * bat's middle through it to the edge of the frame, and freezes every enemy the beam passes through
 * for [freezeSeconds]; see [FrostSystem].
 *
 * [canFreeze] decides what it may freeze (the run excludes bosses, their parts and elites); it
 * never aims at anything else and passes through it. It prefers an enemy not yet frozen.
 *
 * Its charge holds while there is nothing to aim at, so a beam that comes round on an empty screen
 * fires at the first enemy to arrive. It is paced on the tick, so a paused run pauses the beam.
 *
 * Its update can go anywhere in the order; its draw belongs over the sprites, and over the dark in
 * a dark stage, because a beam is light.
 *
 * @param origin the box the beam leaves from - the bat's - or null while it may not fire.
 * @param onFire called with every enemy a beam froze, the one it was aimed at first, and the beam.
 */
class FrostBeamSystem(
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val random: Random,
    private val origin: () -> Rect?,
    private val canFreeze: (EntityId) -> Boolean,
    private val onFire: (frozen: List<EntityId>, beam: FrostBeamComponent) -> Unit = { _, _ -> },
) : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var collisions: ComponentMapper<CollisionComponent>
    private lateinit var healths: ComponentMapper<HealthComponent>
    private lateinit var beams: ComponentMapper<FrostBeamComponent>

    /** Seconds between beams, or zero for a bat that has none. */
    var intervalSeconds = 0f

    /** How long a beam keeps what it catches frozen. */
    var freezeSeconds = 0f

    /** Time banked toward the next beam, held at [intervalSeconds] while there is nothing to aim at. */
    private var charge = 0f

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        collisions = world.mapper(CollisionComponent::class)
        healths = world.mapper(HealthComponent::class)
        beams = world.mapper(FrostBeamComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        world.forEach(beams) { id ->
            val beam = beams.require(id)
            beam.elapsed += deltaTime
            if (beam.elapsed >= FROST_BEAM_SHOW_SECONDS) world.removeEntity(id)
        }

        if (intervalSeconds <= 0f) return
        charge = (charge + deltaTime).coerceAtMost(intervalSeconds)
        if (charge < intervalSeconds) return
        val bat = origin() ?: return

        val reachable = freezable(world)
        val target = pickTarget(world, reachable) ?: return
        charge = 0f

        val aim = transforms.require(target).rect
        val fromX = bat.centerX
        val fromY = bat.centerY
        val (toX, toY) = rayToEdge(fromX, fromY, aim.centerX, aim.centerY, frameWidth, frameHeight)

        val frozen = mutableListOf(target)
        for (id in reachable) {
            if (id == target) continue
            val rect = transforms.require(id).rect.inflate(FROST_BEAM_HALF_WIDTH)
            if (clipSegment(fromX, fromY, toX, toY, rect) != null) frozen += id
        }
        for (id in frozen) FrostSystem.freeze(world, id, freezeSeconds)

        // Shown from where it leaves the bat, so the bat is not drawn over by its own beam.
        val leaves = clipSegment(fromX, fromY, toX, toY, bat)?.endInclusive ?: 0f
        val beam = FrostBeamComponent(
            fromX + (toX - fromX) * leaves,
            fromY + (toY - fromY) * leaves,
            toX,
            toY,
        )
        world.addComponent(world.createEntity(), beam)
        onFire(frozen, beam)
    }

    /** Every living enemy [canFreeze] allows with any of it inside the frame. */
    private fun freezable(world: World): List<EntityId> {
        val found = ArrayList<EntityId>()
        world.forEach(transforms, collisions) { id ->
            if (collisions.require(id).group != CollisionGroup.ENEMY) return@forEach
            if (healths[id]?.alive == false) return@forEach
            val rect = transforms.require(id).rect
            val inFrame =
                rect.right > 0f && rect.left < frameWidth && rect.bottom > 0f && rect.top < frameHeight
            if (inFrame && canFreeze(id)) found += id
        }
        return found
    }

    /**
     * A random one of [reachable] whose middle is inside the frame, preferring one not yet frozen.
     */
    private fun pickTarget(world: World, reachable: List<EntityId>): EntityId? {
        val onScreen = reachable.filter { id ->
            val rect = transforms.require(id).rect
            rect.centerX in 0f..frameWidth.toFloat() && rect.centerY in 0f..frameHeight.toFloat()
        }
        val fresh = onScreen.filter { !FrostSystem.isFrozen(world, it) }
        return fresh.randomOrNull(random) ?: onScreen.randomOrNull(random)
    }

    override fun draw(world: World, graphics: Graphics) {
        world.forEach(beams) { id ->
            val beam = beams.require(id)
            val strength = 1f - (beam.elapsed / FROST_BEAM_SHOW_SECONDS).coerceIn(0f, 1f)
            if (strength <= 0f) return@forEach
            drawBeam(graphics, beam, strength)
        }
    }

    /**
     * It lands at its full width and collapses to a thread: a white core in a pale glow, edged in
     * deep blue. Two strands of frost coil about it, opening out as it goes, and crystals stand off
     * it where the air itself has frozen, growing as the light drains out of it.
     */
    private fun drawBeam(graphics: Graphics, beam: FrostBeamComponent, strength: Float) {
        val dx = beam.toX - beam.fromX
        val dy = beam.toY - beam.fromY
        val length = hypot(dx, dy)
        if (length < 1f) return
        val alongX = dx / length
        val alongY = dy / length
        val gone = 1f - strength
        drawBands(graphics, beam, strength, abs(dy) > abs(dx))

        val coil = COIL_FROM + COIL_OPENS * gone
        val color = EngineColors.scaleAlpha(FROST_BEAM_GLOW_COLOR, 0.8f * strength)
        for (strand in -1..1 step 2) {
            var px = beam.fromX
            var py = beam.fromY
            var at = 0f
            var step = 0
            while (at < length) {
                at = (at + COIL_STEP).coerceAtMost(length)
                val off = strand * coil * sin(at * COIL_TURNS + gone * COIL_RUNS)
                val x = beam.fromX + alongX * at - alongY * off
                val y = beam.fromY + alongY * at + alongX * off
                // Broken up, as frost is, and at half the lines to draw.
                if (step++ % 2 == 0) graphics.drawLine(
                    px.roundToInt(), py.roundToInt(), x.roundToInt(), y.roundToInt(), color
                )
                px = x
                py = y
            }
        }

        // Held to the end and let go, so the ice is still there a moment after the light is not.
        val ice = EngineColors.scaleAlpha(FROST_BEAM_CORE_COLOR, minOf(1f, strength * 2f))
        var at = CRYSTALS_APART / 2f
        var crystal = 0
        while (at < length) {
            val side = if (crystal % 2 == 0) 1f else -1f
            // Never two alike in a row, and the same ones every time.
            val tall = (3f + (crystal * 5 % 7)) * minOf(1f, 0.4f + gone * 1.6f)
            val x = beam.fromX + alongX * at
            val y = beam.fromY + alongY * at
            graphics.drawLine(
                x.roundToInt(),
                y.roundToInt(),
                (x - alongY * side * tall + alongX * tall * 0.6f).roundToInt(),
                (y + alongX * side * tall + alongY * tall * 0.6f).roundToInt(),
                ice,
            )
            at += CRYSTALS_APART
            crystal++
        }

        // Where it left the bat: the cold going off all round.
        val burst = (BURST_REACH * (1f - strength * strength)).roundToInt()
        if (burst > 0) {
            graphics.drawOvalOutline(
                beam.fromX.roundToInt() - burst,
                beam.fromY.roundToInt() - burst,
                2 * burst + 1,
                2 * burst + 1,
                EngineColors.scaleAlpha(FROST_BEAM_GLOW_COLOR, strength),
            )
        }
    }

    /** Lines a pixel apart across the beam, side by side on the grid without overlapping. */
    private fun drawBands(
        graphics: Graphics,
        beam: FrostBeamComponent,
        strength: Float,
        // A steep beam is one pixel per row, so its lines are offset horizontally; a shallow one is
        // one pixel per column, so they are offset vertically.
        steep: Boolean
    ) {
        // Never wider than what it freezes.
        val half = (FROST_BEAM_HALF_WIDTH * strength).roundToInt()
        for (offset in -half..half) {
            val out = if (half == 0) 0f else abs(offset) / half.toFloat()
            val color = when {
                out <= 0.4f -> FROST_BEAM_CORE_COLOR
                out < 0.9f -> FROST_BEAM_GLOW_COLOR
                else -> FROST_BEAM_EDGE_COLOR
            }
            val dx = if (steep) offset else 0
            val dy = if (steep) 0 else offset
            graphics.drawLine(
                beam.fromX.roundToInt() + dx, beam.fromY.roundToInt() + dy,
                beam.toX.roundToInt() + dx, beam.toY.roundToInt() + dy,
                EngineColors.scaleAlpha(color, (1f - 0.35f * out) * minOf(1f, strength * 1.6f)),
            )
        }
    }

    companion object {
        /** The strands: how wide they start and open to, how tightly they coil and how they run. */
        private const val COIL_FROM = 3f
        private const val COIL_OPENS = 6f
        private const val COIL_STEP = 6f
        private const val COIL_TURNS = 0.13f
        private const val COIL_RUNS = 5f
        private const val CRYSTALS_APART = 23f
        private const val BURST_REACH = 15f

        /**
         * Where a ray from ([fromX], [fromY]) through ([throughX], [throughY]) leaves a [width] by
         * [height] frame, never short of the point it was aimed through.
         */
        fun rayToEdge(
            fromX: Float,
            fromY: Float,
            throughX: Float,
            throughY: Float,
            width: Int,
            height: Int,
        ): Pair<Float, Float> {
            val dx = throughX - fromX
            val dy = throughY - fromY
            val alongX = when {
                dx > 0f -> (width - fromX) / dx
                dx < 0f -> -fromX / dx
                else -> Float.POSITIVE_INFINITY
            }
            val alongY = when {
                dy > 0f -> (height - fromY) / dy
                dy < 0f -> -fromY / dy
                else -> Float.POSITIVE_INFINITY
            }
            val along =
                minOf(alongX, alongY).let { if (it.isFinite()) it.coerceAtLeast(1f) else 1f }
            return (fromX + dx * along) to (fromY + dy * along)
        }

        /**
         * The part of the segment from ([x0], [y0]) to ([x1], [y1]) inside [box], as the fractions
         * along the segment where it enters and leaves, 0..1; null when it misses. Liang-Barsky
         * clipping, one edge at a time.
         */
        fun clipSegment(
            x0: Float,
            y0: Float,
            x1: Float,
            y1: Float,
            box: Rect
        ): ClosedFloatingPointRange<Float>? {
            val dx = x1 - x0
            val dy = y1 - y0
            var enter = 0f
            var leave = 1f
            // Each edge as p * t <= q: the segment is outside it where that fails.
            val edges = floatArrayOf(
                -dx, x0 - box.left,
                dx, box.right - x0,
                -dy, y0 - box.top,
                dy, box.bottom - y0,
            )
            for (i in edges.indices step 2) {
                val p = edges[i]
                val q = edges[i + 1]
                if (p == 0f) {
                    if (q < 0f) return null
                    continue
                }
                val t = q / p
                if (p < 0f) enter = maxOf(enter, t) else leave = minOf(leave, t)
                if (enter > leave) return null
            }
            return enter..leave
        }
    }
}
