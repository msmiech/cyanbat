package at.smiech.cyanbat.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import at.smiech.cyanbat.AchievementStore
import at.smiech.cyanbat.HighscoreStore
import at.smiech.cyanbat.StageUnlockStore
import at.smiech.cyanbat.data.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * How the menu's screens lay themselves out: the title screen with every button whole however short
 * the screen, and the stage select's cards in rows of as many as the screen has room for, every
 * card in a row as tall as the others, a locked one's short description or not.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class MenuLayoutTest {

    private object NoHighscores : HighscoreStore {
        override val byStage = MutableStateFlow(emptyMap<Int, Int>())
        override fun saveAsync(stageId: Int, value: Int) = Unit
    }

    /**
     * The menu's [screen], with the first three stages open, in a window of [width] by [height] dp,
     * by a player whose text is [fontScale] times the usual size.
     */
    private fun menu(
        screen: MenuDestination,
        width: Int,
        height: Int,
        fontScale: Float = 1f,
        test: ComposeUiTest.() -> Unit,
    ) {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            runDesktopComposeUiTest(width = width * DENSITY, height = height * DENSITY) {
                mainClock.autoAdvance = false
                val viewModels = object : ViewModelStoreOwner {
                    override val viewModelStore = ViewModelStore()
                }
                val backStack = MenuBackStack(screen)
                setContent {
                    CompositionLocalProvider(
                        LocalViewModelStoreOwner provides viewModels,
                        LocalDensity provides Density(DENSITY.toFloat(), fontScale),
                    ) {
                        CyanBatMenu(
                            MenuHost(
                                settings = FakeSettingsRepository(),
                                menuMusic = null,
                                stageUnlocks = StageUnlockStore.InMemory(3),
                                highscores = NoHighscores,
                                achievements = AchievementStore.InMemory(),
                                onStartGame = { _, _ -> },
                                onExit = {},
                            ),
                            backStack = backStack,
                        )
                    }
                }
                repeat(4) { mainClock.advanceTimeByFrame() }
                test()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** The title screen's own buttons, in their column. */
    private val ComposeUiTest.buttons: List<DpRect>
        get() = listOf("Start Game", "Achievements", "Settings", "Help", "Credits")
            .map { onNodeWithText(it).getUnclippedBoundsInRoot() }

    private val ComposeUiTest.title: DpRect
        get() = onNodeWithContentDescription("CyanBat").getUnclippedBoundsInRoot()

    /** Every button is whole, as tall as the first, and in a window [height] dp tall. */
    private fun assertWhole(buttons: List<DpRect>, height: Int) {
        for (button in buttons) {
            assertEquals(buttons.first().height, button.height, "not all as tall: $buttons")
            assertTrue(
                button.top >= 0.dp && button.bottom <= height.dp,
                "off a window $height dp tall: $buttons"
            )
        }
    }

    @Test
    fun `a tall enough landscape screen has the buttons under the title`() =
        menu(MenuDestination.Main, width = 915, height = 412) {
            assertWhole(buttons, height = 412)
            assertTrue(buttons.first().top >= title.bottom, "$buttons are not under $title")
        }

    @Test
    fun `a phone too short for the buttons under the title has them whole beside it`() {
        // What the system's bars leave of a phone 384 dp tall and of one 360 dp tall, and all there
        // is of a small phone or one with its display size turned up.
        for (height in listOf(330, 312, 300)) {
            menu(MenuDestination.Main, width = 640, height = height) {
                assertWhole(buttons, height)
                assertTrue(
                    buttons.all { it.right <= title.left },
                    "at $height dp, $buttons run into $title"
                )
            }
        }
    }

    @Test
    fun `buttons too tall for the whole screen scroll rather than being cut off`() =
        menu(MenuDestination.Main, width = 640, height = 260, fontScale = 2f) {
            val credits = onNodeWithText("Credits")
            val whole = credits.getUnclippedBoundsInRoot().height
            assertTrue(credits.getBoundsInRoot().height < whole, "it fits without scrolling")
            // The cursor coming to it, as a player's walking down the buttons does, scrolls it in.
            credits.performSemanticsAction(SemanticsActions.RequestFocus)
            mainClock.advanceTimeBy(1_000)
            assertEquals(whole, credits.getBoundsInRoot().height)
        }

    @Test
    fun `a window held upright has the buttons under the title in the middle`() =
        menu(MenuDestination.Main, width = 400, height = 800) {
            assertWhole(buttons, height = 800)
            assertTrue(buttons.first().top > title.bottom, "$buttons are not under $title")
            val above = title.top
            val below = 800.dp - buttons.last().bottom
            assertTrue(above > 100.dp && below > 100.dp, "not in the middle: $above, $below")
        }

    private fun ComposeUiTest.card(name: String): DpRect =
        onNodeWithText(name).getBoundsInRoot()

    private val ComposeUiTest.cards
        get() = listOf(
            card("Stage 1: The Jungle"),
            card("Stage 2: The Cave"),
            card("Stage 3: The Desert"),
            card("Stage 4: The Lagoon"),
        )

    @Test
    fun `a phone held landscape has the four stages in one row, all as tall, the locked one too`() =
        menu(MenuDestination.StageSelect, width = 915, height = 412) {
            val cards = cards
            for (card in cards.drop(1)) {
                assertEquals(cards[0].top, card.top, "not in one row: $cards")
                assertEquals(cards[0].height, card.height, "not all as tall: $cards")
            }
        }

    @Test
    fun `a narrow window has the stages two to a row, each row's cards as tall`() =
        menu(MenuDestination.StageSelect, width = 390, height = 760) {
            val cards = cards
            for ((left, right) in cards.chunked(2)) {
                assertEquals(left.top, right.top, "not side by side: $cards")
                assertEquals(left.height, right.height, "not as tall: $cards")
            }
            assertTrue(
                cards[2].top >= cards[0].bottom,
                "the second row is not under the first: $cards"
            )
        }

    private companion object {
        const val DENSITY = 2
    }
}
