package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resource.GameText
import at.smiech.cyanbat.util.COMBO_FLAME_MAX_HEAT
import at.smiech.cyanbat.util.COMBO_FLAME_MAX_REACH
import at.smiech.cyanbat.util.COMBO_FLAME_MIN_HEAT
import at.smiech.cyanbat.util.COMBO_FLAME_MIN_REACH
import at.smiech.cyanbat.util.COMBO_FLARE_HEAT
import at.smiech.cyanbat.util.COMBO_FLARE_REACH
import at.smiech.cyanbat.util.COMBO_FLARE_SECONDS
import at.smiech.cyanbat.util.COMBO_FONT_SIZE
import at.smiech.cyanbat.util.COMBO_KILL_FLARE
import at.smiech.cyanbat.util.COMBO_POP_GROWTH
import at.smiech.cyanbat.util.COMBO_POP_SECONDS
import at.smiech.cyanbat.util.COMBO_TITLE_POP_GROWTH
import at.smiech.cyanbat.util.COMBO_TITLE_SIZE
import at.smiech.cyanbat.util.HITS_PER_MULTIPLIER_STEP
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The combo readout: the multiplier, big, with the streak's title and the kills toward the next
 * step beside it, set alight once there is a streak and burning hotter the longer it runs.
 * [ComboHeat] says how hot; this animates it, so a number worth something looks it.
 *
 * Each step the count pops (swelling, shaking and flaring its fire) and settles a size bigger, and
 * a new rung pops its title too. Every kill in between lights a pip under the title and fans the
 * flames a little. The letters hold still and are drawn in the fire's bright heart, over flames
 * kept to its darker colors, so they read however high it burns; now and then a glint runs along
 * them. A hit douses it all: the readout drops back to a cold "Combo: x1" and the fire gutters out
 * over a few ticks.
 *
 * Everything moves on the game's fixed tick, fed to [update], so pausing freezes the flames.
 */
internal class ComboMeter(private val random: Random = Random.Default) {

    private val fire = ComboFire(FIRE_COLUMNS, FIRE_ROWS, random)
    private val sparks = ComboSparks(random)

    /** The meter's own clock, which the glint, the flames and the colors run on. */
    private var seconds = 0f

    /** The multiplier and streak as of the last tick, to tell a kill, a step and a hit apart. */
    var multiplier = 1
        private set
    private var streak = 0

    /** The multiplier the fire was last fed at, so a doused fire gutters out in its own colors. */
    private var fireMultiplier = 1

    /** What is left of the count's pop, and of the title's, in seconds. */
    var popTime = 0f
        private set
    private var titlePopTime = 0f

    /** How hard the fire is flaring, from 1 on a step down to 0 once it has settled. */
    var flare = 0f
        private set

    /** The pop's shake, rerolled every tick of it. */
    private var shakeX = 0
    private var shakeY = 0

    /**
     * The text as it stands, a glyph to a string so the glint can pass along it; rebuilt on a step.
     */
    private var title = ""
    private var titleGlyphs = emptyArray<String>()
    private var countGlyphs = emptyArray<String>()
    private var glyphsFor = 0

    /**
     * How the letters were last laid out, their count, sizes and places mixed into one number, so
     * that the fire takes their shapes again only when one has moved or changed. Kept by the draw,
     * since only the draw can measure text while the fire burns on the tick.
     */
    private var laid = 0L

    /** The first column of the fire the title is over: from there on it burns lower. */
    private var titleFrom = 0

    /** The fire's colors, rebuilt only when the colors they come from move. */
    private val palette = IntArray(PALETTE_LEVELS + 1)
    private var paletteEmber = 0
    private var paletteColor = 0

    /** The text the readout's words were last read from; a new one means a new language. */
    private var readIn: GameText? = null

    /** The whole readout while it is cold, which it only ever is at x1. */
    private var coldText = ""

    /** Whether the readout is burning at all, which it does from the first step up. */
    val burning: Boolean get() = ComboHeat.burning(multiplier)

    /** Whether any flame is still standing or spark in the air, doused or not. */
    val fireLit: Boolean get() = fire.lit || sparks.flying

    /** Advances the readout by one tick, given the run's current [streak] and [multiplier]. */
    fun update(deltaTime: Float, streak: Int, multiplier: Int) {
        seconds += deltaTime
        val stepped = multiplier > this.multiplier

        when {
            stepped -> {
                popTime = COMBO_POP_SECONDS
                flare = 1f
                if (ComboHeat.rung(multiplier) != ComboHeat.rung(this.multiplier)) {
                    titlePopTime = COMBO_POP_SECONDS
                }
            }
            // Doused: no pop, and no flare to keep the fire going.
            multiplier < this.multiplier -> {
                popTime = 0f
                titlePopTime = 0f
                flare = 0f
            }

            streak > this.streak -> flare = maxOf(flare, COMBO_KILL_FLARE)
        }
        this.multiplier = multiplier
        this.streak = streak

        popTime = (popTime - deltaTime).coerceAtLeast(0f)
        titlePopTime = (titlePopTime - deltaTime).coerceAtLeast(0f)
        flare = (flare - deltaTime / COMBO_FLARE_SECONDS).coerceAtLeast(0f)

        // A pixel or two of shake at the start of a pop, more the hotter it is, and none after.
        val strength = ComboHeat.flameStrength(multiplier)
        val shake = (popFraction() * (1f + 2f * strength)).roundToInt()
        shakeX = if (shake > 0) random.nextInt(-shake, shake + 1) else 0
        shakeY = if (shake > 0) random.nextInt(-shake, shake + 1) else 0

        fire.rise()
        if (burning) {
            fireMultiplier = multiplier
            val reach = COMBO_FLAME_MIN_REACH +
                    (COMBO_FLAME_MAX_REACH - COMBO_FLAME_MIN_REACH) * strength +
                    COMBO_FLARE_REACH * flare
            fire.burn(fullHeat() * (1f + COMBO_FLARE_HEAT * flare), reach, titleFrom, TITLE_HEAT)
        }
        sparks.fly()
        if (burning) {
            // A steady few off a hot fire, and a burst of them on a step.
            val due = strength * strength * SPARKS_PER_TICK + if (stepped) SPARKS_ON_STEP else 0f
            var thrown = due.toInt()
            if (random.nextFloat() < due - thrown) thrown++
            repeat(thrown) { sparks.throwFrom(fire, if (stepped) SPARK_BURST else 1f) }
        }
    }

    /**
     * Draws the readout with its left edge at [x] on [baseline], in [text]'s language. The flames
     * burn round the letters and up behind whatever HUD is drawn above.
     */
    fun draw(g: Graphics, x: Int, baseline: Int, text: GameText) {
        if (text !== readIn) {
            readIn = text
            coldText = "${text[ComboHeat.title(1)]} x1"
            title = ""
            glyphsFor = 0
        }
        val fireLeft = x - FIRE_LEFT_OF_TEXT
        val fireTop = baseline + FIRE_BELOW_TEXT - FIRE_ROWS * CELL
        if (burning || fire.lit) {
            updatePalette(
                ComboHeat.emberColor(fireMultiplier, seconds),
                ComboHeat.color(fireMultiplier, seconds),
            )
            fire.draw(g, fireLeft, fireTop, CELL, palette, fullHeat())
        }
        sparks.draw(g, fireLeft, fireTop, CELL, palette)

        if (!burning) {
            // Cold, it is drawn as a plain HUD line, with the pips after it once one is lit.
            g.drawOutlinedString(coldText, x, baseline, COMBO_FONT_SIZE, EngineColors.CYAN)
            if (streak > 0) {
                val pips = x + g.measureString(coldText, COMBO_FONT_SIZE) + COLD_PIPS_AFTER
                drawPips(g, pips, baseline - COLD_PIPS_UP, EngineColors.CYAN)
            }
            laid = 0L
            return
        }

        rebuildGlyphs(text)
        val color = ComboHeat.color(multiplier, seconds)
        // Bright enough to stand off the flames, with enough of the rung's color to tell it by.
        val core = mix(ComboHeat.coreColor(multiplier, seconds), EngineColors.WHITE, LETTERS_WHITE)
        val bright = mix(color, core, LETTERS_BRIGHT)
        val titlePop = titlePopTime / COMBO_POP_SECONDS
        val titleSize =
            (COMBO_TITLE_SIZE * (1f + COMBO_TITLE_POP_GROWTH * titlePop * titlePop)).roundToInt()
        val baseCount = ComboHeat.countSize(multiplier)
        val pop = popFraction()
        val countSize = (baseCount * (1f + COMBO_POP_GROWTH * pop * pop)).roundToInt()
        // The pop swells about the count's middle rather than up from its baseline,
        // so it lands like a punch.
        val countBaseline = baseline + ((countSize - baseCount) * POP_DROP).roundToInt() + shakeY
        val titleBaseline = baseline - TITLE_UP

        val left = x + shakeX
        layOut(g, left, countBaseline, countSize, titleBaseline, titleSize, fireLeft, fireTop)
        val countEnd = drawGlyphs(g, countGlyphs, left, countBaseline, countSize, bright, 0)
        // Off the count's end as it stands, so a pop shoves the title along rather than covering
        // it.
        val titleStart = countEnd + GAP
        val titleEnd = drawGlyphs(
            g,
            titleGlyphs,
            titleStart,
            titleBaseline,
            titleSize,
            bright,
            countGlyphs.size
        )
        drawPips(g, titleStart, baseline - PIP_HEIGHT, bright)
    }

    /**
     * Hands the fire the shapes of the letters where they are about to be drawn, if any has moved,
     * swollen or changed since the last time.
     */
    private fun layOut(
        g: Graphics,
        left: Int,
        countBaseline: Int,
        countSize: Int,
        titleBaseline: Int,
        titleSize: Int,
        fireLeft: Int,
        fireTop: Int,
    ) {
        var layout = multiplier.toLong()
        layout = layout * LAYOUT_HASH + left
        layout = layout * LAYOUT_HASH + countBaseline
        layout = layout * LAYOUT_HASH + countSize
        layout = layout * LAYOUT_HASH + titleBaseline
        layout = layout * LAYOUT_HASH + titleSize
        if (layout == laid) return
        laid = layout
        fire.clearFuel()
        val countEnd =
            fuel(g, countGlyphs, left - fireLeft, countBaseline - fireTop, countSize)
        titleFrom = (countEnd + GAP / 2) / CELL
        fuel(g, titleGlyphs, countEnd + GAP, titleBaseline - fireTop, titleSize)
        fire.spreadFuel()
    }

    /**
     * Makes fuel of [glyphs], drawn at [size] from [x] on [baseline] in the fire's own pixels, and
     * returns where the pen ends.
     */
    private fun fuel(
        g: Graphics,
        glyphs: Array<String>,
        x: Int,
        baseline: Int,
        size: Int,
    ): Int {
        var pen = x
        for (glyph in glyphs) {
            val shape = g.textShape(glyph, size)
            fire.addFuel(shape, pen, baseline - shape.baseline, CELL)
            pen += shape.width
        }
        return pen
    }

    /**
     * Draws [glyphs] one at a time from [x], a glint toward white passing along them now and then,
     * and returns where the pen ends. [first] is the first glyph's index in the whole readout, so
     * the glint runs on from the count into the title.
     */
    private fun drawGlyphs(
        g: Graphics,
        glyphs: Array<String>,
        x: Int,
        baseline: Int,
        size: Int,
        color: Int,
        first: Int,
    ): Int {
        var pen = x
        val glint = (seconds * GLINT_SPEED) % GLINT_EVERY
        for (i in glyphs.indices) {
            val near = (1f - abs(glint - (first + i)) / GLINT_WIDTH).coerceAtLeast(0f)
            val lit = mix(color, EngineColors.WHITE, near)
            g.drawOutlinedString(glyphs[i], pen, baseline, size, lit)
            pen += g.measureString(glyphs[i], size)
        }
        return pen
    }

    /**
     * The kills toward the next step, a pip each, from [x] with their tops at [top]: lit in [color]
     * once made, dark until then, on a black backing as the letters are outlined in black. As a
     * step lands they are all lit for the length of its pop, and then start over.
     */
    private fun drawPips(g: Graphics, x: Int, top: Int, color: Int) {
        val lit = if (popTime > 0f) HITS_PER_MULTIPLIER_STEP else streak % HITS_PER_MULTIPLIER_STEP
        val width = HITS_PER_MULTIPLIER_STEP * (PIP_WIDTH + 1) - 1
        g.drawRect(x - 1, top - 1, width + 2, PIP_HEIGHT + 2, EngineColors.BLACK)
        for (pip in 0 until HITS_PER_MULTIPLIER_STEP) {
            val pipColor = if (pip < lit) color else mix(color, EngineColors.BLACK, PIP_DARK)
            g.drawRect(x + pip * (PIP_WIDTH + 1), top, PIP_WIDTH, PIP_HEIGHT, pipColor)
        }
    }

    /** Splits the title and count into glyphs, when the multiplier has changed since last time. */
    private fun rebuildGlyphs(text: GameText) {
        if (glyphsFor == multiplier) return
        glyphsFor = multiplier
        val newTitle = text[ComboHeat.title(multiplier)]
        if (newTitle != title) {
            title = newTitle
            titleGlyphs = Array(title.length) { title[it].toString() }
        }
        val count = "x$multiplier"
        countGlyphs = Array(count.length) { count[it].toString() }
    }

    /**
     * The fire's palette, from the coolest tip at index 1 to the heart at the end: embers (the
     * faintest translucent), then up to the rung's own color, or as near it as is still darker than
     * the letters: a fire as bright as they are, as a star's white would be, swallows them.
     */
    private fun updatePalette(ember: Int, color: Int) {
        if (ember == paletteEmber && color == paletteColor) return
        paletteEmber = ember
        paletteColor = color
        val dark = brightness(ember)
        val span = (brightness(color) - dark).coerceAtLeast(1f)
        val most = ((BRIGHTEST_FLAME - dark) / span).coerceIn(0f, 1f)
        palette[1] = EngineColors.withAlpha(ember, 0.55f)
        for (level in 2..PALETTE_LEVELS) {
            palette[level] = mix(ember, color, most * (level - 2) / (PALETTE_LEVELS - 2))
        }
    }

    /** How bright [color] looks, 0..255. */
    private fun brightness(color: Int): Float =
        0.3f * (color ushr 16 and 0xFF) + 0.59f * (color ushr 8 and 0xFF) + 0.11f * (color and 0xFF)

    /** How hot the fire is kept at the multiplier it was last fed at, before any flare. */
    private fun fullHeat(): Int {
        val strength = ComboHeat.flameStrength(fireMultiplier)
        val span = COMBO_FLAME_MAX_HEAT - COMBO_FLAME_MIN_HEAT
        return (COMBO_FLAME_MIN_HEAT + span * strength).roundToInt()
    }

    /** How much of the pop is left, from 1 the tick it starts down to 0. */
    private fun popFraction(): Float = popTime / COMBO_POP_SECONDS

    private companion object {
        /**
         * One cell of fire, in framebuffer pixels. Two, because a pixel-fine fire this small looks
         * like speckle; at two its tongues read as flames, as chunky as the sprites.
         */
        const val CELL = 2

        /**
         * The fire's grid, in cells: wide enough for the widest title (German and Polish run about
         * ten cells past the widest English) and a four-digit count at the peak of a pop, with room
         * to stream left; tall enough for the hottest flare to reach the top of the frame.
         */
        const val FIRE_COLUMNS = 128
        const val FIRE_ROWS = 42

        /**
         * How far the grid starts left of the text, for the flames streaming back off its start,
         * and how far it goes on under the baseline, for the ones licking out below.
         */
        const val FIRE_LEFT_OF_TEXT = 16
        const val FIRE_BELOW_TEXT = 10

        /** One more than the palette's colors: index 0 is where there is no fire. */
        const val PALETTE_LEVELS = 6

        /** Mixes the numbers a layout is told from the last by into one. */
        const val LAYOUT_HASH = 1_000_003L

        /**
         * Sparks: how many the hottest fire throws a tick, how many more a step throws at once, and
         * how much harder.
         */
        const val SPARKS_PER_TICK = 0.45f
        const val SPARKS_ON_STEP = 10f
        const val SPARK_BURST = 1.8f

        /** Between the count and the title, in framebuffer pixels. */
        const val GAP = 5

        /** How much of a pop's growth goes below the baseline. */
        const val POP_DROP = 0.3f

        /** How far above the count's baseline the title's is, clear of the pips under it. */
        const val TITLE_UP = 7

        /** How hot the fire burns along the title, against the count's: it is the count's fire. */
        const val TITLE_HEAT = 0.6f

        /** How far the letters are from the fire's color toward its white-hot heart. */
        const val LETTERS_BRIGHT = 0.75f
        const val LETTERS_WHITE = 0.35f

        /** How bright a flame may be, 0..255. */
        const val BRIGHTEST_FLAME = 172f

        /** The pips: their size in framebuffer pixels, and how dark one is until it is lit. */
        const val PIP_WIDTH = 9
        const val PIP_HEIGHT = 3
        const val PIP_DARK = 0.75f

        /**
         * Where the pips stand by the cold line: how far after it, and how far up from its
         * baseline.
         */
        const val COLD_PIPS_AFTER = 6
        const val COLD_PIPS_UP = 7

        /**
         * The glint: how many letters a second it passes, how often it comes, and how wide it is.
         */
        const val GLINT_SPEED = 22f
        const val GLINT_EVERY = 48f
        const val GLINT_WIDTH = 1.6f
    }
}
