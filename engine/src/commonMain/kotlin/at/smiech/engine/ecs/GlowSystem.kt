package at.smiech.engine.ecs

import at.smiech.engine.Graphics
import at.smiech.engine.Input
import kotlin.math.floor

/**
 * The glow in the air round every [LightComponent]: a small disc of its color added over its
 * source, so a shot, a flame or a blast burns brighter than anything lit can, by day and by night.
 *
 * Add it after the pass that draws the lights' own sprites. It is apart from [LightingSystem],
 * which says how much of what stands round a light can be seen: that is nothing in daylight, when a
 * flame still glows. It reads the lights' strength, which [LightingSystem] ages, and holds nothing
 * itself.
 *
 * @property strength how much of the glows shows, 0..1. Less over a bright sky, where a colored
 * disc   round every shot reads as a balloon rather than light.
 */
class GlowSystem(
    private val frameWidth: Int,
    private val frameHeight: Int,
    var strength: Float = 1f,
) : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var lights: ComponentMapper<LightComponent>

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        lights = world.mapper(LightComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        // Drawing only.
    }

    override fun draw(world: World, graphics: Graphics) {
        if (strength <= 0f) return
        val interpolation = world.interpolation
        world.forEach(transforms, lights) { id ->
            val light = lights.require(id)
            val shown = light.strength * light.bloom * strength
            if (shown < FAINTEST) return@forEach
            val radius = glowRadius(light.radius)
            val transform = transforms.require(id)
            val x = floor(transform.rect.centerX + transform.drawOffsetX(interpolation)).toInt()
            val y = floor(transform.rect.centerY + transform.drawOffsetY(interpolation)).toInt()
            if (x + radius < 0 || x - radius >= frameWidth) return@forEach
            if (y + radius < 0 || y - radius >= frameHeight) return@forEach
            graphics.drawGlow(x, y, radius, light.color, shown)
        }
    }

    companion object {
        /** How much of a light's reach its glow fills. */
        private const val REACH = 0.6f

        /** Every glow's radius is a multiple of this, since each is a picture that is kept. */
        private const val STEP = 4

        private const val FAINTEST = 0.02f

        /** How far the glow round a light reaching [radius] reaches itself, in frame pixels. */
        fun glowRadius(radius: Int): Int =
            ((radius * REACH / STEP).toInt() * STEP).coerceAtLeast(STEP)
    }
}
