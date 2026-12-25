package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.ecs.ChargedWakeSystem
import at.smiech.cyanbat.service.EntityFactory
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.cyanbat.util.WAKE_HARMLESS_FROM
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.TrailComponent
import at.smiech.engine.ecs.World
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lightning Charged Trail runs through the bat's wake, as it reaches the screen. */
class ChargedWakeTest {
    private val game = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT)
    private val world = World()
    private val factory = EntityFactory(world)

    /** A wake of ten segments laid from the left, the first [spent] of them past shocking. */
    private fun wake(charged: Boolean, spent: Int = 0): List<EntityId> = (0 until 10).map { i ->
        val id = factory.createTrail(100f + i * 8f, 150f, 8f, 10f, seconds = 1f, charged = charged)
        if (i < spent) {
            world.getComponent(id, TrailComponent::class)!!.elapsed = WAKE_HARMLESS_FROM
        }
        id
    }

    /** The columns of the frame the lightning is drawn in. */
    private fun columnsLit(): List<Int> {
        game.graphics.clear(BLACK)
        world.draw(game.graphics)
        return game.capture().withIndex()
            .filter { it.value and 0xFFFFFF != 0 }
            .map { it.index % FRAME_BUFFER_WIDTH }
    }

    @Test
    fun `the lightning stops where the harm does`() {
        world.addSystem(ChargedWakeSystem { 3 })
        wake(charged = true, spent = 5)

        val columns = columnsLit()

        assertTrue(columns.isNotEmpty(), "there is no lightning in a charged wake")
        // The last spent segment's middle is at 136; a fork may lean back a few pixels.
        assertTrue(columns.min() >= 130, "it runs on into the spent wake, to ${columns.min()}")
        assertTrue(columns.max() >= 170, "it does not reach the bat")
    }

    @Test
    fun `an uncharged wake has no lightning`() {
        world.addSystem(ChargedWakeSystem { 0 })
        wake(charged = false)

        assertEquals(0, columnsLit().size)
    }

    /** It runs on the run's clock, so a frame of a held run is the frame before it again. */
    @Test
    fun `the lightning jumps with the run and holds still with it`() {
        world.addSystem(ChargedWakeSystem { 3 })
        wake(charged = true)

        val first = columnsLit()
        assertEquals(first, columnsLit(), "it moved while nothing did")

        repeat(5) { world.update(TICK_INITIAL, null) }
        assertTrue(first != columnsLit(), "it never moves")
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
    }
}
