package com.example.mymatchapp.ui.i18n

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Textes demandés hors de Compose (ViewModels, messages d'erreur, notifications), dans la langue de
 * l'appli. Initialisé par l'Application ; avant cela (tests JVM), renvoie l'identifiant brut.
 *
 * Le contexte traduit est mis en cache (certains textes sont demandés à chaque image de la caméra) et
 * recalculé quand la langue de l'appli, celle du téléphone ou le choix local changent.
 */
object AppText {
    // Contexte d'application uniquement : pas de fuite d'activité.
    @SuppressLint("StaticFieldLeak")
    private var app: Context? = null
    @SuppressLint("StaticFieldLeak")
    @Volatile private var cached: Context? = null
    @Volatile private var cachedKey: String? = null
    @Volatile private var revision = 0

    fun init(context: Context) {
        app = context.applicationContext
        invalidate()
    }

    /** À appeler après un changement de langue fait par l'appli. */
    fun invalidate() {
        revision++
    }

    private fun context(): Context? {
        val base = app ?: return null
        val key = base.resources.configuration.locales.toLanguageTags() + "|" +
            Resources.getSystem().configuration.locales.toLanguageTags() + "|" + revision
        cached?.takeIf { key == cachedKey }?.let { return it }
        return AppLanguage.wrap(base).also { cached = it; cachedKey = key }
    }

    fun get(@StringRes id: Int, vararg args: Any): String {
        val context = context() ?: return fallback(id, args)
        return context.getString(id, *args)
    }

    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String {
        val context = context() ?: return fallback(id, args)
        return context.resources.getQuantityString(id, count, *args)
    }

    /** Tests JVM sans Android : « #identifiant:arg1:arg2 », pour vérifier le texte choisi et ses valeurs. */
    private fun fallback(id: Int, args: Array<out Any>) = (listOf("#$id") + args.map(Any::toString)).joinToString(":")
}
