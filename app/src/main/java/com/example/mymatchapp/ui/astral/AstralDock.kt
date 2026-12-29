package com.example.mymatchapp.ui.astral

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.mymatchapp.MatchoApplication
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.material.icons.rounded.Close
import kotlinx.coroutines.flow.first
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import com.example.mymatchapp.data.social.InboxItem
import java.util.Calendar
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

@Composable
internal fun rememberSky(owner: Long, paused: Boolean): AstralSession {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = remember(owner) { AstralSession((context.applicationContext as MatchoApplication).api,owner,scope) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(session, lifecycle) {
        val prefs = context.getSharedPreferences(TipSettings.FILE, 0)
        fun sync() {
            session.moments = prefs.getBoolean("moments", true) &&
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> sync() }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ -> sync() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        lifecycle.addObserver(observer)
        sync()
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            lifecycle.removeObserver(observer)
            session.suspendRequests()
        }
    }
    LaunchedEffect(session,paused,lifecycle) {
        if (paused) {
            session.suspendRequests()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            session.paused = false
            try {
                session.act("visit")
                while (true) {
                    delay(60000)
                    val s = session.sky
                    if (s == null || session.time()/86400000L != s.state.day) session.act("visit")
                }
            } finally { session.paused = true }
        }
    }
    return session
}

/**
 * Mascotte flottante façon bulle de discussion : on la déplace, elle se range contre le bord le plus
 * proche et réagit à la vie de l'application (saute de joie à l'arrivée d'un message, relance tant que
 * des messages attendent, devient pensive puis s'endort quand rien ne se passe). Toucher la fait réagir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AstralDock(
    session: AstralSession, owner: Long, unread: Int, screen: Int,
    inbox: List<InboxItem> = emptyList(), openPeer: Long? = null, onTip: (TipTarget) -> Unit = {},
    /** Amis en ligne (réaction à l'arrivée sur l'onglet Amis). */
    friendsOnline: Int = 0,
    /** Prénom affiché dans le salut d'accueil. */
    name: String = "",
    /** Idées tirées de l'état du compte (voir [Tips.ideas]), proposées entre deux pensées. */
    ideas: List<Tip> = emptyList(),
    /** Entrée par la porte et salut au retour après une absence (désactivable pour les tests). */
    welcome: Boolean = true,
    clock: () -> Calendar = { Calendar.getInstance() },
    forecast: (suspend () -> WeatherReading?)? = null,
) {
    val state = session.sky?.state
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(TipSettings.FILE, 0) }
    val log = remember(owner) { TipLog(prefs, owner) }
    val reduced = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Ambiance : chapeau de saison (calendrier), météo (MET Norway, si demandée) et petites scènes.
    var weather by remember { mutableStateOf<Weather?>(null) }
    var hat by remember { mutableStateOf<String?>(null) }
    var party by remember { mutableStateOf<Effect?>(null) }
    var rainbow by remember { mutableStateOf(false) }
    var writingOn by remember { mutableStateOf(true) }
    val source = remember {
        val api = (context.applicationContext as? com.example.mymatchapp.MatchoApplication)?.api
        WeatherSource(prefs, server = api?.let { { lat, lon -> WeatherSource.fromServer(it.weather(lat, lon)) } })
    }
    LaunchedEffect(session.panel, lifecycle) {
        // Réglages relus à la fermeture de « Mon compagnon ».
        if (session.panel) return@LaunchedEffect
        writingOn = TipSettings.writing(prefs)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = clock()
                val month = now.get(Calendar.MONTH) + 1
                val day = now.get(Calendar.DAY_OF_MONTH)
                val seasons = TipSettings.seasons(prefs)
                hat = if (seasons) Ambience.seasonHat(month, day) else null
                party = if (seasons) Ambience.seasonEffect(month, day) else null
                val reading = if (!TipSettings.weather(prefs)) null else runCatching {
                    forecast?.invoke() ?: WeatherSource.locate(context)?.let { source.current(it.latitude, it.longitude, now.timeInMillis) }
                }.getOrNull()
                val wet = reading?.previous == Weather.Rain || reading?.previous == Weather.Storm
                val dry = reading?.weather == Weather.Sun || reading?.weather == Weather.Clear
                // Arc-en-ciel : la pluie vient de s'arrêter, une seule fois par jour.
                val today = now.get(Calendar.YEAR) * 1000L + now.get(Calendar.DAY_OF_YEAR)
                val stopped = weather in listOf(Weather.Rain, Weather.Storm) && dry ||
                    wet && dry && now.timeInMillis - reading!!.fetchedAt < 2 * WeatherSource.HOUR
                if (stopped && prefs.getLong("rainbow_day", -1L) != today) {
                    prefs.edit().putLong("rainbow_day", today).apply()
                    rainbow = true
                }
                weather = reading?.weather
                delay(20 * 60_000L)
            }
        }
    }
    LaunchedEffect(state?.day, state?.hidden) {
        if (state == null || state.hidden) return@LaunchedEffect
        if (session.mood == "sleep") {
            delay(1000)
            if (session.mood == "sleep") session.react("wake")
        }
    }
    var previous by remember { mutableIntStateOf(screen) }
    var dragging by remember { mutableStateOf(false) }
    var waiting by remember { mutableIntStateOf(unread) }
    LaunchedEffect(unread) {
        // Nouveau message non lu, y compris après une reprise sans événement temps réel.
        if (unread > waiting) session.react("mail")
        waiting = unread
    }
    var idle by remember { mutableStateOf("") }
    // Dernier contact (toucher, déplacement, espace ouvert, changement d'écran) : elle ne dort, même la nuit,
    // qu'après 5 min sans contact, et se réveille dès qu'on la touche ou qu'on change d'écran (choix du 26/12/2026).
    var rested by remember { mutableStateOf(false) }
    var asleep by remember { mutableStateOf(false) }
    // Contacts réels du doigt sur la mascotte (les réactions automatiques ne comptent pas).
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched, screen, dragging, session.panel) {
        rested = false
        if (asleep) {
            asleep = false
            session.react("wake")
        }
        if (dragging || session.panel) return@LaunchedEffect
        delay(IDLE_SLEEP_MS)
        rested = true
    }
    LaunchedEffect(session.gesture, screen, unread > 0, dragging, session.panel) {
        idle = ""
        if (dragging || session.panel) return@LaunchedEffect
        if (unread > 0) {
            delay(25000)
            session.react("mail")
        } else {
            // Sans contact : rêverie vers 2 min, endormie après 5 min (choix du 26/12/2026).
            delay(IDLE_THINK_MS)
            idle = "think"
            delay(8000)
            idle = ""
            delay(IDLE_SLEEP_MS - IDLE_THINK_MS - 8000)
            idle = "sleep"
        }
    }
    // Pensées : messages sans réponse, cadeaux, matchs et rappel du coucher, selon l'horloge du téléphone.
    var tip by remember { mutableStateOf<Tip?>(null) }
    val currentIdeas by rememberUpdatedState(ideas)
    // Fermeture par ✕ ou fin d'affichage : la bulle éclate en petits nuages de rêve.
    var popping by remember { mutableStateOf(false) }
    var bursts by remember { mutableIntStateOf(0) }
    LaunchedEffect(tip) { if (tip == null && popping) { bursts++; popping = false } }
    // Point de départ de l'horoscope : affichage de la mascotte, puis accueil s'il a lieu.
    var welcomedAt by remember { mutableIntStateOf(0) }
    var horoReady by remember { mutableStateOf(false) }
    LaunchedEffect(welcomedAt) { horoReady = false; delay(60_000); horoReady = true }
    // Bulles dites tout de suite (accueil, réaction à un choix) : pas d'écart, pas de plafond quotidien.
    LaunchedEffect(session.said) {
        val next = session.said.firstOrNull() ?: return@LaunchedEffect
        session.said = session.said.drop(1)
        if (session.panel) return@LaunchedEffect
        if (next.key in log.seen) return@LaunchedEffect
        val now = clock()
        log.record(next, now.timeInMillis, now.get(Calendar.YEAR) * 1000L + now.get(Calendar.DAY_OF_YEAR))
        tip = next
    }
    val typing = WindowInsets.isImeVisible
    val conversations by rememberUpdatedState(inbox)
    val open by rememberUpdatedState(openPeer)
    val keyboard by rememberUpdatedState(typing)
    LaunchedEffect(owner, state == null || state.hidden) {
        if (state == null || state.hidden) return@LaunchedEffect
        while (true) {
            val now = clock()
            val hour = now.get(Calendar.HOUR_OF_DAY)
            val minute = now.get(Calendar.MINUTE)
            val date = now.get(Calendar.YEAR) * 1000L + now.get(Calendar.DAY_OF_YEAR)
            val time = now.timeInMillis
            // De minuit à 6 h, et dès le rappel du coucher affiché jusqu'à minuit : endormie après 5 min sans contact.
            val bedtime = Tips.night(hour) || (Tips.bedtime(hour, minute) && Tips.bed(date).key in log.seen)
            asleep = bedtime && rested
            val quiet = asleep || tip != null || dragging || session.panel || session.onPhoto || session.reading || keyboard
            if (!quiet) {
                val tips = TipSettings.tips(prefs)
                val candidates = buildList {
                    if (TipSettings.bedtime(prefs) && Tips.bedtime(hour, minute)) add(Tips.bed(date))
                    if (tips) {
                        addAll(Tips.fromInbox(conversations, owner, time, open))
                        addAll(session.queued.filter { (it.target as? TipTarget.Chat)?.peer != open })
                        weather?.let { Ambience.tip(it, date) }?.let(::add)
                        // Horoscope du jour une minute après l'apparition ou l'accueil au plus tôt, puis les idées.
                        if (horoReady) session.sky?.state?.let { add(Horoscope.tip(it.sign, date)) }
                        addAll(currentIdeas)
                    }
                }
                val next = Tips.pick(candidates, log.seen, log.lastShown, log.today(date), time)
                if (next != null) {
                    log.record(next, time, date)
                    tip = next
                    session.react(next.mood)
                }
            }
            val seen = log.seen
            if (session.queued.any { it.key in seen } || !TipSettings.tips(prefs) && session.queued.isNotEmpty()) {
                session.queued = session.queued.filterNot { it.key in seen || !TipSettings.tips(prefs) }
            }
            val shown = tip
            if (shown != null) {
                delay(Tips.SHOWN)
                if (tip == shown) { popping = true; tip = null }
                delay(400)
            } else delay(5000)
        }
    }
    LaunchedEffect(typing, session.panel) { if (typing || session.panel) tip = null }
    // Petites scènes de temps en temps : météo, fête du jour, arc-en-ciel après la pluie.
    var effect by remember { mutableStateOf<Effect?>(null) }
    var play by remember { mutableIntStateOf(0) }
    var scene by remember { mutableStateOf("") }
    LaunchedEffect(weather, party, rainbow, asleep, reduced) {
        effect = null
        scene = ""
        if (asleep) return@LaunchedEffect
        delay(3000)
        var roll = 0
        while (true) {
            val (mood, next) = when {
                rainbow -> { rainbow = false; "love" to Effect.Rainbow }
                weather != null && (party == null || roll % 2 == 0) -> Ambience.episode(weather!!, roll)
                party != null -> "love" to party
                else -> return@LaunchedEffect
            }
            scene = mood
            effect = if (reduced) null else next
            play++
            delay(6500)
            scene = ""
            effect = null
            roll++
            delay((4 + roll % 4) * 60_000L)
        }
    }
    // Écrire : carnet ouvert tant que la frappe continue (jamais le texte lui-même).
    var writing by remember { mutableStateOf(false) }
    LaunchedEffect(session.typedAt, writingOn) {
        writing = false
        if (session.typedAt == 0L || !writingOn) return@LaunchedEffect
        writing = true
        delay(1600)
        writing = false
    }
    // Chatouilles, caresse et cœurs.
    val rub = remember { Rub() }
    var tickling by remember { mutableStateOf(false) }
    var giggle by remember { mutableStateOf(false) }
    var petting by remember { mutableStateOf(false) }
    var hearts by remember { mutableIntStateOf(0) }
    LaunchedEffect(tickling) {
        giggle = false
        if (tickling) { delay(2500); giggle = true }
    }
    fun cheer() {
        scope.launch {
            session.react("pant")
            delay(1700)
            session.react("love")
            hearts++
        }
    }
    fun endPet() {
        if (!petting) return
        petting = false
        session.react("love")
        hearts++
    }
    LaunchedEffect(petting) {
        if (!petting) return@LaunchedEffect
        // Ronron : de légères vibrations régulières, six secondes au plus.
        repeat(14) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            delay(420)
        }
        endPet()
    }
    fun tickle() {
        scope.launch {
            tickling = true
            delay(2800)
            tickling = false
            cheer()
        }
    }
    // Accueil : après au moins 30 min d'absence (ou au lancement), une porte s'ouvre au bord de l'écran,
    // elle en sort et salue. Le matin et le soir, le salut change à la première ouverture du jour.
    val entrance = remember { Animatable(1f) }
    var entering by remember { mutableIntStateOf(0) }
    var firstToday by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle, owner) {
        val seenKey = "seen_at_$owner"
        val dueKey = "welcome_due_$owner"
        val firstKey = "welcome_first_$owner"
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            val now = System.currentTimeMillis()
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (welcome && now - prefs.getLong(seenKey, 0L) >= WELCOME_AWAY_MS) {
                        // Accueil dû, noté dans les préférences : si la mascotte est recomposée (chargement,
                        // changement de compte), la nouvelle instance le joue ; un second ON_START ne le rejoue pas.
                        val today = clock().let { it.get(Calendar.YEAR) * 1000L + it.get(Calendar.DAY_OF_YEAR) }
                        val dayKey = "open_day_$owner"
                        prefs.edit().putBoolean(firstKey, prefs.getLong(dayKey, -1L) != today)
                            .putLong(dayKey, today).putLong(dueKey, now).putLong(seenKey, now).apply()
                    }
                    val due = prefs.getLong(dueKey, 0L)
                    if (welcome && due > 0 && now - due < WELCOME_DUE_MS) {
                        firstToday = prefs.getBoolean(firstKey, false)
                        entering++
                    }
                }
                Lifecycle.Event.ON_STOP -> prefs.edit().putLong(seenKey, now).apply()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            prefs.edit().putLong(seenKey, System.currentTimeMillis()).apply()
        }
    }
    LaunchedEffect(entering) {
        if (entering == 0) return@LaunchedEffect
        snapshotFlow { session.sky }.first { it != null }
        val now = clock()
        welcomedAt++
        if (!reduced) {
            entrance.snapTo(0f)
            launch { delay(700); session.react("hello") }
            entrance.animateTo(1f, tween(WELCOME_DOOR_MS, easing = androidx.compose.animation.core.LinearEasing))
        } else session.react("hello")
        prefs.edit().remove("welcome_due_$owner").apply()
        session.say(Tips.welcome(name, now.get(Calendar.HOUR_OF_DAY), firstToday, now.timeInMillis))
    }
    // Danses de temps en temps quand rien ne se passe (sans bulle ni geste en cours).
    LaunchedEffect(asleep, session.panel) {
        if (asleep || session.panel) return@LaunchedEffect
        while (true) {
            delay(kotlin.random.Random.nextLong(70_000, 140_000))
            if (session.mood.isBlank() && tip == null && !dragging && !tickling && !petting && !writing &&
                session.finger == null) {
                val personality = when (state?.sign) {
                    0, 4, 8 -> "boogie"
                    1, 5, 9 -> "boss"
                    2, 6, 10 -> "giggle"
                    else -> "dream"
                }
                session.react(if (session.canPlay) listOf("dance", "sneeze", personality).random()
                    else if (kotlin.random.Random.nextBoolean()) "dance" else "boogie")
            }
        }
    }
    LaunchedEffect(session.heartBurst) { if (session.heartBurst > 0) hearts++ }
    // Changement d'écran : petit saut à l'arrivée et une animation tirée au sort (jamais deux fois la même
    // d'affilée). Messages avec des non lus, Amis avec quelqu'un en ligne : réaction dédiée, 3 min d'écart.
    // Changements très rapides (4 en 3 s) : tournis. Rien pendant une caresse, un déplacement ou le sommeil.
    val hop = remember { Animatable(0f) }
    val squash = remember { Animatable(0f) }
    var dizzyFx by remember { mutableIntStateOf(0) }
    val changes = remember { ArrayDeque<Long>() }
    var lastPick by remember { mutableStateOf("") }
    val noticed = remember { mutableMapOf<Int, Long>() }
    LaunchedEffect(screen) {
        if (previous == screen) return@LaunchedEffect
        hop.snapTo(0f) // un saut interrompu par un nouveau changement ne reste pas en l'air
        val forward = screen > previous
        previous = screen
        if (session.panel || session.mood == "sleep" || asleep || dragging || tickling || petting) return@LaunchedEffect
        val now = android.os.SystemClock.uptimeMillis()
        changes.addLast(now)
        while (changes.isNotEmpty() && now - changes.first() > 3000) changes.removeFirst()
        if (changes.size >= 4) {
            changes.clear()
            session.react("dizzy")
            dizzyFx++
            return@LaunchedEffect
        }
        fun due(tab: Int) = noticed[tab]?.let { now - it > 180_000 } ?: true
        val special = when {
            screen == SCREEN_MESSAGES && unread > 0 && due(screen) -> "mail"
            screen == SCREEN_FRIENDS && friendsOnline > 0 && due(screen) -> "like"
            else -> null
        }
        if (special != null) noticed[screen] = now
        val mood = special ?: TRANSITION_MOODS.map { if (it == "run") (if (forward) "right" else "left") else it }
            .filter { it != lastPick }.random()
        lastPick = mood
        session.react(mood)
        if (mood == "love" || special == "mail") hearts++
        if (!reduced) {
            hop.snapTo(0f)
            hop.animateTo(1f, tween(130))
            hop.animateTo(0f, spring(.38f, 520f))
        }
    }
    // Bord du dernier onglet : elle s'écrase un peu puis reprend sa forme.
    LaunchedEffect(session.bumps) {
        squash.snapTo(0f)
        if (session.bumps == 0 || reduced || dragging) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        squash.snapTo(0f)
        squash.animateTo(1f, tween(90))
        squash.animateTo(0f, spring(.3f, 600f))
    }
    // Pendant le glissement entre onglets, elle penche à l'opposé de la poussée puis se redresse en balancier.
    val lean by animateFloatAsState(if (reduced || dragging) 0f else session.swipe.coerceIn(-1f, 1f),
        spring(.32f, 260f), label = "Tangage")
    var px by rememberSaveable(owner) { mutableFloatStateOf(1f) }
    var py by rememberSaveable(owner) { mutableFloatStateOf(.68f) }
    // Regard qui suit un doigt maintenu sur l'écran.
    val density = LocalDensity.current
    var center by remember { mutableStateOf(Offset.Unspecified) }
    val finger = session.finger
    // Direction du doigt sur les deux axes : elle tourne le corps, la tête et les yeux vers lui,
    // partout autour d'elle (gauche, droite, au-dessus, en dessous).
    val reachPx = with(density) { 110.dp.toPx() }
    val target = finger?.takeIf { center.isSpecified && (it - center).getDistance() > with(density) { 40.dp.toPx() } }
        ?.let { Offset(((it.x - center.x) / reachPx).coerceIn(-1f, 1f), ((it.y - center.y) / reachPx).coerceIn(-1f, 1f)) }
    // Glissement entre onglets : elle regarde la page qui arrive.
    val swiping = kotlin.math.abs(session.swipe) > .02f && !dragging
    // Carte du Matching qui ressemble : elle tourne la tête vers le centre de l'écran.
    val peek = if (session.peeking) (if (px > .5f) -1f else 1f) else null
    val look by animateFloatAsState(target?.x ?: peek ?: if (swiping) (session.swipe * 1.6f).coerceIn(-1f, 1f) else 0f,
        spring(.7f, 220f), label = "Regard")
    val lookUp by animateFloatAsState(target?.y ?: 0f, spring(.7f, 220f), label = "Regard vertical")
    // Au repos elle est tournée de 18° ; en suivant un doigt, ce décalage s'annule pour un regard symétrique.
    val attention by animateFloatAsState(if (target != null || swiping || peek != null) 1f else 0f, spring(.8f, 200f), label = "Attention")
    val gaze = if (target != null || swiping || peek != null || attention > .02f) look else Float.NaN
    val props = remember(weather, hat, session.extra) { Ambience.props(weather, hat) + session.extra }
    if (state != null && !state.hidden && !session.panel && !session.onPhoto &&
        (openPeer == null || session.duoPeer != openPeer)) {
        val diameter = 60.dp
        // `reading` n'est plus activé par les gestes (25/12/2026) : elle reste opaque quand on touche l'écran.
        val opacity = animateFloatAsState(if (session.reading && !dragging && session.mood.isBlank()) .35f else 1f,
            label = "Lecture")
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .padding(start=14.dp,end=14.dp,top=64.dp,bottom=96.dp)) {
            val w = with(density) { (maxWidth - diameter).toPx().coerceAtLeast(1f) }
            val h = with(density) { (maxHeight - diameter).toPx().coerceAtLeast(1f) }
            val x by animateFloatAsState(px, if (dragging) snap() else spring(.62f, 380f), label = "Bord")
            val label = if (unread > 0) AppText.plural(R.plurals.companion_unread, unread, unread)
                else AppText.get(R.string.companion_mine)
            // Effets autour de la mascotte, sans capter les touchers : arc-en-ciel et soleil derrière elle,
            // pluie, neige et cœurs devant.
            val fx = 150.dp
            val behind = effect == Effect.Rainbow || effect == Effect.Sun
            if (behind) Box(Modifier.offset {
                val pad = (fx.roundToPx() - diameter.roundToPx()) / 2
                IntOffset((x * w).roundToInt() - pad, (py * h).roundToInt() - pad)
            }.requiredSize(fx).clearAndSetSemantics { }) { AmbientEffect(effect, play, Modifier.matchParentSize()) }
            // Porte d'accueil derrière la mascotte, le temps qu'elle en sorte.
            if (entrance.value < 1f) WelcomeDoor(entrance.value, Modifier.offset {
                val door = IntOffset(78.dp.roundToPx(), 100.dp.roundToPx())
                IntOffset((x * w).roundToInt() + (diameter.roundToPx() - door.x) / 2,
                    (py * h).roundToInt() + diameter.roundToPx() + 14.dp.roundToPx() - door.y)
            }.requiredSize(78.dp, 100.dp).clearAndSetSemantics { })
            Box(Modifier.offset { IntOffset((x*w).roundToInt(),(py*h).roundToInt()) }
                .size(diameter)
                .onGloballyPositioned { center = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }
                .pointerInput(Unit) {
                    // Fin de la caresse quand le doigt se lève.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        touched++
                        do { val event = awaitPointerEvent() } while (event.changes.any { it.pressed })
                        endPet()
                    }
                }
                .pointerInput(w,h) {
                    var startX = 0f
                    var startY = 0f
                    val near = 64.dp.toPx()
                    var started = 0L
                    var distance = 0f
                    fun release() {
                        when {
                            tickling -> { tickling = false; cheer() }
                            petting -> endPet()
                            dragging -> { px = if (px < .5f) 0f else 1f; dragging = false; session.react(if (session.canPlay && distance > 180.dp.toPx() &&
                                android.os.SystemClock.uptimeMillis() - started < 450) "dizzy" else "land") }
                        }
                        dragging = false
                    }
                    detectDragGestures(
                        onDragStart = { started = android.os.SystemClock.uptimeMillis(); distance = 0f; startX = px; startY = py; rub.reset(); dragging = !petting },
                        onDragEnd = { release() },
                        onDragCancel = { release() }
                    ) { event, drag: Offset ->
                        event.consume()
                        distance += drag.getDistance()
                        val turned = rub.move(drag.x, drag.y, event.uptimeMillis)
                        if (petting) return@detectDragGestures
                        if (rub.tickling) {
                            val far = kotlin.math.abs((px - startX) * w) + kotlin.math.abs((py - startY) * h) > near
                            if (far && !tickling) rub.reset() else {
                                if (!tickling) { tickling = true; dragging = false; px = startX; py = startY }
                                if (turned) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                return@detectDragGestures
                            }
                        }
                        px = (px + drag.x/w).coerceIn(0f,1f)
                        py = (py + drag.y/h).coerceIn(0f,1f)
                    }
                }.semantics(mergeDescendants = true) {
                    contentDescription = label
                    if (asleep) stateDescription = AppText.get(R.string.companion_asleep)
                    customActions = listOf(CustomAccessibilityAction(AppText.get(R.string.companion_tickle)) { touched++; tickle(); true })
                }) {
                Box(Modifier.fillMaxSize().combinedClickable(onClickLabel = AppText.get(R.string.companion_react), onLongClickLabel = AppText.get(R.string.companion_pet),
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        petting = true
                    }) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    session.react(if (unread > 0) "mail" else "like")
                }) {
                    val mood = when {
                            dragging -> "drag"
                            tickling -> if (giggle) "giggle" else "tickle"
                            petting -> "purr"
                            session.mood.isNotBlank() -> session.mood
                            writing -> "write"
                            scene.isNotBlank() -> scene
                            asleep -> "sleep"
                            else -> idle
                        }
                    SideEffect { session.shown = mood; session.wearing = props; session.looking = gaze }
                    Familiar(state.sign,Modifier.requiredSize(88.dp).graphicsLayer {
                            // Sortie de la porte : invisible tant qu'elle s'ouvre, puis elle avance et grandit.
                            val out = ((entrance.value - .22f) / .2f).coerceIn(0f, 1f)
                            alpha = opacity.value * out
                            // Tangage, saut d'arrivée et « boing », pivot aux pieds.
                            transformOrigin = TransformOrigin(.5f, 1f)
                            rotationZ = lean * 14f
                            translationY = -hop.value * 14.dp.toPx() - 10.dp.toPx() * kotlin.math.sin(out * kotlin.math.PI.toFloat())
                            scaleX = (1f + .18f * squash.value) * (.55f + .45f * out)
                            scaleY = (1f - .16f * squash.value) * (.55f + .45f * out)
                        },
                        mood = mood, gesture = session.gesture, props = props, gaze = gaze, pitch = lookUp,
                        angle = if (gaze.isNaN()) 0f else gaze * 38f - 18f * attention)
                }
                if (unread > 0) Badge(Modifier.align(if (px > .5f) Alignment.TopStart else Alignment.TopEnd)
                    .offset(y = (-4).dp).clearAndSetSemantics { }) {
                    Text(if (unread > 9) "9+" else unread.toString())
                }
            }
            Box(Modifier.offset {
                val pad = (fx.roundToPx() - diameter.roundToPx()) / 2
                IntOffset((x * w).roundToInt() - pad, (py * h).roundToInt() - pad)
            }.requiredSize(fx).clearAndSetSemantics { }) {
                if (!behind) AmbientEffect(effect, play, Modifier.matchParentSize())
                if (!reduced) AmbientEffect(if (hearts > 0) Effect.Hearts else null, hearts, Modifier.matchParentSize())
                if (!reduced) AmbientEffect(if (dizzyFx > 0) Effect.Dizzy else null, dizzyFx, Modifier.matchParentSize())
            }
            val gap = with(density) { 6.dp.roundToPx() }
            val side = with(density) { diameter.roundToPx() }
            val above = py * h > with(density) { 96.dp.toPx() }
            val right = px > .5f
            var last by remember { mutableStateOf<Tip?>(null) }
            if (tip != null) last = tip
            Box(Modifier.layout { measurable, constraints ->
                val bubble = measurable.measure(Constraints(maxWidth = minOf(constraints.maxWidth, 248.dp.roundToPx())))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val mx = (x * w).roundToInt()
                    val my = (py * h).roundToInt()
                    val bx = if (right) mx + side - bubble.width else mx
                    val by = if (above) my - bubble.height - gap else my + side + gap
                    bubble.place(bx.coerceIn(0, (constraints.maxWidth - bubble.width).coerceAtLeast(0)),
                        by.coerceIn(0, (constraints.maxHeight - bubble.height).coerceAtLeast(0)))
                }
            }) {
                val origin = TransformOrigin(if (right) .9f else .1f, if (above) 1f else 0f)
                var bubbleSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
                Box {
                    AnimatedVisibility(tip != null, Modifier.onSizeChanged { if (it.width > 0) bubbleSize = it },
                        enter = if (reduced) EnterTransition.None else fadeIn() + scaleIn(spring(.55f, 420f), .4f, origin),
                        // Éclat : la bulle gonfle un instant et disparaît, les nuages prennent le relais.
                        exit = if (reduced) ExitTransition.None else if (popping || bursts > 0 && tip == null)
                            fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 1.12f, transformOrigin = origin)
                            else fadeOut() + scaleOut(targetScale = .7f, transformOrigin = origin)) {
                        last?.let { shown ->
                            SpeechBubble(shown, right, above,
                                onOpen = { tip = null; onTip(shown.target) },
                                onClose = { popping = true; tip = null },
                                onDismiss = { tip = null })
                        }
                    }
                    if (!reduced && bursts > 0 && bubbleSize.width > 0) {
                        val size = with(density) { androidx.compose.ui.unit.DpSize(bubbleSize.width.toDp(), bubbleSize.height.toDp()) }
                        DreamBurst(bursts, Modifier.requiredSize(size).clearAndSetSemantics { })
                    }
                }
            }
        }
    }
    if (session.panel) AstralPanel(session)
}

/**
 * Bulle de discussion de la mascotte : une pointe vers elle, le texte et un ✕ pour la fermer.
 * Toucher la bulle ouvre la cible (discussion, onglet), balayer l'écarte.
 */
@Composable
private fun SpeechBubble(tip: Tip, right: Boolean, above: Boolean, onOpen: () -> Unit, onClose: () -> Unit,
                         onDismiss: () -> Unit) {
    var dx by remember(tip.key) { mutableFloatStateOf(0f) }
    val limit = with(LocalDensity.current) { 56.dp.toPx() }
    val colors = MaterialTheme.colorScheme
    val tail: @Composable () -> Unit = {
        // Pointe en losange, alignée sur la tête de la mascotte (~30 dp du bord).
        Box(Modifier.padding(start = if (right) 0.dp else 24.dp, end = if (right) 24.dp else 0.dp)
            .offset(y = if (above) (-8).dp else 8.dp).size(14.dp)
            .graphicsLayer { rotationZ = 45f }
            .background(colors.secondaryContainer, RoundedCornerShape(3.dp)))
    }
    Column(Modifier.graphicsLayer {
            translationX = dx
            alpha = 1f - (kotlin.math.abs(dx) / (limit * 2)).coerceIn(0f, .7f)
        }.pointerInput(tip.key) {
            detectHorizontalDragGestures(
                onDragEnd = { if (kotlin.math.abs(dx) > limit) onDismiss() else dx = 0f },
                onDragCancel = { dx = 0f }
            ) { change, amount -> change.consume(); dx += amount }
        }.semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            customActions = listOf(CustomAccessibilityAction(AppText.get(R.string.bubble_close)) { onClose(); true })
        },
        horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
        if (!above) tail()
        Surface(onClick = onOpen, shape = RoundedCornerShape(22.dp), color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer, shadowElevation = 6.dp,
            modifier = Modifier.semantics {
                onClick(AppText.get(if (tip.target is TipTarget.None) R.string.action_close else R.string.action_open)) { onOpen(); true }
            }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tip.text, Modifier.weight(1f, fill = false).padding(start = 16.dp, top = 11.dp, bottom = 11.dp, end = 2.dp),
                    style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Close, AppText.get(R.string.bubble_close), Modifier.size(18.dp))
                }
            }
        }
        if (above) tail()
    }
}

/** Éclat de la bulle : petits nuages de rêve qui s'éparpillent en gonflant, et quelques étoiles. */
@Composable
private fun DreamBurst(play: Int, modifier: Modifier) {
    val t = remember { Animatable(1f) }
    LaunchedEffect(play) {
        t.snapTo(0f)
        t.animateTo(1f, tween(720, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val puff = MaterialTheme.colorScheme.secondaryContainer
    val star = com.example.mymatchapp.ui.theme.MatchoAmber
    androidx.compose.foundation.Canvas(modifier) {
        val k = t.value
        if (k >= 1f) return@Canvas
        val c = center
        val fade = 1f - k
        // Neuf nuages répartis sur le contour de la bulle, chacun fait de trois boules.
        repeat(9) { i ->
            val a = (i / 9f) * 2f * kotlin.math.PI.toFloat() + .3f
            val rx = size.width / 2f; val ry = size.height / 2f
            val base = Offset(c.x + kotlin.math.cos(a) * rx * .8f, c.y + kotlin.math.sin(a) * ry * .8f)
            val push = 26.dp.toPx() * k
            val p = base + Offset(kotlin.math.cos(a) * push, kotlin.math.sin(a) * push - 10.dp.toPx() * k)
            val r0 = (9.dp.toPx() + 9.dp.toPx() * k) * (if (i % 2 == 0) 1f else .75f)
            drawCircle(puff.copy(alpha = .95f * fade), r0, p)
            drawCircle(puff.copy(alpha = .95f * fade), r0 * .72f, p + Offset(r0 * .8f, r0 * .15f))
            drawCircle(puff.copy(alpha = .95f * fade), r0 * .62f, p + Offset(-r0 * .75f, r0 * .2f))
            drawCircle(androidx.compose.ui.graphics.Color.White.copy(alpha = .55f * fade), r0 * .35f, p + Offset(-r0 * .25f, -r0 * .3f))
        }
        // Étoiles scintillantes qui montent.
        repeat(4) { i ->
            val a = -kotlin.math.PI.toFloat() / 2f + (i - 1.5f) * .7f
            val d = (size.minDimension / 2f + 18.dp.toPx() * k)
            val p = Offset(c.x + kotlin.math.cos(a) * d * 1.4f, c.y + kotlin.math.sin(a) * d)
            val r = 5.dp.toPx() * (1f - kotlin.math.abs(.5f - k) * 1.2f).coerceAtLeast(.2f)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(p.x, p.y - r); lineTo(p.x + r * .3f, p.y - r * .3f); lineTo(p.x + r, p.y)
                lineTo(p.x + r * .3f, p.y + r * .3f); lineTo(p.x, p.y + r); lineTo(p.x - r * .3f, p.y + r * .3f)
                lineTo(p.x - r, p.y); lineTo(p.x - r * .3f, p.y - r * .3f); close()
            }
            drawPath(path, star.copy(alpha = fade))
        }
    }
}

/**
 * Porte arrondie d'où sort la mascotte à l'accueil : elle apparaît, s'ouvre (battant qui pivote sur
 * sa charnière), laisse passer la mascotte, se referme puis s'efface. [k] va de 0 à 1.
 */
@Composable
private fun WelcomeDoor(k: Float, modifier: Modifier) {
    fun seg(a: Float, b: Float) = ((k - a) / (b - a)).coerceIn(0f, 1f)
    val shown = seg(0f, .1f) * (1f - seg(.86f, 1f))
    val open = seg(.1f, .3f) * (1f - seg(.68f, .84f))
    val frame = com.example.mymatchapp.ui.theme.MatchoAmber
    val leaf = com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
    val inside = com.example.mymatchapp.ui.theme.MatchoPlum
    androidx.compose.foundation.Canvas(modifier.graphicsLayer {
        alpha = shown
        scaleX = .6f + .4f * shown; scaleY = .6f + .4f * shown
        transformOrigin = TransformOrigin(.5f, 1f)
    }) {
        val w = size.width; val h = size.height
        fun arch(x0: Float, x1: Float, top: Float) = androidx.compose.ui.graphics.Path().apply {
            val rad = (x1 - x0) / 2f
            moveTo(x0, h); lineTo(x0, top + rad)
            arcTo(androidx.compose.ui.geometry.Rect(x0, top, x1, top + 2 * rad), 180f, 180f, false)
            lineTo(x1, h); close()
        }
        // Encadrement doré, intérieur nuit étoilé.
        drawPath(arch(0f, w, 0f), frame)
        val m = 6.dp.toPx()
        drawPath(arch(m, w - m, m), inside)
        listOf(.3f to .35f, .62f to .28f, .5f to .55f, .38f to .7f).forEach { (fx, fy) ->
            drawCircle(androidx.compose.ui.graphics.Color.White.copy(alpha = .8f * open), 1.6.dp.toPx(), Offset(w * fx, h * fy))
        }
        // Battant : il pivote sur la charnière gauche (il se rétrécit vers elle en s'ouvrant).
        val leafW = (w - 2 * m) * (1f - .86f * open)
        drawPath(arch(m, m + leafW, m + (1f - (1f - .86f * open)) * 0f), leaf.copy(alpha = 1f - .25f * open))
        if (leafW > 10.dp.toPx()) drawCircle(frame, 3.dp.toPx(), Offset(m + leafW - 9.dp.toPx(), h * .62f))
    }
}

// Observe, sans les consommer, les doigts posés sur l'écran : la mascotte suit des yeux un doigt
// tenu immobile un instant ou qui se déplace, et reste bien visible tant qu'il touche l'écran.
// (Elle ne s'efface plus pendant le défilement : c'était perçu comme une transparence anormale.)
internal fun Modifier.dimPetOnScroll(session: AstralSession) =
    onGloballyPositioned { session.fingerOrigin = it.positionInRoot() }.pointerInput(session) {
    coroutineScope {
        var hold: Job? = null
        var following = false
        try {
            awaitPointerEventScope {
                var start = Offset.Zero
                var last = Offset.Zero
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                    if (!change.previousPressed && change.pressed) {
                        start = change.position
                        hold?.cancel()
                        hold = launch {
                            delay(450)
                            following = true
                            session.finger = session.fingerOrigin + last
                        }
                    }
                    last = change.position
                    if (change.pressed) {
                        if (!following && (change.position - start).getDistance() > viewConfiguration.touchSlop) {
                            hold?.cancel()
                            following = true
                        }
                        if (following) session.finger = session.fingerOrigin + change.position
                    } else {
                        hold?.cancel()
                        if (following) { following = false; session.finger = null }
                    }
                }
            }
        } finally {
            session.reading = false
            session.finger = null
        }
    }
}

/** Index des onglets transmis par le shell dans `screen` (Matching 0, Messages 1, Amis 2, Profil 3). */
private const val SCREEN_MESSAGES = 1
private const val SCREEN_FRIENDS = 2

/** Animations tirées au sort à chaque changement d'écran ; « run » devient une course dans le sens du glissement. */
private val TRANSITION_MOODS = listOf("run", "wow", "haha", "love", "like", "care")

/** Inactivité (sans toucher la mascotte) avant la rêverie, puis avant le sommeil. */
private const val IDLE_THINK_MS = 2 * 60_000L
private const val IDLE_SLEEP_MS = 5 * 60_000L

/** Absence avant le salut d'accueil, et durée de la scène de la porte. */
private const val WELCOME_AWAY_MS = 30 * 60_000L
/** Un accueil dû mais interrompu reste jouable pendant ce délai. */
private const val WELCOME_DUE_MS = 2 * 60_000L
private const val WELCOME_DOOR_MS = 2100
