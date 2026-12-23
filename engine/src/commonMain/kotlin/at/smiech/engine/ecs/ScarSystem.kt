package at.smiech.engine.ecs

import at.smiech.engine.FrameCache
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The marks blows have left on an entity, each a small crater in its sprite where it was struck;
 * see [ScarSystem]. It remembers the last [MOST] of them.
 */
class ScarComponent : Component {
    internal val column = IntArray(MOST)
    internal val row = IntArray(MOST)
    internal val size = IntArray(MOST)
    internal val age = FloatArray(MOST)
    internal val char = IntArray(MOST)
    internal val heat = IntArray(MOST)

    /** How many marks there are, and which of them the next blow writes over once they are full. */
    var count = 0
        internal set
    internal var next = 0

    companion object {
        /** The most marks on one entity. Each is drawn a few pixels at a time, every frame. */
        const val MOST = 8
    }
}

/**
 * Damage shown where it was done: a blow burns a small crater into whatever it lands on, at the
 * place it landed, which glows for a moment and stays charred. A creature worn down by a dozen hits
 * carries a dozen marks, on the side they came from.
 *
 * A mark is held by its pixel of the sprite's frame and drawn over it, turned and magnified with
 * it, and only where the frame showing has something solid there: on a wing that has beaten away it
 * is not drawn until the wing is back. Its colors are the art's own, darkened, so a mark on a pale
 * shell is brown and one on a dark hide black.
 *
 * Add it after the pass that draws what it marks, and before a [LightingSystem]'s dark, which then
 * falls on the marks with the rest.
 */
class ScarSystem : GameSystem() {
    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var sprites: ComponentMapper<SpriteComponent>
    private lateinit var scars: ComponentMapper<ScarComponent>
    private lateinit var dithers: ComponentMapper<DitherComponent>
    private lateinit var crossfades: ComponentMapper<CrossfadeComponent>

    /** Each frame of the art that has been struck, as its own pixels. */
    private val frames = FrameCache(mostSheets = SHEETS_KEPT) { pixmap, x, y, width, height, _ ->
        IntArray(width * height).takeIf { pixmap.readPixels(it, x, y, width, height) }
    }

    /**
     * Where the last [strike] landed, in frame pixels, and the art's color there: for whatever is
     * knocked off by it.
     */
    var struckX = 0f
        private set
    var struckY = 0f
        private set
    var struckColor = 0
        private set

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        sprites = world.mapper(SpriteComponent::class)
        scars = world.mapper(ScarComponent::class)
        dithers = world.mapper(DitherComponent::class)
        crossfades = world.mapper(CrossfadeComponent::class)
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        world.forEach(scars) { id ->
            val scar = scars.require(id)
            for (m in 0 until scar.count) scar.age[m] += deltaTime
        }
    }

    /**
     * Finds where a blow at ([x], [y]), flying ([dirX], [dirY]), meets [id]'s sprite: the first
     * solid pixel of it along the way, or the nearest to the blow if it would pass it by. The place
     * and its color are then [struckX], [struckY] and [struckColor]. If [marks], it leaves a crater
     * there [size] pixels of the art deep, glowing [heat] at first.
     *
     * False, with the blow left where it was, for something with no sprite or no pixels to read.
     */
    fun strike(
        world: World,
        id: EntityId,
        x: Float,
        y: Float,
        dirX: Float,
        dirY: Float,
        size: Int,
        heat: Int,
        marks: Boolean = true,
    ): Boolean {
        struckX = x
        struckY = y
        val sprite = sprites[id] ?: return false
        val rect = transforms[id]?.rect ?: return false
        // Of two pictures crossfading, the one mostly showing: the same drawing in other colors.
        val srcY = crossfades[id]?.takeIf { it.alpha >= 0.5f }?.srcY ?: sprite.srcY
        val pixels = frames[sprite.pixmap, sprite.srcX, srcY, sprite.srcWidth, sprite.srcHeight]
            ?: return false
        val width = sprite.srcWidth
        val height = sprite.srcHeight
        val scale = sprite.scale
        val turn = sprite.rotationDegrees * RADIANS_PER_DEGREE
        val cos = cos(turn)
        val sin = sin(turn)

        // Into the sprite's own pixels, turned back about the middle of its box.
        val ox = x - (rect.left + width * scale / 2f)
        val oy = y - (rect.top + height * scale / 2f)
        val startX = ((ox * cos + oy * sin) / scale + width / 2f).coerceIn(0f, width - 1f)
        val startY = ((-ox * sin + oy * cos) / scale + height / 2f).coerceIn(0f, height - 1f)
        val speed = hypot(dirX, dirY)
        val stepX = if (speed > 0f) (dirX * cos + dirY * sin) / speed else 0f
        val stepY = if (speed > 0f) (-dirX * sin + dirY * cos) / speed else 0f

        var found = -1
        var px = startX
        var py = startY
        // A pixel or two in from the first one met, so the crater is in the thing, not on its rim.
        var deeper = size
        while (px >= 0f && py >= 0f && px < width && py < height) {
            val at = py.toInt() * width + px.toInt()
            if (pixels[at] ushr 24 >= SOLID) {
                found = at
                if (deeper-- <= 0) break
            } else if (found >= 0) break
            if (stepX == 0f && stepY == 0f) break
            px += stepX
            py += stepY
        }
        if (found < 0) found = nearest(pixels, width, height, startX, startY)
        if (found < 0) return false

        val column = found % width
        val row = found / width
        val sx = (column + 0.5f - width / 2f) * scale
        val sy = (row + 0.5f - height / 2f) * scale
        struckX = rect.left + width * scale / 2f + sx * cos - sy * sin
        struckY = rect.top + height * scale / 2f + sx * sin + sy * cos
        struckColor = brightestRound(pixels, width, height, column, row)
        if (!marks) return true

        val scar = scars[id] ?: ScarComponent().also { world.addComponent(id, it) }
        val m = if (scar.count < ScarComponent.MOST) scar.count++ else {
            scar.next.also { scar.next = (it + 1) % ScarComponent.MOST }
        }
        scar.column[m] = column
        scar.row[m] = row
        scar.size[m] = size
        scar.age[m] = 0f
        scar.char[m] = darkened(struckColor)
        scar.heat[m] = heat
        return true
    }

    /** The solid pixel nearest ([x], [y]), or -1 for a frame with none. */
    private fun nearest(pixels: IntArray, width: Int, height: Int, x: Float, y: Float): Int {
        var best = -1
        var least = Float.MAX_VALUE
        for (row in 0 until height) for (column in 0 until width) {
            if (pixels[row * width + column] ushr 24 < SOLID) continue
            val distance = abs(column - x) + abs(row - y)
            if (distance < least) {
                least = distance
                best = row * width + column
            }
        }
        return best
    }

    /** The brightest of the art's pixels round one, so that a chip off an outline is not black. */
    private fun brightestRound(
        pixels: IntArray,
        width: Int,
        height: Int,
        column: Int,
        row: Int
    ): Int {
        var best = pixels[row * width + column]
        for (dy in -2..2) for (dx in -2..2) {
            if (column + dx !in 0 until width || row + dy !in 0 until height) continue
            val pixel = pixels[(row + dy) * width + column + dx]
            if (pixel ushr 24 >= SOLID && brightness(pixel) > brightness(best)) best = pixel
        }
        return best or OPAQUE
    }

    override fun draw(world: World, graphics: Graphics) {
        val interpolation = world.interpolation
        world.forEach(transforms, sprites, scars) { id ->
            // Something half gone from sight does not show its marks through itself.
            if ((dithers[id]?.coverage ?: 1f) < 1f) return@forEach
            val transform = transforms.require(id)
            drawScars(
                graphics,
                scars.require(id),
                sprites.require(id),
                (transform.rect.left + transform.drawOffsetX(interpolation)).toInt(),
                (transform.rect.top + transform.drawOffsetY(interpolation)).toInt(),
            )
        }
    }

    private fun drawScars(
        graphics: Graphics,
        scar: ScarComponent,
        sprite: SpriteComponent,
        left: Int,
        top: Int
    ) {
        val width = sprite.srcWidth
        val height = sprite.srcHeight
        val pixels = frames[sprite.pixmap, sprite.srcX, sprite.srcY, width, height] ?: return
        val scale = sprite.scale
        val side = scale.roundToInt().coerceAtLeast(1)
        val turned = sprite.rotationDegrees != 0f
        val cos = if (turned) cos(sprite.rotationDegrees * RADIANS_PER_DEGREE) else 1f
        val sin = if (turned) sin(sprite.rotationDegrees * RADIANS_PER_DEGREE) else 0f
        val middleX = left + width * scale / 2f
        val middleY = top + height * scale / 2f
        for (m in 0 until scar.count) {
            val shape = CRATERS[(scar.size[m] - 1).coerceIn(0, CRATERS.lastIndex)]
            val glow = 1f - scar.age[m] / GLOW_SECONDS
            var k = 0
            while (k < shape.size) {
                val column = scar.column[m] + shape[k]
                val row = scar.row[m] + shape[k + 1]
                val rim = shape[k + 2]
                k += 3
                if (column !in 0 until width || row !in 0 until height) continue
                if (pixels[row * width + column] ushr 24 < SOLID) continue
                val color = when {
                    glow > rim * RIM_COOLS -> scar.heat[m]
                    rim == 1 -> softened(scar.char[m])
                    else -> scar.char[m]
                }
                val sx = (column + 0.5f - width / 2f) * scale
                val sy = (row + 0.5f - height / 2f) * scale
                graphics.drawRect(
                    (middleX + sx * cos - sy * sin - scale / 2f).roundToInt(),
                    (middleY + sx * sin + sy * cos - scale / 2f).roundToInt(),
                    side,
                    side,
                    color
                )
            }
        }
    }

    private companion object {
        /**
         * More sheets than a stage has at once; the endless stage makes new obstacles as it goes.
         */
        const val SHEETS_KEPT = 16

        /** How long a fresh mark glows. */
        const val GLOW_SECONDS = 0.45f

        /** How much of the glow is left when a crater's rim has cooled. */
        const val RIM_COOLS = 0.45f

        /**
         * The craters, by size: each pixel's place from the middle, across and down, and whether it
         * is of the rim, which is burnt less and cools first.
         */
        val CRATERS = arrayOf(
            intArrayOf(0, 0, 0, 1, 0, 1, 0, 1, 1),
            intArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 0, -1, 0, 1, 0, -1, 1, 2, 1, 1),
            intArrayOf(
                0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0, -1, 0, 0,
                0, -1, 1, 2, 0, 1, 1, 2, 1, -1, 1, 1, -2, -1, 1,
            ),
        )

        const val SOLID = 0x80
        const val OPAQUE = 0xFF000000.toInt()
        const val RADIANS_PER_DEGREE = 0.017453292f

        fun brightness(color: Int): Int =
            ((color shr 16) and 0xFF) + ((color shr 8) and 0xFF) + (color and 0xFF)

        /** The art's own color burnt: a fifth as bright. */
        fun darkened(color: Int): Int =
            OPAQUE or ((((color shr 16) and 0xFF) / 5) shl 16) or
                    ((((color shr 8) and 0xFF) / 6) shl 8) or ((color and 0xFF) / 6)

        /** A burn at a crater's rim, twice as bright as its middle. */
        fun softened(char: Int): Int =
            OPAQUE or ((((char shr 16) and 0xFF) * 2) shl 16) or
                    ((((char shr 8) and 0xFF) * 2) shl 8) or ((char and 0xFF) * 2)
    }
}
