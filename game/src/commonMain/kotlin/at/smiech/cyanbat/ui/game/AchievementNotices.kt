package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.Achievement
import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.achievement_notice
import at.smiech.cyanbat.util.ACHIEVEMENT_NOTICE_FONT_SIZE
import at.smiech.cyanbat.util.ACHIEVEMENT_NOTICE_SECONDS
import at.smiech.cyanbat.util.ACHIEVEMENT_NOTICE_Y
import at.smiech.engine.EngineColors

/**
 * Names each achievement just earned along the bottom of the frame, where nothing else is drawn,
 * for [ACHIEVEMENT_NOTICE_SECONDS]; several earned at once are named one after another.
 */
internal class AchievementNotices {
    /** The achievements still to be named, the first one now, and how long it has been up. */
    private val waiting = ArrayDeque<Achievement>()
    private var seconds = 0f

    /** Has [achievements] named after whatever is waiting. */
    fun add(achievements: List<Achievement>) {
        waiting.addAll(achievements)
    }

    /** Draws the one whose turn it is, [deltaTime] further on: none while the run is paused. */
    fun draw(pen: OverlayPen, deltaTime: Float) {
        if (waiting.isEmpty()) return
        seconds += deltaTime
        if (seconds >= ACHIEVEMENT_NOTICE_SECONDS) {
            waiting.removeFirst()
            seconds = 0f
        }
        val achievement = waiting.firstOrNull() ?: return
        pen.drawCenteredOutlined(
            pen.text.format(Res.string.achievement_notice, pen.text[achievement.title]),
            ACHIEVEMENT_NOTICE_Y,
            ACHIEVEMENT_NOTICE_FONT_SIZE,
            EngineColors.YELLOW,
        )
    }
}
