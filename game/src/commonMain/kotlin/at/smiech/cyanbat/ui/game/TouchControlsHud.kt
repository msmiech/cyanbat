package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.util.PAUSE_BUTTON_FILL
import at.smiech.cyanbat.util.PAUSE_BUTTON_RADIUS
import at.smiech.cyanbat.util.PAUSE_BUTTON_SIGN_COLOR
import at.smiech.cyanbat.util.PAUSE_BUTTON_X
import at.smiech.cyanbat.util.PAUSE_BUTTON_Y
import at.smiech.cyanbat.util.STICK_BASE_COLOR
import at.smiech.cyanbat.util.STICK_KNOB_HELD_COLOR
import at.smiech.cyanbat.util.STICK_KNOB_RADIUS
import at.smiech.cyanbat.util.STICK_RIM_COLOR
import at.smiech.cyanbat.util.STICK_RIM_HELD_COLOR
import at.smiech.cyanbat.util.STICK_SHADOW_COLOR
import at.smiech.engine.Graphics
import at.smiech.engine.VirtualStick
import kotlin.math.roundToInt

/**
 * [stick], while a thumb holds it: a dark disc ringed in light round where the thumb went down, as
 * wide as the player's sensitivity makes it, and the knob where the thumb is now. See-through,
 * since the bat flies under it, and cool, as everything of the player's is. Nothing at all while no
 * thumb is down, so it is never in the way.
 *
 * The disc is ringed in dark as well as light, so it reads on the desert's pale noon sky and in the
 * cave's dark alike.
 */
internal fun Graphics.drawStick(stick: VirtualStick) {
    if (!stick.held) return
    val radius = stick.radius.roundToInt()
    disc(stick.centerX, stick.centerY, radius, STICK_BASE_COLOR, STICK_SHADOW_COLOR)
    disc(stick.centerX, stick.centerY, radius - 1, null, STICK_RIM_HELD_COLOR)
    disc(stick.knobX, stick.knobY, STICK_KNOB_RADIUS, STICK_KNOB_HELD_COLOR, STICK_RIM_HELD_COLOR)
}

/**
 * The pause button, where there is no Back to pause with: a dark disc ringed as the stick is, with
 * the pause sign on it, cyan while a finger is on it ([held]).
 */
internal fun Graphics.drawPauseButton(held: Boolean) {
    val x = PAUSE_BUTTON_X.toFloat()
    val y = PAUSE_BUTTON_Y.toFloat()
    val rim = if (held) STICK_RIM_HELD_COLOR else STICK_RIM_COLOR
    val sign = if (held) STICK_KNOB_HELD_COLOR else PAUSE_BUTTON_SIGN_COLOR
    disc(x, y, PAUSE_BUTTON_RADIUS, PAUSE_BUTTON_FILL, STICK_SHADOW_COLOR)
    disc(x, y, PAUSE_BUTTON_RADIUS - 1, null, rim)
    // Two bars, 3 by 9 pixels, 3 apart, square on the disc's center pixel.
    drawRect(PAUSE_BUTTON_X - 4, PAUSE_BUTTON_Y - 4, 3, 9, sign)
    drawRect(PAUSE_BUTTON_X + 2, PAUSE_BUTTON_Y - 4, 3, 9, sign)
}

/**
 * A disc of [radius] whole frame pixels round ([x], [y]), filled with [fill] if there is one and
 * ringed with [rim]. An odd number of pixels across, so it sits square on its center pixel.
 */
private fun Graphics.disc(x: Float, y: Float, radius: Int, fill: Int?, rim: Int) {
    val left = x.roundToInt() - radius
    val top = y.roundToInt() - radius
    val size = radius * 2 + 1
    if (fill != null) drawOval(left, top, size, size, fill)
    drawOvalOutline(left, top, size, size, rim)
}
