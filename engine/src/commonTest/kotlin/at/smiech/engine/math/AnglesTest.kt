package at.smiech.engine.math

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

/** The angle conversions and the turn sprites are drawn at. */
class AnglesTest {

    @Test
    fun `radians and degrees convert back and forth`() {
        assertEquals(180f, PI.toFloat() * DEGREES_PER_RADIAN, 1e-4f)
        assertEquals(TWO_PI, 360f * RADIANS_PER_DEGREE, 1e-5f)
    }

    @Test
    fun `a turn within half a circle is left alone`() {
        for (degrees in listOf(-179f, -90f, 0f, 45f, 180f)) {
            assertEquals(degrees, normalizedDegrees(degrees))
        }
    }

    @Test
    fun `a longer turn comes round to the same heading`() {
        assertEquals(-170f, normalizedDegrees(190f))
        assertEquals(170f, normalizedDegrees(-190f))
        assertEquals(0f, normalizedDegrees(-360f), 0f)
        assertEquals(10f, normalizedDegrees(730f))
    }

    /** Half a turn is one heading, so it has one name whichever way it was reached. */
    @Test
    fun `half a turn is always positive`() {
        assertEquals(180f, normalizedDegrees(-180f))
        assertEquals(180f, normalizedDegrees(540f))
    }
}
