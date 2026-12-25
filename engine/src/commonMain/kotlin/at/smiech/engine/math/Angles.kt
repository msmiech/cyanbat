package at.smiech.engine.math

import kotlin.math.PI

/** A whole turn, in radians. */
const val TWO_PI: Float = (2.0 * PI).toFloat()

/** Turns radians into the degrees sprites are rotated by. */
const val DEGREES_PER_RADIAN: Float = 57.29578f

/** Turns the degrees sprites are rotated by into radians. */
const val RADIANS_PER_DEGREE: Float = 0.017453292f

/**
 * [degrees] into -180..180, so left-facing artwork flying left sits at zero like an unturned sprite
 * rather than at a full turn.
 */
fun normalizedDegrees(degrees: Float): Float {
    var turned = degrees % 360f
    if (turned > 180f) turned -= 360f
    if (turned <= -180f) turned += 360f
    return turned
}
