package at.smiech.cyanbat.ecs

import at.smiech.cyanbat.resource.Air
import at.smiech.engine.EngineColors
import at.smiech.engine.Graphics
import at.smiech.engine.Input
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.GameSystem
import at.smiech.engine.ecs.World
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * What moves in a stage's air, by its [Air]: the jungle's shafts of sun, its pollen and its leaves,
 * the cave's dust and drips, the desert's blown sand, the glints on the lagoon.
 *
 * Add it over the scenery and under the sprites, and so under the dark. That is what makes the
 * cave's dust what it is: it is drawn pale everywhere, and the dark leaves only what drifts through
 * a light. [front], over the sprites, is the little that passes in front of them.
 *
 * The endless stage has weather instead ([WeatherSystem]), which lands on things; this never does.
 * Everything is held in arrays and moved on the run's ticks, so a pause holds it, and drawn between
 * two ticks as the scenery is.
 *
 * @param darkness how dark the hour is, 0..1, which the lagoon's glints go by.
 */
class AtmosphereSystem(
    private val air: Air,
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val darkness: () -> Float,
    private val random: Random = Random(AIR_SEED),
) : GameSystem() {
    /** The falling leaves, over the sprites. It only draws: this system moves everything. */
    val front: GameSystem = object : GameSystem() {
        override fun update(world: World, deltaTime: Float, input: Input?) = Unit
        override fun draw(world: World, graphics: Graphics) {
            if (air == Air.CANOPY) drawLeaves(graphics, (1f - world.interpolation) * lastTick)
        }
    }

    private var clock = 0f
    private var lastTick = 0f

    private val count = when (air) {
        Air.CANOPY -> POLLEN + LEAVES
        Air.CAVERN -> MOTES + DRIPS
        Air.SANDS -> GRAINS
        Air.SEA -> GLINTS
    }
    private val x = FloatArray(count) { random.nextFloat() * frameWidth }
    private val y = FloatArray(count)
    private val vx = FloatArray(count)
    private val vy = FloatArray(count)
    private val phase = FloatArray(count) { random.nextFloat() * TWO_PI }

    /** How near each is, 0..1: the nearer, the faster it goes by. */
    private val near = FloatArray(count) { random.nextFloat() }

    /** Where each shaft of sun stands, and the one picture they are all drawn from. */
    private val shaftX =
        FloatArray(SHAFTS) { (it + 0.2f + 0.5f * random.nextFloat()) * SHAFT_EVERY }
    private var shaft: Pixmap? = null

    init {
        for (i in 0 until count) place(i)
    }

    /** Gives the [i]th its place in the frame and its way through it. */
    private fun place(i: Int) {
        when (air) {
            Air.CANOPY -> if (i < POLLEN) {
                y[i] = random.nextFloat() * frameHeight
                vx[i] = -14f - 20f * near[i]
                vy[i] = 3f + 4f * random.nextFloat()
            } else {
                y[i] = random.nextFloat() * frameHeight
                vx[i] = -44f - 24f * near[i]
                vy[i] = 20f + 14f * random.nextFloat()
            }

            Air.CAVERN -> if (i < MOTES) {
                y[i] = random.nextFloat() * frameHeight
                vx[i] = -26f - 30f * near[i]
                vy[i] = 2f + 4f * random.nextFloat()
            } else {
                hang(i)
            }

            Air.SANDS -> {
                // Thickest along the ground, a few grains blown high.
                val height = random.nextFloat()
                y[i] = SAND_TOP + (frameHeight - SAND_TOP) * (1f - height * height)
                vx[i] = -120f - 170f * near[i]
            }

            Air.SEA -> {
                y[i] = SEA_TOP + (frameHeight - SEA_TOP) * near[i]
                // As the water at that depth scrolls.
                vx[i] = -(0.4f + 0.6f * near[i]) * SCENERY_SPEED
            }
        }
    }

    /** Hangs a drip off the roof, to fall when its time comes. */
    private fun hang(i: Int) {
        x[i] = random.nextFloat() * (frameWidth + 120f)
        y[i] = ROOF + 26f * random.nextFloat()
        vx[i] = -SCENERY_SPEED * 2f
        vy[i] = 0f
        phase[i] = 0.6f + 3.4f * random.nextFloat()
    }

    override fun update(world: World, deltaTime: Float, input: Input?) {
        clock += deltaTime
        lastTick = deltaTime
        for (i in 0 until count) {
            x[i] += vx[i] * deltaTime
            y[i] += vy[i] * deltaTime
            if (air == Air.CAVERN && i >= MOTES) {
                drip(i, deltaTime)
                continue
            }
            if (x[i] < -LONGEST) x[i] += frameWidth + 2 * LONGEST
            if (y[i] > frameHeight) y[i] -= frameHeight
        }
        if (air == Air.CANOPY) for (i in shaftX.indices) {
            shaftX[i] -= SHAFT_SPEED * deltaTime
            if (shaftX[i] < -SHAFT_WIDTH) shaftX[i] += SHAFTS * SHAFT_EVERY
        }
    }

    /**
     * A drip's life: gathering on the roof while its [phase] runs down, falling, and then a splash
     * on the floor, told apart by the phase going below nothing.
     */
    private fun drip(i: Int, deltaTime: Float) {
        phase[i] -= deltaTime
        when {
            phase[i] > 0f -> Unit
            y[i] < floorOf(i) -> vy[i] += DRIP_GRAVITY * deltaTime
            vy[i] > 0f -> {
                y[i] = floorOf(i)
                vy[i] = 0f
                phase[i] = 0f
            }

            phase[i] < -SPLASH_SECONDS -> hang(i)
        }
        if (x[i] < -LONGEST) hang(i)
    }

    private fun floorOf(i: Int): Float = CAVE_FLOOR + 24f * near[i]

    override fun draw(world: World, graphics: Graphics) {
        // What is between two ticks stands short of where the last one put it.
        val behind = (1f - world.interpolation) * lastTick
        when (air) {
            Air.CANOPY -> drawCanopy(graphics, behind)
            Air.CAVERN -> drawCavern(graphics, behind)
            Air.SANDS -> drawSands(graphics, behind)
            Air.SEA -> drawSea(graphics, behind)
        }
    }

    private fun drawCanopy(graphics: Graphics, behind: Float) {
        val picture = shaft ?: paintShaft(graphics).also { shaft = it }
        for (i in shaftX.indices) {
            // The canopy stirs, and lets more or less through.
            val open = 0.55f + 0.45f * sin(clock * (0.35f + 0.06f * i) + i * 2.1f)
            graphics.drawPixmapFaded(
                picture,
                (shaftX[i] + SHAFT_SPEED * behind).roundToInt(),
                0,
                0,
                0,
                SHAFT_WIDTH,
                frameHeight,
                0.35f + 0.65f * open
            )
        }
        for (i in 0 until POLLEN) {
            val drawnX = x[i] - vx[i] * behind
            val drawnY = y[i] - vy[i] * behind + 5f * sin(clock * 0.9f + phase[i])
            val sunlit = shaftX.any { drawnX - it - drawnY * SHAFT_LEAN in SHAFT_CORE }
            graphics.drawRect(
                drawnX.roundToInt(),
                drawnY.roundToInt(),
                1,
                1,
                if (sunlit) POLLEN_SUNLIT else POLLEN_SHADED
            )
        }
    }

    /**
     * A shaft of sun leaning as it comes down, brightest along its middle and at its top, in steps
     * and dithered between them, as everything see-through in the game's art is.
     */
    private fun paintShaft(graphics: Graphics): Pixmap {
        val pixels = IntArray(SHAFT_WIDTH * frameHeight)
        for (row in 0 until frameHeight) {
            val down = row / frameHeight.toFloat()
            for (column in 0 until SHAFT_WIDTH) {
                val across = (column - row * SHAFT_LEAN) / SHAFT_ACROSS
                if (across !in 0f..1f) continue
                val edge = minOf(across, 1f - across) * 2f
                val bright = minOf(1f, edge * 1.6f) * (1f - 0.75f * down)
                // Rounded up or down to a step by a two by two pattern.
                val pattern = ((column and 1) * 2 + (row and 1) * 3 and 3) / 4f
                val step = (bright * SHAFT_STEPS + pattern).toInt() / SHAFT_STEPS
                pixels[row * SHAFT_WIDTH + column] =
                    EngineColors.withAlpha(SHAFT_COLOR, step * SHAFT_STRENGTH)
            }
        }
        return graphics.newPixmap(SHAFT_WIDTH, frameHeight, pixels)
    }

    private fun drawLeaves(graphics: Graphics, behind: Float) {
        for (i in POLLEN until count) {
            val turn = clock * 2.4f + phase[i]
            val drawnX = x[i] - vx[i] * behind + 9f * sin(turn)
            val drawnY = y[i] - vy[i] * behind + 3f * sin(2f * turn)
            // Flat on, edge on, and flat again as it rocks down.
            val flat = sin(turn + 0.8f)
            val color = if (flat > 0f) LEAF_LIGHT else LEAF_DARK
            val left = drawnX.roundToInt()
            val top = drawnY.roundToInt()
            if (flat > 0.4f || flat < -0.4f) {
                graphics.drawRect(left, top, 3, 1, color)
                graphics.drawRect(left + 1, top + 1, 2, 1, color)
            } else {
                graphics.drawRect(left + 1, top, 1, 3, color)
            }
        }
    }

    private fun drawCavern(graphics: Graphics, behind: Float) {
        for (i in 0 until MOTES) {
            val glimmer = 0.5f + 0.5f * sin(clock * (0.7f + near[i]) + phase[i])
            graphics.drawRect(
                (x[i] - vx[i] * behind).roundToInt(),
                (y[i] - vy[i] * behind + 4f * sin(clock * 0.6f + phase[i])).roundToInt(),
                1,
                1,
                EngineColors.withAlpha(MOTE_COLOR, 0.12f + 0.5f * glimmer)
            )
        }
        for (i in MOTES until count) {
            val left = (x[i] - vx[i] * behind).roundToInt()
            val top = (y[i] - vy[i] * behind).roundToInt()
            when {
                // Gathering, and longer just before it lets go.
                phase[i] > 0f ->
                    graphics.drawRect(left, top, 1, if (phase[i] < 0.5f) 2 else 1, DRIP_COLOR)

                vy[i] > 0f -> graphics.drawRect(left, top - 3, 1, 4, DRIP_COLOR)
                else -> {
                    val out = 1 + (-phase[i] / SPLASH_SECONDS * 5f).toInt()
                    graphics.drawRect(left - out, top - (5 - out) / 2 - 1, 1, 1, DRIP_COLOR)
                    graphics.drawRect(left + out, top - (5 - out) / 2 - 1, 1, 1, DRIP_COLOR)
                    graphics.drawRect(left - out + 1, top, 2 * out - 1, 1, DRIP_FADING)
                }
            }
        }
    }

    private fun drawSands(graphics: Graphics, behind: Float) {
        // Gusts, one after another, and nearly still between them.
        val gust = 0.5f + 0.5f * sin(clock * 0.5f) * sin(clock * 0.23f + 1f)
        for (i in 0 until count) {
            val shown = gust * 1.6f - phase[i] / TWO_PI
            if (shown <= 0f) continue
            val length = (3f + 9f * near[i]).roundToInt()
            graphics.drawRect(
                (x[i] - vx[i] * behind).roundToInt(),
                (y[i] + 2f * sin(clock * 3f + phase[i])).roundToInt(),
                length,
                1,
                EngineColors.withAlpha(
                    SAND_COLOR,
                    minOf(1f, shown * 2f) * (0.25f + 0.35f * near[i])
                )
            )
        }
    }

    private fun drawSea(graphics: Graphics, behind: Float) {
        val night = darkness()
        val color = EngineColors.lerp(SUN_GLINT, NIGHT_GLINT, night)
        for (i in 0 until count) {
            val beat = sin(clock * (1.1f + near[i]) + phase[i])
            // Mostly dark, each lighting up now and again.
            val lit = (beat - GLINT_FROM) / (1f - GLINT_FROM)
            if (lit <= 0f) continue
            val left = (x[i] - vx[i] * behind).roundToInt()
            val top = y[i].roundToInt()
            graphics.drawRect(
                left,
                top,
                2 + (2f * near[i]).roundToInt(),
                1,
                EngineColors.withAlpha(color, lit)
            )
            // What glows in the water by night lights a little of the water round it.
            if (night > 0.3f) {
                graphics.drawRect(
                    left - 2,
                    top - 1,
                    6 + (2f * near[i]).roundToInt(),
                    3,
                    EngineColors.withAlpha(NIGHT_GLINT, 0.22f * lit * night)
                )
            }
        }
    }

    private companion object {
        const val AIR_SEED = 20261223
        const val TWO_PI = (2.0 * PI).toFloat()

        /** What goes out at one edge comes back in this far past the other. */
        const val LONGEST = 12f

        /** How fast an obstacle goes by, in frame pixels a second. */
        const val SCENERY_SPEED = 52.6f

        const val POLLEN = 46
        const val LEAVES = 7
        const val POLLEN_SHADED = 0x5AB9C98C
        const val POLLEN_SUNLIT = 0xFFFFF6B8.toInt()
        const val LEAF_LIGHT = 0xFF6FA35A.toInt()
        const val LEAF_DARK = 0xFF35603F.toInt()

        /**
         * The shafts: how many there are and how far apart, how wide the leaning picture is and how
         * far each reaches across in it, and how much of the frame's light they are.
         */
        const val SHAFTS = 4
        const val SHAFT_EVERY = 230f
        const val SHAFT_WIDTH = 200
        const val SHAFT_ACROSS = 74f
        const val SHAFT_LEAN = 0.35f
        const val SHAFT_SPEED = 16f
        const val SHAFT_STEPS = 6f
        const val SHAFT_STRENGTH = 0.26f
        const val SHAFT_COLOR = 0xFFE6F2A6.toInt()
        val SHAFT_CORE = 12f..62f

        const val MOTES = 64
        const val DRIPS = 6
        const val MOTE_COLOR = 0xFFB8C8E8.toInt()
        const val DRIP_COLOR = 0xFF9FE8FF.toInt()
        const val DRIP_FADING = 0x809FE8FF.toInt()
        const val ROOF = 34f
        const val CAVE_FLOOR = 318f
        const val DRIP_GRAVITY = 460f
        const val SPLASH_SECONDS = 0.28f

        const val GRAINS = 70
        const val SAND_TOP = 236f
        const val SAND_COLOR = 0xFFFFF0C4.toInt()

        const val GLINTS = 80
        const val SEA_TOP = 238f

        /** How far up its beat a glint first shows. */
        const val GLINT_FROM = 0.55f
        const val SUN_GLINT = 0xFFFFFFFF.toInt()
        const val NIGHT_GLINT = 0xFF5CFFE0.toInt()
    }
}
