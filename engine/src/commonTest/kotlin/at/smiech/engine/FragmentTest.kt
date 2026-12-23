package at.smiech.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val RED = 0xFFC03030.toInt()
private const val TAN = 0xFFE0C090.toInt()
private const val DARK = 0xFF100808.toInt()
private const val GREEN = 0xFF60C040.toInt()

/** What [cutUp] makes of a picture, and what its pieces look like turned. */
class FragmentTest {

    /** A red body with a tan wing over it, 12 by 12, the wing's edge stepping across the frame. */
    private val creature = IntArray(12 * 12) {
        val x = it % 12
        val y = it / 12
        if (y < 4 + x / 3) TAN else RED
    }

    /** The point of it all: the cut runs along the wing, not halfway between the two lines. */
    @Test
    fun `a cut follows the edge between two colors`() {
        val lines = listOf(intArrayOf(1, 1, 10, 4), intArrayOf(1, 7, 10, 10))
        val (wing, body) = cutUp(creature, 12, 12, lines)
        assertEquals(setOf(TAN), assertNotNull(wing).colors())
        assertEquals(setOf(RED), assertNotNull(body).colors())
    }

    @Test
    fun `every solid pixel goes to exactly one piece`() {
        val holed = creature.copyOf().also { for (x in 3..8) it[7 * 12 + x] = 0 }
        val pieces = cutUp(
            holed,
            12,
            12,
            listOf(intArrayOf(1, 1), intArrayOf(10, 2), intArrayOf(2, 10, 9, 10))
        )
        assertEquals(12 * 12 - 6, pieces.sumOf { assertNotNull(it).solid })
    }

    /** A part hidden in this frame, or drawn elsewhere in it, leaves a gap in the list. */
    @Test
    fun `a section with nothing of the art near it is no piece`() {
        val half = IntArray(12 * 12) { if (it % 12 < 5) RED else 0 }
        val pieces = cutUp(half, 12, 12, listOf(intArrayOf(2, 6), intArrayOf(11, 6), IntArray(0)))
        assertEquals(60, assertNotNull(pieces[0]).solid)
        assertNull(pieces[1])
        assertNull(pieces[2])
    }

    @Test
    fun `only the cut edges are painted and not the outline`() {
        val (left, right) = cutUp(
            IntArray(12 * 12) { RED },
            12,
            12,
            listOf(intArrayOf(1, 6), intArrayOf(10, 6)),
            rim = GREEN
        )
        for (piece in listOf(left, right)) {
            assertNotNull(piece)
            val painted = (0 until piece.height).count { y ->
                (0 until piece.width).any { x -> piece.pixelAt(x, y) == GREEN }
            }
            assertEquals(12, painted, "rows of the cut that were painted")
        }
        val outer = (0 until 12).map { assertNotNull(left).pixelAt(0, it) }
        assertEquals(setOf(RED), outer.toSet(), "the outside of it was painted as well")
    }

    @Test
    fun `a piece turned a quarter is as wide as it was tall`() {
        val bar = IntArray(3 * 8) { if (it < 3) DARK else RED }
        val piece = assertNotNull(cutUp(bar, 3, 8, listOf(intArrayOf(1, 1, 1, 6)))[0])
        val graphics = FakeGraphics()
        val upright = piece.turned(0, graphics)
        val turned = piece.turned(2, graphics)
        assertEquals(4 to 9, upright.width to upright.height)
        assertEquals(9 to 4, turned.width to turned.height)
        // Clockwise, so what was its top is on the right.
        val pixels = IntArray(9 * 4).also { turned.readPixels(it, 0, 0, 9, 4) }
        assertEquals(DARK, pixels[7])
        assertEquals(RED, pixels[0])
        assertTrue(turned === piece.turned(2 - Fragment.TURNS, graphics), "it was made twice")
    }

    private fun Fragment.colors(): Set<Int> =
        (0 until height).flatMap { y -> (0 until width).map { pixelAt(it, y) } }
            .filter { it != 0 }
            .toSet()
}
