package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.util.FROST_BEAM_CORE_COLOR
import at.smiech.cyanbat.util.FROST_BEAM_EDGE_COLOR
import at.smiech.cyanbat.util.FROST_BEAM_GLOW_COLOR
import at.smiech.cyanbat.util.FROST_DRIFT
import at.smiech.cyanbat.util.FROST_THAW_SECONDS
import at.smiech.cyanbat.util.FROST_TINT
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.Component
import at.smiech.engine.ecs.ComponentMapper
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.PaceComponent
import at.smiech.engine.ecs.TintComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How long an enemy has left frozen; see [FrostSystem]. Zero when not frozen: disarmed rather than
 * removed, like other components here.
 */
class FrostComponent(var seconds: Float = 0f) : Component {
    /** Whether any freeze is left. */
    val frozen: Boolean get() = seconds > 0f

    /** How long it has been frozen, for the ice to grow over; see [FrostSystem.ice]. */
    var age = 0f
        internal set
}

/**
 * Holds every frozen enemy still (its flight, wingbeat and gun all run on its [PaceComponent]) and
 * drifts it with the scenery, tinted [FROST_TINT], until it thaws. That a frozen enemy is harmless
 * to the bat is the run's decision; see [isFrozen].
 *
 * The pace is zeroed every tick rather than once, since a wound sets it too; the run leaves a
 * frozen enemy's pace alone and restores it through [onThaw]. The drift is the only movement: the
 * enemy's own velocity is kept, and it carries on where it left off.
 *
 * Add it after the movement and before the collisions, so a frozen enemy is met
 * where it drifted to.
 *
 * @param onLeave told of each enemy that drifts off the left still frozen, just before it goes, as
 *   the lifetime cull tells of what it takes.
 * @param onThaw called as each enemy thaws, to restore its pace, which depends on its wounds.
 */
class FrostSystem(
    private val onLeave: ((EntityId) -> Unit)? = null,
    private val onThaw: (EntityId) -> Unit,
) : GameSystem() {
    private lateinit var frosts: ComponentMapper<FrostComponent>
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var paces: ComponentMapper<PaceComponent>
    private lateinit var tints: ComponentMapper<TintComponent>

    /** The ice as painted, by the size of what is in it and how far it has grown. */
    private val ices = HashMap<Int, Pixmap>()

    /**
     * The ice on whatever is frozen: crystals grown up round its feet and out of its back, that
     * shrink away as it thaws. It only draws; add it straight over the sprites, and under a dark
     * stage's dark, which it is lit in with them.
     */
    val ice: GameSystem = object : GameSystem() {
        override fun update(world: World, deltaTime: Float, input: Input?) = Unit
        override fun draw(world: World, graphics: Graphics) {
            world.forEach(frosts, transforms) { id ->
                val frost = frosts.require(id)
                if (!frost.frozen) return@forEach
                drawIce(graphics, transforms.require(id), frost, world.interpolation)
            }
        }
    }

    override fun onAttach(world: World) {
        frosts = world.mapper(FrostComponent::class)
        transforms = world.mapper(TransformComponent::class)
        paces = world.mapper(PaceComponent::class)
        tints = world.mapper(TintComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        world.forEach(frosts, transforms) { id ->
            val frost = frosts.require(id)
            if (!frost.frozen) return@forEach

            frost.seconds -= deltaTime
            frost.age += deltaTime
            if (frost.seconds <= 0f) {
                frost.seconds = 0f
                tints[id]?.color = 0
                onThaw(id)
                return@forEach
            }

            paces[id]?.apply {
                motion = 0f
                fire = 0f
            }
            tints[id]?.color = tintFor(frost.seconds)
            val transform = transforms.require(id)
            transform.rect = transform.rect.offset(FROST_DRIFT, 0f)
            // Removed once it drifts off the left: the lifetime cull only takes what travels that
            // way, and something frozen mid-loop can be pointing back the way it came.
            if (transform.rect.right < 0f) {
                onLeave?.invoke(id)
                world.removeEntity(id)
            }
        }
    }

    private fun drawIce(
        graphics: Graphics,
        transform: TransformComponent,
        frost: FrostComponent,
        interpolation: Float
    ) {
        val rect = transform.rect
        val left = rect.left + transform.drawOffsetX(interpolation)
        val top = rect.top + transform.drawOffsetY(interpolation)
        val grown = minOf(1f, frost.age / ICE_GROWS_SECONDS, frost.seconds / FROST_THAW_SECONDS)
        // Grown in steps, a picture each, so ice is one blit and not a row of light at a time.
        val step = (grown * ICE_STEPS).roundToInt()
        if (step == 0) return
        val width = rect.width.roundToInt()
        val height = rect.height.roundToInt()
        val picture = ices.getOrPut((width shl 16) or (height shl 4) or step) {
            paintIce(graphics, width, height, step / ICE_STEPS.toFloat())
        }
        graphics.drawPixmap(
            picture,
            (left + (width - picture.width) / 2f).roundToInt(),
            (top + (height - picture.height) / 2f).roundToInt(),
        )
    }

    /** The ice on something [width] by [height], [grown] of the way, 0..1, with room round it. */
    private fun paintIce(graphics: Graphics, width: Int, height: Int, grown: Float): Pixmap {
        val room = height / 2 + ICE_ROOM
        val across = width + 2 * room
        val down = height + 2 * room
        val pixels = IntArray(across * down)
        fun put(x: Int, y: Int, color: Int) {
            if (x in 0 until across && y in 0 until down) pixels[y * across + x] = color
        }
        for (crystal in CRYSTALS) {
            val length = (crystal.length * grown * height).roundToInt()
            if (length < 2) continue
            val footX = room + crystal.x * width
            val footY = room + crystal.y * height
            // A row at a time from the foot to the point, leaning as it goes: a dark edge, a pale
            // face and a glint down the side the light comes from.
            for (row in 0 until length) {
                val up = row / length.toFloat()
                val half = (crystal.width * grown * (1f - abs(up - 0.25f) / 0.75f))
                    .roundToInt().coerceAtLeast(if (row == length - 1) 0 else 1)
                val middle = (footX + crystal.lean * row).roundToInt()
                val y = (footY + if (crystal.down) row.toFloat() else -row.toFloat()).roundToInt()
                for (x in middle - half..middle + half) {
                    val edge = x == middle - half || x == middle + half
                    put(x, y, if (edge) FROST_BEAM_EDGE_COLOR else FROST_BEAM_GLOW_COLOR)
                }
                if (half >= 1) put(middle - half + 1, y, FROST_BEAM_CORE_COLOR)
            }
        }
        return graphics.newPixmap(across, down, pixels)
    }

    /**
     * A crystal of the ice: where on the box its foot is, how long it is against the box's height,
     * how thick in frame pixels, how far it leans each row, and whether it hangs.
     */
    private class Crystal(
        val x: Float,
        val y: Float,
        val length: Float,
        val width: Float,
        val lean: Float,
        val down: Boolean = false,
    )

    companion object {
        private const val ICE_GROWS_SECONDS = 0.12f

        /** How many sizes ice grows through, and the room its points get past the creature. */
        private const val ICE_STEPS = 6
        private const val ICE_ROOM = 4

        /** Off its feet, its flanks and its back, and none across its face, so it is still seen. */
        private val CRYSTALS = listOf(
            Crystal(0.30f, 0.98f, 0.36f, 2.4f, -0.45f),
            Crystal(0.72f, 0.98f, 0.42f, 2.6f, 0.4f),
            Crystal(0.52f, 1.02f, 0.28f, 2.2f, 0.05f),
            Crystal(0.62f, 0.28f, 0.34f, 2.2f, 0.3f),
            Crystal(0.42f, 0.24f, 0.22f, 1.6f, -0.25f),
            Crystal(0.60f, 0.98f, 0.26f, 1.6f, 0.05f, down = true),
            Crystal(0.40f, 0.98f, 0.18f, 1.4f, 0f, down = true),
        )

        /**
         * Freezes [id] for [seconds], or leaves it frozen longer if it already is: a second beam
         * never cuts a freeze short.
         *
         * Zeroes its pace at once, so nothing it was about to do this tick escapes the beam.
         */
        fun freeze(world: World, id: EntityId, seconds: Float) {
            val frost = world.getComponent(id, FrostComponent::class)
                ?: FrostComponent().also { world.addComponent(id, it) }
            if (!frost.frozen) frost.age = 0f
            frost.seconds = maxOf(frost.seconds, seconds)
            world.getComponent(id, PaceComponent::class)?.apply {
                motion = 0f
                fire = 0f
            }
            val tint = world.getComponent(id, TintComponent::class)
                ?: TintComponent().also { world.addComponent(id, it) }
            tint.color = tintFor(frost.seconds)
        }

        /** Whether [id] is frozen now. */
        fun isFrozen(world: World, id: EntityId): Boolean =
            world.getComponent(id, FrostComponent::class)?.frozen == true

        /** The tint for [seconds] of freeze left: full strength until the thaw begins. */
        fun tintFor(seconds: Float): Int =
            EngineColors.scaleAlpha(FROST_TINT, (seconds / FROST_THAW_SECONDS).coerceIn(0f, 1f))
    }
}
