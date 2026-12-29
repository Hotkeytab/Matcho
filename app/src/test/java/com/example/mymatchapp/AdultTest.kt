package com.example.mymatchapp

import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.auth.ageFrom
import com.example.mymatchapp.ui.auth.isAdult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Inscription et accès réservés aux 18 ans et plus : même règle que le serveur (CurrentUser.adult). */
class AdultTest {
    private fun utc(yearsAgo: Int, days: Int = 0): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.YEAR, -yearsAgo)
        add(Calendar.DAY_OF_MONTH, days)
    }.timeInMillis

    @Test fun eighteenthBirthdayCounts() {
        assertEquals(18, ageFrom(utc(18)))
        assertTrue(isAdult(utc(18)))
        assertEquals(17, ageFrom(utc(18, days = 1)))
        assertFalse(isAdult(utc(18, days = 1)))
    }

    @Test fun minorsFutureAndImplausibleDatesAreRefused() {
        assertFalse(isAdult(utc(15)))
        assertFalse(isAdult(utc(0, days = 3)))
        assertFalse(isAdult(utc(121)))
        assertTrue(isAdult(utc(40)))
    }

    @Test fun accountsWithoutDeclaredBirthAreGated() {
        val base = Me(id = 1, username = "a")
        assertFalse(base.isAdult())
        assertFalse(base.copy(dateOfBirth = "2012-01-01", age = 14).isAdult())
        assertFalse(base.copy(age = 30).isAdult())
        assertTrue(base.copy(dateOfBirth = "1996-05-14", age = 30).isAdult())
    }
}
