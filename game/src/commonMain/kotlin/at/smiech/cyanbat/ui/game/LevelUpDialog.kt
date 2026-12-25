package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.progress.PlayerLoadout
import at.smiech.cyanbat.progress.PowerUp
import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.level_up_choose
import at.smiech.cyanbat.resources.level_up_title
import at.smiech.cyanbat.resources.prompt_choose
import at.smiech.cyanbat.resources.prompt_take
import at.smiech.cyanbat.util.POWER_UP_ARMING_SECONDS
import at.smiech.cyanbat.util.POWER_UP_CARD_GAP
import at.smiech.cyanbat.util.POWER_UP_CARD_HEIGHT
import at.smiech.cyanbat.util.POWER_UP_CARD_PADDING
import at.smiech.cyanbat.util.POWER_UP_CARD_TOP
import at.smiech.cyanbat.util.POWER_UP_CARD_WIDTH
import at.smiech.engine.Controls
import at.smiech.engine.EngineColors
import at.smiech.engine.GameButton
import at.smiech.engine.Graphics
import at.smiech.engine.Input.TouchEvent
import at.smiech.engine.InputMethod

/**
 * The level-up dialog: the bat's new level and the cards on offer, one of which the player has to
 * take before the run goes on. It cannot be dismissed without picking: the pick is the reward.
 *
 * It reads the pick and draws itself; what a pick does is the run's.
 */
class LevelUpDialog(private val frameWidth: Int) {
    /** The power-ups on offer, or empty while the run is not waiting on a choice. */
    var offer: List<PowerUp> = emptyList()
        private set

    /** Whether the dialog is up, and so the run held. */
    val isOpen: Boolean get() = offer.isNotEmpty()

    /** Time before the dialog will accept a pick; see [choose]. */
    private var armingTime = 0f

    /**
     * The card the cursor is on, for a keyboard or a controller: moved by the arrows, the d-pad or
     * the stick, and taken by Confirm. It starts on the leftmost, which Confirm took before there
     * was a cursor.
     */
    private var cursor = 0

    /**
     * Which way the stick or the keys leaned as the cursor last moved: -1, 0 or 1. The cursor moves
     * once a lean, so a player still steering as the dialog opens moves it only by leaning again.
     */
    private var lean = 0

    /** Puts [cards] up. */
    fun open(cards: List<PowerUp>, controls: Controls?) {
        offer = cards
        armingTime = POWER_UP_ARMING_SECONDS
        cursor = 0
        lean = leanOf(controls?.moveX ?: 0f)
    }

    /** Takes the dialog down again. */
    fun close() {
        offer = emptyList()
    }

    /**
     * The card picked this frame, or null for none yet: a tap on it, its number key, or Confirm on
     * the card the cursor is on.
     *
     * Armed on a delay, like the pause overlay, so the finger that was steering when it opened does
     * not pick.
     *
     * @param taps those made since the last frame. Read whether or not they can act yet, as the
     *   presses are, so no backlog reaches the run when the dialog closes.
     */
    fun choose(deltaTime: Float, controls: Controls?, taps: List<TouchEvent>): PowerUp? {
        armingTime -= deltaTime

        // CONFIRM takes the card under the cursor, which the arrows, the d-pad and the stick move:
        // a pad has no number keys. Moved while the dialog is still arming, since moving takes
        // nothing.
        val confirmed = controls?.consumePress(GameButton.CONFIRM) == true
        val pressed = GameButton.CHOICES.map { controls?.consumePress(it) == true }
        moveCursor(controls?.moveX ?: 0f)

        if (armingTime > 0f) return null

        val byKey = pressed.indexOfFirst { it }.takeIf { it >= 0 } ?: cursor.takeIf { confirmed }
        val chosen = byKey ?: taps.firstNotNullOfOrNull { cardIndexAt(it.x, it.y) }
        return chosen?.let { offer.getOrNull(it) }
    }

    /** Moves the cursor a card the way [moveX] newly leans, if it does. */
    private fun moveCursor(moveX: Float) {
        val now = leanOf(moveX)
        if (now != 0 && now != lean) {
            cursor = (cursor + now).coerceIn(0, offer.lastIndex.coerceAtLeast(0))
        }
        lean = now
    }

    /** Which way [moveX] leans, -1, 0 or 1, counting only a stick pushed well over. */
    private fun leanOf(moveX: Float): Int = when {
        moveX <= -CURSOR_LEAN -> -1
        moveX >= CURSOR_LEAN -> 1
        else -> 0
    }

    /** Which card covers ([x], [y]) in framebuffer pixels, or null for a tap that missed. */
    private fun cardIndexAt(x: Int, y: Int): Int? {
        if (y < POWER_UP_CARD_TOP || y > POWER_UP_CARD_TOP + POWER_UP_CARD_HEIGHT) return null
        return offer.indices.firstOrNull { index ->
            val left = cardLeft(index)
            x >= left && x <= left + POWER_UP_CARD_WIDTH
        }
    }

    /** The left edge of card [index], with the row of them centered on the framebuffer. */
    private fun cardLeft(index: Int): Int {
        val stride = POWER_UP_CARD_WIDTH + POWER_UP_CARD_GAP
        val rowWidth = offer.size * stride - POWER_UP_CARD_GAP
        return (frameWidth - rowWidth) / 2 + index * stride
    }

    /**
     * Draws the dialog over the run. Each card is its own tap target and carries no number; the
     * number keys still pick by position, as a keyboard shortcut.
     *
     * @param level the bat's new level.
     * @param loadout what the bat is now, which some cards describe themselves against.
     */
    internal fun draw(pen: OverlayPen, method: InputMethod, level: Int, loadout: PlayerLoadout) {
        val text = pen.text
        pen.dim()
        pen.drawCentered(
            text.format(Res.string.level_up_title, level),
            90,
            30,
            EngineColors.YELLOW
        )
        pen.drawCentered(text[Res.string.level_up_choose], 120, 15, EngineColors.WHITE)

        offer.forEachIndexed { index, powerUp -> drawCard(pen, index, powerUp, loadout) }

        // A keyboard or a controller picks with a cursor, ringing the card it is on, and says how.
        if (method == InputMethod.TOUCH || offer.isEmpty()) return
        drawRing(
            pen.g,
            cardLeft(cursor.coerceIn(0, offer.lastIndex)) - CURSOR_GAP,
            POWER_UP_CARD_TOP - CURSOR_GAP,
            POWER_UP_CARD_WIDTH + 2 * CURSOR_GAP,
            POWER_UP_CARD_HEIGHT + 2 * CURSOR_GAP,
        )
        pen.drawPrompts(
            method,
            listOf(
                Prompt(PromptAction.CHOOSE, text[Res.string.prompt_choose]),
                Prompt(PromptAction.TAKE, text[Res.string.prompt_take]),
            ),
            POWER_UP_CARD_TOP + POWER_UP_CARD_HEIGHT + 30,
        )
    }

    /** The cursor: a two-pixel ring, in the yellow of the dialog's title. */
    private fun drawRing(g: Graphics, left: Int, top: Int, width: Int, height: Int) {
        val color = EngineColors.YELLOW
        g.drawRect(left, top, width, 2, color)
        g.drawRect(left, top + height - 2, width, 2, color)
        g.drawRect(left, top, 2, height, color)
        g.drawRect(left + width - 2, top, 2, height, color)
    }

    /** Card [index] of the offer: its panel, title and wrapped description. */
    private fun drawCard(pen: OverlayPen, index: Int, powerUp: PowerUp, loadout: PlayerLoadout) {
        val left = cardLeft(index)
        val textLeft = left + POWER_UP_CARD_PADDING
        val g = pen.g
        // A panel with a cyan lip, so a card reads as something to press rather than words over the
        // run.
        g.drawRect(left, POWER_UP_CARD_TOP, POWER_UP_CARD_WIDTH, POWER_UP_CARD_HEIGHT, PANEL_FILL)
        g.drawRect(left, POWER_UP_CARD_TOP, POWER_UP_CARD_WIDTH, 2, EngineColors.CYAN)

        val title = pen.text[powerUp.title]
        g.drawString(title, textLeft, POWER_UP_CARD_TOP + 26, 14, EngineColors.CYAN)

        // Wrapped by measured width, not character count: a count that fits in Arial runs off the
        // card in the wider DejaVu Sans.
        val description =
            pen.text.format(powerUp.describe(loadout), *powerUp.numbers.toTypedArray())
        val room = POWER_UP_CARD_WIDTH - 2 * POWER_UP_CARD_PADDING
        wrapWords(description, room) { g.measureString(it, 11) }.forEachIndexed { line, words ->
            val baseline = POWER_UP_CARD_TOP + 48 + line * 14
            g.drawString(words, textLeft, baseline, 11, EngineColors.WHITE)
        }
    }

    private companion object {
        /** How far the stick has to lean to move the cursor. */
        const val CURSOR_LEAN = 0.5f

        /** How far outside its card the cursor is drawn. */
        const val CURSOR_GAP = 3
    }
}
