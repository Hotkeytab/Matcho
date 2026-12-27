package com.example.mymatchapp.ui.i18n

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.example.mymatchapp.R
import java.util.Locale

/**
 * Langue de l'interface Winek : français, arabe ou anglais. Sans choix explicite, la langue du
 * téléphone décide : français → français, arabe → arabe, anglais → anglais, toute autre langue →
 * anglais.
 *
 * Choix explicite : Android 13+ via la langue par appli du système (LocaleManager, aussi réglable
 * dans les Paramètres Android) ; Android 7 à 12 gardé localement. [wrap] applique la langue retenue
 * à l'activité et aux textes hors Compose. Aucune dépendance ajoutée.
 */
object AppLanguage {
    /**
     * Langues proposées, dans l'ordre d'affichage. Arabe de Tunisie (ar-TN) : chiffres 0-9 comme en
     * Tunisie, au lieu des chiffres arabes orientaux.
     */
    enum class Option(val tag: String, @param:StringRes val label: Int) {
        FRENCH("fr", R.string.language_french),
        ARABIC("ar-TN", R.string.language_arabic),
        ENGLISH("en", R.string.language_english);

        val language: String get() = tag.substringBefore('-')
    }

    private const val PREFS = "matcho_language"
    private const val KEY = "tag"

    /** Langue proposée pour une langue de téléphone (code ISO, ex. « fr ») : anglais si non prise en charge. */
    fun forPhone(language: String): Option = Option.entries.firstOrNull { it.language == language } ?: Option.ENGLISH

    /** Langue affichée : le choix explicite, sinon celle déduite du téléphone. */
    fun current(context: Context): Option = chosen(context) ?: phone()

    /** Applique [option] puis recrée l'activité pour afficher la nouvelle langue. */
    fun set(activity: Activity, option: Option) {
        if (Build.VERSION.SDK_INT >= 33) {
            // Le système enregistre le choix et recrée lui-même l'activité.
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags(option.tag)
            AppText.invalidate()
        } else {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, option.tag) }
            AppText.invalidate()
            activity.recreate()
        }
    }

    /**
     * Contexte dans la langue affichée. Android 13+ avec choix explicite : le système l'applique déjà,
     * le contexte est rendu tel quel. Sinon la langue retenue (choix local ou téléphone) est imposée,
     * ce qui évite de retomber sur les textes français par défaut quand le téléphone est en allemand.
     */
    fun wrap(base: Context): Context {
        val chosen = chosen(base)
        if (Build.VERSION.SDK_INT >= 33 && chosen != null) return base
        val locale = Locale.forLanguageTag((chosen ?: phone()).tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /** Choix explicite de l'utilisateur, ou null s'il n'a rien choisi. */
    private fun chosen(context: Context): Option? {
        val tag = if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag()
        } else context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        val language = tag?.let { Locale.forLanguageTag(it).language } ?: return null
        return Option.entries.firstOrNull { it.language == language }
    }

    /** Langue principale du téléphone (réglage système, indépendant de la langue de l'appli). */
    private fun phone(): Option = forPhone(Resources.getSystem().configuration.locales[0].language)
}
