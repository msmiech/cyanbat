package at.smiech.cyanbat.ui.game

import at.smiech.engine.Graphics
import at.smiech.engine.TextShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The fire the combo readout burns in: a small grid of heat that rises a row a tick, cooling and
 * wavering as it goes, off whatever shape it is given to burn.
 *
 * The shape is the letters themselves ([addFuel]), and the fire knows how far every cell is from
 * the nearest ink ([spreadFuel]). So it burns out of every edge of them: up off their tops, out
 * from their sides, down from under them, and through the holes in an 8 or an O, licking in and out
 * as it goes ([burn]).
 *
 * Every tick each cell takes its heat from the row below, from a little to one side, by a slow
 * swirl that travels up with the fire, and loses some on the way, more in some places than others;
 * so the flames bend and part into tongues rather than flickering cell by cell. They lean left, as
 * behind a bat flying right. Burn hotter and they stand taller; stop, and the fire goes out bottom
 * to top in as many ticks as it is tall.
 *
 * Ticked on the game's fixed tick, so it freezes on pause. Drawn row by row as runs of one color,
 * which draws a roaring fire's cells in a few hundred rectangles.
 *
 * @param width cells across.
 * @param height cells up, which is the tallest the flames can stand.
 */
internal class ComboFire(
    val width: Int,
    val height: Int,
    private val random: Random = Random.Default,
) {
    /** Each cell's heat, row by row from the top. */
    private val cells = FloatArray(width * height)

    /** How far each cell is from the nearest ink, in cells; [FAR] where there is none near. */
    private val distance = FloatArray(width * height) { FAR }

    /** The rows and columns with fuel in reach, so that a small readout costs a small fire. */
    private var fuelTop = height
    private var fuelBottom = -1
    private var fuelLeft = width
    private var fuelRight = -1

    /** Ticks since the start, which the swirl and the flicker run on. */
    private var ticks = 0

    /** Whether anything is burning; an unlit fire costs nothing to tick or draw. */
    var lit = false
        private set

    /**
     * The highest row and the last column with any heat in them. Nothing past either is ticked or
     * drawn, since most of the grid is only there for the widest readout at its hottest.
     */
    private var litTop = height
    private var litRight = -1

    /** Forgets the shape being burned, before a new one is added. */
    fun clearFuel() {
        distance.fill(FAR)
        fuelTop = height
        fuelBottom = -1
        fuelLeft = width
        fuelRight = -1
    }

    /**
     * Adds [shape] to what is burned, its corner at [left], [top] in pixels of the fire, [cell] of
     * them to a cell. A cell with any ink in it burns.
     */
    fun addFuel(shape: TextShape, left: Int, top: Int, cell: Int) {
        for (y in 0 until shape.height) for (x in 0 until shape.width) {
            if (!shape.inked(x, y)) continue
            val column = (left + x).floorDiv(cell)
            val row = (top + y).floorDiv(cell)
            if (column !in 0 until width || row !in 0 until height) continue
            distance[row * width + column] = 0f
            fuelTop = minOf(fuelTop, row)
            fuelBottom = maxOf(fuelBottom, row)
            fuelLeft = minOf(fuelLeft, column)
            fuelRight = maxOf(fuelRight, column)
        }
    }

    /**
     * Works out how far every cell near the fuel is from it, once all of it is added: a sweep down
     * and a sweep back up, each cell a step further than its nearest neighbor.
     */
    fun spreadFuel() {
        if (fuelBottom < 0) return
        fuelTop = (fuelTop - MOST_REACH).coerceAtLeast(0)
        fuelBottom = (fuelBottom + MOST_REACH).coerceAtMost(height - 1)
        fuelLeft = (fuelLeft - MOST_REACH).coerceAtLeast(0)
        fuelRight = (fuelRight + MOST_REACH).coerceAtMost(width - 1)
        for (y in fuelTop..fuelBottom) for (x in fuelLeft..fuelRight) {
            nearer(x, y, x - 1, y, 1f)
            nearer(x, y, x - 1, y - 1, DIAGONAL)
            nearer(x, y, x, y - 1, 1f)
            nearer(x, y, x + 1, y - 1, DIAGONAL)
        }
        for (y in fuelBottom downTo fuelTop) for (x in fuelRight downTo fuelLeft) {
            nearer(x, y, x + 1, y, 1f)
            nearer(x, y, x + 1, y + 1, DIAGONAL)
            nearer(x, y, x, y + 1, 1f)
            nearer(x, y, x - 1, y + 1, DIAGONAL)
        }
    }

    /**
     * Brings ([x], [y]) as near the fuel as going by way of its neighbor at [viaX], [viaY] does.
     */
    private fun nearer(x: Int, y: Int, viaX: Int, viaY: Int, step: Float) {
        if (viaX !in 0 until width || viaY !in 0 until height) return
        val by = distance[viaY * width + viaX] + step
        if (by < distance[y * width + x]) distance[y * width + x] = by
    }

    /**
     * Lets every row rise one. Burn after this rather than before: the rise fills each row from the
     * one below it, which under the fuel is usually nothing, and would put the fire out.
     */
    fun rise() {
        ticks++
        if (!lit) return
        // The heat moves up a row and at most a column to the right.
        val top = (litTop - 1).coerceAtLeast(0)
        val right = (litRight + 1).coerceAtMost(width - 1)
        litTop = height
        litRight = -1
        // In place, top row first, so each row is read before it is overwritten.
        for (y in top until height - 1) {
            val row = y * width
            val below = row + width
            for (x in 0..right) {
                // Nothing within the swirl's reach: most of the cells there are.
                if (heatAt(below, x - 1) + heatAt(below, x) + heatAt(below, x + 1) <= 0f) {
                    cells[row + x] = 0f
                    continue
                }
                // Two swirls, one wide and slow and one tighter, both traveling up with the fire.
                val swirl = SINE[(x * 5 + y * 9 + ticks * 8) and WAVE] +
                        0.6f * SINE[(x * 13 - y * 17 - ticks * 14) and WAVE]
                val from = x + LEAN + swirl * SWAY
                val left = floorOf(from)
                val share = from - left
                val heat = heatAt(below, left) * (1f - share) + heatAt(below, left + 1) * share
                if (heat <= 0f) {
                    cells[row + x] = 0f
                    continue
                }
                // Cooling faster in some places than others, which is what parts it into tongues.
                val patch = SINE[(x * 23 + y * 7 + ticks * 11) and WAVE] *
                        SINE[(x * 11 - y * 5 - ticks * 4) and WAVE]
                val cooled = heat - (COOLING + PATCHES * patch + CRACKLE * random.nextFloat())
                    .coerceAtLeast(LEAST_COOLING)
                cells[row + x] = cooled.coerceAtLeast(0f)
                if (cooled > 0f) hot(x, y)
            }
        }
        // The bottom row has nothing under it to rise from.
        cells.fill(0f, (height - 1) * width, height * width)
        lit = litRight >= 0
    }

    /** Takes note that the cell at [x], [y] has heat in it. */
    private fun hot(x: Int, y: Int) {
        if (y < litTop) litTop = y
        if (x > litRight) litRight = x
    }

    /** The heat in column [x] of the row starting at [row]; a flame past either side is gone. */
    private fun heatAt(row: Int, x: Int): Float =
        if (x in 0 until width) cells[row + x] else 0f

    /**
     * Feeds the fire: [heat] on the fuel itself, falling away to nothing [reach] cells from it on
     * every side, and wavering, more the further out, so the edges lick in and out. From column
     * [lowFrom] on it burns at [lowShare] of that.
     */
    fun burn(heat: Float, reach: Float, lowFrom: Int = width, lowShare: Float = 1f) {
        if (heat <= 0f || fuelBottom < 0) return
        for (y in fuelTop..fuelBottom) {
            val row = y * width
            for (x in fuelLeft..fuelRight) {
                val away = distance[row + x] / (reach + 1f)
                if (away >= 1f) continue
                val lick = 0.5f + 0.25f * SINE[(x * 17 + y * 10 + ticks * 9) and WAVE] +
                        0.25f * SINE[(x * 29 - y * 12 - ticks * 15) and WAVE]
                val share = (1f - away) * (1f - (ON_LETTERS + OFF_LETTERS * away) * lick)
                // Below nothing, where the flicker cuts right through: a gap for the picture
                // behind.
                val stoked = heat * share * if (x >= lowFrom) lowShare else 1f
                if (stoked > cells[row + x]) {
                    cells[row + x] = stoked
                    hot(x, y)
                }
            }
        }
        lit = true
    }

    /** Sets the cell at [x] in [row] to [heat]; off the grid is ignored. */
    fun stoke(x: Int, row: Int, heat: Int) {
        if (heat <= 0 || x !in 0 until width || row !in 0 until height) return
        cells[row * width + x] = heat.toFloat()
        hot(x, row)
        lit = true
    }

    /**
     * Draws the fire with its top left corner at [left], [top], each cell a [cell]-pixel square.
     *
     * [palette] runs from the coolest color at index 1 to the hottest at its end;
     * index 0, no fire, is never drawn. A cell at [fullHeat] or hotter takes the
     * hottest color and cooler cells their share of the rest, so a small fire still
     * has a bright heart: its height shows its heat, not its color.
     */
    fun draw(g: Graphics, left: Int, top: Int, cell: Int, palette: IntArray, fullHeat: Int) {
        if (!lit || fullHeat <= 0) return
        val levels = palette.size - 1
        for (y in litTop until height) {
            val row = y * width
            var x = 0
            while (x <= litRight) {
                val level = levelOf(cells[row + x], levels, fullHeat)
                if (level == 0) {
                    x++
                    continue
                }
                var end = x + 1
                while (end <= litRight && levelOf(cells[row + end], levels, fullHeat) == level) {
                    end++
                }
                g.drawRect(left + x * cell, top + y * cell, (end - x) * cell, cell, palette[level])
                x = end
            }
        }
    }

    /** How many rows up from the bottom the highest burning cell is; 0 when nothing burns. */
    fun flameHeight(): Int = height - litTop

    /**
     * A cell on the edge of the fuel, somewhere along it, for a spark to fly off: its row times
     * [width] and its column. -1 if a few tries do not find one.
     */
    fun edgeCell(): Int {
        if (fuelBottom < 0) return -1
        repeat(EDGE_TRIES) {
            val x = random.nextInt(fuelLeft, fuelRight + 1)
            val y = random.nextInt(fuelTop, fuelBottom + 1)
            if (abs(distance[y * width + x] - 1f) < 0.1f) return y * width + x
        }
        return -1
    }

    /** A cell's palette index, rounded up so the faintest cell still shows in the coolest color. */
    private fun levelOf(heat: Float, levels: Int, fullHeat: Int): Int {
        if (heat < FAINTEST) return 0
        return ((heat * levels / fullHeat).toInt() + 1).coerceAtMost(levels)
    }

    /** [value] rounded down; `floor` goes by way of a Double on some platforms. */
    private fun floorOf(value: Float): Int {
        val cut = value.toInt()
        return if (cut > value) cut - 1 else cut
    }

    private companion object {
        /** A sine wave in 256 steps, since a fire takes thousands of them a tick. */
        val SINE = FloatArray(256) { sin(it * 2.0 * PI / 256).toFloat() }
        const val WAVE = 255

        /** Further from the fuel than any fire reaches. */
        const val FAR = 1000f
        const val DIAGONAL = 1.4f

        /** The furthest off the fuel [burn] ever feeds, in whole cells. */
        const val MOST_REACH = 6

        /**
         * Where below a cell takes its heat from, in cells: a little to the right, so the flames
         * lean left, and a swirl to either side of that.
         */
        const val LEAN = 0.22f
        const val SWAY = 0.42f

        /**
         * The heat lost per row: this on average, more and less in patches, and a crackle on top.
         */
        const val COOLING = 1.05f
        const val PATCHES = 1.5f
        const val CRACKLE = 0.15f
        const val LEAST_COOLING = 0.4f

        /**
         * How deep the flicker cuts, on the letters and, on top of that, at the end of its reach.
         */
        const val ON_LETTERS = 0.6f
        const val OFF_LETTERS = 1.3f

        /** Less heat than this no longer shows. */
        const val FAINTEST = 0.6f

        /** How often [edgeCell] looks before giving up. */
        const val EDGE_TRIES = 12
    }
}

/**
 * Sparks thrown off the combo readout's fire: single cells that shoot off the letters, slow, and
 * drift up and back until they go out. In the fire's own cells, and ticked with it.
 */
internal class ComboSparks(private val random: Random = Random.Default) {
    private val x = FloatArray(MOST)
    private val y = FloatArray(MOST)
    private val speedX = FloatArray(MOST)
    private val speedY = FloatArray(MOST)

    /** Ticks each has left; none at zero. */
    private val left = IntArray(MOST)

    /** Which slot the next is thrown into: the oldest's. */
    private var next = 0

    /** Whether any is still in the air. */
    var flying = false
        private set

    /** Throws one off an edge of the letters [fire] burns, [force] times as hard as it drifts. */
    fun throwFrom(fire: ComboFire, force: Float) {
        val edge = fire.edgeCell()
        if (edge < 0) return
        x[next] = (edge % fire.width).toFloat()
        y[next] = (edge / fire.width).toFloat()
        speedX[next] = (random.nextFloat() - 0.6f) * SPREAD * force
        speedY[next] = -(0.4f + random.nextFloat()) * RISE * force
        left[next] = random.nextInt(SHORTEST, LONGEST)
        next = (next + 1) % MOST
        flying = true
    }

    /** Moves every spark on by a tick. */
    fun fly() {
        if (!flying) return
        flying = false
        for (i in 0 until MOST) {
            if (left[i] <= 0) continue
            if (--left[i] > 0) flying = true
            x[i] += speedX[i] + (random.nextFloat() - 0.5f) * WAVER
            y[i] += speedY[i]
            speedX[i] = speedX[i] * DRAG - DRIFT
            speedY[i] *= DRAG
        }
    }

    /** Draws them over the fire as [ComboFire.draw] does its cells, cooling through [palette]. */
    fun draw(g: Graphics, fireLeft: Int, fireTop: Int, cell: Int, palette: IntArray) {
        for (i in 0 until MOST) {
            if (left[i] <= 0) continue
            val level = (left[i] * (palette.size - 1) / LONGEST + 1).coerceAtMost(palette.size - 1)
            g.drawRect(
                fireLeft + x[i].roundToInt() * cell,
                fireTop + y[i].roundToInt() * cell,
                cell,
                cell,
                palette[level],
            )
        }
    }

    private companion object {
        const val MOST = 40

        /**
         * How hard they are thrown, across and up, in cells a tick, and how they slow and drift.
         */
        const val SPREAD = 0.9f
        const val RISE = 0.8f
        const val DRAG = 0.95f
        const val DRIFT = 0.012f
        const val WAVER = 0.35f

        /** How many ticks one lasts. */
        const val SHORTEST = 14
        const val LONGEST = 38
    }
}
