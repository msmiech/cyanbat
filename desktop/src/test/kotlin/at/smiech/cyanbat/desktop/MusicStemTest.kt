package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.music.MusicDirector
import at.smiech.cyanbat.music.MusicLayer
import at.smiech.cyanbat.resource.GameAssets
import at.smiech.cyanbat.resource.Stage
import at.smiech.cyanbat.resource.StageMusic
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.engine.LayeredMusic
import at.smiech.engine.Quantum
import at.smiech.engine.impl.ImaAdpcmClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The generated stems against the grid the game plays them on.
 *
 * The tempo and meter live in two places: the `tools/generate_*_music.py` script that writes a
 * stage's stems, and the `MusicGrid` in `GameAssets` that the mixer lands its changes on. Nothing
 * else ties them together. Regenerate a piece at a new tempo and forget the grid, and nothing
 * crashes: every layer just comes in a little off the beat, a little further off each time round.
 *
 * So this reads every stage's stems the way the game does and holds them to their grid: whole bars
 * long, every one dividing the longest, so the layers stay in step however long a run goes on. The
 * menu's, the game over's and the victory's tracks, which are generated the same way, are held to
 * the same format.
 *
 * It holds the stems to the ladder the game climbs as well: they are leveled, by
 * `tools/musicsynth.py`, for the levels [MusicDirector] plays them at, which are declared in both.
 */
class MusicStemTest {

    private val stages: List<Stage> = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT).let {
        GameAssets.load(
            it.graphics,
            it.audio
        ).stages
    }

    /** The music that is not layered, from `tools/generate_{menu,game_over,victory}_music.py`. */
    private val tracks = listOf("music/menu.wav", "music/game_over.wav", GameAssets.VICTORY_MUSIC)

    private fun clip(name: String): ImaAdpcmClip {
        val stream = javaClass.getResourceAsStream("/$name")
        assertNotNull(stream, "$name is missing - regenerate it with its tools/generate_*_music.py")
        return ImaAdpcmClip.parse(stream.use { it.readBytes() })
    }

    /**
     * Every piece a stage plays, by the stage: its own, its boss fight's where the boss is fought
     * to a piece of its own, and on the endless stage every piece of its playlist.
     */
    private val pieces: List<Pair<String, StageMusic>> =
        stages.flatMap { stage ->
            stage.playlist.flatMap { it.pieces }.map { "stage ${stage.id}" to it }
        }

    @Test
    fun `every stage has a stem for every layer`() {
        for ((_, piece) in pieces) {
            assertEquals(MusicLayer.entries.size, piece.stems.size)
            piece.stems.forEach { clip(it) }
        }
    }

    @Test
    fun `stems and tracks are stereo at the output rate`() {
        for (name in pieces.flatMap { (_, piece) -> piece.stems } + tracks) {
            val stem = clip(name)
            assertEquals(OUTPUT_RATE, stem.sampleRate, "$name's sample rate")
            assertEquals(2, stem.channels, "$name's channels")
        }
    }

    /**
     * A bar has to be a whole number of frames, or the mixer's grid would drift against the music
     * a fraction of a frame a bar; and each stem a whole number of bars, or it would drift a
     * fraction of a bar each time it came round.
     */
    @Test
    fun `stems are whole bars at the tempo the game lands changes on`() {
        for ((stage, piece) in pieces) {
            val framesPerBar = piece.grid.framesPerBar(OUTPUT_RATE)
            assertEquals(
                framesPerBar,
                round(framesPerBar),
                "$stage (${piece.name}): a bar is not whole frames"
            )
            for (name in piece.stems) {
                val frames = clip(name).frames
                assertEquals(
                    0,
                    frames % framesPerBar.toInt(),
                    "$name is ${frames / framesPerBar} bars long"
                )
            }
        }
    }

    /** A short loop under a long one has to come round a whole number of times per turn of it. */
    @Test
    fun `every stem divides the longest`() {
        for ((_, piece) in pieces) {
            val lengths = piece.stems.associateWith { clip(it).frames }
            val longest = lengths.values.max()
            for ((name, frames) in lengths) {
                assertEquals(
                    0,
                    longest % frames,
                    "$name ($frames frames) against the longest ($longest)"
                )
            }
        }
    }

    /**
     * Something in every stem, and nothing pinned at full scale: the stems are leveled as a set so
     * that even the full mix only rarely reaches the mixer's soft clip, so a single stem that clips
     * on its own was not written by the generator.
     */
    @Test
    fun `stems and tracks carry sound without clipping`() {
        for (name in pieces.flatMap { (_, piece) -> piece.stems } + tracks) {
            val stem = clip(name)
            val samples =
                FloatArray(stem.frames * 2).also { stem.cursor().read(it, 0, stem.frames) }
            val rms = sqrt(samples.sumOf { (it * it).toDouble() } / samples.size)
            val peak = samples.maxOf { abs(it) }
            assertTrue(rms > 0.01, "$name is nearly silent: rms $rms")
            assertTrue(peak < 0.99, "$name reaches full scale: peak $peak")
        }
    }

    /** Takes the director's levels, and plays nothing. */
    private class Levels : LayeredMusic {
        val levels = FloatArray(MusicLayer.entries.size)
        override val layerCount = levels.size
        override val isPlaying = true
        override fun play() = Unit
        override fun pause() = Unit
        override fun setLayerLevel(layer: Int, level: Float, quantum: Quantum, fadeBeats: Float) {
            levels[layer] = level
        }

        override fun setMuffle(amount: Float) = Unit
        override fun setPump(by: Int, depths: List<Float>) = Unit
        override fun setVolume(volume: Float) = Unit
        override fun dispose() = Unit
    }

    /**
     * What the director sets the layers to with each of them the highest up, bottom up: the first
     * wave's combo climbing a rung of its fire at a time.
     */
    private val climb: List<FloatArray> = run {
        val music = Levels()
        val director =
            MusicDirector(music, stages.first().music.grid, bossWave = 5, difficulty = 1f)
        // The bed, pulse, drive, lead, boom, roll, chop and fury; the last two share a rung in the
        // first wave, and part on the second.
        listOf(0 to 1, 0 to 2, 0 to 6, 0 to 13, 0 to 18, 0 to 25, 1 to 25, 1 to 35)
            .map { (wave, combo) ->
                director.update(0.02f, wave, combo, bossFight = false, suspended = false)
                music.levels.copyOf()
            }
    }

    /**
     * A high-pass at [hertz], in place: two poles, which is near enough for telling what a small
     * speaker, or an ear, makes of the bass.
     */
    private fun highPass(samples: FloatArray, hertz: Double) {
        val w = tan(PI * hertz / OUTPUT_RATE)
        val norm = 1 / (1 + sqrt(2.0) * w + w * w)
        val b1 = 2 * (w * w - 1) * norm
        val b2 = (1 - sqrt(2.0) * w + w * w) * norm
        for (side in 0..1) {
            var x1 = 0.0
            var x2 = 0.0
            var y1 = 0.0
            var y2 = 0.0
            for (i in side until samples.size step 2) {
                val x = samples[i].toDouble()
                val y = norm * (x - 2 * x1 + x2) - b1 * y1 - b2 * y2
                x2 = x1
                x1 = x
                y2 = y1
                y1 = y
                samples[i] = y.toFloat()
            }
        }
    }

    /**
     * The reason the stems are leveled as they are: each layer adds an audible step as it arrives,
     * in full and on a phone, and none is so large that it drowns what it arrives over. The tune
     * once came in as loud as everything under it, and the layers past it could hardly be heard.
     */
    @Test
    fun `the music climbs a step with every layer`() {
        for ((stage, piece) in pieces.distinctBy { (_, piece) -> piece.name }) {
            val clips = piece.stems.map { clip(it) }
            // Once through the longest stem; the shorter ones come round again under it.
            val frames = clips.maxOf { it.frames }
            val stems = clips.map { clip ->
                val cursor = clip.cursor()
                FloatArray(frames * 2).also { cursor.read(it, 0, frames) }
            }
            for ((hearing, hertz) in listOf("in full" to 60.0, "on a phone" to 300.0)) {
                val heard = stems.map { stem -> stem.copyOf().also { highPass(it, hertz) } }
                val loudness = climb.map { levels ->
                    var power = 0.0
                    for (i in 0 until frames * 2) {
                        var sample = 0f
                        for (layer in heard.indices) sample += heard[layer][i] * levels[layer]
                        power += sample * sample
                    }
                    10 * log10(power / (frames * 2))
                }
                for ((layer, step) in loudness.zipWithNext { a, b -> b - a }.withIndex()) {
                    val name = MusicLayer.entries[layer + 1]
                    assertTrue(
                        step in 0.2..4.0,
                        "$stage (${piece.name}): $name adds $step dB $hearing"
                    )
                }
            }
        }
    }

    /** What the mixer rounds off of the full mix is rare enough not to be heard. */
    @Test
    fun `the full mix only rarely reaches the mixer's knee`() {
        for ((stage, piece) in pieces.distinctBy { (_, piece) -> piece.name }) {
            val clips = piece.stems.map { clip(it) }
            val frames = clips.maxOf { it.frames }
            val mix = FloatArray(frames * 2)
            for ((layer, clip) in clips.withIndex()) {
                val stem = FloatArray(frames * 2)
                clip.cursor().read(stem, 0, frames)
                for (i in mix.indices) mix[i] += stem[i] * climb.last()[layer]
            }
            val over = mix.count { abs(it) > 0.9f }.toDouble() / mix.size
            assertTrue(over < 0.004, "$stage (${piece.name}): $over of the full mix is over it")
        }
    }

    private companion object {
        /** What the generators write, and so the rate the mixer runs at. */
        const val OUTPUT_RATE = 22050
    }
}
