package at.smiech.engine.ecs

import at.smiech.engine.FakeGraphics
import at.smiech.engine.Pixmap
import at.smiech.engine.cutUp
import at.smiech.engine.math.Rect
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A solid block of art with its pixels to read. */
internal class SolidArt(
    override val width: Int,
    override val height: Int,
    private val color: Int = 0xFF808080.toInt()
) : Pixmap {
    override fun dispose() = Unit
    override fun readPixels(
        buffer: IntArray,
        x: Int,
        y: Int,
        width: Int,
        height: Int
    ): Boolean {
        buffer.fill(color, 0, width * height)
        return true
    }
}

private const val TICK = 0.019f
private const val GROUND = 300f
private const val GRAY = 0xFF808080.toInt()
private const val RED = 0xFFC02030.toInt()

/** How [DebrisSystem]'s pieces fly, land and go. */
class DebrisSystemTest {
    private val stone = DebrisMatter(gravity = 500f, drag = 0.3f, bounce = 0.3f, seconds = 3f)
    private val blood =
        DebrisMatter(gravity = 500f, drag = 0.3f, bounce = 0f, seconds = 3f, liquid = true)
    private val debris = DebrisSystem(640, 360, drift = -50f, random = Random(1)).apply {
        groundTop = GROUND
        groundBottom = GROUND
    }
    private val landings = mutableListOf<Pair<Float, Float>>()
    private val world = World().apply { addSystem(debris) }

    private fun fly(seconds: Float) = repeat((seconds / TICK).toInt()) { world.update(TICK, null) }

    private fun drop(x: Float = 320f, y: Float = 100f) =
        debris.throwBit(stone, x, y, 0f, 0f, 4f, 0xFF808080.toInt())

    @Test
    fun `a stone comes down on the ground and lies there until its time is up`() {
        debris.onLanded = Landing { _, x, y, _, _, _ -> landings += x to y; false }
        drop()
        fly(2f)
        assertTrue(landings.isNotEmpty(), "it never landed")
        assertTrue(landings.all { it.second == GROUND }, "it landed off the ground: $landings")
        assertEquals(1, debris.count)
        fly(2f)
        assertEquals(0, debris.count, "it outlived its time")
    }

    /** Bouncing lower each time, and coming to rest rather than trembling on the spot. */
    @Test
    fun `a stone bounces lower each time and stops`() {
        val speeds = mutableListOf<Float>()
        debris.onLanded = Landing { _, _, _, speed, _, _ -> speeds += speed; false }
        drop()
        fly(2f)
        val settled = speeds.size
        assertEquals(speeds.sortedDescending(), speeds)
        fly(0.2f)
        assertEquals(settled, speeds.size, "it is still bouncing")
    }

    @Test
    fun `water swallows what falls into it`() {
        debris.onLanded = Landing { _, _, _, _, _, _ -> true }
        drop()
        fly(1.5f)
        assertEquals(0, debris.count)
    }

    /** Rubble lies on the rock it fell on, above the ground, and falls on once that is gone. */
    @Test
    fun `a stone lands on an obstacle under it`() {
        val rock = world.createEntity()
        world.addComponent(rock, TransformComponent(Rect.fromLTWH(200f, 220f, 200f, 100f)))
        world.addComponent(rock, SpriteComponent(SolidArt(200, 100)))
        world.addComponent(rock, CollisionComponent(0f, CollisionGroup.OBSTACLE))
        debris.onLanded = Landing { _, x, y, _, _, _ -> landings += x to y; false }
        drop()
        fly(1.2f)
        assertTrue(landings.isEmpty(), "it fell through the rock")
        world.removeEntity(rock)
        fly(1f)
        assertTrue(landings.isNotEmpty(), "it hung in the air where the rock was")
    }

    @Test
    fun `a blast throws up what lies about it and leaves the rest`() {
        var landed = 0
        debris.onLanded = Landing { _, _, _, _, _, _ -> landed++; false }
        drop(x = 300f, y = 290f)
        drop(x = 600f, y = 290f)
        fly(0.8f)
        landed = 0
        // Where the first has drifted to.
        debris.blast(260f, 296f, 60f, 300f)
        fly(1f)
        assertTrue(landed > 0, "nothing was thrown up")
        assertEquals(2, debris.count)
    }

    /** However much is thrown, the oldest gives way rather than the arrays running out. */
    @Test
    fun `there is never more than there is room for`() {
        repeat(DebrisSystem.CAPACITY * 2) { drop() }
        assertEquals(DebrisSystem.CAPACITY, debris.count)
        fly(5f)
        assertEquals(0, debris.count)
    }

    /** A plank thrown up on end does not stand there: it comes down on its long side. */
    @Test
    fun `a piece of the art comes to rest lying down`() {
        val plank = cutUp(IntArray(4 * 20) { GRAY }, 4, 20, listOf(intArrayOf(1, 2, 1, 18)))[0]!!
        debris.throwFragment(stone, plank, 320f, 200f, 0f, 0f, scale = 1f, degrees = 0f, spin = 40f)
        fly(2f)
        val drawn = RecordingBlits()
        debris.draw(world, drawn)
        val (_, top, width, height) = drawn.blits.single()
        assertTrue(width > height, "it stands $width wide and $height tall")
        assertEquals(GROUND.toInt(), top + height - 1, "it is not lying on the ground")
    }

    @Test
    fun `a drop lands as a stain wider than itself and dries up`() {
        debris.throwBit(blood, 320f, 200f, 0f, 0f, 3f, RED)
        fly(1f)
        val stained = RecordingBlits().also { debris.draw(world, it) }
        val stain = stained.rects.first()
        assertTrue(stain.width > 3, "a stain ${stain.width} wide")
        assertEquals(1, stain.height)
        assertEquals(GROUND.toInt(), stain.top)
        fly(4f)
        assertEquals(0, debris.count)
    }

    /** Blasts throw stains up again, and each landing used to spread them wider than the last. */
    @Test
    fun `a stain thrown up again and again is never more than one drop`() {
        debris.throwBit(blood, 320f, 290f, 0f, 0f, 3f, RED)
        fly(0.3f)
        val first = RecordingBlits().also { debris.draw(world, it) }.rects.maxOf { it.width }
        repeat(4) {
            debris.blast(300f, 296f, 200f, 90f)
            repeat(20) {
                world.update(TICK, null)
                val drawn = RecordingBlits().also { debris.draw(world, it) }.rects
                val widest = drawn.maxOfOrNull { it.width } ?: 0
                val tallest = drawn.maxOfOrNull { it.height } ?: 0
                assertTrue(widest <= first, "$widest wide, from a stain of $first")
                assertTrue(tallest <= 3, "$tallest tall, from a drop of 3")
            }
        }
    }

    @Test
    fun `a wet piece drips as it falls and a dry one does not`() {
        val lump = cutUp(IntArray(8 * 8) { GRAY }, 8, 8, listOf(intArrayOf(4, 4)))[0]!!
        debris.throwFragment(stone, lump, 320f, 100f, 0f, 0f, scale = 1f, degrees = 0f, spin = 0f)
        fly(0.5f)
        assertEquals(1, debris.count)
        debris.throwFragment(
            stone, lump, 320f, 100f, 0f, 0f, scale = 1f, degrees = 0f, spin = 0f,
            drip = blood, dripColor = RED
        )
        fly(0.5f)
        assertTrue(debris.count > 3, "${debris.count} pieces, the two that were thrown included")
    }
}

/** Writes down where every sprite and rectangle was drawn. */
private class RecordingBlits : FakeGraphics() {
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    val blits = mutableListOf<Box>()
    val rects = mutableListOf<Box>()

    override fun drawRect(x: Int, y: Int, width: Int, height: Int, color: Int) {
        rects += Box(x, y, width, height)
    }

    override fun drawPixmap(
        pixmap: Pixmap,
        x: Int,
        y: Int,
        srcX: Int,
        srcY: Int,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int
    ) {
        blits += Box(x, y, dstWidth, dstHeight)
    }
}
