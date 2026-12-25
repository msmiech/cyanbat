package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.util.RECOIL_FROM
import at.smiech.cyanbat.util.RECOIL_MOST
import at.smiech.cyanbat.util.RECOIL_PIXELS
import at.smiech.engine.Input
import at.smiech.engine.ecs.Component
import at.smiech.engine.ecs.ComponentMapper
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import kotlin.math.abs
import kotlin.math.hypot

/**
 * How heavy one of the bat's weapons is, against its plain shot; with its speed, how hard it lands.
 * Set as it is made, or sized, so a shot in the air keeps the weight it was fired with.
 */
class WeightComponent(var weight: Float) : Component

/**
 * How fast a heavy blow is still driving an enemy off its course, in frame pixels a tick; see
 * [RecoilSystem]. Zero once it has settled.
 */
class RecoilComponent(var x: Float = 0f, var y: Float = 0f) : Component

/**
 * Bounces enemies back off heavy blows: really moved, their boxes with them, unlike
 * [TransformComponent.knock], which only ever moves the picture. Quick at first and settling over
 * a few ticks, on top of whatever the enemy's own flight does meanwhile, which it does not touch.
 *
 * It never drives one out of the frame: an enemy knocked out would count as one that got away.
 *
 * Add it after the movement, and before whatever meets the enemies where they are.
 */
class RecoilSystem(private val frameWidth: Int, private val frameHeight: Int) : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var recoils: ComponentMapper<RecoilComponent>

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        recoils = world.mapper(RecoilComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        world.forEach(transforms, recoils) { id ->
            val recoil = recoils.require(id)
            if (recoil.x == 0f && recoil.y == 0f) return@forEach
            val transform = transforms.require(id)
            val rect = transform.rect
            transform.rect = rect.offset(
                within(recoil.x, rect.left, rect.right, frameWidth.toFloat()),
                within(recoil.y, rect.top, rect.bottom, frameHeight.toFloat()),
            )
            recoil.x = settled(recoil.x)
            recoil.y = settled(recoil.y)
        }
    }

    /** As much of [move] as leaves a box from [from] to [to] no further out of 0..[length]. */
    private fun within(move: Float, from: Float, to: Float, length: Float): Float =
        if (move > 0f) move.coerceAtMost((length - to).coerceAtLeast(0f))
        else move.coerceAtLeast(-from.coerceAtLeast(0f))

    private fun settled(speed: Float): Float =
        if (abs(speed) < SLOWEST) 0f else speed * SETTLING

    companion object {
        /** How much of its speed is left a tick later, and how little is none. */
        private const val SETTLING = 0.8f
        private const val SLOWEST = 0.05f

        /**
         * How far a blow of [force] bounces an ordinary enemy back, in frame pixels: nothing up to
         * [RECOIL_FROM], which no weapon passes before it has been built up.
         */
        fun distanceOf(force: Float): Float =
            ((force - RECOIL_FROM) * RECOIL_PIXELS).coerceIn(0f, RECOIL_MOST)

        /**
         * Drives [id] [distance] frame pixels along ([alongX], [alongY]), a length of one. Blows
         * landing together add up, but never past [most], so a full fan cannot throw one across
         * the frame.
         */
        fun push(
            world: World,
            id: EntityId,
            alongX: Float,
            alongY: Float,
            distance: Float,
            most: Float = RECOIL_MOST,
        ) {
            if (distance <= 0f) return
            val recoil = world.getComponent(id, RecoilComponent::class)
                ?: RecoilComponent().also { world.addComponent(id, it) }
            // Starting at this, and settling, it covers the distance in all.
            val speed = distance * (1f - SETTLING)
            recoil.x += alongX * speed
            recoil.y += alongY * speed
            val fastest = most * (1f - SETTLING)
            val now = hypot(recoil.x, recoil.y)
            if (now > fastest) {
                recoil.x *= fastest / now
                recoil.y *= fastest / now
            }
        }
    }
}
