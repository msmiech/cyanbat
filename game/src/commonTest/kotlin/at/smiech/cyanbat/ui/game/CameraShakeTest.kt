package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.util.SHAKE_PIXELS
import at.smiech.cyanbat.util.TICK_INITIAL
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How far a blow throws the picture, and that it comes back to rest. */
class CameraShakeTest {
    private val shake = CameraShake()

    @Test
    fun `a blow throws the picture a few pixels at most and it settles`() {
        shake.jolt(1f)
        var furthest = 0
        repeat((1f / TICK_INITIAL).toInt()) {
            shake.update(TICK_INITIAL)
            furthest = maxOf(furthest, abs(shake.x), abs(shake.y))
        }
        assertTrue(furthest in 1..SHAKE_PIXELS.toInt(), "thrown $furthest pixels")
        assertEquals(0, shake.x)
        assertEquals(0, shake.y)
        assertEquals(0f, shake.strength)
    }

    /** A screen full of kills shakes it no harder than the hardest of them. */
    @Test
    fun `blows do not add up`() {
        repeat(10) { shake.jolt(0.3f) }
        assertEquals(0.3f, shake.strength)
        shake.jolt(0.1f)
        assertEquals(0.3f, shake.strength)
    }
}
