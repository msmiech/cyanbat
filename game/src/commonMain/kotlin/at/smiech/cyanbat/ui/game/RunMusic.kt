package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.CyanBatEnvironment
import at.smiech.cyanbat.music.MusicDirector
import at.smiech.cyanbat.resource.GameAssets
import at.smiech.cyanbat.resource.Stage
import at.smiech.cyanbat.resource.StageMusic
import at.smiech.cyanbat.service.EnemyGenerator
import at.smiech.engine.Game
import at.smiech.engine.LayeredMusic
import at.smiech.engine.Music
import kotlin.random.Random

/**
 * What a run plays: the stage's layered music and the [MusicDirector] turning the run into its
 * layers, the fanfare of a won stage, and the game over track from the bat's death on. It keeps to
 * the player's music setting, and remembers what a pause cut off.
 *
 * When each plays is the run's to say. The stage's music and the fanfare are owned here and let go
 * by [dispose]; the game over track is the assets', since it plays on across the change of screens.
 *
 * @param generator whose boss and rounds say which piece is due.
 * @param round the endless stage's current round, from zero; null on a stage.
 */
internal class RunMusic(
    private val game: Game,
    private val env: CyanBatEnvironment,
    private val stage: Stage,
    private val generator: EnemyGenerator,
    private val round: () -> Int?,
) {
    /** The order the endless stage's remixes take their turns in, shuffled for the run. */
    private val remixOrder = stage.playlist.drop(1).shuffled(Random.Default)

    /**
     * The stage's music, opened the first time it plays, so a run with music off reads no stems.
     * Owned by the run rather than the assets.
     */
    private var layers: LayeredMusic? = null

    /** Turns the run into the music's layers. Opened with [layers]. */
    private var director: MusicDirector? = null

    /** The won stage's fanfare, opened when it first plays; see [GameAssets.VICTORY_MUSIC]. */
    private var fanfare: Music? = null

    /** Set when a pause cut the fanfare short, so that resuming carries it on; see [hold]. */
    private var fanfareHeld = false

    /** [fanfareHeld], for the game over track. */
    private var gameOverHeld = false

    private val enabled: Boolean get() = env.audioSettings.musicEnabled

    /**
     * Starts or resumes the stage's music, if music is enabled, opening it the first time.
     *
     * @param bossArriving the boss is arriving with it, and its entrance plays from the first note.
     */
    fun play(bossArriving: Boolean = false) {
        if (!enabled) return
        val playing = layers
        if (playing == null) {
            open(bossArriving)?.play()
        } else {
            if (bossArriving) director?.onBossArrived()
            playing.play()
        }
    }

    /** Holds the stage's music where it is, for a won stage or a lost run to be heard over. */
    fun pause() {
        layers?.pause()
    }

    /** Stops the stage's music for good: the next to play opens its own, from the top. */
    fun stop() {
        layers?.dispose()
        layers = null
        director = null
    }

    /**
     * Stops the stage's music when the settings have music off. [play] asks first, but a host's
     * store can answer a frame or two into the run, as Android's does when the system brings a run
     * back in a new process, and until it has the settings say music is on.
     */
    fun silenceIfOff() {
        if (layers != null && !enabled) stop()
    }

    /** Hands the director where the run stands, once a frame; see [MusicDirector.update]. */
    fun steer(deltaTime: Float, comboMultiplier: Int, suspended: Boolean) {
        director?.update(
            deltaTime,
            waveIndex = generator.currentWave.index,
            comboMultiplier = comboMultiplier,
            bossFight = generator.bossSpawned,
            suspended = suspended,
        )
    }

    /**
     * The boss arrives: the drums' weight breaks off for a bar while the rest drives on, and
     * everything slams in on the downbeat. For a stage whose boss has a piece of its own, the
     * stage's music stops dead and the boss's opens in that break.
     */
    fun onBossArrived() {
        if (stage.music.boss != null && layers != null) {
            stop()
            play(bossArriving = true)
        } else {
            director?.onBossArrived()
        }
    }

    /** The boss enters its next phase. */
    fun onBossPhaseChanged() {
        director?.onBossPhaseChanged()
    }

    /** The bat is hit. */
    fun onPlayerHit() {
        director?.onPlayerHit()
    }

    /**
     * The piece due now: the stage's own, or once the boss is here, the boss fight's, for a stage
     * that has one.
     */
    private val score: StageMusic
        get() = round()?.let(::playlistPiece)
            ?: stage.music.boss?.takeIf { generator.bossSpawned }
            ?: stage.music

    /**
     * The piece an endless round is flown to: the stage's own theme on the first and every third
     * after, the remixes taking turns between, in the run's shuffled order. A round's boss is
     * fought to its round's piece.
     */
    private fun playlistPiece(round: Int): StageMusic {
        if (round % THEME_EVERY == 0 || remixOrder.isEmpty()) return stage.music
        return remixOrder[(round - round / THEME_EVERY - 1) % remixOrder.size]
    }

    /** Opens [score]'s stems and a director for them, or returns null without audio. */
    private fun open(bossArriving: Boolean): LayeredMusic? {
        val audio = game.audio ?: return null
        val score = score
        return audio.newLayeredMusic(score.stems, score.grid).also {
            layers = it
            director = MusicDirector(
                it,
                score.grid,
                generator.progression.bossWave,
                generator.progression.difficulty,
                stage.endless,
                bossArriving,
            )
        }
    }

    /** Hands playback to the victory's fanfare, opening it the first time. */
    fun playFanfare() {
        if (!enabled) return
        val audio = game.audio ?: return
        (fanfare ?: audio.newMusic(GameAssets.VICTORY_MUSIC).also { fanfare = it }).play()
    }

    /** Lets the fanfare go, whether or not it still rings. */
    fun stopFanfare() {
        fanfare?.dispose()
        fanfare = null
        fanfareHeld = false
    }

    /** The bat is going down: the stage's music gives way to the game over track. */
    fun playGameOver() {
        pause()
        if (enabled) env.assets.audio.gameOverMusic.play()
    }

    /** The run is paused: holds whatever plays. */
    fun hold() {
        pause()
        // Held only while still playing: one that has ended would restart from the top.
        fanfare?.takeIf { it.isPlaying }?.let {
            it.pause()
            fanfareHeld = true
        }
        // The bat is falling, and the game over track already plays; held as the fanfare is.
        val gameOver = env.assets.audio.gameOverMusic
        if (gameOver.isPlaying) {
            gameOver.pause()
            gameOverHeld = true
        }
    }

    /** Carries the fanfare on from where [hold] cut it off, if it did. */
    fun resumeFanfare() {
        if (!fanfareHeld) return
        fanfareHeld = false
        fanfare?.play()
    }

    /** Carries the game over track on from where [hold] cut it off, if it did. */
    fun resumeGameOver() {
        if (!gameOverHeld) return
        gameOverHeld = false
        env.assets.audio.gameOverMusic.play()
    }

    /** Lets go of what the run opened, or it would play on over the next screen's. */
    fun dispose() {
        stop()
        stopFanfare()
    }

    private companion object {
        /** How often the endless stage's own theme comes round: every this many rounds. */
        const val THEME_EVERY = 3
    }
}
