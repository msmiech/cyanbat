package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resource.Stage
import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.prompt_continue
import at.smiech.cyanbat.resources.prompt_menu
import at.smiech.cyanbat.resources.prompt_next_stage
import at.smiech.cyanbat.resources.score
import at.smiech.cyanbat.resources.stage_5_name
import at.smiech.cyanbat.resources.stage_complete_continue
import at.smiech.cyanbat.resources.stage_complete_endless
import at.smiech.cyanbat.resources.stage_complete_fresh_start
import at.smiech.cyanbat.resources.stage_complete_menu
import at.smiech.cyanbat.resources.stage_complete_next
import at.smiech.cyanbat.resources.stage_complete_title
import at.smiech.cyanbat.resources.stage_highscore
import at.smiech.engine.EngineColors
import at.smiech.engine.InputMethod

/**
 * Draws the stage complete overlay: the run's total against the stage's highscore, and the way on.
 * Drawn over the stage, so the boss's wreckage is still clearing behind it.
 *
 * @param stage the stage just won, and [next] the one it flies on to, or null after the last.
 * @param highscore the stage's, already raised by this run if it set the record, so the two numbers
 *   then match.
 */
internal fun OverlayPen.drawStageComplete(
    method: InputMethod,
    stage: Stage,
    next: Stage?,
    score: Int,
    highscore: Int,
) {
    dim()
    drawCentered(text[Res.string.stage_complete_title], 140, 30, EngineColors.YELLOW)
    drawCentered(text[stage.name], 170, 15, EngineColors.CYAN)

    val total = text.format(Res.string.score, score)
    val record = text.format(Res.string.stage_highscore, highscore)
    // The two share a left edge and are centered as one block, by the wider, so they do not
    // stagger.
    val width = maxOf(g.measureString(total, 20), g.measureString(record, 15))
    val left = (frameWidth - width) / 2
    g.drawString(total, left, 195, 20, EngineColors.WHITE)
    g.drawString(record, left, 217, 15, EngineColors.CYAN)

    if (method == InputMethod.TOUCH) drawWaysOn(next) else drawWaysOnByButton(method, next)
}

/** The way on and the way out, said, for a player touching the screen. */
private fun OverlayPen.drawWaysOn(next: Stage?) {
    if (next == null) {
        drawCentered(text[Res.string.stage_complete_continue], 247, 15, EngineColors.WHITE)
        return
    }
    val onward = if (next.endless) {
        text[Res.string.stage_complete_endless]
    } else {
        text.format(Res.string.stage_complete_next, next.id)
    }
    drawCentered(onward, 247, 15, EngineColors.WHITE)
    drawCentered(text[Res.string.stage_complete_menu], 269, 15, EngineColors.WHITE)
    drawCentered(text[Res.string.stage_complete_fresh_start], 294, 13, EngineColors.CYAN)
}

/** The same, by the buttons of a keyboard or a controller. */
private fun OverlayPen.drawWaysOnByButton(method: InputMethod, next: Stage?) {
    val onward = when {
        next == null -> text[Res.string.prompt_continue]
        next.endless -> text[Res.string.stage_5_name]
        else -> text.format(Res.string.prompt_next_stage, next.id)
    }
    drawPrompt(method, PromptAction.CONFIRM, onward, 247)
    if (next == null) return
    drawPrompt(method, PromptAction.BACK, text[Res.string.prompt_menu], 271)
    drawCentered(text[Res.string.stage_complete_fresh_start], 296, 13, EngineColors.CYAN)
}
