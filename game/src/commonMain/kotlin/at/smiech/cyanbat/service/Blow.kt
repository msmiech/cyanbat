package at.smiech.cyanbat.service

import at.smiech.cyanbat.util.MOST_FORCE
import at.smiech.cyanbat.util.SHOT_SPEED
import kotlin.math.hypot

/**
 * A blow landing: where, which way, and how hard. What it throws about goes that way, and as far as
 * its [force] carries it; see [Wreckage].
 *
 * @param alongX the way it was going, with [alongY] a length of one, or zero for a blow from nowhere
 *   in particular.
 * @param force its momentum - its weight times its speed - against the bat's plain shot's, which is
 *   1; see [of].
 */
class Blow private constructor(
    val x: Float,
    val y: Float,
    val alongX: Float,
    val alongY: Float,
    val force: Float,
) {
    companion object {
        /** Something going up of itself, with nothing flying into it. */
        val NONE = Blow(0f, 0f, 0f, 0f, 0f)

        /** A blow at ([x], [y]) going ([dirX], [dirY]), of whatever length, at [force]. */
        fun toward(x: Float, y: Float, dirX: Float, dirY: Float, force: Float): Blow {
            val length = hypot(dirX, dirY)
            if (length <= 0f) return Blow(x, y, 0f, 0f, 0f)
            return Blow(x, y, dirX / length, dirY / length, force.coerceIn(0f, MOST_FORCE))
        }

        /**
         * The blow of something of [weight], a plain shot's being 1, meeting its target at
         * ([x], [y]) at ([velocityX], [velocityY]) frame pixels a tick.
         */
        fun of(x: Float, y: Float, velocityX: Float, velocityY: Float, weight: Float): Blow =
            toward(
                x,
                y,
                velocityX,
                velocityY,
                weight * hypot(velocityX, velocityY) / SHOT_SPEED
            )
    }
}
