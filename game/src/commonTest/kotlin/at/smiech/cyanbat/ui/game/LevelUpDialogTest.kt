package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.progress.PowerUp
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.POWER_UP_ARMING_SECONDS
import at.smiech.cyanbat.util.POWER_UP_CARD_GAP
import at.smiech.cyanbat.util.POWER_UP_CARD_TOP
import at.smiech.cyanbat.util.POWER_UP_CARD_WIDTH
import at.smiech.engine.Controls
import at.smiech.engine.GameButton
import at.smiech.engine.Input.TouchEvent
import at.smiech.engine.InputMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How [LevelUpDialog] reads the player's pick. */
class LevelUpDialogTest {

    private val cards = listOf(PowerUp.RAPID_FIRE, PowerUp.SPREAD_SHOT, PowerUp.HEAVY_ROUNDS)

    /** Controls whose buttons are pressed by adding them, each good for one press. */
    private class Pressed : Controls {
        val buttons = mutableSetOf<GameButton>()
        override var moveX = 0f
        override val moveY = 0f
        override val inputMethod = InputMethod.KEYBOARD_MOUSE
        override fun consumePress(button: GameButton) = buttons.remove(button)
    }

    private val controls = Pressed()
    private val dialog = LevelUpDialog(FRAME_BUFFER_WIDTH)

    /** A frame of the dialog, with [press] pressed and [taps] made in it. */
    private fun frame(
        press: GameButton? = null,
        taps: List<TouchEvent> = emptyList(),
        seconds: Float = 1f / 60f,
    ): PowerUp? {
        press?.let { controls.buttons += it }
        return dialog.choose(seconds, controls, taps)
    }

    private fun openArmed() {
        dialog.open(cards, controls)
        assertNull(frame(seconds = POWER_UP_ARMING_SECONDS + 0.01f))
    }

    /** A tap in the middle of card [index], in a row centered on the frame. */
    private fun tapOnCard(index: Int): TouchEvent {
        val stride = POWER_UP_CARD_WIDTH + POWER_UP_CARD_GAP
        return TouchEvent().also {
            it.type = TouchEvent.TOUCH_UP
            it.x = FRAME_BUFFER_WIDTH / 2 + (index - 1) * stride
            it.y = POWER_UP_CARD_TOP + 10
        }
    }

    @Test
    fun `it is open for as long as there are cards on it`() {
        assertFalse(dialog.isOpen)
        dialog.open(cards, controls)
        assertTrue(dialog.isOpen)
        assertEquals(cards, dialog.offer)
        dialog.close()
        assertFalse(dialog.isOpen)
    }

    @Test
    fun `a tap picks the card under it and one beside them picks nothing`() {
        openArmed()
        cards.forEachIndexed { index, card ->
            assertEquals(card, frame(taps = listOf(tapOnCard(index))))
        }
        val between = tapOnCard(0).also { it.x += (POWER_UP_CARD_WIDTH + POWER_UP_CARD_GAP) / 2 }
        assertNull(frame(taps = listOf(between)))
        val above = tapOnCard(1).also { it.y = POWER_UP_CARD_TOP - 5 }
        assertNull(frame(taps = listOf(above)))
    }

    @Test
    fun `a number key picks by position`() {
        openArmed()
        assertEquals(cards[2], frame(press = GameButton.CHOICE_3))
    }

    @Test
    fun `a number with no card picks nothing`() {
        dialog.open(cards.take(1), controls)
        frame(seconds = 1f)
        assertNull(frame(press = GameButton.CHOICE_3))
    }

    /** A press held over from the fight is used up while the dialog arms, not kept until it has. */
    @Test
    fun `nothing is picked until it is armed`() {
        dialog.open(cards, controls)
        assertNull(frame(press = GameButton.CONFIRM))
        assertNull(frame(taps = listOf(tapOnCard(1))))
        assertNull(frame(seconds = POWER_UP_ARMING_SECONDS))
    }

    @Test
    fun `confirm takes the card the cursor has been moved to`() {
        openArmed()
        assertEquals(cards[0], frame(press = GameButton.CONFIRM))

        controls.moveX = 1f
        frame()
        // Held over, it moves no further: once a lean.
        frame()
        assertEquals(cards[1], frame(press = GameButton.CONFIRM))
    }

    @Test
    fun `the cursor stops at either end`() {
        openArmed()
        repeat(5) {
            controls.moveX = 1f
            frame()
            controls.moveX = 0f
            frame()
        }
        assertEquals(cards.last(), frame(press = GameButton.CONFIRM))
    }

    /** The bat is usually still being steered as the dialog opens. */
    @Test
    fun `a lean from before it opened does not move the cursor`() {
        controls.moveX = 1f
        openArmed()
        frame()
        assertEquals(cards[0], frame(press = GameButton.CONFIRM))
    }
}
