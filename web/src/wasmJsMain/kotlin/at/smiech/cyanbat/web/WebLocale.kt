package at.smiech.cyanbat.web

import androidx.compose.ui.text.intl.LocaleList
import at.smiech.cyanbat.data.AppLanguage
import kotlinx.browser.document

/**
 * The game's language in a browser. Compose's resources, the menu's and the run's, read it off the
 * browser's own languages, which nothing on a page can change; so the page puts the player's choice
 * in front of them, through a global its script reads (see index.html). Nothing else sets it.
 */
internal object WebLocale {
    /** The language [apply] last put in front of the browser's, or null for none. */
    private var chosen: String? = null

    fun apply(language: AppLanguage) {
        chosen = language.tag
        setChosenLanguage(language.tag)
        // For whatever reads the page aloud.
        document.documentElement?.setAttribute("lang", language.tag ?: browserLanguage())
    }

    /**
     * The language in effect, for a run to lay its text out in: the one the page puts first, and
     * so the one the run's text is read in.
     */
    val locales: LocaleList get() = LocaleList(chosen ?: browserLanguage())
}

/** Puts [tag] in front of the browser's languages, or with null takes it away again. */
@Suppress("UNUSED_PARAMETER")
private fun setChosenLanguage(tag: String?): Unit = js("{ window.cyanbatLanguage = tag; }")

/** The browser's own first language, which the page's script leaves alone. */
private fun browserLanguage(): String = js("window.cyanbatBrowserLanguage()")
