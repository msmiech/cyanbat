package at.smiech.cyanbat.music

import at.smiech.cyanbat.music.MusicDirector.Companion.BREAK
import at.smiech.cyanbat.music.MusicDirector.Companion.COMBO_RUNGS
import at.smiech.cyanbat.music.MusicDirector.Companion.COMBO_STEP
import at.smiech.cyanbat.music.MusicDirector.Companion.ENDLESS_WAVE_RISE
import at.smiech.cyanbat.music.MusicDirector.Companion.WAVE_RISE
import at.smiech.cyanbat.ui.game.ComboHeat
import at.smiech.engine.LayeredMusic
import at.smiech.engine.MusicGrid
import at.smiech.engine.Quantum
import kotlin.math.max

/**
 * Decides, frame by frame, how much of a stage's music is playing and how it sounds.
 *
 * Two inputs set how many layers are up, so the music is only as intense as the fighting. Progress
 * through the stage raises a floor: the cave's opening minute is its bed alone, and by the last
 * wave the drums are in regardless. The combo builds on that floor, and a hit takes it away again,
 * so the player hears how well they are doing. A lost streak winds the music down rather than
 * cutting it: the layers it had built go a beat apart, the top one first, each fading over its beat.
 *
 * The combo is heard on the HUD's heat ladder ([ComboHeat]): each rung it names,
 * HOT to SUPERNOVA, is a step of the music, so a new title on screen and a new
 * layer arrive together. Under the tune a layer takes two rungs, over it one, so
 * the hottest streaks get the 808s, rolling hats and chopped voices a rung apart.
 * SUPERNOVA adds the boss's heavy layer; past it the music has nothing left to add.
 *
 * The kit and the tune, which take two rungs each, spend the first of them far off: quiet under the
 * mix, a promise of what the next rung brings, so that no rung goes by unheard ([Place]).
 *
 * The layers make room for each other as they stack up ([STANDING]). One steps back for another in
 * its own register - the bass's sub for the 808s, the pads for the tune - so each arrival is heard
 * rather than piled on, and the tune moves up as the beat grows, to stay on top of it. The 808s also
 * pump: the pads and the bass dip as each one strikes ([PUMP]).
 *
 * At the edges of the action, a hit is a thud, the music briefly ducking under a
 * low-pass; the level-up dialog, which holds the run still, keeps the music going
 * under a muffle that lifts as the pick is made.
 *
 * The boss gets an entrance: a break, where the weight of the drums - the kit, the 808s and the
 * heavy layer - drops out while the bass, the rolling hats, the tune and the voices drive on, and
 * then a slam on a downbeat with everything, [MusicLayer.FURY] included. Each of its phase changes
 * gets a shorter break of its own. The music never falls back to its bed in the fight: a boss is
 * the most intense the stage gets, and a fight gone quiet for a bar at every phase sounded as if it
 * had ended. Its exit is the screen's: the music stops dead as the boss goes down, handing over to
 * the victory fanfare.
 *
 * Every layer change lands on the beat, or for a slam, the heavy layer or the tune on the bar,
 * because [LayeredMusic] schedules it; this class only says what should be playing.
 *
 * On the endless stage there is no last wave for the floor to rise toward: it rises with every wave
 * of the run instead ([endlessIntensity]), with the combo building on it as ever, so the layers come
 * in one by one as the run goes on until the whole piece is up whatever the streak, and from
 * [ENDLESS_FURY_WAVE] the heavy layer stays in too.
 *
 * @param bossWave the wave the boss arrives on; the floor rises across the waves before it.
 * @param difficulty the stage's own, where stage 1 is 1: a harder stage opens on a higher floor.
 * @param endless whether this is the endless stage's music, whose floor rises with the run's waves.
 * @param bossArriving the music is opened for the boss's arrival, a piece of the boss's own: it
 *   starts in the break, from its first note, rather than on its bed.
 */
class MusicDirector(
    private val music: LayeredMusic,
    grid: MusicGrid,
    private val bossWave: Int,
    private val difficulty: Float,
    private val endless: Boolean = false,
    bossArriving: Boolean = false,
) {
    /** What each layer was last set to, so a level is only ordered when it changes. */
    private val ordered = FloatArray(MusicLayer.entries.size)

    /** Where each layer stands: the combo's and the wave's doing, whatever a break has cut. */
    private val places = Array(MusicLayer.entries.size) { Place.OUT }

    private val beatSeconds = (60.0 / grid.beatsPerMinute).toFloat()
    private val barSeconds = beatSeconds * grid.beatsPerBar

    /** Which layers came forward this frame; only [update]'s, kept to spare it an allocation. */
    private val arriving = BooleanArray(MusicLayer.entries.size)

    /** Time left in a break; above zero, only the [BREAK] layers are up over the bed. */
    private var breakSeconds = 0f

    /** Set as a break runs out: the next orders are the slam, and land on a downbeat. */
    private var slamming = false

    /** Time until a lost streak may take another layer away; see [update]. */
    private var releaseSeconds = 0f

    /** How much of a hit's thud is left, from 1 as it lands to 0 once it has passed. */
    private var thud = 0f

    init {
        music.setPump(MusicLayer.BOOM.ordinal, MusicLayer.entries.map { PUMP[it] ?: 0f })
        places[MusicLayer.BED.ordinal] = Place.NEAR
        if (bossArriving) {
            // Nothing has played yet, so the break is up from the top rather than a beat in.
            places.fill(Place.NEAR)
            for (layer in BREAK) order(layer, level(layer), Quantum.IMMEDIATE, fadeBeats = 0f)
            onBossArrived()
        }
        val bed = level(MusicLayer.BED)
        order(MusicLayer.BED, bed, Quantum.IMMEDIATE, fadeBeats = 0f)
    }

    /**
     * Brings the music into line with the run. Called every frame, whatever the run is doing, so a
     * muffle can lift while the world stands still.
     *
     * @param suspended the run is holding still for the player to choose something.
     */
    fun update(
        deltaTime: Float,
        waveIndex: Int,
        comboMultiplier: Int,
        bossFight: Boolean,
        suspended: Boolean,
    ) {
        thud = max(0f, thud - deltaTime / THUD_SECONDS)
        releaseSeconds = max(0f, releaseSeconds - deltaTime)
        if (breakSeconds > 0f) {
            breakSeconds -= deltaTime
            if (breakSeconds <= 0f) slamming = true
        }
        val breaking = breakSeconds > 0f
        val intensity =
            if (endless) endlessIntensity(waveIndex, comboMultiplier) else intensity(
                waveIndex,
                bossWave,
                comboMultiplier,
                difficulty
            )

        // A layer called for comes in at once. A lost streak takes one away a beat, from the top
        // down, so a hit at a high streak winds the music down over a few beats instead of
        // collapsing it to the floor at once.
        var release: MusicLayer? = null
        for (layer in LAYERED) {
            val called = when {
                breaking || bossFight -> Place.NEAR
                layer == MusicLayer.FURY ->
                    if (comboMultiplier >= ComboHeat.SUPERNOVA ||
                        endless && waveIndex >= ENDLESS_FURY_WAVE
                    ) Place.NEAR else Place.OUT

                else -> place(layer, intensity)
            }
            val before = places[layer.ordinal]
            if (called < before) release = layer
            arriving[layer.ordinal] = called > before
            if (called > before) places[layer.ordinal] = called
        }
        if (release != null && releaseSeconds <= 0f) {
            places[release.ordinal] = if (release == MusicLayer.FURY) Place.OUT
            else place(release, intensity)
            releaseSeconds = beatSeconds
        } else {
            release = null
        }

        for (layer in MusicLayer.entries) {
            // The heavy layer always comes in on a downbeat, for the boss's slam or a supernova
            // streak alike, and so does the tune, to start on a phrase of it.
            val quantum = if (layer in ON_THE_BAR) Quantum.BAR else Quantum.BEAT
            when {
                // The break is a cut, all at once on the beat: the gap is what makes the slam land.
                breaking && layer != MusicLayer.BED && layer !in BREAK ->
                    order(layer, 0f, Quantum.BEAT, BREAK_FADE_BEATS)

                slamming -> order(layer, level(layer), Quantum.BAR, SLAM_FADE_BEATS)
                layer == release -> order(layer, level(layer), Quantum.BEAT, RELEASE_FADE_BEATS)
                arriving[layer.ordinal] && places[layer.ordinal] == Place.FAR ->
                    order(layer, level(layer), Quantum.BEAT, FAR_FADE_BEATS)

                arriving[layer.ordinal] ->
                    order(layer, level(layer), quantum, LayeredMusic.DEFAULT_FADE_BEATS)
                // Making room for another, or taking it back.
                else -> order(layer, level(layer), quantum, STANDING_FADE_BEATS)
            }
        }
        slamming = false

        music.setMuffle(maxOf(if (suspended) SUSPENDED_MUFFLE else 0f, thud * THUD_MUFFLE))
        music.setVolume(if (suspended) SUSPENDED_VOLUME else 1f - thud * THUD_DIP)
    }

    /** The bat took a hit. The combo it cost is read on the next [update]; this is the thud. */
    fun onPlayerHit() {
        thud = 1f
    }

    /** The boss is here: a break of most of a bar, then everything slams in on a downbeat. */
    fun onBossArrived() {
        breakSeconds = barSeconds * ARRIVAL_BREAK_BARS
    }

    /**
     * The boss has changed phase: a shorter break than its arrival's, so the phase is marked
     * without the music letting go of the fight.
     */
    fun onBossPhaseChanged() {
        breakSeconds = barSeconds * PHASE_BREAK_BARS
    }

    /** How loud [layer] is where it stands, making room for whatever has arrived over it. */
    private fun level(layer: MusicLayer): Float = when (places[layer.ordinal]) {
        Place.OUT -> 0f
        Place.FAR -> FORESHADOWED[layer] ?: 0f
        Place.NEAR -> {
            var level = 1f
            for (move in STANDING[layer].orEmpty()) {
                if (places[move.arriving.ordinal] == Place.NEAR) level = move.level
            }
            level
        }
    }

    /** Sets [layer] to [level], unless that is what it was last set to. */
    private fun order(layer: MusicLayer, level: Float, quantum: Quantum, fadeBeats: Float) {
        if (ordered[layer.ordinal] == level) return
        ordered[layer.ordinal] = level
        music.setLayerLevel(layer.ordinal, level, quantum, fadeBeats)
    }

    /** Where a layer stands in the mix, from the back. */
    enum class Place {
        OUT,

        /** Heard at a distance, a rung before its own; see [FORESHADOWED]. */
        FAR,

        /** In its place among the others, at the level [STANDING] gives it. */
        NEAR,
    }

    /** The level a layer moves to once [arriving] is up. */
    private class Move(val arriving: MusicLayer, val level: Float)

    companion object {
        /**
         * Who makes room for whom: the level a layer plays at once others have arrived, 1 before
         * any has. The last in each list to be up counts, so each runs in [MusicLayer]'s order.
         *
         * The generators level the stems to this table (`STANDING` in `tools/musicsynth.py`), so
         * that every arrival adds an even step to the music; `MusicStemTest` holds them to it.
         */
        private val STANDING: Map<MusicLayer, List<Move>> = mapOf(
            // The pads step back for the tune, and again for the voices.
            MusicLayer.BED to listOf(Move(MusicLayer.LEAD, 0.85f), Move(MusicLayer.CHOP, 0.75f)),
            // The bass's sub gives the floor to the 808s.
            MusicLayer.PULSE to listOf(Move(MusicLayer.BOOM, 0.75f)),
            MusicLayer.DRIVE to listOf(Move(MusicLayer.FURY, 0.8f)),
            // The tune is the one that moves up, to ride over the beat growing under it.
            MusicLayer.LEAD to listOf(
                Move(MusicLayer.LEAD, 0.8f),
                Move(MusicLayer.BOOM, 0.9f),
                Move(MusicLayer.CHOP, 1f),
            ),
            MusicLayer.BOOM to listOf(Move(MusicLayer.FURY, 0.85f)),
            MusicLayer.ROLL to listOf(Move(MusicLayer.FURY, 0.85f)),
            MusicLayer.CHOP to listOf(Move(MusicLayer.FURY, 0.85f)),
        )

        /** How far each layer dips as an 808 strikes; the drums and the tune hold their ground. */
        private val PUMP = mapOf(MusicLayer.BED to 0.35f, MusicLayer.PULSE to 0.4f)

        /**
         * The layers two rungs over the one under them, which are heard far off on the first, at
         * these levels: there to be noticed, not yet to be followed. The tune, which carries, needs
         * less than the kit. The pulse is not one of them, though it is two rungs over nothing, so
         * the first stage opens on its bed alone.
         */
        private val FORESHADOWED = mapOf(MusicLayer.DRIVE to 0.6f, MusicLayer.LEAD to 0.4f)

        /** The layers that wait for a downbeat, where the rest come in on any beat. */
        private val ON_THE_BAR = setOf(MusicLayer.LEAD, MusicLayer.FURY)

        /** Where [layer] stands at [intensity]; not the heavy layer, which intensity never calls. */
        fun place(layer: MusicLayer, intensity: Float): Place {
            val over = intensity - threshold(layer) + EPSILON
            return when {
                over >= 0f -> Place.NEAR
                layer in FORESHADOWED && over >= -COMBO_STEP -> Place.FAR
                else -> Place.OUT
            }
        }

        /** Every layer the director brings in and out, bottom up; the bed is always up. */
        private val LAYERED = MusicLayer.entries - MusicLayer.BED

        /**
         * What plays over the bed through a boss's break: the bass, the tune, the rolling hats and
         * the voices, everything but the drums' weight, so the fight drives on into the slam.
         */
        private val BREAK =
            setOf(MusicLayer.PULSE, MusicLayer.LEAD, MusicLayer.ROLL, MusicLayer.CHOP)

        /**
         * How much is going on, from about 0.1 in stage 1's opening seconds upward, compared
         * against each layer's [threshold].
         *
         * The floor rises evenly across the waves before the boss, by [WAVE_RISE]
         * over the stage, and starts higher on a harder stage. Each rung of the
         * combo's heat ladder adds [COMBO_STEP], up to [COMBO_RUNGS] rungs: HOT at
         * a streak of 3, BLAZING at 9, SCORCHING at 15, INFERNO at 24, HELLFIRE at
         * 36, BLUE FLAME at 51, WHITE HOT at 72 and SUPERNOVA at 102.
         */
        fun intensity(
            waveIndex: Int,
            bossWave: Int,
            comboMultiplier: Int,
            difficulty: Float
        ): Float {
            val progress =
                if (bossWave <= 1) 1f else (waveIndex.toFloat() / (bossWave - 1)).coerceIn(0f, 1f)
            val floor = OPENING + WAVE_RISE * progress + (difficulty - 1f) * PER_DIFFICULTY
            val combo = COMBO_STEP * ComboHeat.rung(comboMultiplier).coerceAtMost(COMBO_RUNGS)
            return floor + combo
        }

        /**
         * How much is going on in the endless stage, against the same thresholds as a stage's
         * [intensity]: a floor that opens with the bass already in and rises [ENDLESS_WAVE_RISE] with
         * every wave of the run, bringing in the drums by the fourth, the tune by the sixth and the
         * whole trap beat by the ninth, plus the combo's rungs as on a stage.
         *
         * @param waveIndex the wave of the whole run, from 0, across every round.
         */
        fun endlessIntensity(waveIndex: Int, comboMultiplier: Int): Float {
            val floor = ENDLESS_OPENING + ENDLESS_WAVE_RISE * waveIndex
            return floor + COMBO_STEP * ComboHeat.rung(comboMultiplier).coerceAtMost(COMBO_RUNGS)
        }

        /** The run's wave from which the endless stage keeps its heavy layer up, streak or none. */
        const val ENDLESS_FURY_WAVE = 15

        private const val ENDLESS_OPENING = 0.2f
        private const val ENDLESS_WAVE_RISE = 0.08f

        /**
         * Where each layer comes in, tuned against stage 1, whose first wave is the
         * bed alone: HOT brings in the pulse and SCORCHING the drums, which by the
         * last wave are in without a streak. The melody rewards a sustained streak
         * and gets easier to earn as the stage goes on: HELLFIRE in the first wave,
         * then INFERNO, SCORCHING, BLAZING, and any fire in the last.
         *
         * Over the melody the layers are a rung apart: in the first wave BLUE FLAME brings the
         * 808s, WHITE HOT the rolling hats and SUPERNOVA the chopped voices; in the last, BLAZING,
         * SCORCHING and INFERNO do. The boss brings everything.
         */
        fun threshold(layer: MusicLayer): Float = when (layer) {
            MusicLayer.BED -> 0f
            MusicLayer.PULSE -> 0.2f
            MusicLayer.DRIVE -> 0.4f
            MusicLayer.LEAD -> 0.6f
            MusicLayer.BOOM -> 0.7f
            MusicLayer.ROLL -> 0.8f
            MusicLayer.CHOP -> 0.9f
            // The boss's, or a supernova streak's; never the intensity's.
            MusicLayer.FURY -> Float.MAX_VALUE
        }

        private const val OPENING = 0.1f
        private const val WAVE_RISE = 0.4f
        private const val PER_DIFFICULTY = 0.3f
        private const val COMBO_STEP = 0.1f

        /** The rungs the music climbs with the HUD: every one it names, up to SUPERNOVA. */
        private val COMBO_RUNGS = ComboHeat.rung(ComboHeat.SUPERNOVA)

        /** Sums of tenths do not always land on a tenth in floating point. */
        private const val EPSILON = 1e-4f

        /** A layer far off drifts in rather than lands. */
        private const val FAR_FADE_BEATS = 1f

        /** Slow enough that making room is not heard as a move of its own. */
        private const val STANDING_FADE_BEATS = 2f

        /** A layer a lost streak takes away plays out its beat and fades over the next. */
        private const val RELEASE_FADE_BEATS = 1f

        /** The break is a cut, not a fade: the gap is what makes the slam land. */
        private const val BREAK_FADE_BEATS = 0.0625f

        /**
         * How long a break runs before its slam waits for the downbeat. The arrival's is most of a
         * bar, so a piece opened for the boss slams in on its second bar, and one already playing
         * within two; a phase's is half a bar, so its slam lands within a bar and a half.
         */
        private const val ARRIVAL_BREAK_BARS = 0.75f
        private const val PHASE_BREAK_BARS = 0.5f

        /** The slam arrives all at once, on the downbeat. */
        private const val SLAM_FADE_BEATS = 0.03125f

        /**
         * The level-up dialog: muffled to the bass and kick and a little quieter, so the music
         * stays without competing for attention while the player reads.
         */
        private const val SUSPENDED_MUFFLE = 0.8f
        private const val SUSPENDED_VOLUME = 0.75f

        /** A hit's thud: a muffle and a dip that clear over about half a second. */
        private const val THUD_SECONDS = 0.45f
        private const val THUD_MUFFLE = 0.6f
        private const val THUD_DIP = 0.25f
    }
}
