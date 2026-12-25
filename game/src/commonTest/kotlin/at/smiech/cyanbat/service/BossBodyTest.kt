package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.GunComponent
import at.smiech.cyanbat.ecs.ShotPattern
import at.smiech.cyanbat.ecs.Volley
import at.smiech.cyanbat.service.BodyTrail.PastEnd
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.PlayerControlComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.VelocityComponent
import at.smiech.engine.ecs.WeaponComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the boss brains share: laying a body along its head's path, and firing its volleys. */
class BossBodyTest {

    private val world = World()

    // region the trail

    /** A path flown left along y = 100, from x = 200 to x = 100, ten pixels at a time. */
    private fun flownLeft(pastEnd: PastEnd, capacity: Int = 32) =
        BodyTrail(capacity, pastEnd).apply {
            for (x in 200 downTo 100 step 10) record(x.toFloat(), 100f)
        }

    @Test
    fun `a walk goes back along the path by distance`() {
        val trail = flownLeft(PastEnd.DOWN)
        trail.startWalk(100f, 100f)

        trail.walkOn(25f)
        assertEquals(125f, trail.x, 1e-3f)
        assertEquals(100f, trail.y, 1e-3f)
        // What the part here turns to lie toward: where the last one was put.
        assertEquals(100f, trail.aheadX, 1e-3f)

        trail.walkOn(30f)
        assertEquals(155f, trail.x, 1e-3f)
        assertEquals(125f, trail.aheadX, 1e-3f)
    }

    @Test
    fun `walking to a distance counts from the head`() {
        val trail = flownLeft(PastEnd.DOWN)
        trail.startWalk(100f, 100f)

        trail.walkTo(40f)
        trail.walkTo(65f)

        assertEquals(165f, trail.x, 1e-3f)
    }

    @Test
    fun `past the end of its path a body runs on its own way`() {
        fun endOf(pastEnd: PastEnd): Vector2 {
            val trail = flownLeft(pastEnd)
            trail.startWalk(100f, 100f)
            trail.walkOn(130f)
            return Vector2(trail.x, trail.y)
        }

        assertEquals(Vector2(200f, 130f), endOf(PastEnd.DOWN))
        assertEquals(Vector2(230f, 100f), endOf(PastEnd.RIGHT))
        assertEquals(Vector2(230f, 100f), endOf(PastEnd.ONWARD))
    }

    @Test
    fun `with nowhere flown yet a flier's body hangs upward`() {
        val trail = BodyTrail(8, PastEnd.ONWARD)
        trail.startWalk(50f, 50f)

        trail.walkOn(20f)

        assertEquals(50f, trail.x)
        assertEquals(30f, trail.y)
    }

    /** Only as much path as the body needs is kept, so past that it is the end of the path. */
    @Test
    fun `the oldest points give way to the newest`() {
        val trail = flownLeft(PastEnd.DOWN, capacity = 4)
        trail.startWalk(100f, 100f)

        trail.walkOn(50f)

        assertEquals(130f, trail.x, 1e-3f)
        assertEquals(120f, trail.y, 1e-3f)
    }

    /** A head all but holding still would otherwise fill the path with one place. */
    @Test
    fun `a point within a pixel of the last is not kept`() {
        val trail = BodyTrail(4, PastEnd.DOWN)
        trail.record(0f, 0f)
        trail.record(10f, 0f)
        repeat(20) { trail.record(10.5f, 0f) }
        trail.startWalk(10f, 0f)

        trail.walkOn(10f)

        assertEquals(0f, trail.x, 1e-3f)
        assertEquals(0f, trail.y, 1e-3f)
    }

    @Test
    fun `a path started afresh hangs straight back from the head`() {
        val trail = flownLeft(PastEnd.DOWN)
        trail.restart(300f, 60f, length = 40f, backX = 0f, backY = 1f)
        trail.startWalk(300f, 60f)

        trail.walkOn(32f)

        assertEquals(300f, trail.x, 1e-3f)
        assertEquals(92f, trail.y, 1e-3f)
    }

    // endregion

    // region placing

    private fun part(rect: Rect): EntityId = world.createEntity().also {
        world.addComponent(it, TransformComponent(rect))
        world.addComponent(it, VelocityComponent(Vector2.Zero))
    }

    @Test
    fun `a part is centered where it is put and moves by what it moved`() {
        val id = part(Rect.fromLTWH(90f, 90f, 20f, 20f))

        world.placeCentered(id, 104f, 97f, 20f)

        assertEquals(Rect.fromLTWH(94f, 87f, 20f, 20f), world.rectOf(id))
        assertEquals(
            Vector2(4f, -3f),
            world.getComponent(id, VelocityComponent::class)?.velocity
        )
    }

    @Test
    fun `a jump further than the part's own size leaves it at rest`() {
        val id = part(Rect.fromLTWH(90f, 90f, 20f, 20f))

        world.placeCentered(id, 400f, 100f, 20f)

        assertEquals(Vector2.Zero, world.getComponent(id, VelocityComponent::class)?.velocity)
    }

    @Test
    fun `left-facing art faces the way it heads`() {
        assertEquals(0f, leftFacingRotation(-1f, 0f), 1e-3f)
        assertEquals(180f, leftFacingRotation(1f, 0f), 1e-3f)
        assertEquals(-90f, leftFacingRotation(0f, 1f), 1e-3f)
        assertEquals(90f, leftFacingRotation(0f, -1f), 1e-3f)
    }

    // endregion

    // region the bat

    @Test
    fun `only a bat still alive is found`() {
        assertNull(world.livingBat())
        val bat = part(Rect.fromLTWH(10f, 20f, 30f, 30f))
        world.addComponent(bat, PlayerControlComponent())
        val health = HealthComponent(hitPoints = 3)
        world.addComponent(bat, health)
        assertEquals(Rect.fromLTWH(10f, 20f, 30f, 30f), world.livingBat())

        health.alive = false

        assertNull(world.livingBat())
    }

    // endregion

    // region volleys

    @Test
    fun `queued volleys are fired one at a time and a little apart`() {
        val boss = world.createEntity()
        val gun = GunComponent(emptyList())
        val weapon = WeaponComponent(TRIGGERED_INTERVAL)
        world.addComponent(boss, gun)
        world.addComponent(boss, weapon)
        val first = Volley(ShotPattern.AIMED, speed = 3f)
        val second = Volley(ShotPattern.AIMED, count = 5, speed = 4f)
        val queue = VolleyQueue(world, boss)
        queue.add(first)
        queue.add(second)

        queue.update(0.02f)
        assertEquals(listOf(first), gun.volleys)
        assertEquals(TRIGGERED_INTERVAL, weapon.timeSinceLastShot)

        // The weapon has fired it, and the gap to the next is not over yet.
        weapon.timeSinceLastShot = 0f
        queue.update(VOLLEY_GAP_SECONDS / 2f)
        assertEquals(listOf(first), gun.volleys)
        assertEquals(0f, weapon.timeSinceLastShot)

        queue.update(VOLLEY_GAP_SECONDS / 2f)
        assertEquals(listOf(second), gun.volleys)
        assertEquals(TRIGGERED_INTERVAL, weapon.timeSinceLastShot)
    }

    // endregion
}
