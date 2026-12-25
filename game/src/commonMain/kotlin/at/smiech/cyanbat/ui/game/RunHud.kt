package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.hud_boss
import at.smiech.cyanbat.resources.hud_level
import at.smiech.cyanbat.resources.hud_wave
import at.smiech.cyanbat.resources.hud_wave_endless
import at.smiech.cyanbat.resources.score
import at.smiech.cyanbat.util.STAGE_TIMER_FONT_SIZE
import at.smiech.cyanbat.util.XP_BAR_HEIGHT
import at.smiech.engine.EngineColors
import kotlin.math.roundToInt

/**
 * The run's readouts, along the top of the frame. Health is not among them, since it rides under
 * the bat, where the player looks; nor the highscore, a record for between runs that the end
 * screens and the stage select show.
 *
 * Every line is outlined, since cyan all but vanishes against the desert's bleached noon sky, and
 * stalactites and the bat pass behind the timer.
 */
internal class RunHud {
    private val scoreLine = Readout()
    private val waveLine = Readout()
    private val levelLine = Readout()
    private val timeLine = Readout()

    /**
     * The score, the wave and the level in the corners, and the experience bar over them.
     *
     * @param wave the wave the player is in, from one, where the code indexes them from zero; or
     *   [BOSS_WAVE] once the boss is here.
     * @param lastWave the last of them, the boss's; or [NO_LAST_WAVE] where they never end.
     * @param level the bat's, and [experience] how far it is into it, 0..1.
     */
    fun drawStats(
        pen: OverlayPen,
        score: Int,
        wave: Int,
        lastWave: Int,
        level: Int,
        experience: Float,
    ) {
        val g = pen.g
        val text = pen.text
        val total = scoreLine.of(score) { text.format(Res.string.score, score) }
        g.drawOutlinedString(total, 5, 20, 15, EngineColors.CYAN)
        // How far into the stage the player is, and so how close the boss is.
        val waves = waveLine.of(wave * WAVE_PLACE + lastWave) {
            when {
                wave == BOSS_WAVE -> text[Res.string.hud_boss]
                lastWave == NO_LAST_WAVE -> text.format(Res.string.hud_wave_endless, wave)
                else -> text.format(Res.string.hud_wave, wave, lastWave)
            }
        }
        g.drawOutlinedString(waves, 5, 40, 15, EngineColors.CYAN)
        // The bat's level, top right where the experience bar fills toward, 5 px in like the left
        // column and right-aligned by its measured width.
        val reached = levelLine.of(level) { text.format(Res.string.hud_level, level) }
        val left = pen.frameWidth - 5 - g.measureString(reached, 15)
        g.drawOutlinedString(reached, left, 20, 15, EngineColors.YELLOW)
        drawExperienceBar(pen, experience)
    }

    /**
     * The experience bar, along the top edge, a strip nothing else uses: read out of the corner of
     * the eye, it says how close the next pick is without asking to be looked at.
     */
    private fun drawExperienceBar(pen: OverlayPen, experience: Float) {
        val filled = (pen.frameWidth * experience).roundToInt()
        pen.g.drawRect(0, 0, pen.frameWidth, XP_BAR_HEIGHT, XP_BAR_EMPTY)
        if (filled > 0) pen.g.drawRect(0, 0, filled, XP_BAR_HEIGHT, EngineColors.CYAN)
    }

    /**
     * The stage timer, top center, at [seconds] of the stage clock, in minutes and seconds.
     *
     * White, so it does not run into the cyan bar above. Every digit has the same advance in the
     * faces it is drawn in, so centering it by measured width does not jitter.
     */
    fun drawTimer(pen: OverlayPen, seconds: Float) {
        val time = timeLine.of(seconds.toInt()) { formatStageTime(seconds) }
        pen.drawCenteredOutlined(time, 20, STAGE_TIMER_FONT_SIZE, EngineColors.WHITE)
    }

    companion object {
        /** In place of the wave, once the boss is here. */
        const val BOSS_WAVE = 0

        /** In place of the last wave, on the endless stage. */
        const val NO_LAST_WAVE = 0

        /** Keeps the wave and the last wave apart in one key: no stage has this many. */
        private const val WAVE_PLACE = 1000

        /** The unfilled part of the experience bar. */
        private const val XP_BAR_EMPTY = 0x80000000.toInt()
    }
}

/**
 * One line of the HUD, put into words again only when what it says changes: the HUD is drawn every
 * frame and its lines change now and then, and filling in a translated line costs far more than
 * keeping the last one.
 */
private class Readout {
    private var said = 0
    private var line: String? = null

    /** The line that says [value], made by [words] if it is not the value it last said. */
    inline fun of(value: Int, words: () -> String): String {
        val kept = line
        if (kept != null && value == said) return kept
        said = value
        return words().also { line = it }
    }
}
