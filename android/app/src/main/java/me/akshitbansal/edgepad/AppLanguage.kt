package me.akshitbansal.edgepad

import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList

/**
 * The language chosen in Edgepad below Android 13, where the system keeps none per app. Empty follows the phone; from
 * 13 it stays empty and the system does it all.
 */
object AppLanguage {
    @Volatile
    var tag = ""
        private set

    /** Takes [next] as the choice, for the app's texts and for the dates and numbers written in the default locale. */
    fun use(next: String) {
        if (next.isEmpty() && tag.isEmpty()) return
        tag = next
        val phone = Resources.getSystem().configuration.locales
        LocaleList.setDefault(if (next.isEmpty()) phone else LocaleList.forLanguageTags(next))
    }

    /** Sets [config] to [tag]'s language, and with it the layout direction: Arabic reads from the right. */
    fun apply(config: Configuration) {
        if (tag.isNotEmpty()) config.setLocales(LocaleList.forLanguageTags(tag))
    }

    /** An override that changes nothing but the language; a font scale of 0 leaves the phone's. */
    fun override(): Configuration =
        Configuration().also {
            it.fontScale = 0f
            apply(it)
        }
}

/** The resources of a component that outlives a choice of language: the application and the services. */
class LanguageResources(
    private val owner: ContextWrapper,
) {
    private var tag = ""
    private var cached: Resources? = null

    /** [own] while the phone's language holds, else the same in the chosen one. */
    fun of(own: Resources): Resources {
        val now = AppLanguage.tag
        if (now.isEmpty()) return own
        return cached?.takeIf { tag == now }
            ?: owner.baseContext.createConfigurationContext(AppLanguage.override()).resources.also {
                tag = now
                cached = it
            }
    }
}
