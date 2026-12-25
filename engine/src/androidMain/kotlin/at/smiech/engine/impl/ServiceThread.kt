package at.smiech.engine.impl

import android.os.Process
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * A thread called [name] to call one of the system's services from, a call after another. The sound
 * and vibration services answer when they get to it, which on a phone can be a few frames later, and
 * the game's thread has none to spare: a hit that is heard and felt was a hit that dropped frames.
 *
 * It runs at the music's priority, so that what goes with a frame is not kept waiting by that
 * frame. Once idle for [IDLE_SECONDS] it ends, to be started again by the next call, so whoever has
 * nothing else to let go of need not shut it down. Calls made after a shutdown are dropped.
 */
internal fun serviceThread(name: String): ExecutorService =
    ThreadPoolExecutor(
        1,
        1,
        IDLE_SECONDS,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(),
        { work ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                work.run()
            }, name)
        },
        ThreadPoolExecutor.DiscardPolicy(),
    ).apply { allowCoreThreadTimeOut(true) }

private const val IDLE_SECONDS = 10L
