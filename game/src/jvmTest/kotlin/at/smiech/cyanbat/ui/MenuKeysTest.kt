package at.smiech.cyanbat.ui

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import at.smiech.cyanbat.Achievement
import at.smiech.cyanbat.AchievementStore
import at.smiech.cyanbat.Difficulty
import at.smiech.cyanbat.HighscoreStore
import at.smiech.cyanbat.StageUnlockStore
import at.smiech.cyanbat.data.AppLanguage
import at.smiech.cyanbat.data.FakeSettingsRepository
import at.smiech.cyanbat.data.StickSensitivity
import at.smiech.cyanbat.data.ThemeMode
import at.smiech.cyanbat.data.TouchSteering
import at.smiech.cyanbat.data.WindowMode
import at.smiech.engine.DisplayMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The whole menu, worked from a keyboard alone, as a player with no mouse and no touch screen works
 * it: the cursor, where it starts, how the keys move it and take what it is on, and the way back.
 *
 * On the desktop's own terms - Compose's test harness is the desktop's - so its Back buttons are
 * there, and nothing here covers what Android does with a pad before the menu sees it.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class MenuKeysTest {

    /** The menu under test, and the runs it has started: each stage's id, and how hard. */
    private class Menu(
        val settings: FakeSettingsRepository,
        val started: MutableList<Pair<Int, Difficulty>>,
    )

    private object NoHighscores : HighscoreStore {
        override val byStage = MutableStateFlow(emptyMap<Int, Int>())
        override fun saveAsync(stageId: Int, value: Int) = Unit
    }

    /**
     * The menu, opened on its main screen with stages up to [highestUnlocked] open, for [test] to
     * work, in a window the size of a phone held landscape, which is what the menu is laid out for
     * at its tightest. The view models run on a dispatcher of the test's own, so what they hold is
     * there the moment it is asked for.
     */
    private fun menu(
        highestUnlocked: Int = 1,
        clears: Map<Int, Difficulty> = emptyMap(),
        lastDifficulty: Difficulty = Difficulty.DEFAULT,
        steering: TouchSteering? = null,
        touchScreen: Boolean = false,
        startFailed: Boolean = false,
        test: ComposeUiTest.(Menu) -> Unit,
    ) {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            runDesktopComposeUiTest(
                width = PHONE_WIDTH * PHONE_DENSITY,
                height = PHONE_HEIGHT * PHONE_DENSITY
            ) {
                // The menu's sky moves for as long as it is up, so the clock never stops by itself.
                mainClock.autoAdvance = false
                val menu = Menu(FakeSettingsRepository(), mutableListOf())
                menu.settings.lastDifficulty.value = lastDifficulty
                menu.settings.steering.value = steering
                val viewModels = object : ViewModelStoreOwner {
                    override val viewModelStore = ViewModelStore()
                }
                setContent {
                    // The host's own to clear, once the menu has said it.
                    var failed by remember { mutableStateOf(startFailed) }
                    CompositionLocalProvider(
                        LocalViewModelStoreOwner provides viewModels,
                        LocalDensity provides Density(PHONE_DENSITY.toFloat()),
                    ) {
                        CyanBatMenu(
                            MenuHost(
                                settings = menu.settings,
                                menuMusic = null,
                                stageUnlocks = StageUnlockStore.InMemory(highestUnlocked, clears),
                                highscores = NoHighscores,
                                achievements = AchievementStore.InMemory(),
                                onStartGame = { stage, difficulty ->
                                    menu.started += stage to difficulty
                                },
                                onExit = {},
                                startFailed = failed,
                                onStartFailedRead = { failed = false },
                            ),
                            touchScreen = touchScreen,
                        )
                    }
                }
                settle()
                test(menu)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** A few frames, for the effects a key or a new screen sets off to run. */
    private fun ComposeUiTest.settle() = repeat(4) { mainClock.advanceTimeByFrame() }

    /**
     * Presses and lets go of [key], [times] over, as a player does. Sent to the control under the
     * cursor, where there is one, and with none to the menu itself. A dialog is a window of its
     * own, with a cursor of its own over the menu's, which keeps its place underneath; the dialog's
     * is the later one.
     */
    private fun ComposeUiTest.press(key: Key, times: Int = 1) {
        repeat(times) {
            val focused = onAllNodes(isFocused())
            val target = if (focused.fetchSemanticsNodes().isEmpty()) {
                onAllNodes(isRoot()).onFirst()
            } else {
                focused.onLast()
            }
            target.performKeyInput { pressKey(key) }
            settle()
        }
    }

    /** The cursor is on the control saying [text], the [nth] of them on a screen with more than one. */
    private fun ComposeUiTest.cursorOn(text: String, nth: Int = 0) {
        onAllNodesWithText(text)[nth].assertIsFocused()
    }

    private fun ComposeUiTest.noCursor() {
        onAllNodes(isFocused()).assertCountEquals(0)
    }

    @Test
    fun `the cursor starts on Start Game`() = menu {
        cursorOn("Start Game")
    }

    @Test
    fun `the arrows and WASD move the cursor between the buttons`() = menu {
        press(Key.DirectionDown)
        cursorOn("Achievements")
        press(Key.S)
        cursorOn("Settings")
        press(Key.DirectionDown)
        cursorOn("Help")
        press(Key.DirectionUp)
        press(Key.W, times = 2)
        cursorOn("Start Game")
        // Exit stands apart, at the bottom right.
        press(Key.DirectionRight)
        cursorOn("Exit")
        press(Key.A)
        cursorOn("Credits")
    }

    @Test
    fun `there is nowhere past the first button`() = menu {
        press(Key.DirectionUp)
        cursorOn("Start Game")
    }

    @Test
    fun `Enter opens what the cursor is on, and its screen starts the cursor on its first choice`() =
        menu {
            press(Key.DirectionDown, times = 2)
            press(Key.Enter)
            cursorOn("Music")
        }

    @Test
    fun `Space and Enter work the setting under the cursor`() = menu { menu ->
        press(Key.DirectionDown, times = 2)
        press(Key.Enter)
        press(Key.Spacebar)
        assertFalse(menu.settings.music.value, "Space did not turn the music off")

        // Down past Sounds, Vibration, Blood, the theme and the language to the display: the
        // window's segments, which only the desktop has, then the choices Stretch, Black bars,
        // Ambient bars.
        press(Key.DirectionDown, times = 6)
        cursorOn("Window")
        press(Key.DirectionRight)
        cursorOn("Fullscreen")
        press(Key.DirectionRight)
        cursorOn("Borderless")
        press(Key.Enter)
        assertEquals(WindowMode.BORDERLESS, menu.settings.window.value)
        press(Key.DirectionDown)
        press(Key.Enter)
        assertEquals(DisplayMode.STRETCH, menu.settings.display.value)
    }

    @Test
    fun `the theme's segments take the cursor one at a time`() = menu { menu ->
        press(Key.DirectionDown, times = 2)
        press(Key.Enter)
        // Down past Sounds and Vibration to Blood, and on.
        press(Key.DirectionDown, times = 3)
        cursorOn("Blood")
        press(Key.Enter)
        assertFalse(menu.settings.blood.value, "Enter did not turn the blood off")
        press(Key.DirectionDown)
        cursorOn("System")
        press(Key.DirectionRight)
        cursorOn("Dark")
        press(Key.Enter)
        assertEquals(ThemeMode.DARK, menu.settings.theme.value)
        // The menu turning dark under it leaves the cursor where it was.
        cursorOn("Dark")
    }

    /**
     * The language's segments work as the theme's do. Choosing one redraws the whole menu in it,
     * which puts the cursor back on the screen's first choice - but on the same screen, Settings.
     */
    @Test
    fun `the language's segments take the cursor one at a time`() = menu { menu ->
        press(Key.DirectionDown, times = 2)
        press(Key.Enter)
        press(Key.DirectionDown, times = 5)
        // Down from the theme's System lands on the segment under it, the language row being longer.
        cursorOn("English")
        press(Key.DirectionLeft)
        // The second System: the theme's is the first.
        cursorOn("System", nth = 1)
        press(Key.DirectionRight, times = 2)
        cursorOn("Deutsch")
        press(Key.Enter)
        assertEquals(AppLanguage.GERMAN, menu.settings.chosenLanguage.value)
        cursorOn("Music")
        press(Key.DirectionDown, times = 7)
        cursorOn("Stretch to fit screen")
    }

    @Test
    fun `Escape goes back, to the button the screen was opened from`() = menu {
        press(Key.DirectionDown, times = 4)
        press(Key.Enter)
        onNodeWithText("Credits").assertExists()
        press(Key.Escape)
        cursorOn("Credits")
    }

    @Test
    fun `Backspace goes back too, and up from the first choice is the Back button`() = menu {
        press(Key.DirectionDown, times = 2)
        press(Key.Enter)
        press(Key.DirectionUp)
        cursorOn("← Back")
        press(Key.Backspace)
        cursorOn("Settings")
    }

    @Test
    fun `a pad's B button goes back`() = menu {
        press(Key.DirectionDown, times = 2)
        press(Key.Enter)
        press(Key.ButtonB)
        cursorOn("Settings")
    }

    /**
     * A key held down repeats. Back is one step however long it is held: on Android, the repeats of
     * an Escape that had gone back a screen went on to the main screen, and out of the app from it.
     */
    @Test
    fun `Escape held down goes back once`() {
        var backs = 0
        runComposeUiTest {
            setContent {
                MenuKeys(onBack = { backs++; true }) {
                    val home = remember { FocusRequester() }
                    HomeCursor(home)
                    Button(onClick = {}, modifier = Modifier.focusRequester(home)) { Text("Stay") }
                }
            }
            onNodeWithText("Stay").assertIsFocused().performKeyInput {
                keyDown(Key.Escape)
                // Long enough for the platform's repeats to start and run on.
                advanceEventTime(1_000)
                keyUp(Key.Escape)
            }
            assertEquals(1, backs)
        }
    }

    @Test
    fun `Escape on the main screen stays there`() = menu {
        press(Key.Escape)
        cursorOn("Start Game")
    }

    @Test
    fun `the credits start the cursor on the way back out`() = menu {
        press(Key.DirectionDown, times = 4)
        press(Key.Enter)
        cursorOn("← Back")
        press(Key.Enter)
        cursorOn("Credits")
    }

    @Test
    fun `the stage select starts on the furthest stage open, and Enter starts the one the cursor is on`() =
        menu(highestUnlocked = 3) { menu ->
            press(Key.Enter)
            cursorOn("Stage 3: The Desert")
            press(Key.DirectionRight)
            // The lagoon is locked, and a locked card takes no cursor.
            cursorOn("Stage 3: The Desert")
            press(Key.DirectionLeft)
            press(Key.Enter)
            // Nothing starts until the player has said how hard.
            assertEquals(emptyList(), menu.started)
            cursorOn("Normal")
            press(Key.Enter)
            assertEquals(listOf(2 to Difficulty.NORMAL), menu.started)
        }

    @Test
    fun `Start Game asks how hard, and the arrows and Enter choose`() = menu { menu ->
        press(Key.Enter)
        onNodeWithText("Choose a difficulty").assertExists()
        cursorOn("Normal")
        press(Key.DirectionUp)
        cursorOn("Easy")
        press(Key.DirectionDown, times = 2)
        cursorOn("Hard")
        press(Key.Enter)
        assertEquals(listOf(1 to Difficulty.HARD), menu.started)
        onAllNodesWithText("Choose a difficulty").assertCountEquals(0)
    }

    @Test
    fun `Escape closes the difficulty dialog and starts nothing`() = menu { menu ->
        press(Key.Enter)
        press(Key.Escape)
        onAllNodesWithText("Choose a difficulty").assertCountEquals(0)
        assertEquals(emptyList(), menu.started)
        cursorOn("Start Game")
    }

    /** The browser's run waits on its files, and one whose files never came is back at the menu. */
    @Test
    fun `a run that could not be started is said so, and OK leaves the menu to try again`() =
        menu(startFailed = true) { menu ->
            onNodeWithText("Could not start the game").assertIsDisplayed()
            cursorOn("OK")
            press(Key.Enter)
            onAllNodesWithText("Could not start the game").assertCountEquals(0)
            cursorOn("Start Game")
            assertEquals(emptyList(), menu.started, "a run started by itself")
        }

    @Test
    fun `the difficulty chosen is kept for the next time`() = menu { menu ->
        press(Key.Enter)
        press(Key.DirectionUp)
        press(Key.Enter)
        assertEquals(Difficulty.EASY, menu.settings.lastDifficulty.value)
    }

    /** Kept with the settings, since on Android the menu a run returns to is a new one. */
    @Test
    fun `the difficulty dialog starts on the one the player last chose`() =
        menu(lastDifficulty = Difficulty.HARD) {
            press(Key.Enter)
            cursorOn("Hard")
        }

    @Test
    fun `on a touch screen the first run asks how to fly once the difficulty is chosen`() =
        menu(touchScreen = true) { menu ->
            press(Key.Enter)
            press(Key.Enter)
            assertEquals(emptyList(), menu.started)
            onNodeWithText("How do you want to fly?").assertExists()
            cursorOn("Drag")
            press(Key.DirectionRight)
            cursorOn("Stick")
            press(Key.Enter)

            assertEquals(listOf(1 to Difficulty.NORMAL), menu.started)
            assertEquals(TouchSteering.STICK, menu.settings.steering.value)
            onAllNodesWithText("How do you want to fly?").assertCountEquals(0)
        }

    @Test
    fun `Escape out of how to fly starts nothing, and it is asked again`() =
        menu(touchScreen = true) { menu ->
            press(Key.Enter)
            press(Key.Enter)
            press(Key.Escape)
            onAllNodesWithText("How do you want to fly?").assertCountEquals(0)
            onAllNodesWithText("Choose a difficulty").assertCountEquals(0)
            assertEquals(emptyList(), menu.started)
            assertEquals(null, menu.settings.steering.value)

            press(Key.Enter)
            press(Key.Enter)
            onNodeWithText("How do you want to fly?").assertExists()
        }

    @Test
    fun `a player who has said how to fly is not asked again`() =
        menu(touchScreen = true, steering = TouchSteering.DRAG) { menu ->
            press(Key.Enter)
            press(Key.Enter)
            assertEquals(listOf(1 to Difficulty.NORMAL), menu.started)
        }

    /** A desktop is flown by the mouse or the keys, and has no use for a stick on the screen. */
    @Test
    fun `off a touch screen nobody is asked how to fly, and Settings does not offer it`() =
        menu(touchScreen = false) { menu ->
            press(Key.Enter)
            press(Key.Enter)
            assertEquals(listOf(1 to Difficulty.NORMAL), menu.started)
            onAllNodesWithText("How do you want to fly?").assertCountEquals(0)

            press(Key.DirectionDown, times = 2)
            press(Key.Enter)
            onAllNodesWithText("On-screen stick").assertCountEquals(0)
        }

    @Test
    fun `on a touch screen Settings offers the stick as a switch, under the vibration`() =
        menu(touchScreen = true) { menu ->
            press(Key.DirectionDown, times = 2)
            press(Key.Enter)
            // Down past Sounds and Vibration, which is offered where there is something to vibrate:
            // on the desktop the tests run on, a game controller.
            press(Key.DirectionDown, times = 3)
            cursorOn("On-screen stick")
            press(Key.Enter)
            assertEquals(TouchSteering.STICK, menu.settings.steering.value)
            press(Key.Enter)
            assertEquals(TouchSteering.DRAG, menu.settings.steering.value)
            // And on down past Blood to the theme, as before.
            press(Key.DirectionDown, times = 2)
            cursorOn("System")
        }

    @Test
    fun `the stick's sensitivity is offered under it once it is on`() =
        menu(touchScreen = true) { menu ->
            press(Key.DirectionDown, times = 2)
            press(Key.Enter)
            press(Key.DirectionDown, times = 3)
            cursorOn("On-screen stick")
            onAllNodesWithText("Stick sensitivity").assertCountEquals(0)

            press(Key.Enter)
            onNodeWithText("Stick sensitivity").assertExists()
            press(Key.DirectionDown)
            cursorOn("Low")
            press(Key.DirectionRight, times = 2)
            cursorOn("High")
            press(Key.Enter)
            assertEquals(StickSensitivity.HIGH, menu.settings.sensitivity.value)
            // And on down to the blood.
            press(Key.DirectionDown)
            cursorOn("Blood")
        }

    @Test
    fun `the achievements list every one, earned or not, and Escape goes back to them`() = menu {
        press(Key.DirectionDown)
        press(Key.Enter)
        onNodeWithText("0 of 15 earned").assertExists()
        cursorOn("Fledgling")
        onNodeWithText("First Fall").assertIsNotDisplayed()
        // A card takes the cursor, earned or not, so the keys scroll down the list to the last.
        press(Key.DirectionDown, times = Achievement.entries.size - 1)
        cursorOn("First Fall")
        onNodeWithText("First Fall").assertIsDisplayed()
        press(Key.Escape)
        cursorOn("Achievements")
    }

    @Test
    fun `each open stage's stars say how hard it has been cleared`() =
        menu(highestUnlocked = 3, clears = mapOf(1 to Difficulty.HARD, 2 to Difficulty.EASY)) {
            press(Key.Enter)
            onNodeWithContentDescription("Cleared on Hard", substring = true).assertExists()
            onNodeWithContentDescription("Cleared on Easy", substring = true).assertExists()
            onNodeWithContentDescription("Not cleared yet", substring = true).assertExists()
            // The lagoon is locked, and shows no stars at all.
            onAllNodesWithContentDescription("Not cleared yet", substring = true)
                .assertCountEquals(1)
        }

    /**
     * A click puts the menu in touch mode, where no control can hold the cursor. The first key
     * after it brings the cursor out on the screen's first choice, and takes nothing.
     */
    @Test
    fun `a key after a click brings the cursor back, onto the first choice`() = menu { menu ->
        onNodeWithText("Settings").performMouseInput { click() }
        settle()
        noCursor()

        press(Key.Spacebar)
        cursorOn("Music")
        assertEquals(
            true,
            menu.settings.music.value,
            "the key that brought the cursor out also took the setting"
        )

        press(Key.DirectionDown)
        cursorOn("Sounds")
    }

    private companion object {
        /**
         * A phone held landscape: about 915 by 412 dp, at a density of its own. At the harness's
         * own density of 1, the title is drawn larger and squeezes the buttons under it to nothing.
         */
        const val PHONE_WIDTH = 915
        const val PHONE_HEIGHT = 412
        const val PHONE_DENSITY = 2
    }

    @Test
    fun `the help dialog starts on OK, and Escape closes it`() = menu {
        press(Key.DirectionDown, times = 3)
        press(Key.Enter)
        cursorOn("OK")
        // Up and down scroll the text, which is longer than the dialog, rather than move off OK.
        val text = onNodeWithText("Shoot:", substring = true)
        fun scrolled() =
            text.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertEquals(0f, scrolled())
        press(Key.DirectionDown)
        cursorOn("OK")
        assertTrue(scrolled() > 0f, "Down did not scroll the help text")
        press(Key.DirectionUp)
        repeat(30) { mainClock.advanceTimeByFrame() }
        assertEquals(0f, scrolled(), "Up did not scroll the help text back")
        press(Key.Escape)
        onAllNodesWithText("OK").assertCountEquals(0)
        cursorOn("Help")
    }
}
