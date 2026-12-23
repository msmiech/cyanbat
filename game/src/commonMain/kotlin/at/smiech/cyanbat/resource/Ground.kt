package at.smiech.cyanbat.resource

/**
 * What lies along the bottom of a stage, for what falls on it: rubble comes to rest from [top] down
 * to [bottom], in frame pixels, and whatever lands hard kicks up some of [dust].
 *
 * @param water whether it is open water, which swallows what falls into it and throws up drops of
 *   [dust]'s color instead.
 */
class Ground(val top: Float, val bottom: Float, val dust: Int, val water: Boolean = false)
