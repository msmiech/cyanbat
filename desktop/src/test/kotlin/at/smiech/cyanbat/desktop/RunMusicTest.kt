package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.AchievementStore
import at.smiech.cyanbat.CyanBatEnvironment
import at.smiech.cyanbat.HighscoreStore
import at.smiech.cyanbat.StageUnlockStore
import at.smiech.cyanbat.data.AudioSettings
import at.smiech.cyanbat.desktop.recorder.RunProbe
import at.smiech.cyanbat.resource.GameAssets
import at.smiech.cyanbat.resource.GameText
import at.smiech.cyanbat.service.EntityFactory
import at.smiech.cyanbat.ui.game.GameOverScreen
import at.smiech.cyanbat.ui.game.GameScreen
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.RESUME_ARMING_SECONDS
import at.smiech.cyanbat.util.SHOT_FRAME_WIDTH
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.engine.Audio
import at.smiech.engine.Game
import at.smiech.engine.GameButton
import at.smiech.engine.Haptics
import at.smiech.engine.LayeredMusic
import at.smiech.engine.Music
import at.smiech.engine.MusicGrid
import at.smiech.engine.Quantum
import at.smiech.engine.Sound
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.TransformComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * When a run's music plays and stops, on tracks that only keep count: over the bat's death and onto
 * the game over screen, while the player is away, and with music turned off.
 */
class RunMusicTest {

    /** The game over track, which plays to its end once and then stops by itself. */
    private class Track : Music {
        var starts = 0
        var pauses = 0
        override var isPlaying = false
            private set
        override var isLooping = false

        override fun play() {
            starts++
            isPlaying = true
        }

        override fun pause() {
            pauses++
            isPlaying = false
        }

        fun reachEnd() {
            isPlaying = false
        }

        override fun setVolume(volume: Float) = Unit
        override fun dispose() = pause()
    }

    /** A stage's stems. */
    private class Stems(override val layerCount: Int) : LayeredMusic {
        override var isPlaying = false
            private set

        override fun play() {
            isPlaying = true
        }

        override fun pause() {
            isPlaying = false
        }

        override fun setLayerLevel(
            layer: Int,
            level: Float,
            quantum: Quantum,
            fadeBeats: Float,
        ) = Unit

        override fun setMuffle(amount: Float) = Unit
        override fun setPump(by: Int, depths: List<Float>) = Unit
        override fun setVolume(volume: Float) = Unit
        override fun dispose() = pause()
    }

    /** Hands out [Stems], and remembers them. */
    private class StemsOnly : Audio {
        val opened = mutableListOf<Stems>()

        override fun newLayeredMusic(stems: List<String>, grid: MusicGrid): LayeredMusic =
            Stems(stems.size).also(opened::add)

        override fun newMusic(filename: String): Music = Track()
        override fun newSound(filename: String): Sound = error("Not asked for in a run")
        override fun dispose() = Unit
    }

    private class Settings(override var musicEnabled: Boolean = true) : AudioSettings {
        override val soundsEnabled = false
    }

    private object Unsaved : HighscoreStore {
        override val byStage = MutableStateFlow(emptyMap<Int, Int>())
        override fun saveAsync(stageId: Int, value: Int) = Unit
    }

    private class Run(
        val screen: GameScreen,
        val game: DesktopGame,
        val assets: GameAssets,
        val audio: StemsOnly,
        val settings: Settings,
        val gameOver: Track,
    )

    /** A run of the cave on the desktop's own host, but for its music. */
    private fun run(test: Run.() -> Unit) {
        val desktop = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT)
        val stems = StemsOnly()
        val game = object : Game by desktop {
            override val audio: Audio = stems
        }
        val gameOver = Track()
        val loaded = GameAssets.load(desktop.graphics, desktop.audio)
        val assets = loaded.copy(audio = loaded.audio.copy(gameOverMusic = gameOver))
        val settings = Settings()
        val screen = GameScreen(
            game,
            CyanBatEnvironment(
                assets = assets,
                text = runBlocking { GameText.load() },
                haptics = Haptics.None,
                highscores = Unsaved,
                stageUnlocks = StageUnlockStore.InMemory(),
                achievements = AchievementStore.InMemory(),
                onExitToMenu = {},
                audioSettings = settings,
            ),
            CAVE,
        )
        try {
            Run(screen, desktop, assets, stems, settings, gameOver).test()
        } finally {
            screen.dispose()
            desktop.audio.dispose()
        }
    }

    /** Takes the bat down, which is when the game over track takes over. */
    private fun Run.downBat() {
        val probe = RunProbe(screen)
        val health = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        health.hitPoints = 1
        val bat = probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        EntityFactory(probe.world).createShot(
            x = bat.centerX,
            y = bat.centerY,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = false,
        )
        screen.update(TICK_INITIAL * 1.5f)
        assertFalse(health.alive, "the bat should be dead")
        assertTrue(gameOver.isPlaying, "the game over track should have started")
    }

    /**
     * Android brings a run back in a new process before its store has said that music is off, and
     * the stage's music, started meanwhile, played on for the whole run.
     */
    @Test
    fun `music the settings turn out to have off stops`() = run {
        assertTrue(audio.opened.single().isPlaying, "the stage's music should have started")

        settings.musicEnabled = false
        screen.update(TICK_INITIAL)
        assertFalse(audio.opened.single().isPlaying, "the stage's music played on")

        screen.pause()
        screen.update(RESUME_ARMING_SECONDS + 0.1f)
        game.controlHandler.onButtonPress(GameButton.CONFIRM)
        screen.update(TICK_INITIAL)
        screen.update(TICK_INITIAL)
        assertEquals(1, audio.opened.size, "carrying on opened it again")
    }

    /** Leaving the app as the bat falls left the track playing over whatever the player went to. */
    @Test
    fun `the game over track waits for a player who leaves as the bat falls`() = run {
        downBat()

        screen.pause()
        assertFalse(gameOver.isPlaying, "it played on with the player away")
        screen.resume()
        assertFalse(gameOver.isPlaying, "it came back under the pause screen")

        screen.update(RESUME_ARMING_SECONDS + 0.1f)
        game.controlHandler.onButtonPress(GameButton.CONFIRM)
        screen.update(TICK_INITIAL)
        assertTrue(gameOver.isPlaying, "it did not come back with the run")
    }

    @Test
    fun `the game over track plays on across to its screen, and waits there too`() = run {
        downBat()
        var left = (3f / TICK_INITIAL).toInt()
        while (game.currentScreen == null) {
            assertTrue(left-- > 0, "the run never ended")
            screen.update(TICK_INITIAL)
        }
        val over = assertIs<GameOverScreen>(game.currentScreen)
        assertTrue(gameOver.isPlaying, "the change of screens stopped it")
        assertEquals(1 to 0, gameOver.starts to gameOver.pauses, "starts and pauses on the way")

        over.pause()
        assertFalse(gameOver.isPlaying, "it played on with the player away")
        over.resume()
        assertTrue(gameOver.isPlaying, "it did not come back with the player")

        gameOver.reachEnd()
        over.pause()
        over.resume()
        assertFalse(gameOver.isPlaying, "a track that had ended started over")
    }

    private companion object {
        const val CAVE = 2
    }
}
