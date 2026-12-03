package at.smiech.engine.impl

import androidx.compose.ui.ImageComposeScene

/**
 * Gives Compose its Skia backend, for what draws on the desktop with no window open: the tests and
 * the recorder.
 *
 * Since Compose Multiplatform 1.13, images, canvases and text on the desktop go through a backend
 * that a window, `application {}` or an [ImageComposeScene] registers as it starts, and nothing
 * registers before that. The call that registers it directly is internal API, so this makes a
 * scene of one pixel and closes it at once, for what its start does. The first call does it; the
 * backend then stays for the process, and a window opening later finds it in place.
 */
fun registerComposeBackend() = backend

private val backend: Unit by lazy { ImageComposeScene(1, 1).close() }
