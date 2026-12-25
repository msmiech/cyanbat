package at.smiech.engine.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [smoothstep], which eases whatever slides, fades or swells in the game. */
class EasingTest {

    @Test
    fun `it starts at nothing and ends at one with the middle halfway`() {
        assertEquals(0f, smoothstep(0f))
        assertEquals(0.5f, smoothstep(0.5f))
        assertEquals(1f, smoothstep(1f))
    }

    @Test
    fun `it holds still past either end`() {
        assertEquals(0f, smoothstep(-3f))
        assertEquals(1f, smoothstep(7f))
    }

    @Test
    fun `it never goes back and is gentle at both ends`() {
        val steps = List(101) { smoothstep(it / 100f) }

        assertTrue(steps.zipWithNext().all { (from, to) -> to >= from })
        assertTrue(steps[1] < 0.01f, "starts at a run: ${steps[1]}")
        assertTrue(steps[99] > 0.99f, "stops dead: ${steps[99]}")
    }
}
