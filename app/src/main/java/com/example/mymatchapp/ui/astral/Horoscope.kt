package com.example.mymatchapp.ui.astral

import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/**
 * Horoscope du jour, ludique, calculé sur le téléphone : même texte pour un signe et un jour donnés,
 * sans serveur ni service extérieur. Chance de 1 à 5 étoiles, couleur et petit conseil.
 */
internal object Horoscope {
    private val symbols = listOf("♈", "♉", "♊", "♋", "♌", "♍", "♎", "♏", "♐", "♑", "♒", "♓")
    private val colors = listOf(R.string.horo_color_0, R.string.horo_color_1, R.string.horo_color_2, R.string.horo_color_3, R.string.horo_color_4, R.string.horo_color_5, R.string.horo_color_6, R.string.horo_color_7, R.string.horo_color_8, R.string.horo_color_9, R.string.horo_color_10, R.string.horo_color_11)
    private val advice = listOf(R.string.horo_advice_0, R.string.horo_advice_1, R.string.horo_advice_2, R.string.horo_advice_3, R.string.horo_advice_4, R.string.horo_advice_5, R.string.horo_advice_6, R.string.horo_advice_7, R.string.horo_advice_8, R.string.horo_advice_9, R.string.horo_advice_10, R.string.horo_advice_11, R.string.horo_advice_12, R.string.horo_advice_13, R.string.horo_advice_14, R.string.horo_advice_15)

    /** Graine stable par (signe, jour) : un entier positif bien mélangé. */
    private fun seed(sign: Int, date: Long): Int {
        var x = date * 31 + sign * 1_000_003L + 0x9E3779B9L
        x = (x xor (x ushr 33)) * -0xae502812aa7333L
        x = (x xor (x ushr 33)) * -0x3b314601e57a13adL
        return ((x xor (x ushr 33)) and 0x7FFFFFFF).toInt()
    }

    fun luck(sign: Int, date: Long) = 1 + seed(sign, date) % 5

    fun text(sign: Int, date: Long): String {
        val s = sign.coerceIn(0, 11)
        val n = seed(s, date)
        val stars = "★".repeat(luck(s, date)) + "☆".repeat(5 - luck(s, date))
        return AppText.get(R.string.horo_line, symbols[s], signs[s], stars,
            AppText.get(colors[(n / 5) % colors.size]), AppText.get(advice[(n / 61) % advice.size]))
    }

    fun tip(sign: Int, date: Long) = Tip("horo:$date", text(sign, date), "wow", TipTarget.None, Tips.HORO)
}
