package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.resource.Ground
import at.smiech.cyanbat.service.Anatomy
import at.smiech.cyanbat.service.AnatomyComponent
import at.smiech.cyanbat.service.Blood
import at.smiech.cyanbat.service.Blow
import at.smiech.cyanbat.service.EnemyGun
import at.smiech.cyanbat.service.EnemySpecies
import at.smiech.cyanbat.service.EntityFactory
import at.smiech.cyanbat.service.Wreckage
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.cyanbat.util.WOUND_ROWS
import at.smiech.engine.Graphics
import at.smiech.engine.Pixmap
import at.smiech.engine.cutUp
import at.smiech.engine.ecs.AnimationComponent
import at.smiech.engine.ecs.DebrisSystem
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.ScarSystem
import at.smiech.engine.ecs.SpriteComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * That every creature comes apart into its parts. An [Anatomy]'s lines are measured on the art by
 * eye, so art redrawn in another pose leaves them pointing at nothing without a word from the
 * compiler; and that nobody who turned the blood off is shown any.
 */
class AnatomyTest {
    private val game = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT)
    private val graphics = game.graphics
    private val world = World()
    private val factory = EntityFactory(world)

    /** What [checkParts] found wrong, all of it, since art redrawn puts many lines out at once. */
    private val problems = mutableListOf<String>()

    private fun sheetOf(species: EnemySpecies): Pixmap = graphics.newPixmap(
        when (species) {
            in EnemySpecies.SCOUT..EnemySpecies.STRIKER -> "enemies.png"
            in EnemySpecies.WASP..EnemySpecies.WISP -> "jungleEnemies.png"
            in EnemySpecies.LOCUST..EnemySpecies.SCARAB -> "desertEnemies.png"
            else -> "lagoonEnemies.png"
        }
    )

    private fun spawn(species: EnemySpecies): EntityId {
        val sheet = sheetOf(species)
        val height = sheet.height / WOUND_ROWS.toFloat()
        return factory.createEnemy(300f, 150f, 32f, height, sheet, species)
    }

    /** Every part of [id] in every frame and every wound of it, against the art. */
    private fun checkParts(id: EntityId, name: String) {
        val body = assertNotNull(world.getComponent(id, AnatomyComponent::class), "$name has none")
        val sprite = world.getComponent(id, SpriteComponent::class)!!
        val frames = world.getComponent(id, AnimationComponent::class)?.frameCount ?: 1
        val width = sprite.srcWidth
        val height = sprite.srcHeight
        val pixels = IntArray(width * height)
        for (row in 0 until WOUND_ROWS) for (frame in 0 until frames) {
            sprite.srcX = sprite.baseSrcX + frame * width
            sprite.srcY = row * height
            sprite.pixmap.readPixels(pixels, sprite.srcX, sprite.srcY, width, height)
            val solid = pixels.count { it ushr 24 >= 0x80 }
            val lines = body.lines(sprite)
            val pieces = cutUp(pixels, width, height, lines)
            val where = "$name, frame $frame, wound $row"
            pieces.forEachIndexed { i, piece ->
                if (lines[i].isEmpty()) return@forEachIndexed
                if (piece == null) {
                    // The battered have lost some of themselves already: the end of a tail, a
                    // flame.
                    if (row < WOUND_ROWS - 1) problems += "$where: part $i is not at its line"
                } else if (piece.solid >= solid * MOST_OF_IT) {
                    problems += "$where: part $i is most of it"
                }
            }
            if (pieces.count { it != null } < FEWEST_PARTS) problems += "$where: hardly comes apart"
        }
    }

    @Test
    fun `every enemy comes apart into parts in every frame and wound`() {
        for (species in EnemySpecies.entries) checkParts(spawn(species), species.name)
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `every boss does too, along the whole of its body`() {
        val gun = EnemyGun(1f, emptyList())
        val bar = Rect.fromLTWH(0f, 0f, 10f, 4f)
        val moth = graphics.newPixmap("jungleBoss.png")
        checkParts(factory.createMothQueen(0f, 0f, 0f, moth, 9, 1, gun), "the Moth Queen")
        val imps = graphics.newPixmap("enemies.png")
        checkParts(factory.createBoss(0f, 0f, 0f, imps, 3f, 9, 1, gun, bar), "the Caco Imp")
        val wyrm = graphics.newPixmap("desertBoss.png")
        factory.createSandWyrm(0f, 0f, wyrm, 9, 1, 1, gun, bar)
            .forEachIndexed { i, id -> checkParts(id, "the Sand Wyrm's part $i") }
        val naga = graphics.newPixmap("lagoonBoss.png")
        factory.createNaga(0f, 0f, naga, 9, 1, 1, gun, bar)
            .forEachIndexed { i, id -> checkParts(id, "the Naga's part $i") }
        val viper = graphics.newPixmap("lagoonViper.png")
        factory.createSkyViper(0f, 0f, viper, 9, 1, 1, gun, bar)
            .forEachIndexed { i, id -> checkParts(id, "the Sky Viper's part $i") }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    /** Fire and smoke have nothing in them to spill. */
    @Test
    fun `everything bleeds but the wisp and the djinn`() {
        for (species in EnemySpecies.entries) {
            val blood = Anatomy.of(species).blood
            if (species == EnemySpecies.WISP || species == EnemySpecies.DJINN) {
                assertNull(blood, "$species bleeds")
            } else {
                assertNotNull(blood, "$species does not")
            }
        }
    }

    /**
     * A living creature stands in a stage's dark and is lit by what reaches it, and so are its
     * parts: whatever [DebrisSystem.glowing] draws goes over the dark, as bright as by day.
     */
    @Test
    fun `no part of a creature is drawn over the dark`() {
        val debris = DebrisSystem(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT, 0f, Random(1))
        val scars = ScarSystem()
        val ground = Ground(top = 300f, bottom = 320f, dust = 0xFF806040.toInt())
        world.addSystem(scars)
        world.addSystem(debris)
        val wreckage = Wreckage(world, debris, scars, Random(2)) { ground }
        var pieces = 0
        val counting = object : Graphics by graphics {
            override fun drawPixmap(
                pixmap: Pixmap, x: Int, y: Int, srcX: Int, srcY: Int, srcWidth: Int,
                srcHeight: Int, dstWidth: Int, dstHeight: Int
            ) {
                pieces++
            }
        }
        for (species in EnemySpecies.entries) {
            val id = spawn(species)
            wreckage.shatter(id, Blow.toward(300f, 165f, 1f, 0f, force = 1f))
            world.removeEntity(id)
            world.update(TICK_INITIAL, null)
            debris.glowing.draw(world, counting)
            assertEquals(0, pieces, "parts of $species are drawn over the dark")
            debris.draw(world, counting)
            assertTrue(pieces >= FEWEST_PARTS, "$species did not come apart")
            pieces = 0
            repeat(300) { world.update(TICK_INITIAL, null) }
        }
    }

    /** Where the middle of what is left of an imp is, across, a moment after a blow at [force]. */
    private fun wreckOf(force: Float): Double {
        val world = World()
        val debris = DebrisSystem(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT, 0f, Random(1))
        val scars = ScarSystem()
        val ground = Ground(top = 300f, bottom = 320f, dust = 0xFF806040.toInt())
        world.addSystem(scars)
        world.addSystem(debris)
        val wreckage = Wreckage(world, debris, scars, Random(2), { false }) { ground }
        val sheet = sheetOf(EnemySpecies.SCOUT)
        val height = sheet.height / WOUND_ROWS.toFloat()
        val imp = EntityFactory(world)
            .createEnemy(300f, 150f, 32f, height, sheet, EnemySpecies.SCOUT)
        wreckage.shatter(imp, Blow.toward(300f, 165f, 1f, 0f, force))
        world.removeEntity(imp)
        repeat(12) { world.update(TICK_INITIAL, null) }
        graphics.clear(0xFF000000.toInt())
        debris.draw(world, graphics)
        val frame = game.capture()
        val lit = frame.indices.filter { frame[it] and 0xFFFFFF != 0 }
        assertTrue(lit.isNotEmpty(), "the imp did not come apart")
        return lit.map { it % FRAME_BUFFER_WIDTH }.average()
    }

    @Test
    fun `the harder the blow the further it carries the wreck`() {
        val light = wreckOf(force = 1f)
        val heavy = wreckOf(force = 2.5f)
        val heaviest = wreckOf(force = 5f)

        assertTrue(light > wreckOf(force = 0f), "a shot carried nothing with it")
        assertTrue(heavy > light + 5, "$heavy is hardly past $light")
        assertTrue(heaviest > heavy + 5, "$heaviest is hardly past $heavy")
    }

    /** How many pixels of a beetle's green are on screen a moment after it is shot and killed. */
    private fun bloodShown(bleeds: Boolean): Int {
        val debris = DebrisSystem(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT, 0f, Random(1))
        val scars = ScarSystem()
        val ground = Ground(top = 300f, bottom = 320f, dust = 0xFF806040.toInt())
        world.addSystem(scars)
        world.addSystem(debris)
        val wreckage = Wreckage(world, debris, scars, Random(2), { bleeds }) { ground }
        val beetle = spawn(EnemySpecies.BEETLE)
        val blow = Blow.toward(305f, 165f, 1f, 0f, force = 1f)
        wreckage.strike(beetle, blow, 0xFF40E0FF.toInt(), heavy = true)
        wreckage.tear(beetle)
        wreckage.shatter(beetle, blow)
        world.removeEntity(beetle)
        repeat(10) { world.update(TICK_INITIAL, null) }
        assertTrue(debris.count > FEWEST_PARTS, "the beetle did not come apart")
        graphics.clear(0xFF000000.toInt())
        debris.draw(world, graphics)
        return game.capture().count { it == Blood.GREEN.color || it == Blood.GREEN.shade }
    }

    @Test
    fun `a beetle bleeds green`() {
        assertTrue(bloodShown(bleeds = true) > 30)
    }

    @Test
    fun `with the blood off it comes apart without a drop`() {
        val shown = bloodShown(bleeds = false)
        assertTrue(shown == 0, "$shown pixels of blood")
    }

    private companion object {
        /** No one part of a creature is this much of it, or it has not come apart. */
        const val MOST_OF_IT = 0.62f
        const val FEWEST_PARTS = 3
    }
}
