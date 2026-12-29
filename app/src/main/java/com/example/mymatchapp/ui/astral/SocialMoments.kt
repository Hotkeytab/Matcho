package com.example.mymatchapp.ui.astral

import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.R
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.FriendGraph
import com.example.mymatchapp.ui.components.MemberAvatar
import kotlinx.coroutines.delay
import java.util.Calendar

internal fun dayScene(me: Me, today: String, previous: Long, now: Long): MomentScene? {
    fun anniversary(date: String?) = date != null && date.length >= 10 &&
        date.take(10) < today && date.substring(4,10) == today.substring(4)
    return when {
        anniversary(me.dateOfBirth) -> MomentScene("🎂", "boogie", R.string.moments_birthday)
        anniversary(me.joinedOn) -> MomentScene("📖", "dream", R.string.moments_anniversary)
        me.joinedOn == today -> MomentScene("🎊", "hello", R.string.moments_welcome)
        previous > 0 && now - previous >= 3 * 86400000L -> MomentScene("👋", "wake", R.string.moments_back)
        else -> null
    }
}

@Composable
internal fun BoxScope.SocialMoments(session: AstralSession, me: Me, graph: FriendGraph,
    events: kotlinx.coroutines.flow.SharedFlow<Pair<Long, Boolean>>,
    members: Map<Long, MemberCard>, visible: Boolean, inCall: Boolean, open: (Long?) -> Unit) {
    val context = LocalContext.current
    val enabled = visible && session.canPlay
    var current by remember(me.id) { mutableStateOf<MomentScene?>(null) }

    var wasCalling by remember { mutableStateOf(inCall) }
    val level = session.sky?.level
    var before by remember(me.id) { mutableStateOf(level) }
    LaunchedEffect(events, enabled) {
        if (enabled) events.collect { (id, accepted) ->
            current = if (accepted) MomentScene("💞","love",R.string.moments_friends,id)
                else MomentScene("💌","mail",R.string.moments_request,id)
        }
    }
    LaunchedEffect(graph) {
        val peer = current?.peer ?: return@LaunchedEffect
        if (peer !in graph.incoming && peer !in graph.friends) current = null
    }
    LaunchedEffect(level) {
        if (enabled && level != null && level > (before ?: level))
            current = MomentScene("🦋", "dance", R.string.moments_level)
        before = level
    }
    LaunchedEffect(inCall) {
        if (wasCalling && !inCall && visible && session.moments)
            current = MomentScene("👋", "hello", R.string.moments_call)
        wasCalling = inCall
    }
    LaunchedEffect(enabled, me.id) {
        if (!enabled) { current = null; return@LaunchedEffect }
        val prefs = context.getSharedPreferences(TipSettings.FILE,0)
        val key = "lastMoment." + me.id
        val now = System.currentTimeMillis()
        val last = prefs.getLong(key,0)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
        val today = fmt.format(java.util.Date(now))
        if (fmt.format(java.util.Date(last)) != today && current == null) {
            current = dayScene(me,today,last,now)
            val date = Calendar.getInstance()
            if (TipSettings.seasons(prefs)) {
                val lunar = android.icu.util.IslamicCalendar()
                val month = lunar.get(Calendar.MONTH) + 1
                val day = lunar.get(Calendar.DAY_OF_MONTH)
                val evening = date.get(Calendar.HOUR_OF_DAY) >= 18
                if (current == null) current = when {
                    month == 9 && evening -> MomentScene("🏮", "dream")
                    month == 10 && day == 1 || month == 12 && day == 10 -> MomentScene("🎊", "dance")
                    date.get(Calendar.HOUR_OF_DAY) == 0 -> MomentScene("🌙", "sleep")
                    date.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY && evening -> {
                        session.wear(Props.SHADES, 5000L)
                        MomentScene("😎", "boss")
                    }
                    else -> null
                }
            }
        }
        prefs.edit().putLong(key,now).apply()
    }
    var connected by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(enabled) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { connected = true }
            override fun onLost(network: Network) { connected = cm.activeNetwork != null }
        }
        val registered = enabled && runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess
        onDispose {
            if (registered) cm.unregisterNetworkCallback(callback)
            connected = null
        }
    }
    var lost by remember { mutableStateOf(false) }
    LaunchedEffect(connected) {
        when (connected) {
            false -> {
                delay(1200)
                lost = true
                if (current?.peer == null) current = MomentScene("📡","wow",R.string.moments_offline)
            }
            true -> if (lost) {
                lost = false
                if (current?.peer == null) current = MomentScene("✨","dance",R.string.moments_connected)
            }
            null -> lost = false
        }
    }
    if (!enabled) return
    val scene = current ?: return
    val duration = if (scene.peer == null) 2900 else 8500
    LaunchedEffect(scene) {
        session.react(scene.mood)
        delay(duration.toLong())
        current = null
    }
    Moment(scene, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp), duration) {
        scene.peer?.let { id ->
            if (scene.title == R.string.moments_friends)
                MemberAvatar(me.username, me.photoUrl, 36.dp)
            members[id]?.let { card ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MemberAvatar(card.username,card.photoUrl,36.dp)
                    Text(card.username,Modifier.padding(6.dp),maxLines = 1)
                }
            }
            Row {
                TextButton(onClick = { current = null }) { Text(stringResource(R.string.moments_later)) }
                val accepted = scene.title == R.string.moments_friends
                Button(onClick = { current = null; open(if (accepted) id else null) }) {
                    Text(stringResource(if (accepted) R.string.moments_hello else R.string.moments_open))
                }
            }
        }
    }
}
