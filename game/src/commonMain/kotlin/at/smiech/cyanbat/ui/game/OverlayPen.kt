package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resource.GameText
import at.smiech.cyanbat.util.PAUSE_DIM
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.InputMethod

/** A panel to press on an overlay: dark enough to read white text on, over a dimmed run. */
internal const val PANEL_FILL = 0xE6101820.toInt()

/**
 * What the run's overlays and its HUD are drawn with: the host's graphics, the player's language,
 * and the lines all of them share.
 */
internal class OverlayPen(
    val g: Graphics,
    val text: GameText,
    val frameWidth: Int,
    val frameHeight: Int,
) {
    private val prompts = ButtonPrompts(g)

    /** Dims the run, for an overlay to be read over it. */
    fun dim() {
        g.drawRect(0, 0, frameWidth, frameHeight, PAUSE_DIM)
    }

    /** The x that centers [line] at [fontSize] on the frame. */
    fun centeredX(line: String, fontSize: Int): Int =
        (frameWidth - g.measureString(line, fontSize)) / 2

    /**
     * Draws [line] centered across the frame by its measured width, as every overlay line is: the
     * platforms' faces disagree on widths, so no fixed x is centered in all of them.
     */
    fun drawCentered(line: String, y: Int, fontSize: Int, color: Int) {
        g.drawString(line, centeredX(line, fontSize), y, fontSize, color)
    }

    /** The same outlined, for a line that lands over the run itself, whatever is in it. */
    fun drawCenteredOutlined(line: String, y: Int, fontSize: Int, color: Int) {
        g.drawOutlinedString(line, centeredX(line, fontSize), y, fontSize, color)
    }

    /** One prompt, [action]'s buttons for [method] and then [label], centered on [baseline]. */
    fun drawPrompt(method: InputMethod, action: PromptAction, label: String, baseline: Int) {
        drawPrompts(method, listOf(Prompt(action, label)), baseline)
    }

    /** [row]'s prompts side by side, centered on [baseline]. */
    fun drawPrompts(method: InputMethod, row: List<Prompt>, baseline: Int) {
        prompts.drawCentered(method, row, frameWidth / 2, baseline, 15, EngineColors.WHITE)
    }
}
