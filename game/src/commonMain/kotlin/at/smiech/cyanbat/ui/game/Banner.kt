package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.util.BANNER_FONT_SIZE
import at.smiech.cyanbat.util.WAVE_BANNER_SECONDS
import at.smiech.engine.EngineColors

/** The line a wave, a boss or a power-up is announced by, one at a time, and how long it stays. */
class Banner {
    private var line: String? = null
    private var secondsLeft = 0f

    /** The announcement on screen, or null while there is none. */
    val showing: String? get() = line?.takeIf { secondsLeft > 0f }

    /** Puts [text] up over the run for [seconds], replacing whatever was there. */
    fun show(text: String, seconds: Float = WAVE_BANNER_SECONDS) {
        line = text
        secondsLeft = seconds
    }

    /** Counts it down by [deltaTime]. */
    fun update(deltaTime: Float) {
        if (secondsLeft > 0f) secondsLeft -= deltaTime
    }

    /** Takes it down at once. */
    fun clear() {
        secondsLeft = 0f
    }

    /** Draws it, if there is one: outlined, since it lands over anything, and centered. */
    internal fun draw(pen: OverlayPen) {
        val line = showing ?: return
        pen.drawCenteredOutlined(line, pen.frameHeight / 3, BANNER_FONT_SIZE, EngineColors.YELLOW)
    }
}
