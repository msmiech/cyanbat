package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.ecs.ElitePalette
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.MAX_SHOT_SIZE_LEVEL
import at.smiech.cyanbat.util.SHOT_BODY_COLORS
import at.smiech.cyanbat.util.heavyOrbTop
import at.smiech.cyanbat.util.heavyShotTop
import at.smiech.cyanbat.util.orbFrameSize
import at.smiech.cyanbat.util.shotFrameHeight
import at.smiech.cyanbat.util.shotFrameWidth
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The generated sheets against the layout the game addresses them with.
 *
 * These assets are produced by the scripts in `tools/`, which means they can be regenerated at a
 * different size while the code that walks them stays as it was. Nothing else would catch that:
 * `AnimationSystem` happily advances a source rectangle off the end of a sheet, and the result is
 * not a crash but a sprite that silently turns into empty space part way through its beat.
 *
 * The numbers here are deliberately spelled out rather than derived. A test that computed them the
 * same way the code does would agree with the code about a sheet that had changed underneath both.
 */
class SpriteSheetTest {

    private fun sizeOf(name: String): Pair<Int, Int> {
        val stream = javaClass.getResourceAsStream("/$name")
        assertNotNull(stream, "$name is missing - check the assets/ resources srcDir")
        val image = stream.use { ImageIO.read(it) }
        assertNotNull(image, "$name did not decode as an image")
        return image.width to image.height
    }

    /**
     * Five frames of the bat going limp, the same 45x40 as the flap sheet it is swapped for. One row
     * only, battered: the bat falls on it whatever its health was, and `WoundSystem` leaves the dead
     * on the row they have.
     */
    @Test
    fun `the death sheet holds five frames`() {
        assertEquals(45 * 5 to 40, sizeOf("cyanBatDeath.png"))
    }

    /** Six frames of 45x40, unhurt, wounded and battered; see `EntityFactory.BAT_FRAME_*`. */
    @Test
    fun `the bat sheet holds six frames in every state`() {
        assertEquals(45 * 6 to 40 * WOUND_ROWS, sizeOf("cyanBat.png"))
    }

    /** Six 14x14 frames of an orb, the energy in it swirling; see `ORB_FRAME` and `ORB_FRAME_COUNT`. */
    @Test
    fun `the orb sheet holds six frames`() {
        assertEquals(14 * 6 to 14, sizeOf("orb.png"))
        assertNoBlankFrames("orb.png", frameWidth = 14, frames = 6)
    }

    /**
     * The orb again at each size Heavy Rounds gives it, drawn at that size: a band of six frames per
     * size, top to bottom, each frame as wide as the orb's box there. The game finds them with
     * `orbFrameSize` and `heavyOrbTop`.
     */
    @Test
    fun `the heavy orb sheet holds the orb at every bigger size`() {
        val sizes = listOf(17, 20, 22)
        assertEquals(22 * 6 to 17 + 20 + 22, sizeOf("orbHeavy.png"))
        assertEquals(sizes, (1..MAX_SHOT_SIZE_LEVEL).map { orbFrameSize(it) })
        assertEquals(listOf(0, 17, 37), (1..MAX_SHOT_SIZE_LEVEL).map { heavyOrbTop(it) })
    }

    /**
     * A blit paints a column and a row short of its frame, so an orb drawn out to either was cut off
     * there. Every frame of every size leaves both clear, is drawn, and is in the base orb's colors.
     */
    @Test
    fun `no orb is drawn out to the edges a blit leaves off`() {
        val orb = javaClass.getResourceAsStream("/orb.png")!!.use { ImageIO.read(it) }
        val heavy = javaClass.getResourceAsStream("/orbHeavy.png")!!.use { ImageIO.read(it) }
        val colors = opaqueColors(orb, 0, orb.width)
        val frames = (0 until 6).map { Triple(orb, it * 14, 0) to 14 } +
                (1..MAX_SHOT_SIZE_LEVEL).flatMap { level ->
                    val size = orbFrameSize(level)
                    (0 until 6).map { Triple(heavy, it * size, heavyOrbTop(level)) to size }
                }
        for ((at, size) in frames) {
            val (image, left, top) = at
            val drawn = { x: Int, y: Int -> image.getRGB(left + x, top + y) ushr 24 != 0 }
            val where = "the orb at ($left, $top)"
            assertTrue(
                (0 until size).none { drawn(size - 1, it) },
                "$where is drawn on its last column"
            )
            assertTrue(
                (0 until size).none { drawn(it, size - 1) },
                "$where is drawn on its last row"
            )
            assertTrue(
                (0 until size).any { y -> (0 until size).any { drawn(it, y) } },
                "$where is blank"
            )
        }
        assertTrue(
            colors.containsAll(opaqueColors(heavy, 0, heavy.width)),
            "a bigger orb strays out of its colors"
        )
    }

    /** Four 18x18 frames of the Caco Imp's ember throbbing; see `EMBER_FRAME`. */
    @Test
    fun `the ember sheet holds four frames`() {
        assertEquals(18 * 4 to 18, sizeOf("ember.png"))
        assertNoBlankFrames("ember.png", frameWidth = 18, frames = 4)
    }

    /**
     * Eight 19x19 frames of an elite's drop spinning half a turn; see `POWER_UP_DROP_FRAME` and
     * `POWER_UP_DROP_FRAME_COUNT`.
     */
    @Test
    fun `the power-up drop sheet holds eight frames`() {
        assertEquals(19 * 8 to 19, sizeOf("powerUpDrop.png"))
        assertNoBlankFrames("powerUpDrop.png", frameWidth = 19, frames = 8)
    }

    /**
     * It turns about its upright axis: square on in its first frame, as wide as it is tall, and side
     * on halfway through the half turn, a sliver of its edge.
     */
    @Test
    fun `the power-up drop narrows to its edge as it spins`() {
        val image = javaClass.getResourceAsStream("/powerUpDrop.png")!!.use { ImageIO.read(it) }
        fun width(frame: Int): Int {
            val columns = (frame * 19 until (frame + 1) * 19).filter { x ->
                (0 until 19).any { y -> (image.getRGB(x, y) ushr 24) != 0 }
            }
            return columns.size
        }

        val widths = (0 until 8).map(::width)

        assertTrue(widths[4] < widths[0] / 2, "side on it is not a sliver: $widths")
        assertEquals(widths.max(), widths[0], "square on is not its widest: $widths")
    }

    /** Silver: no color of it warmer than it is blue, as the bat's things are cool. */
    @Test
    fun `the power-up drop is a cool steel`() {
        val image = javaClass.getResourceAsStream("/powerUpDrop.png")!!.use { ImageIO.read(it) }
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val argb = image.getRGB(x, y)
                if ((argb ushr 24) == 0) continue
                val red = (argb shr 16) and 0xFF
                val blue = argb and 0xFF
                assertTrue(red <= blue, "(${x}, $y) is warm: ${argb.toUInt().toString(16)}")
            }
        }
    }

    /** Seven 40x40 frames of rock breaking; see `EntityFactory.SHATTER_FRAME_*`. */
    @Test
    fun `the shatter sheet holds seven frames`() {
        assertEquals(40 * 7 to 40, sizeOf("shatter.png"))
    }

    /** Eight 32x32 frames of one fireball; see `EntityFactory.EXPLOSION_FRAME_*`. */
    @Test
    fun `the explosion sheet holds eight frames`() {
        assertEquals(32 * 8 to 32, sizeOf("explosion.png"))
    }

    /**
     * Every frame has to carry something. The sheet this replaced had two frames that were entirely
     * empty, and the animation played straight through them - a blast that blinked out halfway and
     * came back. Nothing failed; it just looked wrong, which is exactly the kind of thing worth
     * pinning down once it has been fixed.
     */
    @Test
    fun `no frame of the explosion is empty`() {
        assertNoBlankFrames("explosion.png", frameWidth = 32, frames = 8)
    }

    /** Four 32x29 frames of each of the cave's three imps; see `EntityFactory.srcXOf`. */
    @Test
    fun `the cave's sheet holds four frames of each imp`() {
        assertEquals(32 * 4 * 3 to 29 * WOUND_ROWS, sizeOf("enemies.png"))
    }

    /**
     * Every beat of the bat's wings, every frame of it dying, and every one of the cave's imps, in
     * every state. A wounded row left empty would make a creature vanish the moment it was hurt.
     */
    @Test
    fun `no frame of the bat or the cave's creatures is empty`() {
        assertNoBlankFrames("cyanBat.png", frameWidth = 45, frames = 6, rows = WOUND_ROWS)
        assertNoBlankFrames("cyanBatDeath.png", frameWidth = 45, frames = 5)
        assertNoBlankFrames("enemies.png", frameWidth = 32, frames = 4 * 3, rows = WOUND_ROWS)
    }

    /** Every creature on the jungle's sheet, and every beat of the Moth Queen's wings. */
    @Test
    fun `no frame of the jungle's creatures is empty`() {
        assertNoBlankFrames("jungleEnemies.png", frameWidth = 32, frames = 4 * 5, rows = WOUND_ROWS)
        assertNoBlankFrames("jungleBoss.png", frameWidth = 96, frames = 4, rows = WOUND_ROWS)
    }

    /**
     * Every creature on the desert's sheet, and every part of the Sand Wyrm and its sand. The sand
     * is never hurt, so its four frames are only drawn in the top row.
     */
    @Test
    fun `no frame of the desert's creatures is empty`() {
        assertNoBlankFrames("desertEnemies.png", frameWidth = 32, frames = 4 * 5, rows = WOUND_ROWS)
        assertNoBlankFrames("desertBoss.png", frameWidth = 48, frames = 10, rowHeight = 48)
        assertNoBlankFrames("desertBoss.png", frameWidth = 48, frames = 6, rows = WOUND_ROWS)
    }

    /**
     * Every creature on the lagoon's sheet, and every part of the Naga and its water. The water is
     * never hurt, so its four frames are only drawn in the top row.
     */
    @Test
    fun `no frame of the lagoon's creatures is empty`() {
        assertNoBlankFrames("lagoonEnemies.png", frameWidth = 32, frames = 4 * 5, rows = WOUND_ROWS)
        assertNoBlankFrames("lagoonBoss.png", frameWidth = 64, frames = 11, rowHeight = 64)
        assertNoBlankFrames("lagoonBoss.png", frameWidth = 64, frames = 7, rows = WOUND_ROWS)
    }

    /**
     * Every part of the Sky Viper, its four beats of the wings among them, and its venom, which is
     * never hurt, so its four frames are only drawn in the top row.
     */
    @Test
    fun `no frame of the Sky Viper is empty`() {
        assertNoBlankFrames("lagoonViper.png", frameWidth = 80, frames = 15, rowHeight = 80)
        assertNoBlankFrames("lagoonViper.png", frameWidth = 80, frames = 11, rows = WOUND_ROWS)
    }

    /**
     * A wound has to show. Every frame of every wounded row is checked against the same frame a row
     * up - the healthier picture - because a row that came out the same as it would be a mark the
     * player crosses without anything happening on screen.
     */
    @Test
    fun `every wound changes the picture`() {
        for ((name, frameWidth, frames) in listOf(
            Triple("cyanBat.png", 45, 6),
            Triple("enemies.png", 32, 4 * 3),
            Triple("jungleEnemies.png", 32, 4 * 5),
            Triple("desertEnemies.png", 32, 4 * 5),
            Triple("jungleBoss.png", 96, 4),
            Triple("desertBoss.png", 48, 6),
            Triple("lagoonEnemies.png", 32, 4 * 5),
            Triple("lagoonBoss.png", 64, 7),
            Triple("lagoonViper.png", 80, 11),
        )) {
            val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }
            val rowHeight = image.height / WOUND_ROWS
            for (row in 1 until WOUND_ROWS) {
                for (frame in 0 until frames) {
                    val changed = (0 until rowHeight).sumOf { y ->
                        (frame * frameWidth until (frame + 1) * frameWidth).count { x ->
                            image.getRGB(x, row * rowHeight + y) != image.getRGB(
                                x,
                                (row - 1) * rowHeight + y
                            )
                        }
                    }
                    assertTrue(
                        changed > 0,
                        "frame $frame of $name looks the same in row $row as in the row above"
                    )
                }
            }
        }
    }

    /**
     * @param rows how many rows of the sheet to check, from the top, each [rowHeight] tall - which
     *   is the sheet's height over [rows] unless it is given.
     */
    private fun assertNoBlankFrames(
        name: String,
        frameWidth: Int,
        frames: Int,
        rows: Int = 1,
        rowHeight: Int? = null,
    ) {
        val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }
        val height = rowHeight ?: (image.height / rows)
        for (row in 0 until rows) {
            for (frame in 0 until frames) {
                var opaque = 0
                for (y in row * height until (row + 1) * height) {
                    for (x in frame * frameWidth until (frame + 1) * frameWidth) {
                        if ((image.getRGB(x, y) ushr 24) != 0) opaque++
                    }
                }
                assertTrue(opaque > 0, "frame $frame of row $row of $name is blank")
            }
        }
    }

    /**
     * Fourteen colorways of a 24x12 shot, four frames of it each: the player's, one per cave enemy
     * type, then the jungle's spitter, wisp and Moth Queen, the Sand Wyrm's, one per elite palette, and
     * the Naga's; see `EnemySpecies.shotVariant`, `SAND_WYRM_SHOT_VARIANT`, `ElitePalette`,
     * `NAGA_SHOT_VARIANT` and `SHOT_FRAME_COUNT`.
     */
    @Test
    fun `the shot sheet holds a colorway per shooter`() {
        assertEquals(24 * 4 * 14 to 12, sizeOf("shot.png"))
    }

    /**
     * The bat's bolt again at each size Heavy Rounds gives it, drawn at that size: a band of four
     * frames per size, top to bottom, each frame as wide as the bolt's box there. The game finds them
     * with `shotFrameWidth`, `shotFrameHeight` and `heavyShotTop`.
     */
    @Test
    fun `the heavy shot sheet holds the bat's bolt at every bigger size`() {
        val bands = listOf(29 to 14, 34 to 17, 38 to 19)
        assertEquals(38 * 4 to 14 + 17 + 19, sizeOf("shotHeavy.png"))
        assertEquals(bands.size, MAX_SHOT_SIZE_LEVEL)
        assertEquals(
            bands,
            (1..MAX_SHOT_SIZE_LEVEL).map { shotFrameWidth(it) to shotFrameHeight(it) })
        assertEquals(listOf(0, 14, 31), (1..MAX_SHOT_SIZE_LEVEL).map { heavyShotTop(it) })
    }

    /**
     * A blit paints a column and a row short of its frame, so a bolt drawn out to either was cut off
     * there - its nose to a straight line. Every frame of every size leaves both clear, and its nose
     * reaches the column before.
     */
    @Test
    fun `no bolt is drawn out to the edges a blit leaves off`() {
        val shots = javaClass.getResourceAsStream("/shot.png")!!.use { ImageIO.read(it) }
        val heavy = javaClass.getResourceAsStream("/shotHeavy.png")!!.use { ImageIO.read(it) }
        val frames = (0 until 14 * 4).map { Triple(shots, it * 24, 0) to (24 to 12) } +
                (1..MAX_SHOT_SIZE_LEVEL).flatMap { level ->
                    (0 until 4).map { frame ->
                        val width = shotFrameWidth(level)
                        Triple(
                            heavy,
                            frame * width,
                            heavyShotTop(level)
                        ) to (width to shotFrameHeight(level))
                    }
                }
        for ((at, size) in frames) {
            val (image, left, top) = at
            val (width, height) = size
            val drawn = { x: Int, y: Int -> image.getRGB(left + x, top + y) ushr 24 != 0 }
            val where = "the bolt at ($left, $top)"
            assertTrue(
                (0 until height).none { drawn(width - 1, it) },
                "$where is drawn on its last column"
            )
            assertTrue(
                (0 until width).none { drawn(it, height - 1) },
                "$where is drawn on its last row"
            )
            assertTrue(
                (0 until height).any { drawn(width - 2, it) },
                "$where falls short of its box"
            )
        }
    }

    /** The bigger bolts are the bat's, in its colorway's ramp and nothing else. */
    @Test
    fun `the bigger bolts are drawn in the bat's ramp`() {
        val shots = javaClass.getResourceAsStream("/shot.png")!!.use { ImageIO.read(it) }
        val heavy = javaClass.getResourceAsStream("/shotHeavy.png")!!.use { ImageIO.read(it) }
        val ramp = opaqueColors(shots, 0, 24 * 4)
        assertTrue(
            ramp.containsAll(opaqueColors(heavy, 0, heavy.width)),
            "a bigger bolt strays out of the bat's colors"
        )
    }

    /** The hit, six 21x21 frames of it, in the same fourteen colorways; see `IMPACT_FRAME_*`. */
    @Test
    fun `the hit sheet holds a colorway per shooter`() {
        assertEquals(21 * 6 * 14 to 21, sizeOf("impact.png"))
    }

    /**
     * The bolt burns as it flies, so every frame of it is a picture of its own; and the hit is a spark
     * going off, with no frame of it empty and none the same as the one before.
     */
    @Test
    fun `every frame of a shot and of its hit moves on from the one before`() {
        for ((name, frameWidth, frames) in listOf(
            Triple("shot.png", 24, 4),
            Triple("impact.png", 21, 6)
        )) {
            assertNoBlankFrames(name, frameWidth = frameWidth, frames = frames * 14)
            val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }
            for (variant in 0 until 14) {
                for (frame in 1 until frames) {
                    val left = (variant * frames + frame) * frameWidth
                    val changed = (0 until image.height).sumOf { y ->
                        (0 until frameWidth).count { x ->
                            image.getRGB(left + x, y) != image.getRGB(
                                left - frameWidth + x,
                                y
                            )
                        }
                    }
                    assertTrue(
                        changed > 0,
                        "frame $frame of colorway $variant of $name is the frame before it again"
                    )
                }
            }
        }
    }

    /**
     * Each colorway is one ramp - a tail, a body, a tip, and the hot core, the wisps and a hostile
     * shot's dark rim worked out from them - and a hit is drawn from its shot's ramp and nothing
     * else, so it comes out the color of what struck. Read per colorway, since fourteen ramps on
     * one sheet are fourteen palettes.
     */
    @Test
    fun `a shot and its hit are drawn in one ramp per colorway`() {
        val shots = javaClass.getResourceAsStream("/shot.png")!!.use { ImageIO.read(it) }
        val hits = javaClass.getResourceAsStream("/impact.png")!!.use { ImageIO.read(it) }
        for (variant in 0 until 14) {
            val ramp = opaqueColors(shots, variant * 24 * 4, 24 * 4)
            assertTrue(ramp.size <= 6, "colorway $variant's bolt carries ${ramp.size} colors")
            val hit = opaqueColors(hits, variant * 21 * 6, 21 * 6)
            assertTrue(
                ramp.containsAll(hit),
                "colorway $variant's hit strays out of its bolt's colors"
            )
        }
    }

    /**
     * In the dark a shot gives off the light of its body's color, which the game declares apart from
     * the sheet, in `SHOT_BODY_COLORS`. This holds the two together, colorway by colorway: the body is
     * the color most of every frame of the bolt is drawn in, whatever burns inside it.
     */
    @Test
    fun `every shot gives off the color of its bolt`() {
        val image = javaClass.getResourceAsStream("/shot.png").use { ImageIO.read(it) }
        assertEquals(
            image.width / (24 * 4),
            SHOT_BODY_COLORS.size,
            "a light color for every colorway"
        )
        for (variant in SHOT_BODY_COLORS.indices) {
            for (frame in 0 until 4) {
                val body = bodyOfBolt(image, variant, frame)
                assertEquals(
                    SHOT_BODY_COLORS[variant] and 0xFFFFFF,
                    body and 0xFFFFFF,
                    "frame $frame of colorway $variant's bolt is #%06X, its light #%06X"
                        .format(body and 0xFFFFFF, SHOT_BODY_COLORS[variant] and 0xFFFFFF),
                )
            }
        }
    }

    /**
     * An elite's bolts are the color of its glow, and the two are declared apart - the glow in
     * `ElitePalette`, the bolts in `generate_shot_sprite.py`. This holds them together: the body of
     * each colorway, read off the sheet, is exactly its palette's rim.
     */
    @Test
    fun `every elite's bolts are the color of its glow`() {
        val image = javaClass.getResourceAsStream("/shot.png").use { ImageIO.read(it) }
        for (palette in ElitePalette.entries) {
            val body = bodyOfBolt(image, palette.shotVariant, frame = 0)
            assertEquals(
                palette.aura.rim and 0xFFFFFF,
                body and 0xFFFFFF,
                "$palette's bolts are #%06X, its glow's rim #%06X"
                    .format(body and 0xFFFFFF, palette.aura.rim and 0xFFFFFF),
            )
        }
    }

    /** The color most of [frame] of colorway [variant]'s bolt is drawn in: its body. */
    private fun bodyOfBolt(image: BufferedImage, variant: Int, frame: Int): Int {
        val left = (variant * 4 + frame) * 24
        val counts = mutableMapOf<Int, Int>()
        for (y in 0 until image.height) {
            for (x in left until left + 24) {
                val argb = image.getRGB(x, y)
                if (argb ushr 24 != 0) counts[argb] = (counts[argb] ?: 0) + 1
            }
        }
        return counts.maxBy { it.value }.key
    }

    /** Every color drawn in the [width] columns of [image] from [left], less the transparent. */
    private fun opaqueColors(image: BufferedImage, left: Int, width: Int): Set<Int> = buildSet {
        for (y in 0 until image.height) {
            for (x in left until left + width) {
                val argb = image.getRGB(x, y)
                if (argb ushr 24 != 0) add(argb)
            }
        }
    }

    @Test
    fun `the cave strip is as tall as the frame`() {
        assertEquals(1440 to FRAME_BUFFER_HEIGHT, sizeOf("background.png"))
    }

    @Test
    fun `the jungle strip is as tall as the frame`() {
        assertEquals(1440 to FRAME_BUFFER_HEIGHT, sizeOf("jungleBackground.png"))
    }

    /**
     * The strip is tiled end to end as it scrolls, so its last column has to continue into its
     * first. Checked against how much the picture changes between *any* two neighboring columns,
     * because "the edges are similar" means nothing without knowing what similar looks like here.
     *
     * Worth testing rather than trusting: the generator builds every ridgeline out of noise that is
     * periodic across the width, and a change that broke that periodicity would still produce a
     * perfectly good-looking cave - with a seam in it that only shows up once it is moving.
     */
    @Test
    fun `the cave strip meets itself`() {
        assertTiles("background.png")
    }

    /** The same claim for the jungle, whose trunks, fronds and vines wrap round the seam as well. */
    @Test
    fun `the jungle strip meets itself`() {
        assertTiles("jungleBackground.png")
    }

    /**
     * The desert's three bands, each four keyframes of one strip stacked from noon to night; see
     * `Daylight.KEYFRAMES` and `GameAssets`, which places them. The far and middle bands are two
     * framebuffers wide rather than three: they scroll slower, so they take no less time to repeat.
     */
    @Test
    fun `the desert's bands hold four keyframes of their strips`() {
        assertEquals(960 to 116 * KEYFRAMES, sizeOf("desertFar.png"))
        assertEquals(960 to 90 * KEYFRAMES, sizeOf("desertMid.png"))
        assertEquals(1440 to 57 * KEYFRAMES, sizeOf("desertNear.png"))
        assertEquals(24 to 24, sizeOf("desertMoon.png"))
    }

    /** Every band tiles, in every light: the temples, the palms and the stones wrap round too. */
    @Test
    fun `the desert's bands meet themselves`() {
        assertTiles("desertFar.png")
        assertTiles("desertMid.png")
        assertTiles("desertNear.png")
    }

    /** A keyframe left empty would crossfade the ground into nothing at that hour. */
    @Test
    fun `no keyframe of the desert's scenery is empty`() {
        for (name in DESERT_KEYFRAMED) {
            val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }
            val rowHeight = image.height / KEYFRAMES
            for (row in 0 until KEYFRAMES) {
                val opaque = (row * rowHeight until (row + 1) * rowHeight).sumOf { y ->
                    (0 until image.width).count { x -> (image.getRGB(x, y) ushr 24) != 0 }
                }
                assertTrue(opaque > 0, "keyframe $row of $name is blank")
            }
        }
    }

    /**
     * The lagoon's bands, each four keyframes of one strip stacked from night to noon, and the temple
     * strips that take over three of them; see `Daybreak.KEYFRAMES` and `GameAssets`, which places
     * them. A band and the strip that takes it over are the same size, as `SkySystem` requires.
     */
    @Test
    fun `the lagoon's bands hold four keyframes of their strips`() {
        assertEquals(1280 to 120 * KEYFRAMES, sizeOf("lagoonClouds.png"))
        assertEquals(960 to 128 * KEYFRAMES, sizeOf("lagoonSea.png"))
        assertEquals(960 to 72 * KEYFRAMES, sizeOf("lagoonFar.png"))
        assertEquals(960 to 72 * KEYFRAMES, sizeOf("lagoonFarTemple.png"))
        assertEquals(960 to 120 * KEYFRAMES, sizeOf("lagoonMid.png"))
        assertEquals(960 to 120 * KEYFRAMES, sizeOf("lagoonMidTemple.png"))
        assertEquals(1440 to 58 * KEYFRAMES, sizeOf("lagoonNear.png"))
        assertEquals(1440 to 58 * KEYFRAMES, sizeOf("lagoonNearTemple.png"))
        assertEquals(32 to 32, sizeOf("lagoonMoon.png"))
    }

    /** Every band tiles in every light: the islands, the ruins and the boats wrap round too. */
    @Test
    fun `the lagoon's bands meet themselves`() {
        for (name in LAGOON_BANDS) assertTiles(name)
    }

    /**
     * The game switches a band to the temple's strip a stretch at a time as it comes into view, so
     * the end of either has to follow on into the start of the other: both strips of a pair share
     * their first and their last columns, in every light.
     */
    @Test
    fun `the lagoon's bands meet the temple's strips that take them over`() {
        for ((band, ahead) in listOf(
            "lagoonFar.png" to "lagoonFarTemple.png",
            "lagoonMid.png" to "lagoonMidTemple.png",
            "lagoonNear.png" to "lagoonNearTemple.png",
        )) {
            val a = javaClass.getResourceAsStream("/$band")!!.use { ImageIO.read(it) }
            val b = javaClass.getResourceAsStream("/$ahead")!!.use { ImageIO.read(it) }
            for (x in intArrayOf(0, a.width - 1)) {
                for (y in 0 until a.height) {
                    assertEquals(
                        a.getRGB(x, y),
                        b.getRGB(x, y),
                        "$band and $ahead differ at column $x, row $y"
                    )
                }
            }
        }
    }

    /** The lagoon keeps the cave's footprints, standing - the limestone, and the temple's stones after it. */
    @Test
    fun `the lagoon's obstacles keep the cave's footprints in every light`() {
        for (prefix in listOf("lagoonObstacle", "templeObstacle")) {
            assertEquals(41 to 46 * KEYFRAMES, sizeOf("${prefix}1.png"))
            assertEquals(38 to 57 * KEYFRAMES, sizeOf("${prefix}2.png"))
            assertEquals(76 to 50 * KEYFRAMES, sizeOf("${prefix}3.png"))
            assertEquals(96 to 54 * KEYFRAMES, sizeOf("${prefix}4.png"))
        }
    }

    /** Five types of four 32x29 frames, like every stage's; see `EnemySpecies.strip`. */
    @Test
    fun `the lagoon's enemy sheet holds five strips of four frames`() {
        assertEquals(32 * 4 * 5 to 29 * WOUND_ROWS, sizeOf("lagoonEnemies.png"))
    }

    /** The head twice, four sizes of body, the tail and four frames of water; see `NAGA_FRAME`. */
    @Test
    fun `the Naga's sheet holds its parts and its water`() {
        assertEquals(64 * 11 to 64 * WOUND_ROWS, sizeOf("lagoonBoss.png"))
    }

    /**
     * The head twice, four beats of the wings, four sizes of body, the tail and four frames of
     * venom; see `SKY_VIPER_FRAME`.
     */
    @Test
    fun `the Sky Viper's sheet holds its parts and its venom`() {
        assertEquals(80 * 15 to 80 * WOUND_ROWS, sizeOf("lagoonViper.png"))
    }

    @Test
    fun `no keyframe of the lagoon's scenery is empty`() {
        for (name in LAGOON_KEYFRAMED) {
            val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }
            val rowHeight = image.height / KEYFRAMES
            for (row in 0 until KEYFRAMES) {
                val opaque = (row * rowHeight until (row + 1) * rowHeight).sumOf { y ->
                    (0 until image.width).count { x -> (image.getRGB(x, y) ushr 24) != 0 }
                }
                assertTrue(opaque > 0, "keyframe $row of $name is blank")
            }
        }
    }

    @Test
    fun `the lagoon's scenery is flat in every light`() {
        for (name in LAGOON_KEYFRAMED) {
            val rowHeight = sizeOf(name).second / KEYFRAMES
            for (row in 0 until KEYFRAMES) assertFlat(
                name,
                row * rowHeight until (row + 1) * rowHeight
            )
        }
    }

    private fun assertTiles(name: String) {
        val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }

        fun step(left: Int, right: Int) = (0 until image.height).sumOf { y ->
            val a = image.getRGB(left, y)
            val b = image.getRGB(right, y)
            var total = 0
            for (shift in intArrayOf(16, 8, 0)) {
                total += kotlin.math.abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF))
            }
            total
        } / image.height.toDouble()

        val seam = step(image.width - 1, 0)
        val typical = (0 until image.width - 1 step 7).map { step(it, it + 1) }.average()

        assertTrue(
            seam <= typical * 4 + 1,
            "$name does not tile: edge step $seam against a typical $typical",
        )
    }

    /** Three types of four 32x29 frames, on an exact stride; see `EntityFactory.srcXOf`. */
    @Test
    fun `the enemy sheet holds three strips of four frames`() {
        assertEquals(32 * 4 * 3 to 29 * WOUND_ROWS, sizeOf("enemies.png"))
    }

    /**
     * Five types of four 32x29 frames, the same frame as the cave's so `EnemyGenerator` can size
     * every enemy off either sheet the same way; see `EnemySpecies.strip`.
     */
    @Test
    fun `the jungle's enemy sheet holds five strips of four frames`() {
        assertEquals(32 * 4 * 5 to 29 * WOUND_ROWS, sizeOf("jungleEnemies.png"))
    }

    /** Five types of four 32x29 frames, like the jungle's; see `EnemySpecies.strip`. */
    @Test
    fun `the desert's enemy sheet holds five strips of four frames`() {
        assertEquals(32 * 4 * 5 to 29 * WOUND_ROWS, sizeOf("desertEnemies.png"))
    }

    /** The head twice, three plates, the tail and four frames of sand; see `SAND_WYRM_FRAME`. */
    @Test
    fun `the Sand Wyrm's sheet holds its parts and its sand`() {
        assertEquals(48 * 10 to 48 * WOUND_ROWS, sizeOf("desertBoss.png"))
    }

    /** Four 96x80 frames; see `MOTH_QUEEN_FRAME_WIDTH`. */
    @Test
    fun `the Moth Queen's sheet holds four frames`() {
        assertEquals(96 * 4 to 80 * WOUND_ROWS, sizeOf("jungleBoss.png"))
    }

    /**
     * The obstacles carry no frames, but their size *is* their hitbox - `createObstacle` takes the
     * collision rectangle straight off the pixmap, and `ObstacleGenerator` anchors a bottom one by
     * its own height. Redrawing one at a different size is a balance change wearing an art change's
     * clothes, so it should have to be deliberate.
     */
    @Test
    fun `the obstacles keep the footprints the cave was balanced around`() {
        assertEquals(41 to 46, sizeOf("topObstacle1.png"))
        assertEquals(38 to 57, sizeOf("topObstacle2.png"))
        assertEquals(76 to 50, sizeOf("bottomObstacle1.png"))
        assertEquals(96 to 54, sizeOf("bottomObstacle2.png"))
    }

    /**
     * The desert keeps the cave's four footprints too - all four standing, under its open sky -
     * each drawn in the four lights of its day, one above the other.
     */
    @Test
    fun `the desert's obstacles keep the cave's footprints in every light`() {
        assertEquals(41 to 46 * KEYFRAMES, sizeOf("desertObstacle1.png"))
        assertEquals(38 to 57 * KEYFRAMES, sizeOf("desertObstacle2.png"))
        assertEquals(76 to 50 * KEYFRAMES, sizeOf("desertObstacle3.png"))
        assertEquals(96 to 54 * KEYFRAMES, sizeOf("desertObstacle4.png"))
    }

    /** The jungle keeps the cave's footprints, so its scenery is exactly as hard to fly through. */
    @Test
    fun `the jungle's obstacles keep the cave's footprints`() {
        assertEquals(41 to 46, sizeOf("jungleTopObstacle1.png"))
        assertEquals(38 to 57, sizeOf("jungleTopObstacle2.png"))
        assertEquals(76 to 50, sizeOf("jungleBottomObstacle1.png"))
        assertEquals(96 to 54, sizeOf("jungleBottomObstacle2.png"))
    }

    /**
     * What separates the generated art from what it replaced. The old sheets carried hundreds to
     * thousands of colors apiece - anti-aliased fringes and resize artifacts - and the whole point
     * of generating them is that a sprite now has as many colors as its palette and no more.
     */
    @Test
    fun `the generated art is flat, not resampled`() {
        for (name in listOf(
            "cyanBat.png",
            "cyanBatDeath.png",
            "enemies.png",
            "orb.png",
            "orbHeavy.png",
            "powerUpDrop.png",
            "ember.png",
            "background.png",
            "explosion.png",
            "shatter.png",
            "topObstacle1.png",
            "topObstacle2.png",
            "bottomObstacle1.png",
            "bottomObstacle2.png",
            "jungleEnemies.png",
            "jungleBoss.png",
            "jungleBackground.png",
            "jungleTopObstacle1.png",
            "jungleTopObstacle2.png",
            "jungleBottomObstacle1.png",
            "jungleBottomObstacle2.png",
            "desertEnemies.png",
            "desertBoss.png",
            "desertMoon.png",
            "lagoonEnemies.png",
            "lagoonBoss.png",
            "lagoonViper.png",
            "lagoonMoon.png",
        )) {
            assertFlat(name, 0 until sizeOf(name).second)
        }
    }

    /**
     * The same claim for the scenery drawn in four lights, made of each light on its own: a sheet
     * of four pictures carries four palettes, but each picture is as flat as any other.
     */
    @Test
    fun `the desert's scenery is flat in every light`() {
        for (name in DESERT_KEYFRAMED) {
            val rowHeight = sizeOf(name).second / KEYFRAMES
            for (row in 0 until KEYFRAMES) assertFlat(
                name,
                row * rowHeight until (row + 1) * rowHeight
            )
        }
    }

    private fun assertFlat(name: String, rows: IntRange) {
        val image = javaClass.getResourceAsStream("/$name")!!.use { ImageIO.read(it) }
        val colors = buildSet {
            for (y in rows) {
                for (x in 0 until image.width) add(image.getRGB(x, y))
            }
        }
        assertTrue(
            colors.size <= MAX_COLORS,
            "$name has ${colors.size} colors in rows $rows, which means it has been resampled rather than drawn",
        )
    }

    private companion object {
        /**
         * Above the largest palette in `tools/` - the jungle's enemy sheet, which carries five
         * creatures' ramps at about three dozen colors - and far below a resized photograph.
         */
        const val MAX_COLORS = 48

        /** Noon, the golden hour, sunset and night; see `Daylight.KEYFRAMES`. */
        const val KEYFRAMES = 4

        /** Unhurt, wounded and battered, top to bottom; see `WOUND_ROWS` and `WoundComponent`. */
        const val WOUND_ROWS = 3

        /** The lagoon's bands, which tile end to end. */
        val LAGOON_BANDS = listOf(
            "lagoonClouds.png", "lagoonSea.png", "lagoonFar.png", "lagoonFarTemple.png",
            "lagoonMid.png", "lagoonMidTemple.png", "lagoonNear.png", "lagoonNearTemple.png",
        )

        /** The lagoon's scenery, drawn once in each of the [KEYFRAMES] - night to noon - and stacked. */
        val LAGOON_KEYFRAMED = LAGOON_BANDS + (1..4).flatMap {
            listOf(
                "lagoonObstacle$it.png",
                "templeObstacle$it.png"
            )
        }

        /** The desert's scenery, drawn once in each of the [KEYFRAMES] and stacked. */
        val DESERT_KEYFRAMED = listOf(
            "desertFar.png",
            "desertMid.png",
            "desertNear.png",
            "desertObstacle1.png",
            "desertObstacle2.png",
            "desertObstacle3.png",
            "desertObstacle4.png",
        )
    }
}
