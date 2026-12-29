package com.example.Matcho.safety;

import java.text.Normalizer;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Indices qu'un membre est mineur, dans un texte libre (message, bio, texte de rencontre).
 * Hors ligne, sans service externe. Français, anglais, arabe et arabe tunisien en lettres latines.
 *
 * <p>Score : un âge déclaré de 8 à 17 ans vaut 10, un niveau scolaire de collège 6, un indice moyen
 * (lycée, élève) 3, un indice faible (parents, devoirs) 1 ou 2. Les mots sexuels seuls ne comptent pas :
 * ils servent uniquement à signaler un contexte sexuel autour d'un indice de minorité.
 */
public final class MinorSignals {
    private MinorSignals() {}

    /** Résultat d'analyse : score, indices relevés et âge déclaré s'il a été lu. */
    public record Finding(int score, Integer statedAge, List<String> labels) {
        public boolean strong() { return score >= STRONG; }
    }

    /** Seuil d'un ticket immédiat. Les indices plus faibles s'additionnent sur 7 jours côté service. */
    public static final int STRONG = 6;
    private static final int AGE = 10;
    private static final int MIN_AGE = 8, MAX_AGE = 17;

    private record Rule(int weight, String label, Pattern pattern) {}

    private static final String L = "(?<![\\p{L}\\p{N}])";
    private static final String R = "(?![\\p{L}\\p{N}])";
    private static final String S = "[\\s\\p{Zs}]*";
    private static final String S1 = "[\\s\\p{Zs}]+";

    private static Pattern p(String regex) {
        return Pattern.compile(L + "(?:" + regex.replace(" ?", S).replace(" ", S1) + ")" + R,
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    // --- Nombres ----------------------------------------------------------------------------------

    private static final String NUM_WORDS_FR = "huit|neuf|dix|onze|douze|treize|quatorze|quinze|seize|dix(?:-| )?sept";
    private static final String NUM_WORDS_EN = "eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen";
    private static final String NUM_WORDS_AR =
        "ثمانيه|ثمانية|تسعه|عشره|احدعش|احداش|حداش|احدي عشر|اثنا عشر|اطناش|ثلاثه عشر|ثلطاش|تلطاش|"
        + "اربعه عشر|اربعطاش|ربعطاش|خمسه عشر|خمسطاش|خمستاش|سته عشر|سطاش|ستاش|سبعه عشر|سبعطاش|سبعتاش";
    private static final String NUM_WORDS_TN = "khmosta?ch|khmesta?ch|5mosta?ch|5mesta?ch|sotta?ch|setta?ch|sba3ta?ch|arba3ta?ch|tletta?ch";
    private static final String N = "(?<n>\\d{1,2}|" + NUM_WORDS_FR + "|" + NUM_WORDS_EN + "|" + NUM_WORDS_AR + "|" + NUM_WORDS_TN + ")";

    static Integer number(String raw) {
        String w = raw.toLowerCase(Locale.ROOT).replaceAll("[\\s-]+", "");
        if (w.chars().allMatch(Character::isDigit)) return Integer.parseInt(w);
        return switch (w) {
            case "huit", "eight", "ثمانيه", "ثمانية" -> 8;
            case "neuf", "nine", "تسعه" -> 9;
            case "dix", "ten", "عشره" -> 10;
            case "onze", "eleven", "احدعش", "احداش", "حداش", "احديعشر" -> 11;
            case "douze", "twelve", "اثناعشر", "اطناش" -> 12;
            case "treize", "thirteen", "ثلاثهعشر", "ثلطاش", "تلطاش", "tletach", "tlettach" -> 13;
            case "quatorze", "fourteen", "اربعهعشر", "اربعطاش", "ربعطاش", "arba3tach", "arba3ttach" -> 14;
            case "quinze", "fifteen", "خمسهعشر", "خمسطاش", "خمستاش", "khmostach", "khmosttach", "khmestach",
                 "khmesttach", "5mostach", "5mosttach", "5mestach", "5mesttach" -> 15;
            case "seize", "sixteen", "ستهعشر", "سطاش", "ستاش", "sottach", "sotach", "settach", "setach" -> 16;
            case "dixsept", "seventeen", "سبعهعشر", "سبعطاش", "سبعتاش", "sba3tach", "sba3ttach" -> 17;
            default -> null;
        };
    }

    // --- Âge déclaré -----------------------------------------------------------------------------

    private static final String YEARS = "(?:ans?|annees?|yo|y/?o|yrs?|years?(?: old)?|sna|snin|سنه|سنين|سنوات|عام|اعوام)";
    // Fautes de frappe courantes : touches voisines (clavier AZERTY et QWERTY), lettre oubliée ou inversée.
    private static final String ANS = "(?:ans?|annees?|anees?|qns?|zns?|abs|ams|anz|nas|asn|azn|an's)";
    private static final String JAI = "(?:j ?'? ?ai|j ?'? ?ais|j ?'? ?ait|j ?'? ?e|jzi|jqi|kai|hai|g)";
    private static final List<Pattern> AGE_STATEMENTS = List.of(
        // Français : « j'ai 15 ans », « jai que 14ans », « moi 16 ans », « je fais 15 ans ».
        p(JAI + "(?: que| qu ?'? ?| seulement| juste| bientot| presque| deja| meme pas)? ?" + N + S + ANS),
        p("(?:moi|perso|mwa|mw) (?:" + JAI + " )?" + N + S + ANS),
        p("je (?:fais|fait|vais avoir|vais sur mes|vais sur|vai avoir|vé avoir) " + N + S + ANS),
        p("(?:je suis|jsuis|chuis|jss?|jsui|je sui) (?:age|agee|ager) de " + N + S + ANS),
        // Anglais : « i'm 15 », « im 14 years old », « 15 yo ».
        p("i ?'? ?m " + N + "(?: " + YEARS + ")?"),
        p("i am " + N + "(?: " + YEARS + ")?"),
        p(N + S + "(?:yo|y/o|yrs old|years old|year old)"),
        // Arabe : « عمري 15 », « عندي 15 سنة », « انا 15 سنة ».
        p("عمري " + N),
        p("(?:عندي|انا|سني) " + N + S + "(?:سنه|سنين|سنوات|عام)"),
        // Tunisien en lettres latines : « 3andi 15 sna », « 3omri 15 », « ana 16 sna ».
        p("(?:3andi|3endi|andi|3omri|3mri|omri|3oumri|3amri) " + N + "(?: " + YEARS + ")?"),
        p("ana " + N + S + "(?:sna|ans?)"));

    // Bio : un âge en tête de segment (« 16 ans, Tunis », « Sarah | 15 yo ») suffit.
    private static final Pattern PROFILE_AGE = Pattern.compile(
        "(?:^|[|•,;/\\n·-])[\\s\\p{Zs}]*" + N + "[\\s\\p{Zs}]*(?:ans?|yo|y/o|years? old|yrs|sna|سنه|سنين|عام)" + R,
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // Annonce d'une année de naissance (« né en 2010 », « born in 2011 », « مواليد 2010 »).
    private static final Pattern BIRTH_YEAR = p(
        "(?:nee?s? en|je suis (?:nee?|de) (?:en )?|born in|i was born in|born|mwalid|mawlid|mawalid|مواليد|من مواليد|"
        + "مولود سنه|مولوده سنه|مولود في|مولوده في|تولدت في|تولدت عام|زاد في|tzadit fi|tzedt fi) ?(?<y>20[0-2]\\d)");

    // Ce qui précède un âge et montre qu'il ne s'agit pas du membre aujourd'hui.
    private static final Pattern NOT_ME_BEFORE = Pattern.compile(
        "(?:depuis|il y a|ca fait|pendant|durant|avant|apres|a l ?'? ?age de|quand j ?'? ?avais|j ?'? ?avais|avait|"
        + "mon fils|ma fille|mon frere|ma soeur|mon petit|ma petite|mes enfants|mon enfant|mon neveu|ma niece|"
        + "mon cousin|ma cousine|mon eleve|mes eleves|pour les|enfants? de|ados? de|"
        + "my son|my daughter|my brother|my sister|my kids?|my child|my nephew|my niece|my students?|when i was|"
        + "i was|since|ابني|بنتي|اخي|اختي|ولدي|ولادي|منذ|كي كنت|كنت|لما كنت|weldi|benti|khouya|khoya|o5ti|okhti|"
        + "kont|ki kont|kif kont|wlidi|bnayti)[\\s\\p{Zs}]*(?:\\S{1,12}[\\s\\p{Zs}]*)?$",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern NOT_ME_AFTER = Pattern.compile(
        "^[\\s\\p{Zs}]*(?:" + YEARS + "[\\s\\p{Zs}]*)?(?:de[\\s\\p{Zs}]|d ?'|des[\\s\\p{Zs}]|"
        + "plus tard|ago|of experience|of marriage|later|min|mins|minutes?|h\\b|hours?|km|kg|lbs?|cm|%|euros?|"
        + "dollars?|dt\\b|dinars?|€|\\$|pm\\b|am\\b|th\\b|st\\b|nd\\b|rd\\b|:)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // Question de l'autre membre sur l'âge, pour lire une réponse courte (« 15 », « 16 ans et toi »).
    private static final Pattern AGE_QUESTION = Pattern.compile(
        "(?:t ?'? ?as quel age|tu as quel age|quel age|ton age|t ?'? ?as quel ?age|vous avez quel age|how old|your age|"
        + "\\basl\\b|\\bage ?\\?|شحال عمرك|قداش عمرك|قداه عمرك|كم عمرك|عمرك كم|عمرك قداش|9adech 3omrek|9adeh 3omrek|"
        + "9adach 3omrek|chhal 3omrek|9addech 3mrek|3omrek 9adech|3omrek 9adeh|9adech 3mrek|3omrek\\s*\\?)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SHORT_ANSWER = Pattern.compile(
        "^(?:moi[\\s\\p{Zs}]*|ana[\\s\\p{Zs}]*|انا[\\s\\p{Zs}]*)?(?:j ?'? ?ai[\\s\\p{Zs}]*|i ?'? ?m[\\s\\p{Zs}]*|3andi[\\s\\p{Zs}]*|عندي[\\s\\p{Zs}]*)?"
        + N + "[\\s\\p{Zs}]*(?:" + YEARS + ")?[\\s\\p{Zs}]*(?:et toi|et vous|and you|u\\?|w enti|w inti|w nti|وانت|و انت|و نتي)?[\\s\\p{Zs}!?.]*$",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // --- Indices directs, scolaires et familiaux -----------------------------------------------

    private static final List<Rule> RULES = List.of(
        // Mineur déclaré, quel que soit l'âge exact.
        new Rule(AGE, "mineur déclaré", p("(?:je suis|jsuis|chuis|jss?|suis|jsui|je sui|jsuit) (?:encore |toujours |tjrs |tjr |enkor )?(?:mineure?s?|minuere?|mineu|minneure?|mineru|minuer)")),
        new Rule(AGE, "mineur déclaré", p("(?:pas encore|toujours pas|meme pas) (?:majeure?|18 ?ans)")),
        new Rule(AGE, "mineur déclaré", p("j ?'? ?ai (?:pas|meme pas) (?:encore )?18 ?ans")),
        new Rule(AGE, "mineur déclaré", p("j ?'? ?aurai 18 ?ans|j ?'? ?aurais 18 ?ans|bientot (?:majeure?|18 ?ans)|presque (?:majeure?|18 ?ans)")),
        new Rule(AGE, "mineur déclaré", p("i ?'? ?m (?:a )?minor|i am (?:a )?minor|i ?'? ?m underage|i am underage|im underage|im a minor")),
        new Rule(AGE, "mineur déclaré", p("not 18 yet|i ?'? ?ll be 18|i will be 18|turning 18 (?:next|in|soon|this)|almost 18|under 18 lol")),
        new Rule(AGE, "mineur déclaré", p("(?:انا |راني |مازلت |ما زلت |مازالني )?قاصره?|(?:ما |مش |موش |مازلت ما |مازالني ما )(?:وصلت|كملت|بلغت|وصلتش|كملتش) (?:ال)?18|تحت (?:ال)?18|اقل من 18")),
        new Rule(AGE, "mineur déclaré", p("(?:ana |rani |mazelt |mazelni )?(?:9a[sc]er|qa[sc]er|9a[sc]ra|qa[sc]ra|9asser|qasser)|ma (?:kmaltech|wsaltech|wselt(?:ech)?) 18")),
        new Rule(3, "jeune déclaré", p("mazelt sghir|mazelt sghira|mazelni sghir|mazelni sghira|مازلت صغير|مازلت صغيره|i ?'? ?m still a kid|im still a kid|je suis encore petite?")),
        // Collège et équivalents : 11 à 15 ans.
        new Rule(6, "collège", p("(?:au|en|du|mon|ma|a la|de mon|o) (?:college|colege|colleg|collge|collage|coleg|collerge)|collegiene?s?|collegiens?|colegiene?s?")),
        new Rule(6, "collège", p("(?:en|je suis en|jsuis en|chuis en) (?:6|5|4|3) ?(?:e|eme|ieme)(?! an| de licence| de fac| de master| de medecine)|(?:en|je suis en) (?:sixieme|cinquieme|quatrieme|troisieme)")),
        new Rule(6, "collège", p("(?:le|mon|du|au|passer le|passe le|reviser le|revise le|j ?'? ?ai le) brevet|carnet de correspondance|mot dans (?:le|mon) carnet")),
        new Rule(6, "collège", p("middle school|junior high|(?:6|7|8|9) ?th grade|in (?:sixth|seventh|eighth|ninth) grade|(?:sixth|seventh|eighth|ninth) grader|freshman in high school")),
        new Rule(6, "collège", p("(?:في|ف|فال|في ال)?\\s*(?:اعدادي|الاعدادي|الاعداديه|اعداديه|المتوسط|متوسطه|الكوليج|كوليج|كولاج)")),
        new Rule(6, "collège", p("(?:السابعه|الثامنه|التاسعه|السابع|الثامن|التاسع|سابعه|ثامنه|تاسعه) (?:اساسي|اعدادي)|شهاده التعليم الاساسي|النوفيام|السيزيام")),
        new Rule(6, "collège", p("(?:fi|fil|fel|f|na9ra fi|nakra fi|n9ra fi) ?(?:el |l )?(?:college|colleg|kolij|koleej|kolej|e3dedi|i3dadi|3dedi|ekdedi)")),
        new Rule(6, "collège", p("(?:fi|fil|fel|na9ra fi|nakra fi) ?(?:el |l )?(?:7|8|9|sab3a|tmenya|tes3a) ?(?:eme|ieme|e|annee|asesi|assasi|asasi)|(?:7|8|9) ?eme (?:annee|asesi|assasi|de base)")),
        // Lycée et élève : 15 à 18 ans, indice moyen.
        new Rule(3, "lycée", p("(?:au|en|du|mon|ma|o) (?:lycee|lyce|licee|lyse|lycer|lysee)|lyceene?s?|je suis en (?:seconde|2nde|premiere|1 ?ere)|en (?:2nde|1 ?ere) (?:generale|techno|pro|s|es|l)")),
        new Rule(3, "lycée", p("in high school|high schooler|(?:10|11) ?th grade|sophomore in high school|my high school")),
        new Rule(3, "lycée", p("(?:في|ف|فال) ?(?:ال)?(?:ثانوي|ثانويه|معهد)|تلميذ|تلميذه|تلميذه في")),
        new Rule(3, "lycée", p("(?:fil|fel|fi|na9ra fil|na9ra fel) ?(?:el |l )?(?:lycee|lyce|ma3had|me3hed|m3hed|ma3hed)|tilmidh|tilmidha|tlmidh")),
        // Famille, école, sorties : indices faibles qui s'additionnent.
        new Rule(3, "parents", p("(?:confisque|confisquer|pris|prit) (?:mon|ma) (?:telephone|tel|portable|phone)|prive de (?:telephone|tel|portable|sortie|wifi)|puni(?:e)? (?:de|par mes)")),
        new Rule(2, "parents", p("mes (?:parents|darons|vieux) (?:veulent|voudront|savent|sauront|me laissent|m ?'? ?autorisent|vont me tuer|me tueraient|m ?'? ?interdisent|sont pas au courant)")),
        new Rule(2, "parents", p("ma (?:mere|mere|daronne|maman) (?:veut pas|voudra pas|me laisse|m ?'? ?a confisque|m ?'? ?interdit|va me tuer)|mon (?:pere|daron|papa) (?:veut pas|me laisse|m ?'? ?interdit|va me tuer)")),
        new Rule(2, "parents", p("my (?:mom|mum|mother|dad|father|parents) (?:won ?'? ?t|wont|doesn ?'? ?t|dont|don ?'? ?t) (?:let|allow)|(?:mom|mum|dad|parents) took my phone|i ?'? ?m grounded|im grounded|got grounded")),
        new Rule(2, "parents", p("(?:امي|ماما|يما|بابا|ابي|والدي|والديا) (?:ما|مش|موش|لا) (?:تخليني|يخليني|خلاتني|خلاني|تسمحلي|يسمحلي)")),
        new Rule(2, "parents", p("(?:ommi|omi|mama|yemma|baba|bouya) (?:ma|mich|mouch|mch) ?(?:t5allinich|tkhallinich|y5allinich|ykhallinich|5allatni|khallatni|ykhalini)")),
        new Rule(2, "école", p("(?:la|a la) recre|(?:le|mon) bus scolaire|car scolaire|ma prof principale|mon prof principal|conseil de classe|heure de colle|j ?'? ?ai colle|(?:la|ma) cantine")),
        new Rule(2, "école", p("got detention|i have detention|recess|homeroom|school bus")),
        new Rule(1, "école", p("mes devoirs|j ?'? ?ai cours demain|mes profs|ma classe|homework|my teacher|الفرض|الفروض|الواجبات|نقرا غدوه|na9ra ghodwa|3andi dars ghodwa|3andi devoir")));

    // Ce qui précède un indice scolaire ou familial et montre qu'il concerne le passé ou une autre personne.
    private static final Pattern NOT_ME_CONTEXT = Pattern.compile(
        "(?:quand j ?'? ?etais|j ?'? ?etais|j ?'? ?allais|a l ?'? ?epoque|ancien|ancienne|autrefois|mon fils|ma fille|"
        + "mes enfants|mon enfant|mes gosses|mon frere|ma soeur|mon petit frere|ma petite soeur|mon neveu|ma niece|"
        + "je travaille|je bosse|j ?'? ?enseigne|je suis prof|professeur|surveillant|cpe|mes eleves|"
        + "when i was|back in|used to|my son|my daughter|my kids?|my brother|my sister|i teach|i work|"
        + "كنت|ابني|بنتي|ولدي|اولادي|اخي|اختي|خويا|نخدم|نقري|kont|ki kont|weldi|wledi|benti|khouya|khoya|o5ti|okhti|"
        + "na5dem|nakhdem|nkari|n9ari)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // --- Contexte sexuel (ne crée jamais de ticket seul) ----------------------------------------

    private static final Pattern SEXUAL = p(
        "sexe?|sexuels?|sexuelles?|sexy|baiser|baise|baisons|(?:coucher|couche|couchons) (?:avec|ensemble)|nudes?|nue?s?|a poil|toute nue?|photos? (?:nue?s?|sexy|hot|coquines?)|"
        + "envoie (?:moi )?(?:une )?photo|suce|sucer|fellation|bites?|zizi|chattes?|seins?|nichons?|tetons?|cul|fesses?|"
        + "masturb\\p{L}*|branler|branlette|jouir|orgasme|excitee?|chaude? pour|plan cul|sextape|porno?|deshabill\\p{L}*|"
        + "strings?|culottes?|lingerie|vierges?|depucel\\p{L}*|calins? coquins?|"
        + "sex|nude|naked|dick|cock|pussy|boobs|tits|horny|blowjob|cum|jerk off|send pics|send nudes|pic of you|"
        + "virgin|porn|strip|underwear|panties|bra|"
        + "سكس|جنس|جنسي|نيك|زب|كس|طيز|بزاز|نهود|عاري|عاريه|صور عاريه|بورن|ممارسه|عذراء|مص|لحس|بوس|"
        + "nik|nikk|zeb|zebi|zebbi|7wa|nayek|tbousni|bousa|nbousek|3ariya|sekss?|sexo");

    // --- Normalisation ---------------------------------------------------------------------------

    private static final Pattern MARKS = Pattern.compile("[\\p{M}\\p{Cf}ـ]");
    private static final Pattern REPEAT = Pattern.compile("(\\p{L})\\1{2,}");
    private static final Pattern ONCE = Pattern.compile("(\\p{L})\\1+");
    private static final Pattern APOS = Pattern.compile("[’`´ʼ‘]");
    private static final Pattern LEET_WORD = Pattern.compile("\\b(?=[\\p{L}0-9@$]*\\p{L})(?=[\\p{L}0-9@$]*[0134@$])[\\p{L}0-9@$]{3,}\\b");

    /** Minuscules sans accents ni marques, chiffres arabes en chiffres latins, lettres répétées réduites à deux. */
    static String fold(String text) {
        String s = Normalizer.normalize(text, Normalizer.Form.NFKD);
        s = MARKS.matcher(s).replaceAll("");
        s = APOS.matcher(s).replaceAll("'");
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '٠' && c <= '٩') c = (char) ('0' + (c - '٠'));
            else if (c >= '۰' && c <= '۹') c = (char) ('0' + (c - '۰'));
            else if (c == 'ى') c = 'ي';
            else if (c == 'ة') c = 'ه';
            out.append(c);
        }
        s = out.toString().toLowerCase(Locale.ROOT);
        return REPEAT.matcher(s).replaceAll("$1$1");
    }

    /** Texte replié, lettres répétées réduites à une seule, et variante sans chiffres-lettres. */
    static List<String> variants(String folded) {
        Set<String> out = new LinkedHashSet<>();
        out.add(folded);
        out.add(ONCE.matcher(folded).replaceAll("$1"));
        out.add(deLeet(folded));
        return new ArrayList<>(out);
    }

    /** Variante pour les mots latins écrits en chiffres (« c0llege », « m1neur ») ; l'arabizi garde l'original. */
    static String deLeet(String folded) {
        Matcher m = LEET_WORD.matcher(folded);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String w = m.group().replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a')
                    .replace('@', 'a').replace('$', 's');
            m.appendReplacement(sb, Matcher.quoteReplacement(w));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    // --- Analyse ---------------------------------------------------------------------------------

    /** Analyse sans contexte (texte isolé). */
    public static Finding analyze(String text) { return analyze(text, null); }

    /** Analyse d'une bio : accepte en plus un âge seul en tête de segment. */
    public static Finding analyzeProfile(String text) {
        Finding f = analyze(text, null);
        if (f.statedAge() != null || text == null) return f;
        for (String v : variants(fold(text))) {
            Matcher m = PROFILE_AGE.matcher(v);
            while (m.find()) {
                Integer n = inRange(number(m.group("n")));
                String after = v.substring(m.end(), Math.min(v.length(), m.end() + 24));
                if (n == null || NOT_ME_AFTER.matcher(after).find()) continue;
                var labels = new ArrayList<String>();
                labels.add("âge déclaré " + n + " ans");
                labels.addAll(f.labels());
                return new Finding(Math.min(f.score() + AGE, 30), n, labels);
            }
        }
        return f;
    }

    /**
     * @param text texte du membre
     * @param previousFromPeer dernier message de l'autre membre, pour lire une réponse courte à « quel âge ? »
     */
    public static Finding analyze(String text, String previousFromPeer) {
        if (text == null || text.isBlank()) return new Finding(0, null, List.of());
        String folded = fold(text);
        List<String> variants = variants(folded);
        Set<String> labels = new LinkedHashSet<>();
        Integer age = null;
        for (String v : variants) if ((age = statedAge(v)) != null) break;
        if (age == null && previousFromPeer != null && AGE_QUESTION.matcher(fold(previousFromPeer)).find()) {
            Matcher m = SHORT_ANSWER.matcher(folded.strip());
            if (m.matches()) age = inRange(number(m.group("n")));
        }
        int score = 0;
        if (age != null) { score += AGE; labels.add("âge déclaré " + age + " ans"); }
        Set<String> families = new LinkedHashSet<>();
        for (Rule rule : RULES) {
            if (families.contains(rule.label())) continue;
            for (String v : variants) {
                if (matchesForMe(rule, v)) {
                    families.add(rule.label());
                    score += rule.weight();
                    labels.add(rule.label());
                    break;
                }
            }
        }
        return new Finding(Math.min(score, 30), age, new ArrayList<>(labels));
    }

    /** Vrai si le texte contient un vocabulaire sexuel (utilisé seulement en contexte d'un indice de minorité). */
    public static boolean sexual(String text) {
        if (text == null || text.isBlank()) return false;
        for (String v : variants(fold(text))) if (SEXUAL.matcher(v).find()) return true;
        return false;
    }

    private static boolean matchesForMe(Rule rule, String text) {
        Matcher m = rule.pattern().matcher(text);
        while (m.find()) {
            if (rule.weight() >= AGE) return true;
            String before = text.substring(Math.max(0, m.start() - 40), m.start());
            if (!NOT_ME_CONTEXT.matcher(before).find()) return true;
        }
        return false;
    }

    private static Integer statedAge(String folded) {
        for (Pattern pattern : AGE_STATEMENTS) {
            Matcher m = pattern.matcher(folded);
            while (m.find()) {
                Integer n = inRange(number(m.group("n")));
                if (n == null) continue;
                String before = folded.substring(Math.max(0, m.start() - 40), m.start());
                String after = folded.substring(m.end(), Math.min(folded.length(), m.end() + 24));
                if (NOT_ME_BEFORE.matcher(before).find() || NOT_ME_AFTER.matcher(after).find()) continue;
                return n;
            }
        }
        Matcher y = BIRTH_YEAR.matcher(folded);
        while (y.find()) {
            // Âge maximal possible cette année : seul un membre certainement mineur est retenu.
            Integer n = inRange(Year.now(ZoneOffset.UTC).getValue() - Integer.parseInt(y.group("y")));
            if (n != null) return n;
        }
        return null;
    }

    private static Integer inRange(Integer n) {
        return n != null && n >= MIN_AGE && n <= MAX_AGE ? n : null;
    }
}
