package at.smiech.engine.ecs

import at.smiech.engine.Fragment
import at.smiech.engine.FrameCache
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import at.smiech.engine.Pixmap
import at.smiech.engine.math.Rect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * What a piece of debris is made of, which decides how it flies and falls: heavy stone drops fast
 * and hardly bounces, a spark is slowed by the air and burns out, smoke rises.
 *
 * @param gravity how fast it gathers speed downward, in frame pixels per second per second;
 *   negative for something lighter than air.
 * @param drag how much of its speed through the air it loses, per second.
 * @param bounce how much of its speed it keeps off the ground, 0..1; [FALLS_THROUGH] for something
 *   the ground does not stop.
 * @param seconds how long it lasts, give or take a quarter.
 * @param glows whether it gives off its own light, and so is drawn over a stage's dark rather than
 *   in it.
 * @param grows how many frame pixels it spreads by over its life, for smoke and dust.
 * @param opacity how solid it is at first; what grows thins out to nothing.
 * @param flutter how fast it is carried from side to side as it falls, in frame pixels per second,
 *   as a torn wing or a feather is.
 * @param liquid whether it is a drop: drawn out along its flight, and where it lands it spreads
 *   into a stain rather than bouncing.
 */
class DebrisMatter(
    val gravity: Float,
    val drag: Float,
    val bounce: Float,
    val seconds: Float,
    val glows: Boolean = false,
    val grows: Float = 0f,
    val opacity: Float = 1f,
    val flutter: Float = 0f,
    val liquid: Boolean = false,
) {
    companion object {
        /** A [bounce] for what the ground does not stop. */
        const val FALLS_THROUGH = -1f
    }
}

/**
 * Told of a piece of [DebrisSystem]'s reaching the ground: what it is made of, where, how fast it
 * came down in frame pixels per second, how big it is, and its color, which means nothing for a
 * piece of the art. True if the ground swallows it, as water does.
 */
fun interface Landing {
    fun landed(
        matter: DebrisMatter,
        x: Float,
        y: Float,
        speed: Float,
        size: Float,
        color: Int
    ): Boolean
}

/**
 * The bits and pieces that come off things: chips, rubble, sparks, dust, drops, and pieces of the
 * art itself. Each flies by its [DebrisMatter] - thrown, slowed by the air, pulled down - and what
 * is solid lands on the ground and on whatever stands on it, bounces, tumbles, and comes to rest
 * there, scrolling away with the scenery until it goes.
 *
 * For the eye alone. Nothing here is an entity, collides with anything that matters or is ever read
 * by the game: a few hundred entities would be sorted and queried every frame for nothing. They are
 * kept in arrays, and one more past [CAPACITY] takes the place of whichever has least left to it.
 *
 * It draws what does not glow, so add it over the sprites and under a [LightingSystem]'s dark,
 * which then lights the rubble with the rest; add [glowing] after the dark, for what burns.
 *
 * All of it moves on the ticks the world is updated by, so a paused run is a paused cloud of dust,
 * and is drawn between two of them as sprites are; see [World.interpolation].
 *
 * @param drift how fast the ground scrolls, in frame pixels per second, negative to the left.
 */
class DebrisSystem(
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val drift: Float,
    private val random: Random = Random.Default,
) : GameSystem() {
    /**
     * Where the ground is: a piece comes to rest somewhere from [groundTop] down to [groundBottom],
     * each at a depth of its own, so a heap lies across the ground rather than along a line.
     */
    var groundTop: Float = frameHeight.toFloat()
    var groundBottom: Float = frameHeight.toFloat()

    /** Told of every piece that comes down on the ground itself, rather than on an obstacle. */
    var onLanded: Landing? = null

    /** What glows, to be added over the dark. It only draws: this system moves everything. */
    val glowing: GameSystem = object : GameSystem() {
        override fun update(world: World, deltaTime: Float, input: Input?) = Unit
        override fun draw(world: World, graphics: Graphics) =
            drawAll(graphics, world.interpolation, glowing = true)
    }

    private lateinit var transforms: ComponentMapper<TransformComponent>
    private lateinit var collisions: ComponentMapper<CollisionComponent>
    private lateinit var sprites: ComponentMapper<SpriteComponent>

    /** How many pieces there are, the first of every array below. */
    var count = 0
        private set

    private val matter = arrayOfNulls<DebrisMatter>(CAPACITY)
    private val x = FloatArray(CAPACITY)
    private val y = FloatArray(CAPACITY)
    private val fromX = FloatArray(CAPACITY)
    private val fromY = FloatArray(CAPACITY)
    private val vx = FloatArray(CAPACITY)
    private val vy = FloatArray(CAPACITY)
    private val angle = FloatArray(CAPACITY)
    private val spin = FloatArray(CAPACITY)
    private val age = FloatArray(CAPACITY)
    private val life = FloatArray(CAPACITY)

    /** How far down the ground, 0..1, this one lies; see [groundTop]. */
    private val depth = FloatArray(CAPACITY)
    private val resting = BooleanArray(CAPACITY)

    /** Half as wide and half as tall as it is, for rubble and for a piece of the art alike. */
    private val halfWidth = FloatArray(CAPACITY)
    private val halfHeight = FloatArray(CAPACITY)
    private val color = IntArray(CAPACITY)
    private val lastColor = IntArray(CAPACITY)

    /** The piece of the art it is, or null for a plain bit of its [color]. */
    private val art = arrayOfNulls<Fragment>(CAPACITY)
    private val scale = FloatArray(CAPACITY)

    /** What it drips as it flies, and how long until the next drop; null for what is dry. */
    private val drips = arrayOfNulls<DebrisMatter>(CAPACITY)
    private val untilDrip = FloatArray(CAPACITY)

    /** This tick's obstacles, that a piece can come down on. */
    private val standing = ArrayList<Standing>()
    private var standingCount = 0

    /** The first solid row down each column of a frame of the art, -1 for a column with none. */
    private val crests =
        FrameCache(mostSheets = SHEETS_KEPT) { pixmap, left, top, width, height, _ ->
            crest(pixmap, left, top, width, height)
        }

    override fun onAttach(world: World) {
        transforms = world.mapper(TransformComponent::class)
        collisions = world.mapper(CollisionComponent::class)
        sprites = world.mapper(SpriteComponent::class)
    }

    /**
     * Throws a bit of [matter] from ([startX], [startY]) at [speedX] and [speedY] frame pixels a
     * second: [size] pixels across, [color] at first and turning to [lastColor] by its end. A solid
     * one more than two pixels across is rubble, an uneven block that tumbles as it flies.
     */
    fun throwBit(
        matter: DebrisMatter,
        startX: Float,
        startY: Float,
        speedX: Float,
        speedY: Float,
        size: Float,
        color: Int,
        lastColor: Int = color,
    ) {
        val i = add(matter, startX, startY, speedX, speedY)
        // Uneven, so no two blocks tumble alike.
        halfWidth[i] = size / 2f
        halfHeight[i] = size / 2f * (0.6f + 0.4f * random.nextFloat())
        this.color[i] = color
        this.lastColor[i] = lastColor
    }

    /**
     * Throws [fragment], a piece of the art itself, magnified [scale] times, its middle starting at
     * ([startX], [startY]) and turned [degrees] clockwise. It turns [spin] degrees a second as it
     * flies, and comes to rest lying on its longer side.
     *
     * With [drip] it leaves a trail of that in [dripColor] while it is in the air, and a stain
     * where it first lands.
     */
    fun throwFragment(
        matter: DebrisMatter,
        fragment: Fragment,
        startX: Float,
        startY: Float,
        speedX: Float,
        speedY: Float,
        scale: Float,
        degrees: Float,
        spin: Float,
        drip: DebrisMatter? = null,
        dripColor: Int = 0,
    ) {
        val i = add(matter, startX, startY, speedX, speedY)
        halfWidth[i] = fragment.width * scale / 2f
        halfHeight[i] = fragment.height * scale / 2f
        art[i] = fragment
        this.scale[i] = scale
        angle[i] = degrees
        this.spin[i] = spin
        color[i] = dripColor
        lastColor[i] = dripColor
        drips[i] = drip
        untilDrip[i] = DRIP_SECONDS * random.nextFloat()
    }

    /**
     * A blast at ([centerX], [centerY]): everything loose within [radius] frame pixels is thrown
     * away from it, at [speed] frame pixels a second beside it and less further off, whatever lay
     * on the ground with it.
     */
    fun blast(centerX: Float, centerY: Float, radius: Float, speed: Float) {
        for (i in 0 until count) {
            val dx = x[i] - centerX
            val dy = y[i] - centerY
            val distance = hypot(dx, dy)
            if (distance >= radius) continue
            val push = speed * (1f - distance / radius)
            val along = if (distance < 1f) 0f else dx / distance
            val down = if (distance < 1f) -1f else dy / distance
            vx[i] += along * push
            // What lies on the ground can only be thrown up off it.
            vy[i] = if (resting[i]) -push * 0.8f else vy[i] + down * push
            if (resting[i]) spin[i] = along * push * 3f
            resting[i] = false
        }
    }

    private fun add(
        kind: DebrisMatter,
        startX: Float,
        startY: Float,
        speedX: Float,
        speedY: Float
    ): Int {
        val i = if (count < CAPACITY) count++ else leastLeft()
        matter[i] = kind
        x[i] = startX
        y[i] = startY
        fromX[i] = startX
        fromY[i] = startY
        vx[i] = speedX
        vy[i] = speedY
        angle[i] = random.nextFloat() * 360f
        spin[i] = (random.nextFloat() - 0.5f) * 2f * SPIN + speedX
        age[i] = 0f
        life[i] = kind.seconds * (0.75f + 0.5f * random.nextFloat())
        depth[i] = random.nextFloat()
        resting[i] = false
        art[i] = null
        drips[i] = null
        return i
    }

    /** The piece with the least time left to it, which a new one takes the place of. */
    private fun leastLeft(): Int {
        var least = 0
        for (i in 1 until count) if (life[i] - age[i] < life[least] - age[least]) least = i
        return least
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        if (count == 0) return
        gatherStanding(world)
        var i = 0
        while (i < count) {
            if (move(i, deltaTime)) i++ else remove(i)
        }
    }

    /** Moves piece [i] on by a tick. False once it is gone. */
    private fun move(i: Int, deltaTime: Float): Boolean {
        val kind = matter[i]!!
        age[i] += deltaTime
        if (age[i] >= life[i]) return false
        fromX[i] = x[i]
        fromY[i] = y[i]
        val lie = groundTop + (groundBottom - groundTop) * depth[i]

        if (resting[i]) {
            x[i] += drift * deltaTime
            // Whatever it lay on may have been shot from under it.
            if (y[i] + footOf(i) < minOf(lie, crestUnder(x[i], y[i] + footOf(i))) - 1.5f) {
                resting[i] = false
                vx[i] = drift
                vy[i] = 0f
            }
            return x[i] > -MARGIN
        }

        // The air slows a piece toward the scenery's own drift, which it is thrown through.
        val held = 1f / (1f + kind.drag * deltaTime)
        vx[i] = drift + (vx[i] - drift) * held
        vy[i] = (vy[i] + kind.gravity * deltaTime) * held
        val before = y[i] + footOf(i)
        // Each at a swing of its own, by its depth, so two wings do not fall in step.
        val swing = kind.flutter * sin((age[i] * FLUTTERS_PER_SECOND + depth[i]) * TWO_PI)
        x[i] += (vx[i] + swing) * deltaTime
        y[i] += vy[i] * deltaTime
        angle[i] += spin[i] * deltaTime
        if (x[i] < -MARGIN || x[i] > frameWidth + MARGIN) return false
        if (y[i] > frameHeight + MARGIN) return false
        drip(i, deltaTime)

        if (kind.bounce < 0f || vy[i] <= 0f) return true
        val floor = minOf(lie, crestUnder(x[i], before))
        if (y[i] + footOf(i) < floor) return true
        // Come down under its own lie, below which the ground is behind it: it falls on through.
        if (before > floor + LANDING) return true
        val size = 2f * halfWidth[i]
        if (floor == lie && onLanded?.landed(kind, x[i], floor, vy[i], size, color[i]) == true) {
            return false
        }
        if (kind.liquid) {
            splash(i, floor)
            return true
        }
        stain(i, floor)
        if (vy[i] * kind.bounce < REST_SPEED) {
            resting[i] = true
            if (art[i] != null) angle[i] = lying(i)
        } else {
            vy[i] *= -kind.bounce
            vx[i] = drift + (vx[i] - drift) * GRIP
            spin[i] *= GRIP
        }
        y[i] = floor - footOf(i)
        return true
    }

    /**
     * How far below its middle piece [i] reaches: half its height for a plain bit, and for a piece
     * of the art half of however tall it is turned as it is.
     */
    private fun footOf(i: Int): Float {
        if (art[i] == null) return halfHeight[i]
        return when (turnOf(i) % (Fragment.TURNS / 2)) {
            0 -> halfHeight[i]
            Fragment.TURNS / 4 -> halfWidth[i]
            else -> (halfWidth[i] + halfHeight[i]) * DIAGONAL
        }
    }

    /** Which of a [Fragment]'s turns piece [i] is nearest to. */
    private fun turnOf(i: Int): Int = (angle[i] / Fragment.DEGREES_PER_TURN).roundToInt()

    /** The angle piece [i] comes to rest at: flat along its longer side, whichever is nearer. */
    private fun lying(i: Int): Float {
        val upended = if (halfHeight[i] > halfWidth[i]) 90f else 0f
        return ((angle[i] - upended) / 180f).roundToInt() * 180f + upended
    }

    /** Lets piece [i] shed a drop behind it, if it is due one and there is room for it. */
    private fun drip(i: Int, deltaTime: Float) {
        val liquid = drips[i] ?: return
        untilDrip[i] -= deltaTime
        if (untilDrip[i] > 0f || count == CAPACITY) return
        // Less and less of it: there is only so much in a wing.
        untilDrip[i] += DRIP_SECONDS * (0.5f + random.nextFloat()) * (1f + DRIES * age[i])
        val size = if (random.nextInt(3) == 0) 2f else 1f
        throwBit(liquid, x[i], y[i], vx[i] * 0.5f, vy[i] * 0.5f, size, color[i])
    }

    /** A wet piece leaves a stain where it first comes down, and is dry from then on. */
    private fun stain(i: Int, floor: Float) {
        val liquid = drips[i] ?: return
        drips[i] = null
        if (count == CAPACITY) return
        throwBit(liquid, x[i], floor, drift, 0f, 3f, color[i])
        splash(count - 1, floor)
    }

    /**
     * Drop [i] come down at [floor]: a stain from here on, wider the bigger the drop. It is only
     * drawn wider, and keeps the drop's own size, since a blast can throw it up again, or the rock
     * it is on be shot from under it: it is one drop then, and leaves the same stain.
     */
    private fun splash(i: Int, floor: Float) {
        resting[i] = true
        // It dries from when it first came down, however often it is thrown about after.
        if (halfHeight[i] > 0f) age[i] = 0f
        halfHeight[i] = 0f
        y[i] = floor
        fromY[i] = floor
    }

    /** Takes the obstacles in the frame, for this tick's pieces to land on. */
    private fun gatherStanding(world: World) {
        standingCount = 0
        world.forEach(transforms, collisions, sprites) { id ->
            if (collisions.require(id).group != CollisionGroup.OBSTACLE) return@forEach
            val rect = transforms.require(id).rect
            if (rect.right < 0f || rect.left > frameWidth) return@forEach
            val sprite = sprites.require(id)
            val width = sprite.srcWidth
            val height = sprite.srcHeight
            val crest = crests[sprite.pixmap, sprite.srcX, sprite.srcY, width, height]
                ?: return@forEach
            if (standingCount == standing.size) standing += Standing(rect, crest)
            standing[standingCount].rect = rect
            standing[standingCount].crest = crest
            standingCount++
        }
    }

    /**
     * The top of whatever obstacle a piece at [px], its foot at [foot], is over; the bottom of the
     * world when it is over none, or already past the top of the one it is over.
     */
    private fun crestUnder(px: Float, foot: Float): Float {
        var highest = Float.MAX_VALUE
        for (i in 0 until standingCount) {
            val obstacle = standing[i]
            val column = floor(px - obstacle.rect.left).toInt()
            if (column !in obstacle.crest.indices) continue
            val row = obstacle.crest[column]
            // What hangs from the top of the frame has its crest off it.
            if (row < 0 || obstacle.rect.top + row <= 1f) continue
            val top = obstacle.rect.top + row
            if (foot <= top + LANDING) highest = minOf(highest, top)
        }
        return highest
    }

    private fun remove(i: Int) {
        val last = --count
        matter[i] = matter[last]
        x[i] = x[last]
        y[i] = y[last]
        fromX[i] = fromX[last]
        fromY[i] = fromY[last]
        vx[i] = vx[last]
        vy[i] = vy[last]
        angle[i] = angle[last]
        spin[i] = spin[last]
        age[i] = age[last]
        life[i] = life[last]
        depth[i] = depth[last]
        resting[i] = resting[last]
        halfWidth[i] = halfWidth[last]
        halfHeight[i] = halfHeight[last]
        color[i] = color[last]
        lastColor[i] = lastColor[last]
        art[i] = art[last]
        scale[i] = scale[last]
        drips[i] = drips[last]
        untilDrip[i] = untilDrip[last]
        art[last] = null
    }

    override fun draw(world: World, graphics: Graphics) =
        drawAll(graphics, world.interpolation, glowing = false)

    private fun drawAll(graphics: Graphics, interpolation: Float, glowing: Boolean) {
        for (i in 0 until count) {
            val kind = matter[i]!!
            if (kind.glows != glowing) continue
            val drawnX = fromX[i] + (x[i] - fromX[i]) * interpolation
            val drawnY = fromY[i] + (y[i] - fromY[i]) * interpolation
            val gone = age[i] / life[i]
            when {
                kind.grows > 0f -> drawPuff(graphics, i, kind, drawnX, drawnY, gone)
                kind.glows && art[i] == null -> drawSpark(graphics, i, drawnX, drawnY, gone)
                kind.liquid -> drawDrop(graphics, i, drawnX, drawnY)
                // Solid to the last, and then it blinks out, as nothing solid in the art fades.
                life[i] - age[i] < minOf(BLINK_SECONDS, life[i] * BLINK_SHARE) &&
                        ((life[i] - age[i]) * BLINKS_PER_SECOND).toInt() % 2 == 0 -> Unit

                art[i] != null -> drawPiece(graphics, i, drawnX, drawnY)
                halfWidth[i] <= 1f -> {
                    val size = (2f * halfWidth[i]).roundToInt().coerceAtLeast(1)
                    graphics.drawRect(
                        (drawnX - halfWidth[i]).roundToInt(),
                        (drawnY - halfHeight[i]).roundToInt(),
                        size,
                        size,
                        mix(color[i], lastColor[i], gone)
                    )
                }

                else -> drawRubble(graphics, i, drawnX, drawnY)
            }
        }
    }

    /** A piece of the art, turned to the nearest of the turns it is kept in. */
    private fun drawPiece(graphics: Graphics, i: Int, centerX: Float, centerY: Float) {
        val pixmap = art[i]?.turned(turnOf(i), graphics) ?: return
        // The picture has a bare row and column at its far edges, which are not part of the piece.
        val width = (pixmap.width - 1) * scale[i]
        val height = (pixmap.height - 1) * scale[i]
        graphics.drawPixmap(
            pixmap,
            (centerX - width / 2f).roundToInt(),
            (centerY - height / 2f).roundToInt(),
            0,
            0,
            pixmap.width,
            pixmap.height,
            (pixmap.width * scale[i]).roundToInt(),
            (pixmap.height * scale[i]).roundToInt(),
        )
    }

    /**
     * A drop in the air, with a thinner, darker one close behind it; or the stain it left, a streak
     * along the ground that is thicker in the middle and dries up from its ends.
     */
    private fun drawDrop(graphics: Graphics, i: Int, centerX: Float, centerY: Float) {
        val dark = mix(color[i], BLACK, SHADE)
        if (resting[i]) {
            val left = ((life[i] - age[i]) / DRYING_SECONDS).coerceAtMost(1f)
            // Each a little wider or narrower, by its depth, so that no two are alike.
            val spread = 2f * (halfWidth[i] * STAIN_SPREAD + depth[i])
            val width = (spread * left).roundToInt()
            if (width <= 0) return
            val start = (centerX - width / 2f).roundToInt()
            val top = centerY.roundToInt()
            graphics.drawRect(start, top, width, 1, color[i])
            // Its thick middle, a row nearer the eye, once there is enough of it to have one.
            if (width >= 4) graphics.drawRect(start + width / 4, top + 1, width / 2, 1, dark)
            return
        }
        val size = (2f * halfWidth[i]).roundToInt().coerceAtLeast(1)
        val left = (centerX - halfWidth[i]).roundToInt()
        val top = (centerY - halfWidth[i]).roundToInt()
        drawBlob(
            graphics,
            left - ((vx[i] - drift) * STREAK_SECONDS).roundToInt(),
            top - (vy[i] * STREAK_SECONDS).roundToInt(),
            (size - 1).coerceAtLeast(1),
            dark
        )
        drawBlob(graphics, left, top, size, color[i])
    }

    /** A spot of liquid [size] pixels across, its corners off once it is big enough to have any. */
    private fun drawBlob(graphics: Graphics, left: Int, top: Int, size: Int, color: Int) {
        if (size < 3) {
            graphics.drawRect(left, top, size, size, color)
            return
        }
        graphics.drawRect(left + 1, top, size - 2, size, color)
        graphics.drawRect(left, top + 1, size, size - 2, color)
    }

    /** A puff: a disc that spreads and thins as it goes. */
    private fun drawPuff(
        graphics: Graphics,
        i: Int,
        kind: DebrisMatter,
        centerX: Float,
        centerY: Float,
        gone: Float
    ) {
        val size = (2f * halfWidth[i] + kind.grows * gone).roundToInt()
        // In steps, as everything see-through in the game thins.
        val left = ((1f - gone) * PUFF_STEPS).roundToInt() / PUFF_STEPS
        val shown = withAlpha(mix(color[i], lastColor[i], gone), kind.opacity * left)
        graphics.drawOval(
            (centerX - size / 2f).roundToInt(),
            (centerY - size / 2f).roundToInt(),
            size,
            size,
            shown
        )
    }

    /** A spark: a hot point, with a dimmer one behind it along its flight while it is fast. */
    private fun drawSpark(graphics: Graphics, i: Int, centerX: Float, centerY: Float, gone: Float) {
        val size = (2f * halfWidth[i] * (1f - gone * 0.5f)).roundToInt().coerceAtLeast(1)
        val shown = mix(color[i], lastColor[i], gone)
        val left = (centerX - size / 2f).roundToInt()
        val top = (centerY - size / 2f).roundToInt()
        if (abs(vx[i] - drift) + abs(vy[i]) > STREAK_SPEED && !resting[i]) {
            graphics.drawRect(
                left - ((vx[i] - drift) * STREAK_SECONDS).roundToInt(),
                top - (vy[i] * STREAK_SECONDS).roundToInt(),
                size,
                size,
                withAlpha(shown, 0.45f)
            )
        }
        graphics.drawRect(left, top, size, size, withAlpha(shown, minOf(1f, (1f - gone) * 2f)))
    }

    /**
     * A block of rubble turned to its angle, a row of pixels at a time: each row of a turned
     * rectangle is one run between two of its sides. Lit from above, as the art is.
     */
    private fun drawRubble(graphics: Graphics, i: Int, centerX: Float, centerY: Float) {
        // In steps, so a block turns as pixel art does and a resting one does not shimmer.
        val turned = (angle[i] / TURN_STEP).roundToInt() * TURN_STEP * RADIANS_PER_DEGREE
        val cos = cos(turned)
        val sin = sin(turned)
        val a = halfWidth[i]
        val b = halfHeight[i]
        val reach = (abs(a * sin) + abs(b * cos))
        val rows = (2f * reach).roundToInt().coerceAtLeast(1)
        val top = (centerY - reach).roundToInt()
        val middle = color[i]
        for (row in 0 until rows) {
            val dy = row + 0.5f - rows / 2f
            // Within |x cos + y sin| <= a and |-x sin + y cos| <= b.
            var low = -MAX_REACH
            var high = MAX_REACH
            if (abs(cos) > LEVEL) {
                val first = (-a - dy * sin) / cos
                val second = (a - dy * sin) / cos
                low = maxOf(low, minOf(first, second))
                high = minOf(high, maxOf(first, second))
            }
            if (abs(sin) > LEVEL) {
                val first = (dy * cos - b) / sin
                val second = (dy * cos + b) / sin
                low = maxOf(low, minOf(first, second))
                high = minOf(high, maxOf(first, second))
            }
            val left = (centerX + low).roundToInt()
            val width = (centerX + high).roundToInt() - left
            if (width <= 0 || high - low > 2f * MAX_REACH - 1f) continue
            val shade = when {
                row * 3 < rows -> mix(middle, WHITE, HIGHLIGHT)
                row * 3 >= rows * 2 -> mix(middle, BLACK, SHADE)
                else -> middle
            }
            graphics.drawRect(left, top + row, width, 1, shade)
        }
    }

    /** The first solid row of each column of a frame of the art; null for art with no pixels. */
    private fun crest(pixmap: Pixmap, left: Int, top: Int, width: Int, height: Int): IntArray? {
        val pixels = IntArray(width * height)
        if (!pixmap.readPixels(pixels, left, top, width, height)) return null
        return IntArray(width) { column ->
            (0 until height).firstOrNull { pixels[it * width + column] ushr 24 >= SOLID } ?: -1
        }
    }

    private class Standing(var rect: Rect, var crest: IntArray)

    companion object {
        /** The most pieces there are at once. */
        const val CAPACITY = 480

        /** More obstacle sheets than are ever in the frame; the endless stage makes new ones. */
        private const val SHEETS_KEPT = 12

        /** How far past the frame's edges a piece is let go, in frame pixels. */
        private const val MARGIN = 24f

        /** A piece coming off the ground slower than this stays on it, in frame pixels a second. */
        private const val REST_SPEED = 26f

        /** How much of its speed along the ground, and of its spin, a bounce leaves a piece. */
        private const val GRIP = 0.6f

        /** How far under a top a piece may have come in a tick and still have landed on it. */
        private const val LANDING = 8f

        /** The fastest a piece is set spinning, in degrees a second, besides by its own flight. */
        private const val SPIN = 420f
        private const val TURN_STEP = 22.5f

        /** Half the diagonal of a square against half its side and half its height together. */
        private const val DIAGONAL = 0.70710677f

        /** How often a piece that drips does, and how many times a second a flutter swings. */
        private const val DRIP_SECONDS = 0.08f
        private const val FLUTTERS_PER_SECOND = 1.6f

        /** How much longer it is between drops for every second it has been dripping. */
        private const val DRIES = 4f

        /** How much wider a drop's stain is than the drop, and how long it takes to dry up. */
        private const val STAIN_SPREAD = 2.2f
        private const val DRYING_SECONDS = 0.8f

        /** How long a piece blinks before it goes: this, or this share of a short life. */
        private const val BLINK_SECONDS = 0.5f
        private const val BLINK_SHARE = 0.25f
        private const val BLINKS_PER_SECOND = 16f
        private const val PUFF_STEPS = 6f

        /** From how fast, in frame pixels a second, a spark trails, and how far behind itself. */
        private const val STREAK_SPEED = 70f
        private const val STREAK_SECONDS = 0.02f

        private const val HIGHLIGHT = 0.28f
        private const val SHADE = 0.42f
        private const val MAX_REACH = 64f

        /** A sine or cosine smaller than this is of a side that lies along the row. */
        private const val LEVEL = 0.01f
        private const val SOLID = 0x80
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val BLACK = 0xFF000000.toInt()
        private const val RADIANS_PER_DEGREE = 0.017453292f
        private const val TWO_PI = 6.2831855f

        private fun withAlpha(color: Int, alpha: Float): Int =
            (color and 0xFFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24)

        /**
         * [from] turned [t] of the way to [to], opaque: a few hundred times a frame, so in place.
         */
        private fun mix(from: Int, to: Int, t: Float): Int {
            if (from == to) return from
            val share = (t.coerceIn(0f, 1f) * 256f).toInt()
            val red = channel(from ushr 16, to ushr 16, share)
            val green = channel(from ushr 8, to ushr 8, share)
            val blue = channel(from, to, share)
            return BLACK or (red shl 16) or (green shl 8) or blue
        }

        private fun channel(from: Int, to: Int, share: Int): Int {
            val a = from and 0xFF
            return a + (((to and 0xFF) - a) * share shr 8)
        }
    }
}
