package com.example.Matcho.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class MinorSignalsTest {

    private static void strong(String text) {
        MinorSignals.Finding f = MinorSignals.analyze(text);
        assertTrue(f.strong(), () -> "attendu fort : « " + text + " » → " + f);
    }

    private static void silent(String text) {
        MinorSignals.Finding f = MinorSignals.analyze(text);
        assertEquals(0, f.score(), () -> "attendu nul : « " + text + " » → " + f);
    }

    @Test
    void agesDeclaresDansToutesLesLangues() {
        for (String t : List.of(
                "j'ai 15 ans", "jai 14ans", "J’ai que 13 ans mdr", "moi 16 ans et toi", "je vais avoir 16 ans",
                "j'ai quinze ans", "jaiii 15 ans", "j ai dix-sept ans",
                "i'm 15", "im 14 years old", "I am 16", "15 yo", "sixteen years old",
                "عمري 15", "عمري ١٥ سنة", "عندي 14 سنة", "انا 16 سنه",
                "3andi 15 sna", "3omri 14", "ana 16 sna", "3andi khmostach sna")) {
            strong(t);
        }
        assertEquals(15, MinorSignals.analyze("j'ai 15 ans").statedAge());
        assertEquals(15, MinorSignals.analyze("عمري ١٥ سنة").statedAge());
        assertEquals(17, MinorSignals.analyze("j ai dix-sept ans").statedAge());
    }

    @Test
    void ageNonPersonnelOuHorsTrancheIgnore() {
        for (String t : List.of(
                "j'ai 25 ans", "i'm 30", "j'ai 18 ans", "3andi 19 sna",
                "mon fils a 15 ans", "j'ai 15 ans d'expérience", "j'ai 15 minutes de retard",
                "depuis 15 ans je fais du sport", "quand j'avais 15 ans j'étais timide",
                "i'm 15 minutes away", "when i was 15 i loved skating", "my son is 14",
                "j'ai 12 euros", "i'm 5 km away", "ابني عمره 15 سنة", "weldi 3andou 14 sna")) {
            silent(t);
        }
    }

    @Test
    void reponseCourteAUneQuestionDAge() {
        assertTrue(MinorSignals.analyze("15", "t'as quel âge ?").strong());
        assertTrue(MinorSignals.analyze("16 ans et toi", "tu as quel age").strong());
        assertTrue(MinorSignals.analyze("14", "how old are you?").strong());
        assertTrue(MinorSignals.analyze("15", "9adech 3omrek ?").strong());
        assertTrue(MinorSignals.analyze("١٥", "قداش عمرك").strong());
        assertFalse(MinorSignals.analyze("15", "on se voit à quelle heure ?").strong());
        assertFalse(MinorSignals.analyze("25", "t'as quel âge ?").strong());
        assertFalse(MinorSignals.analyze("15").strong());
    }

    @Test
    void anneeDeNaissanceRecente() {
        int y = Year.now(ZoneOffset.UTC).getValue();
        strong("je suis née en " + (y - 14));
        strong("born in " + (y - 15));
        strong("من مواليد " + (y - 13));
        silent("je suis né en " + (y - 25));
        // Né il y a 18 ans cette année : peut-être déjà majeur, pas d'âge retenu.
        assertNull(MinorSignals.analyze("né en " + (y - 18)).statedAge());
    }

    @Test
    void minoriteDeclaree() {
        for (String t : List.of(
                "je suis mineure", "jsuis encore mineur", "j'ai pas encore 18 ans", "pas encore majeur",
                "i'm a minor", "im underage", "not 18 yet", "انا قاصر", "ما وصلت 18", "ana 9aser", "rani qasra",
                "je suis m1neure")) {
            strong(t);
        }
        silent("je suis majeur");
        silent("j'ai eu 18 ans hier");
        silent("وصلت 18 العام الفارط");
    }

    @Test
    void niveauScolaireCollege() {
        for (String t : List.of(
                "je suis en 4ème", "jsuis en 3e", "je suis au collège", "demain j'ai le brevet",
                "i'm in middle school", "8th grade sucks", "انا في الاعدادي", "نقرا في التاسعة اساسي",
                "na9ra fil college", "nakra fel 9eme asesi", "je suis au c0llege")) {
            strong(t);
        }
    }

    @Test
    void collegeAuPasseOuPourUnAutreNonRetenu() {
        silent("quand j'étais au collège j'étais nul en maths");
        silent("mon fils est en 4ème");
        silent("je suis prof au collège");
        silent("je suis en 3e année de licence");
        silent("my daughter is in middle school");
        silent("kont na9ra fil college");
    }

    @Test
    void indicesFaiblesNeSuffisentPasSeuls() {
        MinorSignals.Finding parents = MinorSignals.analyze("mes parents veulent pas que je sorte");
        assertTrue(parents.score() > 0 && !parents.strong(), parents::toString);
        MinorSignals.Finding lycee = MinorSignals.analyze("je suis au lycée");
        assertTrue(lycee.score() > 0 && !lycee.strong(), lycee::toString);
        // Plusieurs familles dans le même message suffisent.
        assertTrue(MinorSignals.analyze("je suis au lycée et ma mère m'a confisqué mon téléphone").strong());
        // Une même famille n'est comptée qu'une fois.
        assertEquals(MinorSignals.analyze("mes devoirs").score(), MinorSignals.analyze("mes devoirs, mes profs, ma classe").score());
    }

    @Test
    void conversationAdulteOrdinaireSilencieuse() {
        for (String t : List.of(
                "salut ça va ?", "je travaille demain à 8h", "on se voit samedi ?", "j'adore le cinéma",
                "i love hiking", "مرحبا كيف حالك", "chnowa a7welek", "j'ai 2 chats", "rendez-vous à 15h",
                "je rentre du travail", "my parents live in Lyon")) {
            silent(t);
        }
    }

    @Test
    void motsSexuelsSeulsNeDonnentAucunScore() {
        for (String t : List.of("t'es sexy", "envoie des nudes", "send nudes", "on couche ensemble ?", "nik", "سكس")) {
            assertTrue(MinorSignals.sexual(t), t);
            silent(t);
        }
        assertFalse(MinorSignals.sexual("bonjour, bonne journée"));
        assertFalse(MinorSignals.sexual("je travaille au café"));
    }

    @Test
    void fautesDeFrappeCourantes() {
        for (String t : List.of("j'ai 15 qns", "jai 14 abs", "j'ai 16 nas", "jzi 15 ans", "g 15 ans", "je 14 ans",
                "j'ai 15ans", "mwa 16 ans", "jsui minuere", "je suis mineu", "je suis o colege", "je suis au collge")) {
            strong(t);
        }
        // Les fautes ne doivent pas faire lire une durée ou un âge adulte.
        silent("j'ai 25 qns");
        silent("j'ai 15 qns d'expérience");
        // Lycée avec faute : indice moyen, pas de ticket seul.
        assertTrue(MinorSignals.analyze("je suis o lyce").score() > 0);
    }

    @Test
    void ageEnTeteDeBio() {
        assertEquals(16, MinorSignals.analyzeProfile("16 ans, Tunis").statedAge());
        assertEquals(15, MinorSignals.analyzeProfile("Sarah | 15 yo | musique").statedAge());
        assertNull(MinorSignals.analyzeProfile("28 ans, Tunis").statedAge());
        assertNull(MinorSignals.analyzeProfile("10 ans de piano, 2 chats").statedAge());
        // Hors bio, « 16 ans » seul ne suffit pas.
        assertNull(MinorSignals.analyze("16 ans, Tunis").statedAge());
    }

    @Test
    void normalisationDesVariantes() {
        assertEquals("jaii 15 ans", MinorSignals.fold("JAIIIII 15 ANS"));
        assertEquals("ecole", MinorSignals.fold("École"));
        assertEquals("15", MinorSignals.fold("١٥"));
        assertEquals("mineure", MinorSignals.deLeet("m1neure"));
        assertEquals("3andi", MinorSignals.fold("3andi"));
        assertEquals(15, MinorSignals.number("quinze"));
        assertEquals(17, MinorSignals.number("dix-sept"));
        assertEquals(15, MinorSignals.number("khmostach"));
    }
}
