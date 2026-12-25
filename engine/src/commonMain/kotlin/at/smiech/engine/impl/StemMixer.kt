package at.smiech.engine.impl

import at.smiech.engine.MusicGrid
import at.smiech.engine.Quantum
import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.tan
import kotlin.math.tanh

/**
 * The platform-independent core of a [at.smiech.engine.LayeredMusic]: decoding the stems, mixing
 * them at their levels, and landing each level change on the grid. A platform wraps it in a thread
 * that pulls frames from [render] and writes them to a device.
 *
 * Two threads touch it. The game thread only calls the setters, which publish orders the audio
 * thread reads once per chunk; everything else belongs to the audio thread. Each order is an
 * immutable object swapped in whole, so no lock is needed (and common code could not take one).
 *
 * Every stem moves on with every chunk, audible or not, because a stem's position is how far it has
 * been read: one left standing while silent would come back out of step. Only what is heard is
 * decoded, though, so a stage's opening costs the one or two stems it plays rather than all eight.
 *
 * Music loops unless told otherwise; see [isLooping]. Single tracks played once, like the game
 * over's, go through here too, so all music is decoded the same way on every platform.
 */
class StemMixer(stems: List<ImaAdpcmClip>, grid: MusicGrid) {
    init {
        require(stems.isNotEmpty()) { "Layered music needs at least one stem" }
        require(stems.all { it.sampleRate == stems[0].sampleRate }) {
            "Every stem has to share one sample rate"
        }
    }

    val sampleRate: Int = stems[0].sampleRate
    val layerCount: Int = stems.size

    private val framesPerBeat = grid.framesPerBeat(sampleRate)
    private val framesPerBar = grid.framesPerBar(sampleRate)
    private val cursors = stems.map { it.cursor() }
    private val layers = Array(layerCount) { Layer() }

    /** Once through the music: its longest stem, which every shorter one divides. */
    private val length = stems.maxOf { it.frames }.toLong()

    /**
     * Game thread. Whether the music starts over at its end, as layered music always does, or stops
     * there; see [hasEnded]. Turned off mid-loop, the music stops at the end of the current pass.
     */
    @Volatile
    var isLooping = true

    // Written by the game thread, read by the audio thread.
    @Volatile
    private var orders: Array<Order?> = arrayOfNulls(layerCount)

    @Volatile
    private var muffleTarget = 0f

    @Volatile
    private var volumeTarget = 1f

    @Volatile
    private var pump: Pump? = null

    /** Frames rendered since the top. The grid is counted from here, as the stems are. */
    var position = 0L
        private set

    /**
     * Audio thread. True once music that does not loop has played to its end. From there it renders
     * silence, and the next [fadeTransport] on starts it again from the top.
     */
    var hasEnded = false
        private set

    private var muffle = 0f
    private var volume = 1f
    private var transport = 1f
    private var transportTarget = 1f

    // The low-pass filter's state, per channel.
    private var leftState1 = 0f
    private var leftState2 = 0f
    private var rightState1 = 0f
    private var rightState2 = 0f

    // How loud the pumping layer is: as it strikes, and lagging behind that; see [follow].
    private var strike = 0f
    private var sustain = 0f

    private val mix = FloatArray(CHUNK_FRAMES * 2)

    /** How much of its dip each layer takes at each frame of the chunk, 0 to 1; see [follow]. */
    private val dips = FloatArray(CHUNK_FRAMES)
    private val stem = FloatArray(CHUNK_FRAMES * 2)

    private val openHz = minOf(OPEN_HZ, OPEN_FRACTION_OF_RATE * sampleRate)
    private val smoothing = 1f - exp(-CHUNK_FRAMES / (GLIDE_SECONDS * sampleRate))
    private val transportStep = 1f / (sampleRate * DECLICK_SECONDS)
    private val strikeRise = perFrame(STRIKE_RISE_SECONDS)
    private val strikeFall = perFrame(STRIKE_FALL_SECONDS)
    private val sustainPace = perFrame(SUSTAIN_SECONDS)

    /** Game thread. See [at.smiech.engine.LayeredMusic.setLayerLevel]. */
    fun setLayerLevel(layer: Int, level: Float, quantum: Quantum, fadeBeats: Float) {
        require(layer in 0 until layerCount) { "No layer $layer in music of $layerCount" }
        val next = orders.copyOf()
        next[layer] = Order(level.coerceIn(0f, 1f), quantum, fadeBeats.coerceAtLeast(0f))
        orders = next
    }

    /** Game thread. See [at.smiech.engine.LayeredMusic.setMuffle]. */
    fun setMuffle(amount: Float) {
        muffleTarget = amount.coerceIn(0f, 1f)
    }

    /** Game thread. See [at.smiech.engine.LayeredMusic.setPump]. */
    fun setPump(by: Int, depths: List<Float>) {
        require(by in 0 until layerCount) { "No layer $by in music of $layerCount" }
        require(depths.size == layerCount) { "${depths.size} depths for $layerCount layers" }
        pump = Pump(by, FloatArray(layerCount) { depths[it].coerceIn(0f, 1f) })
    }

    /** Game thread. See [at.smiech.engine.LayeredMusic.setVolume]. */
    fun setVolume(volume: Float) {
        volumeTarget = volume.coerceIn(0f, 1f)
    }

    /**
     * Audio thread. Fades the output to silence, or back up from it, over a few milliseconds, so a
     * pause does not cut a waveform mid-cycle and click. The music's position keeps advancing
     * during the fade; a platform pauses its device once [isSilenced] is true.
     *
     * Music that has played to its end starts again from the top when faded back on.
     */
    fun fadeTransport(on: Boolean) {
        if (on && hasEnded) rewind()
        transportTarget = if (on) 1f else 0f
    }

    /** Audio thread. True once a fade out asked for by [fadeTransport] has finished. */
    val isSilenced: Boolean get() = transportTarget == 0f && transport == 0f

    /** Audio thread. Fills [out] with the next [frames] frames, interleaved 16-bit stereo. */
    fun render(out: ShortArray, frames: Int) {
        var done = 0
        while (done < frames) {
            val count = minOf(CHUNK_FRAMES, frames - done)
            renderChunk(out, done, count)
            done += count
        }
    }

    private fun renderChunk(out: ShortArray, offset: Int, count: Int) {
        takeOrders()

        // Music that does not loop plays to the end of the current pass; the rest of the chunk, and
        // every chunk after it, is silence.
        val audible = when {
            hasEnded -> 0
            isLooping -> count
            else -> {
                val untilEnd = length - position % length
                if (untilEnd <= count) hasEnded = true
                minOf(untilEnd, count.toLong()).toInt()
            }
        }

        mix.fill(0f, 0, count * 2)
        if (audible > 0) {
            // The pumping layer first and alone, so the mix is its sound for [follow] to read.
            val pump = pump
            val pumping = pump != null && follow(add(pump.by, audible, depth = 0f), audible)
            for (index in layers.indices) {
                if (index == pump?.by) continue
                add(index, audible, if (pumping) pump.depths[index] else 0f)
            }
        }

        // Glided once per chunk and interpolated across it, so a caller setting these every frame
        // gets a smooth curve rather than chunk-wide steps.
        val volumeFrom = volume
        volume += (volumeTarget - volume) * smoothing
        val wetFrom = wetFor(muffle)
        muffle += (muffleTarget - muffle) * smoothing
        val wetTo = wetFor(muffle)
        val filter = Svf(cutoffFor(muffle), sampleRate)

        for (f in 0 until count) {
            val t = (f + 1).toFloat() / count
            val gain = volumeFrom + (volume - volumeFrom) * t
            val wet = wetFrom + (wetTo - wetFrom) * t
            transport = when {
                transport < transportTarget -> minOf(transportTarget, transport + transportStep)
                transport > transportTarget -> max(transportTarget, transport - transportStep)
                else -> transport
            }

            val left = mix[2 * f]
            val right = mix[2 * f + 1]

            var v3 = left - leftState2
            var v1 = filter.a1 * leftState1 + filter.a2 * v3
            var v2 = leftState2 + filter.a2 * leftState1 + filter.a3 * v3
            leftState1 = 2f * v1 - leftState1
            leftState2 = 2f * v2 - leftState2
            val lowLeft = v2

            v3 = right - rightState2
            v1 = filter.a1 * rightState1 + filter.a2 * v3
            v2 = rightState2 + filter.a2 * rightState1 + filter.a3 * v3
            rightState1 = 2f * v1 - rightState1
            rightState2 = 2f * v2 - rightState2
            val lowRight = v2

            val level = gain * transport
            out[2 * (offset + f)] = toPcm((left + (lowLeft - left) * wet) * level)
            out[2 * (offset + f) + 1] = toPcm((right + (lowRight - right) * wet) * level)
        }
        flushDenormals()
        position += count
    }

    /**
     * Decodes the next [frames] frames of layer [index] and adds them to the mix at its level,
     * dipping by [depth] of [dips]. False if it is silent throughout and added nothing; its stem is
     * then only moved on.
     */
    private fun add(index: Int, frames: Int, depth: Float): Boolean {
        val layer = layers[index]
        if (layer.isSilentThrough(position, position + frames)) {
            cursors[index].skip(frames)
            return false
        }
        cursors[index].read(stem, 0, frames)
        for (f in 0 until frames) {
            val gain = layer.gainAt(position + f) * (1f - depth * dips[f])
            mix[2 * f] += stem[2 * f] * gain
            mix[2 * f + 1] += stem[2 * f + 1] * gain
        }
        layer.settle(position + frames)
        return true
    }

    /**
     * Works out [dips] from the mix, which holds the pumping layer alone. False if there are none,
     * as whenever that layer has been silent for a moment.
     *
     * It reads a level off the layer that jumps with a strike, and another that lags behind the
     * first, and dips by how far apart they are. So a note's start is a dip and the rest of it is
     * not, however long an 808 rings, and the dip is as deep whatever level the stem is at. The
     * second follows the first rather than the sound: a ringing note's peaks stand over its average
     * for as long as it rings, and measured against that it would hold the layers down throughout.
     */
    private fun follow(heard: Boolean, frames: Int): Boolean {
        if (!heard && strike < SILENCE) {
            strike = 0f
            sustain = 0f
            return false
        }
        for (f in 0 until frames) {
            val level = max(abs(mix[2 * f]), abs(mix[2 * f + 1]))
            strike += (level - strike) * (if (level > strike) strikeRise else strikeFall)
            sustain += (strike - sustain) * sustainPace
            dips[f] = (REACH * (strike - sustain) / (strike + SILENCE)).coerceIn(0f, 1f)
        }
        return true
    }

    /** How much of the way a one-pole follower goes each frame to take [seconds] over most of it. */
    private fun perFrame(seconds: Float): Float = 1f - exp(-1f / (seconds * sampleRate))

    /** Picks up whatever the game thread has ordered since the last chunk. */
    private fun takeOrders() {
        val current = orders
        for (index in layers.indices) {
            val order = current[index] ?: continue
            val layer = layers[index]
            if (order === layer.seen) continue
            layer.seen = order
            schedule(layer, order)
        }
    }

    /**
     * Takes every stem, and the grid, back to the first frame. Each layer keeps its level, and its
     * latest order is scheduled again from the new top.
     */
    private fun rewind() {
        for (index in layers.indices) {
            val layer = layers[index]
            val level = layer.gainAt(position)
            layer.current = Ramp(0L, 0L, level, level)
            layer.pending = null
            layer.seen = null
            cursors[index].rewind()
        }
        position = 0L
        hasEnded = false
        strike = 0f
        sustain = 0f
    }

    /**
     * Schedules [order] on the grid. It replaces an order still waiting for its boundary: the layer
     * carries on as it was until the new one lands, which then fades from wherever that leaves it.
     */
    private fun schedule(layer: Layer, order: Order) {
        val now = position
        val fade = max(MIN_FADE_FRAMES, (order.fadeBeats * framesPerBeat).roundToLong())
        layer.pending = null
        val rising = order.level > layer.current.to
        val unit = if (order.quantum == Quantum.BAR) framesPerBar else framesPerBeat

        val start: Long
        val end: Long
        when {
            order.quantum == Quantum.IMMEDIATE -> {
                start = now
                end = now + fade
            }
            // A layer coming in must be fully up on the beat, where its first note lands, so it
            // fades in just before.
            rising -> {
                end = nextBoundary(now + fade, unit)
                start = end - fade
            }
            // One going out plays the beat it leaves on and fades after it.
            else -> {
                start = nextBoundary(now, unit)
                end = start + fade
            }
        }

        val ramp = Ramp(start, end, layer.current.at(start), order.level)
        if (start <= now) layer.current = ramp else layer.pending = ramp
    }

    /** The first grid line at or after [atLeast], lines falling every [unit] frames from the top. */
    private fun nextBoundary(atLeast: Long, unit: Double): Long {
        val k = ceil(atLeast / unit)
        val frame = round(k * unit).toLong()
        return if (frame >= atLeast) frame else round((k + 1) * unit).toLong()
    }

    /**
     * The filter opens exponentially as the muffle lifts, which is how a sweep sounds even. With no
     * muffle it is out of the signal altogether rather than wide open; [wetFor] crossfades it in
     * while its cutoff is still too high for the switch to be heard.
     */
    private fun cutoffFor(muffle: Float): Float = openHz * (FLOOR_HZ / openHz).pow(muffle)

    /** How much of the filtered signal replaces the dry one at [muffle]. */
    private fun wetFor(muffle: Float): Float = (muffle * WET_PER_MUFFLE).coerceAtMost(1f)

    /** Very small floats are slow on some processors, and a filter in silence decays toward them. */
    private fun flushDenormals() {
        if (abs(leftState1) < DENORMAL) leftState1 = 0f
        if (abs(leftState2) < DENORMAL) leftState2 = 0f
        if (abs(rightState1) < DENORMAL) rightState1 = 0f
        if (abs(rightState2) < DENORMAL) rightState2 = 0f
    }

    private fun toPcm(sample: Float): Short = (softClip(sample) * 32767f).toInt().toShort()

    /**
     * Linear below [CLIP_KNEE], rounded off above it. The stems leave headroom with every layer up,
     * so this only catches a rare coinciding peak, and a rounded peak sounds far better than a
     * wrapped one.
     */
    private fun softClip(x: Float): Float {
        val magnitude = abs(x)
        if (magnitude <= CLIP_KNEE) return x
        val over = (magnitude - CLIP_KNEE) / (1f - CLIP_KNEE)
        val clipped = CLIP_KNEE + (1f - CLIP_KNEE) * tanh(over)
        return if (x < 0f) -clipped else clipped
    }

    /** What the game thread last asked of one layer. */
    private class Order(val level: Float, val quantum: Quantum, val fadeBeats: Float)

    /** The layer the others give way to, and how far each does; see [setPump]. */
    private class Pump(val by: Int, val depths: FloatArray)

    /** A straight line from [from] at [start] to [to] at [end], held flat either side. */
    private class Ramp(val start: Long, val end: Long, val from: Float, val to: Float) {
        fun at(frame: Long): Float = when {
            frame <= start -> from
            frame >= end -> to
            else -> from + (to - from) * ((frame - start).toFloat() / (end - start))
        }
    }

    /** One stem's level over time, as the audio thread schedules it. */
    private class Layer {
        var current = Ramp(0L, 0L, 0f, 0f)

        /** A ramp waiting for its grid line, which takes over from [current] once reached. */
        var pending: Ramp? = null

        /** The last order scheduled, so an unchanged one is not scheduled again. */
        var seen: Order? = null

        fun gainAt(frame: Long): Float {
            val next = pending
            return if (next != null && frame >= next.start) next.at(frame) else current.at(frame)
        }

        /** Hands over to the pending ramp once [frame] has passed its start. */
        fun settle(frame: Long) {
            val next = pending ?: return
            if (frame >= next.start) {
                current = next
                pending = null
            }
        }

        fun isSilentThrough(from: Long, until: Long): Boolean {
            val next = pending
            return !(next != null && next.start < until) && current.to == 0f && current.end <= from
        }
    }

    /**
     * Coefficients of a two-pole state variable low-pass in topology-preserving form, which stays
     * stable while its cutoff is swept.
     */
    private class Svf(cutoffHz: Float, sampleRate: Int) {
        val a1: Float
        val a2: Float
        val a3: Float

        init {
            val g = tan(PI * cutoffHz / sampleRate).toFloat()
            a1 = 1f / (1f + g * (g + DAMPING))
            a2 = g * a1
            a3 = g * a2
        }
    }

    private companion object {
        /** Frames mixed at a time: small enough that a glide is smooth, large enough to be cheap. */
        const val CHUNK_FRAMES = 256

        /** How long [setMuffle] and [setVolume] take to get most of the way to a new value. */
        const val GLIDE_SECONDS = 0.03f

        /** A pause fades out over this rather than cutting mid-waveform. */
        const val DECLICK_SECONDS = 0.01f

        /** The shortest fade a layer is given, however short it is asked to be: 2 ms, no click. */
        const val MIN_FADE_FRAMES = 48L

        /**
         * How fast a strike of the pumping layer is heard, and how long it takes to let go: quick
         * enough to be out of the way of the strike itself, slow enough down that it swells back
         * rather than flutters with the bass's own cycles.
         */
        const val STRIKE_RISE_SECONDS = 0.004f
        const val STRIKE_FALL_SECONDS = 0.09f

        /** How far the lagging level is behind: about as long as the layers take to swell back. */
        const val SUSTAIN_SECONDS = 0.25f

        /**
         * How much a strike over a note still ringing counts for: at this, one a third louder than
         * what it lands on takes the whole dip, as the 808s' do, which seldom fall silent between.
         */
        const val REACH = 4f

        /** A level too low to pump anything by, some 60 dB down. */
        const val SILENCE = 1e-3f

        /** The muffle filter's cutoff with no muffle, before it is taken out of the signal. */
        const val OPEN_HZ = 9000f
        const val OPEN_FRACTION_OF_RATE = 0.45f

        /** Where a full muffle closes the filter down to: the bass and the thump of the drums. */
        const val FLOOR_HZ = 250f

        /** How fast the filter is crossfaded in as the muffle rises from nothing. */
        const val WET_PER_MUFFLE = 6f

        /** 1/Q. A little under the flat 1.41, for a hint of resonance as the filter sweeps. */
        const val DAMPING = 1.1f

        const val CLIP_KNEE = 0.9f
        const val DENORMAL = 1e-15f
    }
}
