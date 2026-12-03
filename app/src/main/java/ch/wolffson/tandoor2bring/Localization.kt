package ch.wolffson.tandoor2bring

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Fehler mit übersetzbarem Grund ([reason], String-Ressource) und
 * technischem Detail (z. B. "HTTP 500: …"), das unübersetzt angehängt wird.
 */
open class AppException(@StringRes val reason: Int, val detail: String = "") :
    Exception(detail)

/** Die Sprachen der App. Leerer Tag = Systemsprache. */
object AppLanguages {
    /** Sprachname jeweils in der eigenen Sprache, damit man ihn immer wiederfindet. */
    val supported = listOf(
        "de" to "Deutsch",
        "en" to "English",
        "fr" to "Français",
        "it" to "Italiano"
    )

    fun current(): String =
        AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',')

    fun set(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
            else LocaleListCompat.forLanguageTags(tag)
        )
    }
}

/**
 * Context in der in der App gewählten Sprache. Nötig für Texte, die außerhalb
 * einer Activity entstehen (ViewModel), da vor Android 13 nur Activities
 * automatisch umgestellt werden.
 */
fun Context.localized(): Context {
    val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    if (tags.isEmpty()) return this
    val config = Configuration(resources.configuration)
    config.setLocales(LocaleList.forLanguageTags(tags))
    return createConfigurationContext(config)
}

/** Lesbare, übersetzte Beschreibung eines Fehlers. */
fun Context.describe(e: Throwable): String = when (e) {
    is AppException -> getString(e.reason) + if (e.detail.isNotBlank()) " (${e.detail})" else ""
    else -> e.message ?: e.javaClass.simpleName
}
