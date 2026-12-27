package com.example.mymatchapp

import android.app.LocaleManager
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.test.runner.AndroidJUnitRunner

/**
 * Lance les tests d'écran en français (langue de référence des textes vérifiés), quelle que soit la
 * langue de l'appareil, puis rétablit le choix de langue de l'appli. Les tests d'une autre langue
 * changent la langue eux-mêmes.
 */
class WinekTestRunner : AndroidJUnitRunner() {
    private var previous: LocaleList? = null

    override fun onCreate(arguments: Bundle?) {
        if (Build.VERSION.SDK_INT >= 33) {
            targetContext.getSystemService(LocaleManager::class.java)?.let {
                previous = it.applicationLocales
                it.applicationLocales = LocaleList.forLanguageTags("fr")
            }
        }
        super.onCreate(arguments)
    }

    override fun finish(resultCode: Int, results: Bundle?) {
        if (Build.VERSION.SDK_INT >= 33) {
            previous?.let { targetContext.getSystemService(LocaleManager::class.java)?.applicationLocales = it }
        }
        super.finish(resultCode, results)
    }
}
