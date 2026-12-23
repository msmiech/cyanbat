package at.smiech.engine.ecs

import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import kotlin.math.roundToInt

/**
 * A ring of pressure running out from the middle of the entity's box, thinning as it goes, after
 * which the entity is removed; drawn by [ShockwaveSystem].
 *
 * @param reach how far out it runs, in frame pixels.
 */
class ShockwaveComponent(val color: Int, val reach: Float, val seconds: Float) : Component {
    var elapsed: Float = 0f
}

/**
 * Runs and draws the [ShockwaveComponent]s. Add it over the sprites, whose blasts they come from.
 */
class ShockwaveSystem : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var waves: ComponentMapper<ShockwaveComponent>

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        waves = world.mapper(ShockwaveComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        world.forEach(waves) { id ->
            val wave = waves.require(id)
            wave.elapsed += deltaTime
            if (wave.elapsed >= wave.seconds) world.removeEntity(id)
        }
    }

    override fun draw(world: World, graphics: Graphics) {
        val interpolation = world.interpolation
        world.forEach(transforms, waves) { id ->
            val wave = waves.require(id)
            val run = (wave.elapsed / wave.seconds).coerceIn(0f, 1f)
            val left = 1f - run
            // Fast out of the blast and slowing, as pressure does.
            val radius = (wave.reach * (1f - left * left)).roundToInt()
            if (radius < 1) return@forEach
            val transform = transforms.require(id)
            val x = (transform.rect.centerX + transform.drawOffsetX(interpolation)).roundToInt()
            val y = (transform.rect.centerY + transform.drawOffsetY(interpolation)).roundToInt()
            val thickness = (left * THICKEST).roundToInt().coerceAtLeast(1)
            for (ring in 0 until thickness) {
                val r = radius - ring
                if (r < 1) break
                graphics.drawOvalOutline(
                    x - r,
                    y - r,
                    2 * r + 1,
                    2 * r + 1,
                    // Brightest at its front.
                    EngineColors.withAlpha(wave.color, left * STRONGEST / (1 + ring))
                )
            }
        }
    }

    private companion object {
        const val THICKEST = 3f
        const val STRONGEST = 0.8f
    }
}
