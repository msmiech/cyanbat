package at.smiech.engine.ecs

import at.smiech.engine.Graphics
import at.smiech.engine.Pixmap
import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import kotlin.test.Test
import kotlin.test.assertEquals

/** A plain ten by ten frame; nothing here reads its pixels. */
private class TenByTenPixmap : Pixmap {
    override val width = 10
    override val height = 10
    override fun dispose() = Unit
}

/** Keeps where each sprite and each rectangle was drawn. */
private class PlacingGraphics : Graphics {
    val sprites = mutableListOf<Pair<Int, Int>>()
    val rects = mutableListOf<Pair<Int, Int>>()

    override fun drawPixmap(
        pixmap: Pixmap,
        x: Int,
        y: Int,
        srcX: Int,
        srcY: Int,
        srcWidth: Int,
        srcHeight: Int
    ) {
        sprites += x to y
    }

    override fun drawRect(x: Int, y: Int, width: Int, height: Int, color: Int) {
        rects += x to y
    }

    override fun newPixmap(filename: String) = TenByTenPixmap()
    override fun clear(color: Int) = Unit
    override fun drawPixel(x: Int, y: Int, color: Int) = Unit
    override fun drawPixmap(pixmap: Pixmap, x: Int, y: Int) = Unit
    override fun drawPixmap(
        pixmap: Pixmap, x: Int, y: Int, srcX: Int, srcY: Int, srcWidth: Int, srcHeight: Int,
        dstWidth: Int, dstHeight: Int
    ) = Unit

    override fun drawPixmap(
        pixmap: Pixmap, x: Int, y: Int, srcX: Int, srcY: Int, srcWidth: Int, srcHeight: Int,
        dstWidth: Int, dstHeight: Int, rotationDegrees: Float
    ) = Unit

    override fun drawPixmapSilhouette(
        pixmap: Pixmap, x: Int, y: Int, srcX: Int, srcY: Int, srcWidth: Int, srcHeight: Int,
        dstWidth: Int, dstHeight: Int, color: Int
    ) = Unit

    override fun drawString(s: String?, x: Int, y: Int, fontSize: Int, col: Int) = Unit
    override fun measureString(s: String, fontSize: Int) = 0
    override val width = 640
    override val height = 360
}

/**
 * How a frame drawn between two ticks places what moves: part of the way through the last tick's
 * motion, on the pixel, and never smeared in from somewhere it did not fly from.
 */
class InterpolationSystemTest {

    private val world = World().apply {
        addSystem(InterpolationSystem())
        addSystem(MovementSystem())
        addSystem(LifetimeSystem(640))
        addSystem(RenderSystem())
        addSystem(HealthBarSystem(360))
    }

    private fun spawn(x: Float, y: Float = 50f, velocityX: Float = 0f): EntityId {
        val id = world.createEntity()
        world.addComponent(id, TransformComponent(Rect.fromLTWH(x, y, 10f, 10f)))
        world.addComponent(id, VelocityComponent(Vector2(velocityX, 0f)))
        world.addComponent(id, SpriteComponent(TenByTenPixmap()))
        world.addComponent(id, LifetimeComponent(true))
        return id
    }

    private fun transformOf(id: EntityId) = world.getComponent(id, TransformComponent::class)!!

    /** Where the frame drawn at [interpolation] puts the first sprite. */
    private fun drawnAt(interpolation: Float): Pair<Int, Int> {
        world.interpolation = interpolation
        return PlacingGraphics().also { world.draw(it) }.sprites.first()
    }

    @Test
    fun `a sprite is drawn part of the way through the last tick's motion and on the pixel`() {
        spawn(10.5f, velocityX = 3f)
        world.update(TICK, null)

        assertEquals(13.5f, transformOf(0).rect.left, "the tick itself moves it all the way")
        assertEquals(10 to 50, drawnAt(0f))
        assertEquals(12 to 50, drawnAt(0.5f))
        assertEquals(13 to 50, drawnAt(0.9f))
        assertEquals(13 to 50, drawnAt(1f))
    }

    @Test
    fun `a world nobody sets the interpolation of draws everything where it stands`() {
        spawn(10.5f, velocityX = 3f)
        world.update(TICK, null)

        val drawn = PlacingGraphics().also { world.draw(it) }.sprites.single()
        assertEquals(13 to 50, drawn)
    }

    @Test
    fun `something made since the last tick is drawn where it is`() {
        world.update(TICK, null)
        spawn(200.5f, velocityX = 3f)

        assertEquals(200 to 50, drawnAt(0f))
    }

    @Test
    fun `a recycled id is drawn where its new entity is and not slid in from its last`() {
        val first = spawn(5f, velocityX = -8f)
        world.update(TICK, null)
        world.update(TICK, null) // Past the left edge now, and culled at the end of this tick.

        val second = spawn(300f)
        assertEquals(first, second, "the id should have been recycled")
        assertEquals(300 to 50, drawnAt(0f))
    }

    @Test
    fun `a box put further than anything flies in a tick is drawn there at once`() {
        val id = spawn(600f)
        world.update(TICK, null)
        transformOf(id).rect = Rect.fromLTWH(20f, 50f, 10f, 10f)

        assertEquals(20 to 50, drawnAt(0f))
    }

    @Test
    fun `a box made off another starts from where that one is drawn`() {
        val gun = spawn(100f, velocityX = 8f)
        world.update(TICK, null)
        val shot = spawn(120f)
        transformOf(shot).startFrom(transformOf(gun))

        world.interpolation = 0.5f
        val drawn = PlacingGraphics().also { world.draw(it) }.sprites
        assertEquals(listOf(104 to 50, 116 to 50), drawn, "the shot four behind, as its gun is")
    }

    @Test
    fun `a health bar rides under its entity where the entity is drawn`() {
        val id = spawn(10.5f, velocityX = 3f)
        world.addComponent(id, HealthComponent(hitPoints = 3))
        world.addComponent(id, HealthBarComponent())
        world.update(TICK, null)

        world.interpolation = 0.5f
        val graphics = PlacingGraphics().also { world.draw(it) }
        assertEquals(12, graphics.sprites.single().first)
        assertEquals(12, graphics.rects.first().first)
    }

    private companion object {
        const val TICK = 0.019f
    }
}
