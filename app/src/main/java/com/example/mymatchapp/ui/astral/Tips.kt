package com.example.mymatchapp.ui.astral

import android.content.SharedPreferences
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.InboxItem
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Où mène le toucher d'une bulle de conseil. */
internal sealed interface TipTarget {
    data class Chat(val peer: Long) : TipTarget
    /** Onglet de l'application (0 Matching, 1 Messages, 2 Amis, 3 Profil). */
    data class Tab(val index: Int) : TipTarget
    data object None : TipTarget
}

/**
 * Pensée de la mascotte. [key] identifie l'événement : une même pensée n'est jamais montrée deux fois.
 * Le texte ne contient que le prénom et la nature de l'action, jamais le contenu d'un message.
 */
internal data class Tip(val key: String, val text: String, val mood: String, val target: TipTarget, val priority: Int)

/** Réglages locaux de la mascotte, propres à l'appareil (aucun envoi au serveur). */
internal object TipSettings {
    const val FILE = "astral_ui"
    private const val TIPS = "tips_enabled"
    private const val BEDTIME = "bedtime_enabled"
    fun tips(prefs: SharedPreferences) = prefs.getBoolean(TIPS, true)
    fun bedtime(prefs: SharedPreferences) = prefs.getBoolean(BEDTIME, true)
    fun setTips(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(TIPS, on).apply()
    fun setBedtime(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(BEDTIME, on).apply()
    private const val WRITING = "writing_enabled"
    private const val SEASONS = "seasons_enabled"
    private const val WEATHER = "weather_enabled"
    /** Carnet pendant la saisie et avion en papier à l'envoi. */
    fun writing(prefs: SharedPreferences) = prefs.getBoolean(WRITING, true)
    fun setWriting(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(WRITING, on).apply()
    /** Chapeaux et petites fêtes selon le calendrier du téléphone. */
    fun seasons(prefs: SharedPreferences) = prefs.getBoolean(SEASONS, true)
    fun setSeasons(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(SEASONS, on).apply()
    /** Météo : désactivée tant que la personne ne l'a pas demandée (permission de position). */
    fun weather(prefs: SharedPreferences) = prefs.getBoolean(WEATHER, false)
    fun setWeather(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(WEATHER, on).apply()
}

internal object Tips {
    const val HOUR = 3_600_000L
    /** Délai avant de rappeler un message resté sans réponse (1 h depuis le 26/12/2026). */
    const val UNANSWERED = HOUR
    /** Au-delà, la conversation est considérée comme terminée : pas de rappel. */
    const val STALE = 7 * 24 * HOUR
    /** Un cadeau plus ancien n'est plus une nouvelle. */
    const val GIFT_FRESH = 24 * HOUR
    /** Écart minimal entre deux pensées et plafond quotidien (le coucher n'est pas compté). */
    const val GAP = 10 * 60_000L
    const val DAILY = 8
    /** Durée d'affichage d'une bulle (fermable plus tôt avec ✕). */
    const val SHOWN = 8_000L
    /** Rappel du coucher à 23 h 30, heure du téléphone. */
    const val BEDTIME_MINUTES = 23 * 60 + 30

    const val GIFT = 3
    const val MATCH = 2
    const val REPLY = 1
    const val BED = 4
    /** Réaction à un choix de la personne (invitation, profil qui lui ressemble) : dite tout de suite. */
    const val EVENT = 5
    /** Salut à l'ouverture de l'application. */
    const val WELCOME = 6
    /** Horoscope du jour et idées : les moins prioritaires. */
    const val HORO = 1
    const val IDEA = 0
    /** Bulles hors plafond quotidien et hors écart : coucher, accueil, réactions aux choix. */
    fun uncounted(priority: Int) = priority == BED || priority == WELCOME || priority == EVENT

    /** De minuit à 6 h : la mascotte dort et ne dit rien. */
    fun night(hour: Int) = hour < 6
    fun bedtime(hour: Int, minute: Int) = hour * 60 + minute >= BEDTIME_MINUTES

    private fun gift(id: String) = AppText.get(when (id) {
        "rose" -> R.string.tip_gift_rose
        "star" -> R.string.tip_gift_star
        "kiss" -> R.string.tip_gift_kiss
        "fire" -> R.string.tip_gift_fire
        "heart" -> R.string.tip_gift_heart
        "diamond" -> R.string.tip_gift_diamond
        "crown" -> R.string.tip_gift_crown
        "rocket" -> R.string.tip_gift_rocket
        else -> R.string.tip_gift_other
    })

    /** Cadeaux reçus non encore vus et messages restés sans réponse. */
    fun fromInbox(inbox: List<InboxItem>, me: Long, now: Long, openPeer: Long?): List<Tip> = inbox.mapNotNull { item ->
        val last = item.last ?: return@mapNotNull null
        if (item.muted || item.peer == openPeer) return@mapNotNull null
        if (last.sender != item.peer || last.recipient != me || last.kind == DirectMessage.WITHDRAWN) return@mapNotNull null
        val name = item.card?.username?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val age = now - (parseInstant(last.sentAt) ?: return@mapNotNull null)
        when {
            last.kind == DirectMessage.GIFT && last.readAt == null && item.unread > 0 && age in 0..GIFT_FRESH ->
                Tip("gift:${last.id}", AppText.get(R.string.tip_gift_received, name, gift(last.body)), "mail", TipTarget.Chat(item.peer), GIFT)
            age in UNANSWERED..STALE ->
                Tip("reply:${last.id}", AppText.get(R.string.tip_reply, name), "think", TipTarget.Chat(item.peer), REPLY)
            else -> null
        }
    }

    fun match(peer: Long, name: String) =
        Tip("match:$peer", AppText.get(R.string.tip_match, name), "match", TipTarget.Chat(peer), MATCH)

    /**
     * Salut à l'ouverture après une absence : le matin « bien dormi ? », le soir si c'est la première
     * ouverture du jour « j'espère que ta journée s'est bien passée », sinon un simple salut.
     */
    fun welcome(name: String, hour: Int, firstToday: Boolean, now: Long): Tip {
        val (named, anonymous) = when {
            firstToday && hour in 5..11 -> R.string.tip_welcome_morning to R.string.tip_welcome_morning_anon
            firstToday && hour >= 18 -> R.string.tip_welcome_evening to R.string.tip_welcome_evening_anon
            firstToday -> R.string.tip_welcome_day to R.string.tip_welcome_day_anon
            else -> R.string.tip_welcome_again to R.string.tip_welcome_again_anon
        }
        val text = if (name.isNotBlank()) AppText.get(named, name) else AppText.get(anonymous)
        return Tip("welcome:$now", text, "hello", TipTarget.None, WELCOME)
    }

    /**
     * Idées tirées de l'état réel du compte, une fois par jour chacune : bio vide, pas de photo,
     * amis en ligne, petit cadeau à un ami avec qui on discute.
     */
    fun ideas(date: Long, bioMissing: Boolean, photoMissing: Boolean, online: List<String>,
              gift: Pair<Long, String>?): List<Tip> = buildList {
        if (photoMissing) add(Tip("idea:photo:$date", AppText.get(R.string.tip_idea_photo), "like", TipTarget.Tab(3), IDEA))
        if (bioMissing) add(Tip("idea:bio:$date", AppText.get(R.string.tip_idea_bio), "think", TipTarget.Tab(3), IDEA))
        when (online.size) {
            0 -> Unit
            1 -> add(Tip("idea:online:$date", AppText.get(R.string.tip_idea_online_one, online[0]), "like", TipTarget.Tab(2), IDEA))
            else -> add(Tip("idea:online:$date", AppText.plural(R.plurals.tip_idea_online_many, online.size, online.size), "like", TipTarget.Tab(2), IDEA))
        }
        gift?.let { (peer, name) ->
            add(Tip("idea:gift:$date", AppText.get(R.string.tip_idea_gift, name), "love", TipTarget.Chat(peer), IDEA))
        }
    }

    fun bed(day: Long) = Tip("bed:$day", AppText.get(R.string.tip_bed), "think", TipTarget.None, BED)

    /** Pensée la plus importante encore inédite, dans le respect de l'écart et du plafond du jour. */
    fun pick(candidates: List<Tip>, seen: Set<String>, lastShown: Long, today: Int, now: Long): Tip? {
        val fresh = candidates.filter { it.key !in seen }.sortedByDescending { it.priority }
        fresh.firstOrNull { it.priority == BED }?.let { return it }
        if (today >= DAILY || now - lastShown < GAP) return null
        return fresh.firstOrNull()
    }
}

/** Mémoire locale des pensées (par compte) : clés déjà montrées, dernier affichage, compte du jour. */
internal class TipLog(private val prefs: SharedPreferences, owner: Long) {
    private val keys = "tips_seen_$owner"
    private val last = "tips_last_$owner"
    private val count = "tips_count_$owner"
    private val day = "tips_day_$owner"
    private val ordered: List<String> get() = prefs.getString(keys, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
    val seen: Set<String> get() = ordered.toSet()
    val lastShown: Long get() = prefs.getLong(last, 0L)
    fun today(date: Long) = if (prefs.getLong(day, -1L) == date) prefs.getInt(count, 0) else 0
    fun record(tip: Tip, now: Long, date: Long) {
        // On garde les 200 clés les plus récentes : assez pour ne jamais répéter un événement récent.
        val next = (ordered.filter { it != tip.key }.takeLast(199) + tip.key).joinToString("\n")
        val counted = !Tips.uncounted(tip.priority)
        prefs.edit().putString(keys, next)
            .putLong(last, if (counted) now else lastShown)
            .putLong(day, date)
            .putInt(count, today(date) + if (counted) 1 else 0)
            .apply()
    }
}
