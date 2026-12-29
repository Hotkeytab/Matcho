package com.example.mymatchapp.ui.astral

import android.os.SystemClock
import androidx.compose.runtime.*
import com.example.mymatchapp.data.api.*
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

@Serializable
internal data class Journey(
    val frame: Int = -1, val revision: Long = 0, val day: Long = 0, val xp: Int = 0, val today: Int = 0,
    val crystals: Int = 0, val visits: Int = 0, val sign: Int = 0, val mode: Int = 0,
    val weeklyTasks: Int = 0, val weeklyQuiz: Int = 0, val weeklyCare: Int = 0,
    val nickname: String = "", val destination: String = "", val equipped: String = "",
    val explainSharing: Boolean = false, val petGestures: Boolean = true,
    val shareWithFriends: Boolean = false, val hatched: Boolean = false, val hidden: Boolean = false, val showPet: Boolean = false,
    val showBadge: Boolean = false, val privateLikes: Boolean = false, val intent: String = "",
    val arrival: Long = 0L, val departed: Long = -1L,
    val done: Set<String> = emptySet(), val explored: Set<String> = emptySet(),
    val weeklyPlaces: Set<String> = emptySet(), val weekly: Set<String> = emptySet(),
    val souvenirs: Set<String> = emptySet(), val owned: Set<String> = emptySet(),
    val badges: Set<String> = emptySet(),
) {
    val name get() = nickname.ifBlank { names[sign] }
}

@Serializable
internal data class Sky(val state: Journey, val level: Int, val grade: Int, val serverTime: Long,
    val prices: Map<String,Int>) {
    val progress get() = state.xp - (level - 1) * (level + 2)
    val goal get() = 2 * level + 2
}

@Serializable
internal data class AstralCommand(val op: String, val value: String, val revision: Long?)

internal val LocalSky = staticCompositionLocalOf<AstralSession?> { null }

internal class AstralSession(
    private val scope: CoroutineScope,
    private val sendCompliment: suspend (Long,String) -> Unit,
    private val execute: suspend (AstralCommand) -> Sky,
) {
    constructor(api: MatchoApi, owner: Long, scope: CoroutineScope) : this(
        scope,
        { peer, kind -> api.send("PUT","/api/astral/compliments/$peer?kind=$kind",owner=owner) },
        { command ->
            val body = api.json(AstralCommand.serializer(), command)
            ApiJson.decodeFromString<Sky>(api.send("POST","/api/astral",body,owner=owner))
        },
    )
    var sky by mutableStateOf<Sky?>(null)
        private set
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var mood by mutableStateOf("sleep")
    var gesture by mutableIntStateOf(0)
        private set
    var reading by mutableStateOf(false)
    var onPhoto by mutableStateOf(false)
    var panel by mutableStateOf(false)
    /** Pensée en attente venue d'un événement (match), consommée par la bulle de la mascotte. */
    var queued by mutableStateOf<List<Tip>>(emptyList())
    /** Dernière frappe dans une discussion (horloge [SystemClock.uptimeMillis]), jamais le texte. */
    var typedAt by mutableLongStateOf(0L)
        private set
    fun typed() { typedAt = SystemClock.uptimeMillis() }
    /** Message envoyé : la mascotte lance un avion en papier. */
    fun sent() { typedAt = 0L; react("plane") }
    /**
     * Glissement entre onglets en cours : décalage signé de la page (-1..1, positif vers l'onglet suivant),
     * 0 au repos. Elle suit la page des yeux et tangue.
     */
    var swipe by mutableFloatStateOf(0f)
    /** Bord du dernier onglet atteint en glissant : elle s'y cogne doucement (« boing »). */
    var bumps by mutableIntStateOf(0)
        private set
    fun bump() { bumps++ }
    /** Doigt maintenu sur l'écran (coordonnées racine), suivi du regard ; null sinon. */
    var finger by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    internal var fingerOrigin = androidx.compose.ui.geometry.Offset.Zero
    /** Humeur et accessoires réellement affichés par la bulle (lecture seule, pour les tests). */
    internal var shown by mutableStateOf("")
    internal var wearing by mutableStateOf<Set<String>>(emptySet())
    internal var looking by mutableFloatStateOf(Float.NaN)
    var duoPeer by mutableStateOf<Long?>(null)
    var moments by mutableStateOf(false)
    var paused = false
    private var request: Job? = null
    private var animation: Job? = null
    private var synced = 0L
    fun time() = (sky?.serverTime ?: 0L) + (SystemClock.elapsedRealtime() - synced)
    fun react(code: String) {
        animation?.cancel()
        gesture++
        mood = code
        // Les danses et petites scènes durent plus longtemps qu'une réaction (voir [moodSeconds]).
        animation = scope.launch { delay((moodSeconds(code) * 1000).toLong() + 250); mood = "" }
    }

    /** Bulle à dire tout de suite (accueil, réaction à un choix) : passe devant l'écart entre deux pensées. */
    var said by mutableStateOf<List<Tip>>(emptyList())
    fun say(tip: Tip) { said = said + tip }
    /** Accessoires portés quelques secondes (lunettes de parrain…), en plus de ceux de la météo et des saisons. */
    var extra by mutableStateOf<Set<String>>(emptySet())
        private set
    fun wear(prop: String, ms: Long) {
        extra = extra + prop
        scope.launch { delay(ms); extra = extra - prop }
    }
    /** Elle regarde vers le centre de l'écran (une carte du Matching) au lieu de regarder la personne. */
    var peeking by mutableStateOf(false)
    /** Petite pluie de cœurs demandée par une scène. */
    var heartBurst by mutableIntStateOf(0)
        private set

    /** Invitation refusée : lunettes noires et air de parrain ; acceptée : regard rêveur, une histoire s'annonce. */
    fun invitation(accepted: Boolean, name: String?) {
        val now = System.currentTimeMillis()
        if (accepted) {
            react("dream")
            heartBurst++
            say(Tip("accept:$now", name?.let { AppText.get(R.string.astral_story_with, it) }
                ?: AppText.get(R.string.astral_story), "dream", TipTarget.None, Tips.EVENT))
        } else {
            wear(Props.SHADES, 4200)
            react("boss")
            say(Tip("refuse:$now", AppText.get(R.string.astral_next), "boss", TipTarget.None, Tips.EVENT))
        }
    }

    private var kindredDay = -1L
    private var kindredCount = 0
    private val kindredSeen = mutableSetOf<Long>()
    /**
     * Profil du Matching qui te ressemble : elle se tourne vers la carte, la regarde, puis revient vers toi
     * pour le dire. Trois fois par jour au plus, jamais deux fois pour la même carte (clé de la bulle).
     */
    fun kindred(card: Long, name: String) {
        val day = System.currentTimeMillis() / 86_400_000L
        if (day != kindredDay) { kindredDay = day; kindredCount = 0 }
        if (kindredCount >= 3 || panel || mood == "sleep" || !kindredSeen.add(card)) return
        kindredCount++
        scope.launch {
            peeking = true
            react("think")
            delay(1700)
            peeking = false
            react("wow")
            say(Tip("kindred:$card", AppText.get(R.string.astral_kindred, name), "wow", TipTarget.None, Tips.EVENT))
        }
    }
    suspend fun compliment(peer: Long, kind: String) {
        sendCompliment(peer,kind)
    }
    fun suspendRequests() {
        paused = true
        request?.cancel()
        panel = false
    }
    private suspend fun call(op: String, value: String): Sky {
        return execute(AstralCommand(op,value,sky?.state?.revision))
    }
    fun act(op: String, value: String = "") {
        if (busy || paused) return
        busy = true
        error = null
        notice = null
        request = scope.launch {
            try {
                val result = call(op,value)
                synced = SystemClock.elapsedRealtime()
                sky = result
                if (op != "visit") notice = AppText.get(R.string.astral_saved)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val code = (e as? ApiException)?.code
                error = when (code) {
                    409 -> AppText.get(R.string.astral_conflict)
                    400 -> AppText.get(R.string.astral_unavailable)
                    else -> e.toUserMessage()
                }
                if (code == 409 || (op != "visit" && code == null)) {
                    try {
                        sky = call("visit","")
                        synced = SystemClock.elapsedRealtime()
                        error = AppText.get(R.string.astral_resynced)
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { error = AppText.get(R.string.astral_unknown) }
                }
            } finally { busy = false }
        }
    }
}
