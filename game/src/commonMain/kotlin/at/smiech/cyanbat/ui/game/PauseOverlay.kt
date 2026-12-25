package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.pause_quit
import at.smiech.cyanbat.resources.pause_quit_button
import at.smiech.cyanbat.resources.pause_resume
import at.smiech.cyanbat.resources.pause_title
import at.smiech.cyanbat.resources.prompt_resume
import at.smiech.cyanbat.util.QUIT_BUTTON_HEIGHT
import at.smiech.cyanbat.util.QUIT_BUTTON_SLOP
import at.smiech.cyanbat.util.QUIT_BUTTON_TOP
import at.smiech.cyanbat.util.QUIT_BUTTON_WIDTH
import at.smiech.engine.EngineColors
import at.smiech.engine.InputMethod

/** The pause overlay: the run dimmed, and how to resume or quit. */
internal class PauseOverlay(frameWidth: Int) {
    /** The left edge of the Quit button, which is centered on the frame. */
    private val quitLeft = (frameWidth - QUIT_BUTTON_WIDTH) / 2

    /** Whether a tap at ([x], [y]) lands on the Quit button, or near enough. */
    fun isOnQuit(x: Int, y: Int): Boolean =
        x >= quitLeft - QUIT_BUTTON_SLOP &&
                x < quitLeft + QUIT_BUTTON_WIDTH + QUIT_BUTTON_SLOP &&
                y >= QUIT_BUTTON_TOP - QUIT_BUTTON_SLOP &&
                y < QUIT_BUTTON_TOP + QUIT_BUTTON_HEIGHT + QUIT_BUTTON_SLOP

    /**
     * Draws it for a player on [method]. With a keyboard or a controller, the ways on are its
     * buttons, drawn. Touched, they are said, and with [quitButton], where there is no Back to quit
     * with, quitting is a button, drawn as a power-up card is, as something to press.
     */
    fun draw(pen: OverlayPen, method: InputMethod, quitButton: Boolean) {
        val text = pen.text
        pen.dim()
        pen.drawCentered(text[Res.string.pause_title], 160, 30, EngineColors.CYAN)
        if (method != InputMethod.TOUCH) {
            pen.drawPrompt(method, PromptAction.RESUME, text[Res.string.prompt_resume], 195)
            pen.drawPrompt(method, PromptAction.BACK, text[Res.string.pause_quit_button], 219)
            return
        }
        pen.drawCentered(text[Res.string.pause_resume], 195, 15, EngineColors.WHITE)
        if (!quitButton) {
            pen.drawCentered(text[Res.string.pause_quit], 217, 15, EngineColors.WHITE)
            return
        }
        val g = pen.g
        g.drawRect(quitLeft, QUIT_BUTTON_TOP, QUIT_BUTTON_WIDTH, QUIT_BUTTON_HEIGHT, PANEL_FILL)
        g.drawRect(quitLeft, QUIT_BUTTON_TOP, QUIT_BUTTON_WIDTH, 2, EngineColors.CYAN)
        val label = text[Res.string.pause_quit_button]
        pen.drawCentered(label, QUIT_BUTTON_TOP + 21, 15, EngineColors.WHITE)
    }
}
