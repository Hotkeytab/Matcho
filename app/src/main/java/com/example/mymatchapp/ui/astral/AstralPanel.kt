package com.example.mymatchapp.ui.astral

import androidx.compose.ui.res.stringResource
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.mymatchapp.ui.profile.Tier
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/**
 * Fiche « Mon compagnon », ouverte depuis Profil : prénom, signe, visibilité et options de carte.
 * Niveaux, missions, voyages, boutique et succès sont mis de côté sur la branche
 * `mascotte-defis-voyage-v1`.
 */
@Composable
internal fun AstralPanel(session: AstralSession) {
    val sky = session.sky
    Dialog(onDismissRequest = { session.panel = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ session.panel = false }) { Icon(Icons.Rounded.Close,stringResource(R.string.action_close)) }
                    Text(stringResource(R.string.companion_mine),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton({ session.act("visit") },enabled = !session.busy) { Icon(Icons.Rounded.Refresh,stringResource(R.string.action_refresh)) }
                }
                if (session.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                session.error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                session.notice?.let { Text(it,color=MaterialTheme.colorScheme.primary) }
                if (sky == null) {
                    if (!session.busy) Button({ session.act("visit") }) { Text(stringResource(R.string.companion_load)) }
                } else {
                    val s = sky.state
                    Column(Modifier.widthIn(max=550.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(
                            Color(0xFF171B48),Color(0xFF473594),Color(0xFF195171))),RoundedCornerShape(32.dp))
                            .padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                                StarMap(Modifier.matchParentSize(),s.sign)
                                Familiar(s.sign,Modifier.size(150.dp),mood=session.mood,gesture=session.gesture)
                            }
                            Text(s.name,color=Color.White,style=MaterialTheme.typography.headlineSmall)
                            Text(signs[s.sign],color=Color.White)
                        }
                        Settings(session,s)
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Settings(session: AstralSession,s: Journey) {
    var name by rememberSaveable(s.nickname) { mutableStateOf(s.nickname) }
    Text(stringResource(R.string.companion_yours),style=MaterialTheme.typography.titleLarge)
    OutlinedTextField(name,{ if(it.length<=20) name=it },Modifier.fillMaxWidth(),singleLine=true,
        label={Text(stringResource(R.string.companion_first_name))},placeholder={Text(names[s.sign])})
    Button({ session.act("name",name) },enabled=!session.busy && name!=s.nickname) { Text(stringResource(R.string.companion_save_name)) }
    Text(stringResource(R.string.companion_free_choice))
    repeat(4) { row ->
        Row(Modifier.fillMaxWidth()) {
            repeat(3) { col ->
                val i=row*3+col
                Column(Modifier.weight(1f).clickable(enabled=!session.busy) {session.act("sign",i.toString())},
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Familiar(i,Modifier.size(76.dp),animate=false)
                    Text((if(i==s.sign) "✓ " else "")+names[i])
                    Text(signs[i],style=MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    Text(stringResource(R.string.companion_visibility),style=MaterialTheme.typography.titleMedium)
    @Composable fun toggle(title:String,on:Boolean,op:String) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f))
            Switch(on,{session.act(op,if(it) "1" else "0")},enabled=!session.busy)
        }
    }
    toggle(stringResource(R.string.moments_share),s.shareWithFriends,"shareWithFriends")
    if (s.shareWithFriends) toggle(stringResource(R.string.duo_gestures),s.petGestures,"petGestures")
    toggle(stringResource(R.string.companion_hide),s.hidden,"hidden")
    toggle(stringResource(R.string.companion_show_badge),s.showBadge,"showBadge")
    toggle(stringResource(R.string.companion_show_likes),!s.privateLikes,"visibility")
    Text(stringResource(R.string.companion_thoughts),style=MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.companion_local_note))
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(TipSettings.FILE, 0) }
    var tips by remember { mutableStateOf(TipSettings.tips(prefs)) }
    var bedtime by remember { mutableStateOf(TipSettings.bedtime(prefs)) }
    var writing by remember { mutableStateOf(TipSettings.writing(prefs)) }
    var seasons by remember { mutableStateOf(TipSettings.seasons(prefs)) }
    var weather by remember { mutableStateOf(TipSettings.weather(prefs) && WeatherSource.permitted(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        weather = granted
        TipSettings.setWeather(prefs, granted)
    }
    @Composable fun local(title: String, detail: String, on: Boolean, change: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change),
            verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title)
                Text(detail,style=MaterialTheme.typography.bodySmall)
            }
            Switch(on, null)
        }
    }
    var moments by remember { mutableStateOf(prefs.getBoolean("moments", true)) }
    local(stringResource(R.string.moments_title), stringResource(R.string.moments_detail), moments) {
        moments = it
        prefs.edit().putBoolean("moments", it).apply()
    }
    local(stringResource(R.string.companion_tips), stringResource(R.string.companion_tips_detail), tips) {
        tips = it; TipSettings.setTips(prefs, it)
    }
    local(stringResource(R.string.companion_bedtime), stringResource(R.string.companion_bedtime_detail), bedtime) {
        bedtime = it; TipSettings.setBedtime(prefs, it)
    }
    local(stringResource(R.string.companion_writing), stringResource(R.string.companion_writing_detail), writing) {
        writing = it; TipSettings.setWriting(prefs, it)
    }
    local(stringResource(R.string.companion_seasons), stringResource(R.string.companion_seasons_detail), seasons) {
        seasons = it; TipSettings.setSeasons(prefs, it)
    }
    local(stringResource(R.string.companion_weather), stringResource(R.string.companion_weather_detail), weather) { on ->
        if (on && !WeatherSource.permitted(context)) ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        else { weather = on; TipSettings.setWeather(prefs, on) }
    }
    if (weather) Text(stringResource(R.string.companion_weather_credit), style=MaterialTheme.typography.labelSmall)
    Text(stringResource(R.string.companion_frame),style=MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.companion_frame_body))
    FilterChip(s.frame<0,{session.act("frame","-1")},{Text(stringResource(R.string.companion_no_frame))},enabled=!session.busy)
    Tier.entries.forEachIndexed { index,tier ->
        val available = index <= (session.sky?.grade ?: 0)
        FilterChip(s.frame==index,{session.act("frame",index.toString())},{
            Text(if (available) stringResource(tier.title) else stringResource(tier.title) + " · " + stringResource(tier.since))
        }, enabled=available && !session.busy, leadingIcon={
            Box(Modifier.size(16.dp).background(Brush.linearGradient(listOf(tier.base,tier.shine)),RoundedCornerShape(8.dp)))
        })
    }
    Text(stringResource(R.string.companion_intent),style=MaterialTheme.typography.titleMedium)
    intents.forEach { (value, label) ->
        FilterChip(s.intent==value,{session.act("intent",value)},{Text(stringResource(label))},enabled=!session.busy)
    }
}

/** Intentions : la valeur française est celle du serveur et des autres appareils ; seul le libellé se traduit. */
internal val intents = listOf("" to R.string.intent_hidden, "Relation sérieuse" to R.string.intent_serious,
    "Rencontre" to R.string.intent_meet, "Amitié" to R.string.intent_friendship,
    "Découverte culturelle" to R.string.intent_culture, "Discuter" to R.string.intent_chat, "Au feeling" to R.string.intent_feeling)

/** Libellé traduit d'une intention reçue ; une valeur inconnue s'affiche telle quelle. */
internal fun intentLabel(value: String): String =
    intents.firstOrNull { it.first.isNotEmpty() && it.first.equals(value, ignoreCase = true) }?.let { AppText.get(it.second) } ?: value
