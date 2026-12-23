package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.util.SHAKE_PIXELS
import at.smiech.cyanbat.util.SHAKE_SETTLE_PER_SECOND
import at.smiech.cyanbat.util.SHAKE_SWINGS_PER_SECOND
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How a heavy blow jolts the picture: the run's frame thrown a few whole pixels about and settling,
 * harder for a boss going up than for a rock. The HUD over it stays where it is, and nothing in the
 * run is moved, so a shot aimed through a shake still goes where it was aimed.
 *
 * On the run's ticks, so a pause holds it still.
 */
class CameraShake {
    /** How shaken the picture is, 0..1. */
    var strength = 0f
        private set

    private var clock = 0f

    /** How far to draw the run off its place now, in whole frame pixels. */
    val x: Int get() = offset(SHAKE_SWINGS_PER_SECOND, 0f)
    val y: Int get() = offset(SHAKE_SWINGS_PER_SECOND * 1.37f, 1.9f)

    /**
     * Jolts the picture by [strength]. Blows in quick succession do not add up past the hardest of
     * them, or a screen full of kills would never stand still.
     */
    fun jolt(strength: Float) {
        this.strength = maxOf(this.strength, strength.coerceIn(0f, 1f))
    }

    /** One tick of settling. */
    fun update(deltaTime: Float) {
        if (strength <= 0f) return
        clock += deltaTime
        strength = (strength - SHAKE_SETTLE_PER_SECOND * deltaTime).coerceAtLeast(0f)
    }

    private fun offset(swings: Float, phase: Float): Int =
        (SHAKE_PIXELS * strength * strength * sin(TWO_PI * swings * clock + phase)).roundToInt()

    private companion object {
        const val TWO_PI = (2.0 * PI).toFloat()
    }
}
