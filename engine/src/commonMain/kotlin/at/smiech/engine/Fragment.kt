package at.smiech.engine

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * One piece of a picture cut up by [cutUp]: the pixels of its own section and nothing else, so its
 * outline is whatever shape the section had. It is drawn from pictures of itself turned an eighth
 * of a turn at a time, each made the first time it is wanted and kept, since a piece tumbling
 * through the air is drawn at a new angle every few frames.
 *
 * @param left where its corner was in the picture it is cut from, as [top].
 * @param solid how many of its pixels there are; the rest of its box is empty.
 */
class Fragment(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val solid: Int,
    private val pixels: IntArray,
) {
    private val turns = arrayOfNulls<Pixmap>(TURNS)

    /** This piece turned [turn] eighths clockwise, centered in a picture of its own. */
    fun turned(turn: Int, graphics: Graphics): Pixmap {
        val step = turn.mod(TURNS)
        return turns[step] ?: turn(step, graphics).also { turns[step] = it }
    }

    /** Each pixel of the turned box takes whichever pixel of the piece it came from. */
    private fun turn(step: Int, graphics: Graphics): Pixmap {
        val radians = step * RADIANS_PER_TURN
        val cos = cos(radians)
        val sin = sin(radians)
        // Rounded first, or a right angle's stray billionth would round up to a pixel more.
        val across = ceil(near(width * abs(cos) + height * abs(sin))).toInt()
        val down = ceil(near(width * abs(sin) + height * abs(cos))).toInt()
        // A row and a column bare at the far edges, which a blit does not paint.
        val turned = IntArray((across + 1) * (down + 1))
        for (y in 0 until down) for (x in 0 until across) {
            val dx = x + 0.5f - across / 2f
            val dy = y + 0.5f - down / 2f
            val fromX = floor(near(dx * cos + dy * sin + width / 2f)).toInt()
            val fromY = floor(near(dy * cos - dx * sin + height / 2f)).toInt()
            if (fromX !in 0 until width || fromY !in 0 until height) continue
            turned[y * (across + 1) + x] = pixels[fromY * width + fromX]
        }
        return graphics.newPixmap(across + 1, down + 1, turned)
    }

    /** The color of its pixel at ([x], [y]) of its box, unturned; 0 where it has none. */
    fun pixelAt(x: Int, y: Int): Int = pixels[y * width + x]

    private fun near(value: Float): Float = (value * 256f).roundToInt() / 256f

    companion object {
        /** How many ways round a piece is drawn, and how far apart they are. */
        const val TURNS = 8
        const val DEGREES_PER_TURN = 360f / TURNS
        private const val RADIANS_PER_TURN = 0.7853982f
    }
}

/**
 * Cuts a [width] by [height] picture, [pixels] row by row, into one piece for each of [sections],
 * as a thing comes apart along its joints rather than along a ruler.
 *
 * A section is a line down the middle of a part - x and y by turns, one point or several - and
 * grows out from it over the solid pixels until it meets the next. It spreads easily over one color
 * and with difficulty from one color to another, and hardest into the dark an outline is drawn in,
 * so the cuts settle on the edges the art already has: round a wing, down a seam between two
 * plates. Where there is no edge to follow they fall about halfway, a little ragged.
 *
 * Every piece keeps its place in the list, and is null for a section that has nothing solid within
 * [SNAP] pixels of any of its points, or that comes to fewer than [LEAST] pixels.
 *
 * @param rim the color the cut edges are painted, 0 to leave them the art's own.
 * @param rimLight what a pixel of them here and there is painted instead, so they look torn.
 */
fun cutUp(
    pixels: IntArray,
    width: Int,
    height: Int,
    sections: List<IntArray>,
    rim: Int = 0,
    rimLight: Int = rim,
): List<Fragment?> {
    val owner = Spread(pixels, width, height).over(sections)
    return sections.indices.map { section ->
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        var solid = 0
        for (y in 0 until height) for (x in 0 until width) {
            if (owner[y * width + x] != section) continue
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
            solid++
        }
        if (solid < LEAST) return@map null
        val pieceWidth = right - left + 1
        val piece = IntArray(pieceWidth * (bottom - top + 1))
        for (y in top..bottom) for (x in left..right) {
            val at = y * width + x
            if (owner[at] != section) continue
            // A sliver would be all edge, and nothing of what it was.
            val cut = rim != 0 && solid >= LEAST_RIMMED && isCut(owner, width, height, x, y)
            piece[(y - top) * pieceWidth + x - left] = when {
                !cut -> pixels[at]
                rough(x, y) < RIM_LIT -> rimLight
                else -> rim
            }
        }
        Fragment(left, top, pieceWidth, bottom - top + 1, solid, piece)
    }
}

/** Whether the pixel at ([x], [y]) has another section's right beside it. */
private fun isCut(owner: IntArray, width: Int, height: Int, x: Int, y: Int): Boolean {
    val mine = owner[y * width + x]
    fun other(px: Int, py: Int): Boolean {
        if (px !in 0 until width || py !in 0 until height) return false
        val theirs = owner[py * width + px]
        return theirs != NOBODY && theirs != mine
    }
    return other(x - 1, y) || other(x + 1, y) || other(x, y - 1) || other(x, y + 1)
}

/**
 * The shortest way from any section to every solid pixel, by a ring of lists, one for each cost.
 */
private class Spread(
    private val pixels: IntArray,
    private val width: Int,
    private val height: Int,
) {
    private val cost = IntArray(width * height) { Int.MAX_VALUE }
    private val owner = IntArray(width * height) { NOBODY }

    /** The first entry waiting at each cost, round and round; no step costs as much as a round. */
    private val waiting = IntArray(RING) { NOBODY }
    private var entryPixel = IntArray(width * height)
    private var entryNext = IntArray(width * height)
    private var entries = 0
    private var left = 0

    fun over(sections: List<IntArray>): IntArray {
        sections.forEachIndexed(::plant)
        var now = 0
        while (left > 0) {
            // What is reached at no further cost is put back on this list, so it is read afresh.
            while (waiting[now % RING] != NOBODY) {
                val entry = waiting[now % RING]
                waiting[now % RING] = entryNext[entry]
                left--
                val at = entryPixel[entry]
                if (cost[at] == now) step(at, now)
            }
            now++
        }
        return owner
    }

    /**
     * Starts [section] off along its [line], each point of it moved onto the art if it is close.
     */
    private fun plant(section: Int, line: IntArray) {
        for (point in 0 until line.size / 2) {
            val x = line[2 * point]
            val y = line[2 * point + 1]
            val at = nearestSolid(x, y)
            if (at != NOBODY) reach(at, section, 0)
            if (2 * point + 3 >= line.size) break
            val dx = line[2 * point + 2] - x
            val dy = line[2 * point + 3] - y
            val steps = maxOf(abs(dx), abs(dy))
            for (i in 1 until steps) {
                val px = x + (dx * i / steps.toFloat()).roundToInt()
                val py = y + (dy * i / steps.toFloat()).roundToInt()
                if (isSolid(px, py)) reach(py * width + px, section, 0)
            }
        }
    }

    private fun step(at: Int, now: Int) {
        val x = at % width
        val y = at / width
        if (x > 0) cross(at, at - 1, now)
        if (x < width - 1) cross(at, at + 1, now)
        if (y > 0) cross(at, at - width, now)
        if (y < height - 1) cross(at, at + width, now)
    }

    private fun cross(from: Int, to: Int, now: Int) {
        val color = pixels[to]
        if (color ushr 24 < SOLID) return
        val before = pixels[from]
        val change = abs((color shr 16 and 0xFF) - (before shr 16 and 0xFF)) +
                abs((color shr 8 and 0xFF) - (before shr 8 and 0xFF)) +
                abs((color and 0xFF) - (before and 0xFF))
        val light = (color shr 16 and 0xFF) + (color shr 8 and 0xFF) + (color and 0xFF)
        val into = STEP + change / 2 + rough(to % width, to / width) / 12 +
                if (light < OUTLINE) INTO_OUTLINE else 0
        reach(to, owner[from], now + into)
    }

    private fun reach(at: Int, section: Int, at0: Int) {
        if (at0 >= cost[at]) return
        cost[at] = at0
        owner[at] = section
        if (entries == entryPixel.size) {
            entryPixel = entryPixel.copyOf(entries * 2)
            entryNext = entryNext.copyOf(entries * 2)
        }
        entryPixel[entries] = at
        entryNext[entries] = waiting[at0 % RING]
        waiting[at0 % RING] = entries++
        left++
    }

    private fun nearestSolid(x: Int, y: Int): Int {
        if (isSolid(x, y)) return y * width + x
        var nearest = NOBODY
        var least = SNAP * SNAP + 1
        for (dy in -SNAP..SNAP) for (dx in -SNAP..SNAP) {
            val away = dx * dx + dy * dy
            if (away >= least || !isSolid(x + dx, y + dy)) continue
            least = away
            nearest = (y + dy) * width + x + dx
        }
        return nearest
    }

    private fun isSolid(x: Int, y: Int): Boolean =
        x in 0 until width && y in 0 until height && pixels[y * width + x] ushr 24 >= SOLID
}

/** A number from 0 to 255 for every pixel, the same each time: what makes a cut ragged. */
private fun rough(x: Int, y: Int): Int {
    var n = x * 374761393 + y * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    return (n xor (n ushr 16)) and 0xFF
}

/**
 * How far off the art a section's point may be and still be moved onto it: it moves as it beats.
 */
private const val SNAP = 3

/** The fewest pixels worth calling a piece, and worth painting the edges of. */
private const val LEAST = 3
private const val LEAST_RIMMED = 28
private const val RIM_LIT = 80

/**
 * What it costs to grow by a pixel, and more to grow into an outline, which is darker than this.
 */
private const val STEP = 24
private const val INTO_OUTLINE = 200
private const val OUTLINE = 66

/** More than any one step can cost. */
private const val RING = 1024
private const val NOBODY = -1
private const val SOLID = 0x80
