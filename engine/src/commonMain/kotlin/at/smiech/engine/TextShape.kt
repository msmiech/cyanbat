package at.smiech.engine

/**
 * The pixels a string is inked on, on the frame's own grid: what [Graphics.textShape] gives a
 * caller that wants to do something round the letters rather than draw them, such as set them
 * alight.
 *
 * @param width the string's width, as [Graphics.measureString] gives it.
 * @param height how many rows it has, the tallest letter and the deepest tail included.
 * @param baseline which of those rows the letters stand on, so that a string drawn at a baseline of
 *   y has its first row at y - [baseline].
 * @param ink whether each pixel is inked, row by row.
 */
class TextShape(
    val width: Int,
    val height: Int,
    val baseline: Int,
    private val ink: BooleanArray,
) {
    /** Whether the pixel at [x], [y] is inked; anywhere off the shape is not. */
    fun inked(x: Int, y: Int): Boolean =
        x in 0 until width && y in 0 until height && ink[y * width + x]

    companion object {
        /** A solid block of [width] by [height] standing on its baseline. */
        fun block(width: Int, height: Int) =
            TextShape(width, height, height, BooleanArray(width * height) { true })
    }
}
