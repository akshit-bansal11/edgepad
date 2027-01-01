package me.akshitbansal.edgepad

import android.app.Application
import android.app.LocaleManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import me.akshitbansal.edgepad.widget.OverlayWidgetHub

/**
 * Puts [CrashLog] and the chosen language in place before any activity, service or widget of this process runs. Its
 * resources, which the widgets and the broadcast notices draw their words from, are in that language.
 */
class EdgepadApp : Application() {
    private val language = LanguageResources(this)

    override fun getResources(): Resources = language.of(super.getResources())

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        val settings = Settings(this)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            AppLanguage.use(settings.language)
        } else if (settings.language.isNotEmpty()) {
            // Chosen before the phone was updated to Android 13: the system keeps it from here on.
            getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(settings.language)
            settings.language = ""
        }
    }

    // A change of the phone's settings resets the default locale to the phone's.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguage.use(AppLanguage.tag)
        // The home-screen widgets follow the phone's theme; one whose picture is unchanged is not drawn again.
        OverlayWidgetHub.onSelectionOrLinkChanged(this)
    }
}
