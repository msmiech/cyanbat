package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.ecs.FrostSystem
import at.smiech.cyanbat.ecs.OrbComponent
import at.smiech.cyanbat.ecs.OrbitSystem
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.ORB_RADIUS
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.engine.Graphics
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The tails of the orbs and the ice on the frozen, painted once and kept, as they are drawn. */
class OrbTailAndIceTest {
    private val game = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT)
    private val world = World()

    /** Where in the frame [system] draws, as column to row. */
    private fun drawnBy(system: GameSystem): List<Pair<Int, Int>> {
        game.graphics.clear(BLACK)
        system.draw(world, game.graphics)
        return game.capture().withIndex()
            .filter { it.value and 0xFFFFFF != 0 }
            .map { it.index % FRAME_BUFFER_WIDTH to it.index / FRAME_BUFFER_WIDTH }
    }

    /** Clockwise from the right the orb swings down, so its tail is above it there, and so round. */
    @Test
    fun `a tail lies on the ring behind its orb, all the way round`() {
        val bat = Rect.fromLTWH(300f, 160f, 45f, 40f)
        val orbit = OrbitSystem { bat }
        world.addSystem(orbit)
        val orb = world.createEntity()
        world.addComponent(orb, TransformComponent(Rect.fromLTWH(0f, 0f, 14f, 14f)))

        for (quarter in 0 until 4) {
            val swing = OrbComponent(quarter * PI.toFloat() / 2f)
            world.addComponent(orb, swing)
            world.update(TICK_INITIAL, null)
            val at = world.getComponent(orb, TransformComponent::class)!!.rect

            val tail = drawnBy(orbit.tails)

            assertTrue(tail.size > 50, "there is hardly a tail in quarter $quarter")
            for ((x, y) in tail) {
                val out = hypot(x + 0.5f - bat.centerX, y + 0.5f - bat.centerY)
                assertTrue(abs(out - ORB_RADIUS) < 8f, "$x, $y is off the ring by $out")
            }
            val behindX = tail.map { it.first }.average() - at.centerX
            val behindY = tail.map { it.second }.average() - at.centerY
            val along = behindX * swing.velocityX + behindY * swing.velocityY
            assertTrue(along < 0f, "the tail runs ahead of its orb in quarter $quarter")
        }
    }

    @Test
    fun `ice stands on what is frozen until it thaws`() {
        val frost = FrostSystem { }
        world.addSystem(frost)
        val enemy = world.createEntity()
        val box = Rect.fromLTWH(300f, 160f, 30f, 24f)
        world.addComponent(enemy, TransformComponent(box))
        assertEquals(0, drawnBy(frost.ice).size)

        FrostSystem.freeze(world, enemy, seconds = 1f)
        repeat(20) { world.update(TICK_INITIAL, null) }
        val ice = drawnBy(frost.ice)

        assertTrue(ice.size > 50, "there is hardly any ice")
        val around = world.getComponent(enemy, TransformComponent::class)!!.rect.inflate(18f)
        for ((x, y) in ice) {
            assertTrue(
                x + 0.5f in around.left..around.right && y + 0.5f in around.top..around.bottom,
                "ice at $x, $y is nowhere near it"
            )
        }

        repeat(60) { world.update(TICK_INITIAL, null) }
        assertEquals(0, drawnBy(frost.ice).size, "the ice outlasted the freeze")
    }

    /**
     * Painting is what is slow, so a picture once painted is kept: flown about at places no two of
     * which round the same, the orbs have all their tails after a turn and paint none in the next.
     */
    @Test
    fun `the tails are painted once and kept`() {
        var bat = Rect.fromLTWH(300f, 160f, 45f, 40f)
        val orbit = OrbitSystem { bat }
        world.addSystem(orbit)
        repeat(3) {
            val orb = world.createEntity()
            world.addComponent(orb, TransformComponent(Rect.fromLTWH(0f, 0f, 14f, 14f)))
            world.addComponent(orb, OrbComponent(it * 2f * PI.toFloat() / 3f))
        }
        val painter = CountingGraphics(game.graphics)
        fun fly(ticks: Int) = repeat(ticks) {
            bat = bat.offset(0.137f, 0.071f)
            world.update(TICK_INITIAL, null)
            orbit.tails.draw(world, painter)
        }

        fly(ticks = 800)
        val painted = painter.painted
        fly(ticks = 100)

        assertTrue(painted in 1..128, "$painted pictures were painted")
        assertTrue(painter.painted - painted < 10, "they are still being painted")
    }

    /** Draws as [to] does, and counts the pictures it is asked to make. */
    private class CountingGraphics(private val to: Graphics) : Graphics by to {
        var painted = 0
            private set

        override fun newPixmap(width: Int, height: Int, pixels: IntArray): Pixmap {
            painted++
            return to.newPixmap(width, height, pixels)
        }
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
    }
}
