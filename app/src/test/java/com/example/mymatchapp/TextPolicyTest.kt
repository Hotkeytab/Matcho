package com.example.mymatchapp

import com.example.mymatchapp.data.social.TextPolicy
import org.junit.Assert.*
import org.junit.Test

class TextPolicyTest {
    @Test fun masksWholeWordsOnly() {
        assertEquals("**** ! ****, **** 👋", TextPolicy.mask("MERDE ! shit, قحبة 👋"))
        assertEquals("conseil et contenu", TextPolicy.mask("conseil et contenu"))
    }

    @Test fun frenchSpellingVariants() {
        listOf("putain", "enculer", "enculé", "ENCULÉES", "conard", "conards", "connard", "CONNARDS",
            "conasse", "connasses").forEach { assertEquals(it, "**** !", TextPolicy.mask("$it !")) }
    }

    @Test fun multilingualWordsAndPhrases() {
        listOf("Va te faire foutre", "sale chien", "fils de pute", "CRÉTINE", "enfoirées",
            "encu\u200Bler", "trou du cul", "ta   gueule", "motherfuckers", "BiTcH", "piece of shit",
            "FUCKING", "assholes", "يا حمار", "ابن الكلب", "شَرْمُوطَة", "قـحـبـة", "كسمك",
            "9a7ba", "nik ommek", "zebbi").forEach {
            assertEquals(it, "**** !", TextPolicy.mask("$it !"))
        }
        val mixed = "👩‍💻 ****, ****، **** !"
        assertEquals(mixed, TextPolicy.mask("👩‍💻 salaud, bullshit، خرا !"))
        assertEquals(mixed, TextPolicy.mask(mixed))
    }

    @Test fun ordinaryConversationStaysIntact() {
        listOf("Je suis en retard. Je promène mon chien. Tu connais la région ?", "École, garçon, pédaler.",
            "Class assignment in Scunthorpe. Dick is my friend.", "أحب كلبي، صباح الخير",
            "عندي حمار صغير", "❤️👩‍👩‍👧‍👦", "a".repeat(2000)).forEach {
            assertEquals(it, TextPolicy.mask(it))
        }
    }

    @Test fun socialLinksAndHandles() {
        listOf("https://www.instagram.com/test", "wa.me/123", "t . me/nom", "Snap: toto",
            "insta\u200Bgram.com", "@pseudo").forEach { assertTrue(it, TextPolicy.sharesAccount(it)) }
        listOf("abc@example.org", "Tu connais Instagram ?", "texte.com").forEach {
            assertFalse(it, TextPolicy.sharesAccount(it))
        }
    }

    @Test fun possiblePhones() {
        assertTrue(TextPolicy.containsPhone("+33 6 12 34 56 78"))
        assertTrue(TextPolicy.containsPhone("06-12-34-56-78"))
        assertFalse(TextPolicy.containsPhone("Le 2026-12-18 à 20h"))
    }
}
