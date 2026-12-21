package at.smiech.cyanbat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import at.smiech.cyanbat.AchievementStore
import at.smiech.cyanbat.Difficulty
import at.smiech.cyanbat.HighscoreStore
import at.smiech.cyanbat.StageUnlockStore
import at.smiech.cyanbat.data.AppLanguage
import at.smiech.cyanbat.data.SettingsRepository
import at.smiech.cyanbat.data.ThemeMode
import at.smiech.cyanbat.data.TouchSteering
import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.button_back
import at.smiech.engine.InputMethod
import at.smiech.engine.Music
import org.jetbrains.compose.resources.stringResource

/**
 * Everything the shared menu needs from its host.
 *
 * Android supplies a DataStore-backed [SettingsRepository] and starts an Activity; desktop
 * supplies a preferences-backed one and swaps the window content; the browser keeps its settings in
 * the page's storage. None of these details reaches the UI.
 */
class MenuHost(
    val settings: SettingsRepository,
    /** Menu track, or null where audio is unavailable. */
    val menuMusic: Music?,
    /** Which stages the player can start from. The same store the game unlocks them in. */
    val stageUnlocks: StageUnlockStore,
    /** Each stage's highscore, for the stage select. The same store the game saves them in. */
    val highscores: HighscoreStore,
    /** What the player has achieved, for its own screen. The same store the game adds them to. */
    val achievements: AchievementStore,
    /** Start a run on the stage with this 1-based id, on the difficulty the player chose for it. */
    val onStartGame: (stageId: Int, difficulty: Difficulty) -> Unit,
    /**
     * Quits the game, or null where the game cannot quit itself, and the main screen then has no
     * Exit: a page cannot close its own browser tab.
     */
    val onExit: (() -> Unit)?,
    /**
     * What the player last worked the game with, read where the menu speaks of the controls, so a
     * controller's own buttons are named while one is in their hands. Read in composition: backed
     * by snapshot state, it redraws what reads it as it changes.
     */
    val inputMethod: () -> InputMethod = { InputMethod.TOUCH },
    /**
     * Whether the last run asked for could not be started, which the menu then says, for a host
     * whose runs can fail to: a page has its pictures to fetch first, over a connection that can
     * drop.
     */
    val startFailed: Boolean = false,
    /** Called once the player has been told of [startFailed], for the host to clear it. */
    val onStartFailedRead: () -> Unit = {},
)

/** The room between a menu screen's edge and what is on it. */
internal val SCREEN_PADDING = 16.dp

/**
 * The widest a screen of text and settings is laid out, about as wide as a line of its text still
 * reads at a glance; a wider screen keeps it in the middle.
 */
internal val CONTENT_WIDTH = 600.dp

/** How far the way back sits off the screen's corner. */
private val BACK_INSET = 8.dp

private val LightColors = lightColorScheme()
private val DarkColors = darkColorScheme()

/**
 * The whole menu: main screen, stage select, achievements, settings and credits, with a back stack.
 *
 * Shared by both platforms - this is the entry point Android's MainActivity and the desktop
 * window each render. It is drawn light or dark by the player's [ThemeMode], and worked by touch,
 * by mouse, or by a keyboard or a game pad alone; see [MenuKeys].
 */
@Composable
fun CyanBatMenu(
    host: MenuHost,
    /** Pass a host-owned stack to route a platform back gesture into [MenuBackStack.back]. */
    backStack: MenuBackStack = rememberMenuBackStack(),
    /**
     * Whether the player may fly by touch, which has the menu ask how before their first run and
     * Settings offer it; the platform's own unless a test says otherwise.
     */
    touchScreen: Boolean = hasTouchScreen,
) {
    // The default until the store is read, a frame or two in, rather than a blank frame: the menu
    // opens on the main screen, whose sky is the same in either theme, so at worst its buttons
    // change color, and only for a player who chose against the system.
    val themeMode by host.settings.themeMode.collectAsState(ThemeMode.DEFAULT)
    val dark = themeMode.isDark(isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors) {
        // The main screen draws its night sky in either theme, so the bars over it stay light.
        SystemBarIcons(overDark = dark || backStack.current == MenuDestination.Main)
        // Hoisted above the destinations, so the main screen and the stage select share one - and
        // with it one menu track, which keeps playing as the player moves between them.
        val menuViewModel = viewModel {
            MainMenuViewModel(
                host.settings,
                host.menuMusic,
                host.stageUnlocks,
                host.highscores,
                host.achievements,
            )
        }
        // Every string is read again when the language changes, which nothing else would make a
        // string read again: Compose's resources pick the language when a string is first read.
        // The host has put it into effect by the time it tells the menu of it, and the back stack
        // is out here, so the player is still in Settings, where they chose it.
        val language by host.settings.language.collectAsState(AppLanguage.DEFAULT)
        // The stage the player has picked, while they choose how hard to fly it; null otherwise.
        // Every way into a stage asks, so it is asked here rather than by each screen.
        var choosing by rememberSaveable { mutableStateOf<Int?>(null) }
        // How hard, once they have said, while they are still to be asked how to steer.
        var chosenDifficulty by rememberSaveable { mutableStateOf<Difficulty?>(null) }
        val steering by menuViewModel.touchSteering.collectAsState()
        val start = { stageId: Int, difficulty: Difficulty ->
            choosing = null
            chosenDifficulty = null
            // Only now: the menu's music plays on while the player makes up their mind.
            menuViewModel.stopMusic()
            host.onStartGame(stageId, difficulty)
        }
        key(language) {
            // Keeps what a screen remembers while the player is in another one, so the main
            // screen's cursor is still on Settings when they come back out of it.
            val screens = rememberSaveableStateHolder()
            MenuKeys(onBack = backStack::back) {
                screens.SaveableStateProvider(backStack.current.name) {
                    Destination(
                        backStack,
                        host,
                        menuViewModel,
                        touchScreen,
                        onStartStage = { choosing = it },
                    )
                }
            }
            val lastDifficulty by menuViewModel.lastDifficulty.collectAsState()
            val stageId = choosing
            val difficulty = chosenDifficulty
            when {
                stageId == null -> Unit

                difficulty == null -> DifficultyDialog(
                    stage = stageNameOf(stageId),
                    home = lastDifficulty,
                    onChoose = { chosen ->
                        menuViewModel.rememberDifficulty(chosen)
                        // A player on a touch screen who has not said how to steer is asked once,
                        // before their first run, rather than left to find the stick in Settings.
                        if (touchScreen && steering == null) {
                            chosenDifficulty = chosen
                        } else {
                            start(stageId, chosen)
                        }
                    },
                    onDismiss = { choosing = null },
                )

                else -> SteeringDialog(
                    home = TouchSteering.DEFAULT,
                    onChoose = { chosen ->
                        menuViewModel.chooseTouchSteering(chosen)
                        start(stageId, difficulty)
                    },
                    // Back out of the run altogether, as from the difficulty: nothing starts
                    // until both are answered.
                    onDismiss = {
                        choosing = null
                        chosenDifficulty = null
                    },
                )
            }
            if (host.startFailed) StartFailedDialog(onDismiss = host.onStartFailedRead)
        }
    }
}

/** The screen on top of [backStack]; [onStartStage] asks how hard to fly the stage it is given. */
@Composable
private fun Destination(
    backStack: MenuBackStack,
    host: MenuHost,
    menuViewModel: MainMenuViewModel,
    touchScreen: Boolean,
    onStartStage: (stageId: Int) -> Unit,
) {
    when (backStack.current) {
        MenuDestination.Main -> {
            MainMenuScreen(
                viewModel = menuViewModel,
                onNavigateToSettings = { backStack.navigateTo(MenuDestination.Settings) },
                onNavigateToCredits = { backStack.navigateTo(MenuDestination.Credits) },
                onNavigateToStageSelect = { backStack.navigateTo(MenuDestination.StageSelect) },
                onNavigateToAchievements = { backStack.navigateTo(MenuDestination.Achievements) },
                onStartStage = onStartStage,
                onExit = host.onExit,
                inputMethod = host.inputMethod,
            )
        }

        MenuDestination.StageSelect -> SubScreen(onBack = { backStack.back() }) {
            StageSelectScreen(menuViewModel, onStartStage = onStartStage)
        }

        MenuDestination.Achievements -> SubScreen(onBack = { backStack.back() }) {
            AchievementsScreen(menuViewModel)
        }

        MenuDestination.Settings -> SubScreen(onBack = { backStack.back() }) {
            val viewModel = viewModel { SettingsViewModel(host.settings) }
            SettingsScreen(viewModel, touchScreen)
        }

        // Nothing on it to choose, so the cursor starts on the way back out, where there is one.
        MenuDestination.Credits -> SubScreen(onBack = { backStack.back() }, backIsHome = true) {
            CreditsScreen()
        }
    }
}

/**
 * A screen reached from the main menu, with a way back to it where the platform has none of its
 * own. On Android the system back already does this and a second control would only crowd it.
 *
 * @param backIsHome whether the cursor starts on the back button, for a screen with nothing else
 *   on it to choose; see [HomeCursor].
 */
@Composable
private fun SubScreen(
    onBack: () -> Unit,
    backIsHome: Boolean = false,
    content: @Composable () -> Unit
) {
    if (hasSystemBack) {
        content()
        return
    }
    val back = remember { FocusRequester() }
    if (backIsHome) HomeCursor(back)
    val cursor = rememberCursorMark()
    // The corner the way back sits in is where an iPhone has its Dynamic Island or a rounded
    // corner, so the button keeps clear of them. The screen under it is clear of the top's inset
    // by then, and pads itself to the other sides.
    val corner = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
    Surface {
        Column(Modifier.fillMaxSize()) {
            TextButton(
                onClick = onBack,
                // Off the corner, so the cursor's ring round it is not cut by the screen's edge.
                modifier = Modifier.windowInsetsPadding(corner)
                    .padding(start = BACK_INSET, top = BACK_INSET)
                    .focusRequester(back).then(cursor.modifier),
                border = cursor.border(),
            ) {
                Text("← " + stringResource(Res.string.button_back))
            }
            Box(
                Modifier.weight(1f)
                    .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            ) { content() }
        }
    }
}
