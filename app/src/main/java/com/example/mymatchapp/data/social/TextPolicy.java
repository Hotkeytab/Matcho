package com.example.mymatchapp.data.social;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Règles hors ligne communes à Matcho Android et au serveur. Tester les deux copies ensemble. */
public final class TextPolicy {
    private TextPolicy() {}

    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}\\uFE0F]");
    private static final Pattern DOT = Pattern.compile("\\s{0,8}\\.\\s{0,8}");
    private static final Pattern SOCIAL = Pattern.compile(
        "(?i)(?<![\\p{L}\\p{N}_-])(?:"
        + "whatsapp\\.com|whatsapp\\.net|wa\\.me|wa\\.link|instagram\\.com|instagr\\.am|ig\\.me|"
        + "facebook\\.com|fb\\.com|fb\\.me|m\\.me|messenger\\.com|snapchat\\.com|snap\\.com|"
        + "tiktok\\.com|t\\.me|telegram\\.(?:me|org)|discord\\.(?:gg|com)|signal\\.(?:me|group)|"
        + "twitter\\.com|x\\.com|threads\\.(?:net|com)|linkedin\\.com|viber\\.com|"
        + "youtube\\.com|youtu\\.be|linktr\\.ee|beacons\\.ai|reddit\\.com|bsky\\.app|"
        + "wechat\\.com|line\\.me|pinterest\\.com|tinder\\.com|onlyfans\\.com"
        + ")(?![\\p{L}\\p{N}_-])|(?:whatsapp|instagram|snapchat|tg|discord|fb|twitter)://"
        + "|(?<![\\p{L}\\p{N}_+-])@[\\p{L}\\p{N}_][\\p{L}\\p{N}_.-]*"
        + "|\\b(?:insta(?:gram)?|snap(?:chat)?|whats\\s*app|telegram|tik\\s*tok|discord|facebook)\\s*[:=]\\s*\\S");
    // Les expressions composées passent avant les mots isolés.
    private static final Pattern PHRASES = Pattern.compile(
        ("(?<![\\p{L}\\p{N}_])(?:"
        + "(?:suce|mange) ma bite|ta gueule|ferme ta gueule|(?:fils|fille) de (?:pute|chienne)|nique (?:ta m[èe]re|tes morts)|"
        + "va te faire (?:foutre|enculer)|trou du cul|sac [àa] merde|sale (?:chien|chienne|porc|race)|"
        + "son of a bitch|piece of shit|go fuck yourself|suck my dick|you dick|you retard|kiss my ass|dumb ass|"
        + "(?:يا )?(?:ابن|إبن|بن|ولد|بنت|ولاد) (?:ال)?(?:كلب|كلبة|حرام|شرموطة|قحبة|عاهرة|زنا)|"
        + "يا (?:طحان|كلب|حمار|حيوان|خنزير|زبالة|وسخ|حقير|غبي|متخلف)|"
        + "(?:كس|كسم|نيك|يلعن) (?:أمك|امك|اختك|أختك|مك|يمك)|"
        + "(?:nik|nique) (?:ommek|omok|mok|yemmak)|weld (?:el |l)?(?:kahba|9a7ba|kelb)"
        + ")(?![\\p{L}\\p{N}_])").replace(" ", "[\\s\\p{Zs}]+"),
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}_][\\p{L}\\p{N}\\p{M}\\p{Cf}_]*");
    private static final Pattern MARKS = Pattern.compile("[\\p{M}\\p{Cf}ـ]");
    // Formes sans accents, comparées au mot entier. Les termes ambigus restent dans PHRASES.
    private static final String FRENCH =
        "merdes?|merdiques?|emmerd(?:e|es|er|eur|eurs|euse|euses)|putains?|putes?|put1|ptn|ptain|"
        + "salopes?|salopards?|saloperies?|salauds?|conn?ards?|conn?asses?|conn?eries?|cons?|connes?|"
        + "imbeciles?|abrutie?s?|cretine?s?|debiles?|idiots?|idiotes?|bouffons?|bouffonnes?|enfoiree?s?|"
        + "encul(?:er|ee?s?|ez|ent|ons|age|eurs?)|batarde?s?|bordel|fdp|ntm|tg|vtff|bdp|"
        + "niqu(?:er|ee?s?|ez|ent|ons)|niqueurs?|niqueuses?|"
        + "branleurs?|branleuses?|branlettes?|branler|gougnafiers?|"
        + "chiasses?|chier|chieurs?|chieuses?|foutre|fumiers?|ordures?|pouffiasses?|petasses?|"
        + "grognasses?|pouffes?|garces?|raclures?|tocards?|ducons?|trouducs?|trousducs?|"
        + "taree?s?|degeneree?s?|demeurees?|vauriens?|crevards?|crevures?|fiottes?|"
        + "couilles?|couillons?|couillonnes?|burnes?|"
        + "teubs?|teuchs?|tepus?|taspes?|boloss?e?s?|baltringues?|"
        + "pedes?|tapettes?|bougnoules?|bamboulas?|youpins?|negros?|negres?";

    private static final String ENGLISH =
        "f+u+c+k+(?:s|ed|ing|in|ers?|heads?|faces?|wits?|tards?|boys?|ups?)?|fck(?:ing)?|fuk(?:ing)?|"
        + "motherf(?:uck|ck)(?:er|ers|ing|a|as)?|mofos?|stfu|gtfo|wtf|lmfao|"
        + "s+h+i+t+(?:s|y|ing|heads?|bags?|faces?|holes?|stains?)?|bullshit|horseshit|dogshit|dipshits?|"
        + "b+i+t+c+h+(?:es|y|ing)?|biatch(?:es)?|bastards?|assholes?|arseholes?|dumbasses|dumbass|"
        + "jackass(?:es)?|asshats?|asswipes?|assclowns?|douchebags?|scumbags?|"
        + "dick(?:s|heads?|wads?|faces?|weeds?)|cock(?:suckers?|heads?|wombles?)|pricks?|wankers?|"
        + "twats?|cunts?|whores?|sluts?|skanks?|dildos?|pussies|pussy|blowjobs?|handjobs?|"
        + "morons?|idiots?|imbeciles?|retarded|dumbfucks?|losers?|jerkoffs?|"
        + "fagg?ots?|fags?|nigg(?:er|a)s?|chinks?|kikes?|spics?|ragheads?|pakis?";

    private static final String ARABIC =
        "(?:يا|ال|وال)?(?:قحب[ةه]|قحاب|قحبات|شرموط[ةه]?|شراميط|شرموطات|عاهر[ةه]|عاهرات|عواهر|"
        + "خول|منيوك[ةه]?|متناك[ةه]?|متناكين|معرص[ةه]?|معرصين|عرص|اعراص|ديوث|دياث[ةه]|"
        + "زامل|زوامل|طحان[ةه]|طحانين|مخنث|قواد[ةه]?|خرا|خراء|خره|زق|زفت|"
        + "سافل[ةه]?|سفله|حقير[ةه]?|وغد|نذل[ةه]?|منحط[ةه]?|وسخ[ةه]?|قذر[ةه]?|تافه[ةه]?|احمق|اغبياء|غبي[ةه]?)|"
        + "كس(?:مك|امك|ختك|اختك|ك|ها|كم|مكم|مو|مه)?|كسم|كسمين|زب(?:ي|ك|ه|ها|كم)?|"
        + "طيز(?:ي|ك|ه|ها|كم)?|نيك(?:ك|ها|ه|مك|امك|اختك|كم)?|انيك(?:ك|مك|كم|امك|ها)?|"
        + "تنيك|تناك|يتناك|تتناك|نايك|نايكك|انقلع|انطم|تفو+|احا|كحبه|"
        + "ولدالقحبة|ولدالحرام|ابنالكلب|بزول[ةه]?|زبر(?:ي|ك|ه|ها)|منيك|منيوكين";

    private static final String ARABIZI =
        "(?:9|q|k)a(?:7|h)b(?:a|ah|eh)|(?:9|q|k)hab|(?:9|q|k)7ba|charmouta|sharmou?ta|charmota|"
        + "zebbi|zebi|zabbi|zbi|zobbi|zobb|zebek|zebbek|zebby|zeb(i|y)k|"
        + "koss?om(?:ak|ek|ok)|kosomk|kosk|nik(?:omok|ommek|mok|mouk|emek|ommok|yemmak)|"
        + "manyak|manyakah|manyouk|mnyek|mnayek|metnek|metnak|"
        + "ta7an|ta77an|zamel|zawamel|khra|5ra|khara|kharra|7mar|7ayawan|weldl9a7ba";

    private static final Pattern WORDS = Pattern.compile(
        FRENCH + "|" + ENGLISH + "|" + ARABIC + "|" + ARABIZI);

    private static final Pattern PHONE = Pattern.compile(
        "(?<![\\p{N}\\p{L}])(?:\\+|00)?(?:\\p{Nd}[ .()\\-\\u00a0]{0,3}){7,14}\\p{Nd}(?![\\p{N}\\p{L}])");
    private static final Pattern DATE = Pattern.compile("(?:[0-9]{4}[-.][0-9]{2}[-.][0-9]{2}|[0-9]{2}[-.][0-9]{2}[-.][0-9]{4})");

    private static String normalize(String text) {
        return INVISIBLE.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("");
    }

    public static boolean sharesAccount(String text) {
        String normalized = DOT.matcher(normalize(text).replace('。', '.')).replaceAll(".");
        return SOCIAL.matcher(normalized).find();
    }

    public static String mask(String text) {
        String filtered = PHRASES.matcher(text).replaceAll("****");
        java.util.regex.Matcher tokens = TOKEN.matcher(filtered);
        StringBuilder result = new StringBuilder(filtered.length());
        int start = 0;
        while (tokens.find()) {
            String key = Normalizer.normalize(tokens.group(), Normalizer.Form.NFKD)
                    .toLowerCase(java.util.Locale.ROOT);
            key = MARKS.matcher(key).replaceAll("");
            if (WORDS.matcher(key).matches()) {
                result.append(filtered, start, tokens.start()).append("****");
                start = tokens.end();
            }
        }
        return result.append(filtered, start, filtered.length()).toString();
    }

    public static boolean containsPhone(String text) {
        java.util.regex.Matcher match = PHONE.matcher(normalize(text));
        while (match.find()) {
            if (!DATE.matcher(match.group()).matches()) return true;
        }
        return false;
    }
}
