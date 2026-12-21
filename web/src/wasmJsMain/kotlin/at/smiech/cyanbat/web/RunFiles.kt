package at.smiech.cyanbat.web

import at.smiech.engine.impl.WebAssets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * The pictures and sounds every run is built from, fetched into [assets] once for the page, from
 * the moment it opens, while the player is still in the menu.
 *
 * A fetch can fail on a connection that drops for a moment, so one that has failed is made again
 * when the next run asks for the files, rather than failing every run until the page is reloaded.
 *
 * @param scope outlives any one run, and carries on past a fetch that fails.
 */
internal class RunFiles(private val assets: WebAssets, private val scope: CoroutineScope) {
    private var fetching = fetch()

    /** Waits until the files are in. Fails if they could not be fetched, this time round. */
    suspend fun await() {
        // A Deferred that failed counts as canceled.
        if (fetching.isCancelled) fetching = fetch()
        fetching.await()
    }

    private fun fetch(): Deferred<Unit> = scope.async {
        // Everything but the music, which is most of the download and is fetched as it is played.
        val files = assets.text("index.txt").lines()
            .filter { it.isNotBlank() && !it.startsWith("music/") }
        assets.preload(files)
    }
}
