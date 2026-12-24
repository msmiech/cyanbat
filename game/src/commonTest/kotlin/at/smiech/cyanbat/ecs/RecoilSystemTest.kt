package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.service.Blow
import at.smiech.cyanbat.util.CRITICAL_WEIGHT
import at.smiech.cyanbat.util.MAX_SHOT_SIZE_LEVEL
import at.smiech.cyanbat.util.MOST_FORCE
import at.smiech.cyanbat.util.ORB_RADIUS
import at.smiech.cyanbat.util.ORB_SECONDS_PER_TURN
import at.smiech.cyanbat.util.ORB_WEIGHT
import at.smiech.cyanbat.util.RECOIL_MOST
import at.smiech.cyanbat.util.SHOT_SPEED
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.cyanbat.util.shotScaleAt
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How hard the bat's weapons land, and how [RecoilSystem] bounces an enemy back off them. */
class RecoilSystemTest {

    private val world = World().apply { addSystem(RecoilSystem(FRAME_WIDTH, FRAME_HEIGHT)) }

    private fun enemy(left: Float = 300f, top: Float = 100f): EntityId {
        val id = world.createEntity()
        world.addComponent(id, TransformComponent(Rect.fromLTWH(left, top, 30f, 20f)))
        return id
    }

    private fun rectOf(id: EntityId): Rect =
        world.getComponent(id, TransformComponent::class)!!.rect

    private fun settle() = repeat(60) { world.update(TICK_INITIAL, null) }

    private fun forceOfShot(size: Int, weight: Float = 1f): Float {
        val area = shotScaleAt(size) * shotScaleAt(size)
        return Blow.of(0f, 0f, SHOT_SPEED, 0f, area * weight).force
    }

    @Test
    fun `a blow counts for its weight and its speed`() {
        assertEquals(1f, forceOfShot(size = 0), 0.001f)
        assertEquals(2f, Blow.of(0f, 0f, SHOT_SPEED, 0f, weight = 2f).force, 0.001f)
        assertEquals(0.5f, Blow.of(0f, 0f, 0f, SHOT_SPEED / 2f, weight = 1f).force, 0.001f)
        assertEquals(MOST_FORCE, Blow.of(0f, 0f, SHOT_SPEED, 0f, weight = 100f).force)
    }

    @Test
    fun `a blow goes the way of its weapon`() {
        val blow = Blow.of(10f, 20f, 3f, -4f, weight = 1f)

        assertEquals(0.6f, blow.alongX, 0.001f)
        assertEquals(-0.8f, blow.alongY, 0.001f)
        assertEquals(0f, Blow.of(0f, 0f, 0f, 0f, weight = 5f).force, "it was not moving")
    }

    /** Neither the gun nor the orbs bounce anything as they are first had, a critical included. */
    @Test
    fun `no weapon bounces anything back before it is built up`() {
        assertEquals(0f, RecoilSystem.distanceOf(forceOfShot(size = 0)))
        assertEquals(0f, RecoilSystem.distanceOf(forceOfShot(size = 0, weight = CRITICAL_WEIGHT)))
        val orbSpeed = 2f * PI.toFloat() * ORB_RADIUS * TICK_INITIAL / ORB_SECONDS_PER_TURN
        assertEquals(
            0f,
            RecoilSystem.distanceOf(Blow.of(0f, 0f, orbSpeed, 0f, ORB_WEIGHT).force)
        )
    }

    @Test
    fun `each size of shot past the first bounces further`() {
        val distances = (1..MAX_SHOT_SIZE_LEVEL).map { RecoilSystem.distanceOf(forceOfShot(it)) }

        assertEquals(distances.sorted(), distances)
        assertTrue(distances.last() > 0f, "the heaviest shot bounces nothing")
        assertTrue(RecoilSystem.distanceOf(MOST_FORCE) <= RECOIL_MOST)
    }

    @Test
    fun `an enemy is driven the way it was struck and settles there`() {
        val enemy = enemy()

        RecoilSystem.push(world, enemy, 0.6f, 0.8f, distance = 10f)
        world.update(TICK_INITIAL, null)
        val first = rectOf(enemy).left - 300f
        world.update(TICK_INITIAL, null)
        val second = rectOf(enemy).left - 300f - first
        settle()

        assertTrue(first > second, "it is not quickest off the blow")
        assertEquals(306f, rectOf(enemy).left, 0.3f)
        assertEquals(108f, rectOf(enemy).top, 0.3f)
        val rest = rectOf(enemy)
        settle()
        assertEquals(rest, rectOf(enemy), "it never came to rest")
    }

    @Test
    fun `blows landing together never bounce past the most`() {
        val enemy = enemy()

        repeat(5) { RecoilSystem.push(world, enemy, 1f, 0f, distance = 10f, most = 12f) }
        settle()

        assertEquals(312f, rectOf(enemy).left, 0.3f)
    }

    /** One driven out would be culled as one that got past the bat. */
    @Test
    fun `an enemy is never bounced out of the frame`() {
        val right = enemy(left = FRAME_WIDTH - 32f)
        val low = enemy(top = FRAME_HEIGHT - 21f)
        val arriving = enemy(left = FRAME_WIDTH - 10f)

        RecoilSystem.push(world, right, 1f, 0f, distance = 10f)
        RecoilSystem.push(world, low, 0f, 1f, distance = 10f)
        RecoilSystem.push(world, arriving, 1f, 0f, distance = 10f)
        settle()

        assertEquals(FRAME_WIDTH.toFloat(), rectOf(right).right, 0.01f)
        assertEquals(FRAME_HEIGHT.toFloat(), rectOf(low).bottom, 0.01f)
        assertEquals(FRAME_WIDTH - 10f, rectOf(arriving).left, 0.01f, "it was pushed further out")
    }

    private companion object {
        const val FRAME_WIDTH = 640
        const val FRAME_HEIGHT = 360
    }
}
