package at.smiech.engine.ecs

import at.smiech.engine.math.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where a blow leaves its mark, and how a knock settles. */
class ScarSystemTest {
    private val scars = ScarSystem()
    private val world = World().apply { addSystem(scars) }
    private val color = 0xFFA06040.toInt()

    private fun creature(): EntityId {
        val id = world.createEntity()
        world.addComponent(id, TransformComponent(Rect.fromLTWH(100f, 50f, 30f, 20f)))
        world.addComponent(id, SpriteComponent(SolidArt(30, 20, color)))
        return id
    }

    private fun strike(id: EntityId, y: Float = 60f, marks: Boolean = true) =
        scars.strike(world, id, 90f, y, 5f, 0f, 2, 0xFFFFFFFF.toInt(), marks)

    @Test
    fun `a blow lands on the side it came from`() {
        val id = creature()
        assertTrue(strike(id))
        assertTrue(scars.struckX in 100f..106f, "struck at ${scars.struckX}")
        assertEquals(60f, scars.struckY, 1f)
        assertEquals(color, scars.struckColor)
        assertEquals(1, world.getComponent(id, ScarComponent::class)?.count)
    }

    @Test
    fun `a blow that does not get through leaves no mark`() {
        val id = creature()
        assertTrue(strike(id, marks = false))
        assertNull(world.getComponent(id, ScarComponent::class))
    }

    @Test
    fun `the oldest mark gives way to a new one`() {
        val id = creature()
        repeat(ScarComponent.MOST + 3) { strike(id, y = 52f + it) }
        assertEquals(ScarComponent.MOST, world.getComponent(id, ScarComponent::class)?.count)
    }

    @Test
    fun `something with no sprite is not struck`() {
        assertFalse(strike(world.createEntity()))
    }

    /** What is drawn is knocked back and settles; the box a shot has to hit never moves. */
    @Test
    fun `a knock moves the picture and not the box and settles`() {
        val id = creature()
        val transform = world.getComponent(id, TransformComponent::class)!!
        transform.knock(3f, 0f)
        assertEquals(3f, transform.drawOffsetX(1f))
        assertEquals(100f, transform.rect.left)
        repeat(12) { transform.remember() }
        assertEquals(0f, transform.drawOffsetX(1f))
    }

    @Test
    fun `a shockwave is gone once it has run out`() {
        world.addSystem(ShockwaveSystem())
        val id = creature()
        world.addComponent(id, ShockwaveComponent(color, reach = 40f, seconds = 0.1f))
        world.update(0.05f, null)
        assertTrue(world.hasComponent(id, ShockwaveComponent::class))
        world.update(0.06f, null)
        assertTrue(world.query(ShockwaveComponent::class).isEmpty())
    }
}
