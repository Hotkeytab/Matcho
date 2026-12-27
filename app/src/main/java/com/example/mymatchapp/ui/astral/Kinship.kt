package com.example.mymatchapp.ui.astral

import java.text.Normalizer

/**
 * Ressemblance entre deux profils du Matching, calculée sur le téléphone à partir de ce que la carte
 * affiche déjà (aucune analyse de photo, rien d'envoyé) : signes compatibles, mots communs dans la bio,
 * âge et pays proches, même intention. Un point par critère ; la mascotte réagit à partir de [THRESHOLD].
 */
internal object Kinship {
    const val THRESHOLD = 2

    data class Side(val sign: Int?, val bio: String?, val age: Int?, val country: String?, val intent: String?)

    /** Élément du signe : feu (Bélier, Lion, Sagittaire), terre, air, eau. */
    private fun element(sign: Int) = sign.mod(4)

    /** Même élément, ou feu/air et terre/eau qui s'accordent. */
    fun signs(a: Int, b: Int): Boolean {
        val x = element(a); val y = element(b)
        return x == y || setOf(x, y) == setOf(0, 2) || setOf(x, y) == setOf(1, 3)
    }

    private val stop = setOf("avec", "dans", "pour", "mais", "tout", "tous", "toute", "bien", "plus", "moins",
        "suis", "aime", "adore", "cherche", "personne", "quelqu", "quelque", "chose", "etre", "avoir", "faire",
        "vous", "nous", "elle", "elles", "ils", "mon", "mes", "ton", "tes", "son", "ses", "une", "des", "les",
        "qui", "que", "quoi", "est", "sont", "pas", "très", "tres", "vie", "the", "and", "you", "love")

    fun words(bio: String?): Set<String> {
        if (bio.isNullOrBlank()) return emptySet()
        val plain = Normalizer.normalize(bio.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain.split(Regex("[^a-z0-9]+")).filter { it.length >= 4 && it !in stop }
            // « voyages » et « voyage » comptent comme le même mot.
            .map { it.trimEnd('s') }.toSet()
    }

    fun score(me: Side, other: Side): Int {
        var points = 0
        if (me.sign != null && other.sign != null && signs(me.sign, other.sign)) points++
        if (words(me.bio).intersect(words(other.bio)).isNotEmpty()) points++
        if (me.age != null && other.age != null && kotlin.math.abs(me.age - other.age) <= 5 &&
            !me.country.isNullOrBlank() && me.country.equals(other.country, ignoreCase = true)) points++
        if (!me.intent.isNullOrBlank() && me.intent.equals(other.intent, ignoreCase = true)) points++
        return points
    }
}
