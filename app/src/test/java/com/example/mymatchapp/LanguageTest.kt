package com.example.mymatchapp

import com.example.mymatchapp.ui.i18n.AppLanguage
import com.example.mymatchapp.ui.i18n.AppLanguage.Option
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageTest {
    @Test
    fun phoneLanguageIsFollowedWhenSupportedElseEnglish() {
        assertEquals(Option.FRENCH, AppLanguage.forPhone("fr"))
        assertEquals(Option.ARABIC, AppLanguage.forPhone("ar"))
        assertEquals(Option.ENGLISH, AppLanguage.forPhone("en"))
        assertEquals(Option.ENGLISH, AppLanguage.forPhone("de"))
        assertEquals(Option.ENGLISH, AppLanguage.forPhone("it"))
        assertEquals(Option.ENGLISH, AppLanguage.forPhone(""))
    }

    @Test
    fun menuOffersOnlyTheThreeLanguages() {
        assertEquals(listOf(Option.FRENCH, Option.ARABIC, Option.ENGLISH), Option.entries)
    }
}
