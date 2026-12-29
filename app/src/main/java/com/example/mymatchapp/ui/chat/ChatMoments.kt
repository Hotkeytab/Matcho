package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.R
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.astral.*
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

internal fun DirectMessage.scenes(): List<MomentScene> = buildList {
    if (id <= 0 || kind == "WITHDRAWN") return@buildList
    val bits = moment ?: 0
    if (bits and 1 != 0) add(MomentScene("💫", "hello", R.string.moments_first))
    if (bits and 2 != 0) add(MomentScene("🎉", "boogie", R.string.moments_hundred))
    if (bits and 4 != 0) add(MomentScene("🎙️", "dance", R.string.moments_voice))
    if (kind == DirectMessage.TEXT && editedAt == null) when (body) {
        "❤️", "❤" -> add(MomentScene("❤️", "love"))
        "😂", "😂😂😂" -> add(MomentScene("😂", "giggle"))
    }
}

@Composable
internal fun BoxScope.ChatMoments(session: AstralSession, state: ChatUiState, peer: Long, covered: Boolean,
    reading: Boolean = false, petSignals: kotlinx.coroutines.flow.Flow<Pair<Long,String>> = kotlinx.coroutines.flow.emptyFlow(),
    sendGesture: (suspend (String) -> Unit)? = null, account: Long? = null) {
    val s = session.sky?.state
    val other = state.peer?.takeIf { it.id == peer && it.friend }?.pet
    val pets = if (s != null && s.shareWithFriends && other != null && other in 0..11)
        s.sign to other else null
    val visible = session.canPlay && !covered && !state.recording && state.canWrite
    val enabled = visible && !state.hasNewer && !reading
    val motion = remember(peer, pets) { DuoMotion() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val remote = pets != null && s?.petGestures == true && visible
    DisposableEffect(session,peer,pets) {
        if (pets != null) session.duoPeer = peer
        onDispose { if (session.duoPeer == peer) session.duoPeer = null }
    }
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("duo_returns",0)
    val owner = account ?: state.items.firstOrNull { it.message.id > 0 }?.message?.let {
        if (it.sender == peer) it.recipient else it.sender
    }
    var reunion by remember(peer) { mutableStateOf(false) }
    LaunchedEffect(peer,owner,pets,visible) {
        if (owner != null && pets != null && visible) {
            val key = "$owner.$peer"
            val now = System.currentTimeMillis()
            val old = prefs.getLong(key,0L)
            reunion = old > 0 && now-old >= 3 * 86400000L
            prefs.edit().putLong(key,now).apply()
        }
    }
    var last by rememberSaveable(peer) { mutableLongStateOf(-1L) }
    var queue by remember(peer) { mutableStateOf(emptyList<MomentScene>()) }
    var greeted by rememberSaveable(peer) { mutableStateOf(false) }
    var lastGame by remember(peer) { mutableStateOf<DuoGame?>(null) }
    var autoGame by remember(peer) { mutableStateOf<Play?>(null) }
    val gift = state.celebrationQueue.firstOrNull()
    val busy = gift != null || state.celebratingGift != null
    LaunchedEffect(remote,petSignals,peer,busy,lifecycle) {
        if (remote && !busy) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            petSignals.collect { (sender,code) ->
                val action = PetAction.entries.firstOrNull { it.code == code }
                val game = DuoGame.parse(code)
                if (peer == sender && action != null) {
                    motion.touch()
                    motion.start(Play(action.mood,action.icon,mine = false))
                } else if (peer == sender && code.startsWith("round-")) {
                    // L'ami a déjà joué (coup gardé secret par le serveur) : à moi de choisir.
                    val parts = code.removePrefix("round-").split('-')
                    val duelGame = DuoGame.entries.firstOrNull { it.code == parts[0] && it.interactive }
                    val question = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0 until WAVE_QUESTIONS }
                    if (duelGame != null && (duelGame != DuoGame.Wave || question != null) && motion.duel?.move == null) {
                        motion.menu = false
                        motion.duel = Duel(duelGame, invited = true, question = question)
                    }
                } else if (peer == sender && code.startsWith("done-")) {
                    val parts = code.removePrefix("done-").split('-')
                    val duelGame = DuoGame.entries.firstOrNull { it.code == parts[0] && it.interactive }
                    val moves = parts.drop(1).mapNotNull { it.toIntOrNull()?.takeIf { m -> m in 0..MAX_TAPS } }
                    if (duelGame != null && moves.size == 3 && moves[2] <= 1) {
                        motion.duel = null
                        motion.touch()
                        motion.start(duelPlay(duelGame, moves[0], moves[1], started = moves[2] == 1,
                            duelIcons(context, duelGame, moves[0], moves[1])))
                    }
                } else if (peer == sender && game != null) {
                    // Partie lancée par l'ami : même jeu, même issue, vue depuis l'autre côté.
                    motion.touch()
                    motion.start(game.first.play(game.second, mine = false))
                }
            }
        }
    }
    LaunchedEffect(enabled, busy, gift?.messageId) {
        if (!enabled || busy) queue = emptyList()
        if (enabled && busy) session.react(if (gift?.compliment == true) "dream" else "wow")
    }
    LaunchedEffect(state.items, state.loading, state.hasNewer) {
        if (state.loading || state.hasNewer) return@LaunchedEffect
        val messages = state.items.map { it.message }.filter { it.id > 0 && it.id > last }
        if (enabled && !busy) {
            val fresh = messages.filter { last >= 0 || (it.sender == peer && it.readAt == null) }
            val scenes = fresh.sortedBy { it.id }.flatMap { msg ->
                msg.scenes().filter { scene ->
                    if (pets == null || scene.title != 0) true else {
                        motion.start(Play(if (scene.mood == "love") "throw" else "haha",scene.icon,msg.sender != peer))
                        false
                    }
                }
            }
            if (scenes.any { it.title == R.string.moments_hundred }) motion.start(Play("boogie","🎉"))
            queue = (queue + scenes).take(4)
        }
        last = maxOf(last, messages.maxOfOrNull { it.id } ?: 0L)
    }
    val typing = session.typedAt
    var pencils by remember(peer) { mutableStateOf(false) }
    LaunchedEffect(state.peerTyping, typing) {
        if (!state.peerTyping) pencils = false
        if (!pencils && enabled && !busy && state.peerTyping && typing > 0 &&
            android.os.SystemClock.uptimeMillis() - typing in 0L..3000L && queue.isEmpty()) {
            pencils = true
            if (pets != null) motion.start(Play("write","✍️"))
            else queue = listOf(MomentScene("✍️", "write"))
        }
    }
    LaunchedEffect(enabled, pets, last, busy, typing, motion.activity, state.peerTyping) {
        if (!enabled || pets == null || busy || last < 0) return@LaunchedEffect
        // Une action du membre interrompt la sieste ou le jeu automatique, jamais une partie choisie ou reçue.
        if (motion.play?.mood == "sleep" || (motion.play != null && motion.play === autoGame)) motion.play = null
        if (!greeted) {
            greeted = true
            if (motion.play == null) motion.start(if (reunion) Play("love","💕") else Play("hello","👋"))
        }
        delay(12000)
        if (!motion.menu && motion.play == null && motion.held == null) {
            val mine = (last + motion.activity) % 2 == 0L
            motion.start(Play(personality(if (mine) pets.first else pets.second),mine = mine,both = false))
        }
        // Petits jeux tirés au sort, locaux : chacun voit sa propre partie, rien n'est envoyé.
        repeat(3) {
            delay(kotlin.random.Random.nextLong(18000, 30000))
            if (!motion.menu && motion.held == null && motion.play == null) {
                val (month, hour) = clockNow()
                val game = pickGame(pets, lastGame, month, hour)
                lastGame = game
                val play = game.play(kotlin.random.Random.nextInt(1000), kotlin.random.Random.nextBoolean())
                autoGame = play
                motion.start(play)
            }
        }
        delay(60000)
        if (!motion.menu && motion.held == null) motion.start(Play("sleep","💤"))
    }
    if (visible && !busy && pets != null) key(peer) {
        CompanionPair(pets, motion, reading || state.hasNewer,
            if (remote) sendGesture else null,Modifier.padding(top = 72.dp, bottom = 102.dp))
    }
    if (!enabled || busy) return
    LaunchedEffect(queue.isEmpty()) {
        while (queue.isNotEmpty()) {
            session.react(queue.first().mood)
            delay(2900)
            queue = queue.drop(1)
        }
    }
    queue.firstOrNull()?.let { scene ->
        Moment(scene, Modifier.align(Alignment.TopCenter).padding(top = 80.dp))
    }
}
