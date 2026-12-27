package com.example.mymatchapp.ui.tutorial

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoMark
import com.example.mymatchapp.ui.components.MatchoWordmark
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoApricot
import kotlinx.coroutines.launch

/** Une préférence locale indépendante des comptes et des jetons de connexion. */
@Composable
internal fun rememberTutorialCompletion(): (() -> Unit)? {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("matcho_tutorial", Context.MODE_PRIVATE) }
    var finished by remember(prefs) { mutableStateOf(prefs.getBoolean("finished", false)) }
    if (finished) return null
    return {
        prefs.edit().putBoolean("finished", true).apply()
        finished = true
    }
}

private enum class Lesson(@param:StringRes val title: Int, @param:StringRes val body: Int, @param:StringRes val hint: Int) {
    VIDEO(
        R.string.login_title_new,
        R.string.tuto_video_body,
        R.string.tuto_video_hint,
    ),
    MATCH(
        R.string.tuto_match_title,
        R.string.tuto_match_body,
        R.string.tuto_match_hint,
    ),
    CHAT(
        R.string.tuto_chat_title,
        R.string.tuto_chat_body,
        R.string.tuto_chat_hint,
    ),
    SAFETY(
        R.string.tuto_safety_title,
        R.string.tuto_safety_body,
        R.string.tuto_safety_hint,
    ),
}

@Composable
internal fun TutorialScreen(onFinish: () -> Unit, modifier: Modifier = Modifier, replay: Boolean = false) {
    val pager = rememberPagerState { Lesson.entries.size }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page == pager.pageCount - 1
    fun move(delta: Int) {
        if (!pager.isScrollInProgress) scope.launch { pager.animateScrollToPage(page + delta) }
    }
    BackHandler(enabled = page > 0) { move(-1) }
    Column(
        modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MatchoWordmark(style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onFinish) { Text(if (replay) stringResource(R.string.action_close) else stringResource(R.string.action_skip)) }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
            val lesson = Lesson.entries[index]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            ) {
                Illustration(lesson)
                Text(stringResource(lesson.title), Modifier.semantics { heading() }, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(lesson.body), Modifier.widthIn(max = 420.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(lesson.hint), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pager.pageCount) { index ->
                Box(Modifier.animateContentSize().height(8.dp).width(if (index == page) 26.dp else 8.dp)
                    .background(if (index == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
            }
            Text(stringResource(R.string.tuto_page, page + 1, pager.pageCount), style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 6.dp))
        }
        Row(Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (page > 0) {
                FilledTonalIconButton(onClick = { move(-1) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_previous))
                }
            }
            GradientButton(
                text = when {
                    !last -> stringResource(R.string.action_next)
                    replay -> stringResource(R.string.action_finish)
                    else -> stringResource(R.string.tuto_start)
                },
                onClick = { if (last) onFinish() else move(1) },
                modifier = Modifier.weight(1f),
                enabled = !pager.isScrollInProgress,
            )
        }
    }
}

@Composable
private fun Illustration(lesson: Lesson) {
    val accent = when (lesson) {
        Lesson.MATCH -> MatchoApricot
        Lesson.SAFETY -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    Box(Modifier.size(200.dp).border(1.dp, accent.copy(alpha = 0.24f), CircleShape)
        .background(accent.copy(alpha = 0.06f), CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(150.dp).background(accent.copy(alpha = 0.12f), CircleShape))
        when (lesson) {
            Lesson.VIDEO -> MatchoMark(size = 110.dp)
            Lesson.MATCH -> {
                var liked by rememberSaveable { mutableStateOf(false) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconToggleButton(checked = liked, onCheckedChange = { liked = it }, modifier = Modifier.size(92.dp)) {
                        Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            stringResource(R.string.tuto_try_heart), Modifier.size(80.dp), tint = MaterialTheme.colorScheme.tertiary)
                    }
                    AnimatedContent(liked, label = "demoMatch") { active ->
                        Text(if (active) stringResource(R.string.tuto_its_a_match) else stringResource(R.string.tuto_your_turn), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Lesson.CHAT -> {
                var reacted by rememberSaveable { mutableStateOf(false) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.tuto_hello), color = Color.White, style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.background(MatchoGradients.brand(), RoundedCornerShape(24.dp, 24.dp, 24.dp, 4.dp))
                            .combinedClickable(role = Role.Button, onClickLabel = stringResource(R.string.tuto_try_reaction),
                                onClick = { reacted = !reacted }, onLongClick = { reacted = true })
                            .padding(horizontal = 22.dp, vertical = 14.dp))
                    if (reacted) {
                        Surface(shape = CircleShape, shadowElevation = 4.dp) {
                            Text("❤️   😂   😮", Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }
            Lesson.SAFETY -> Icon(Icons.Rounded.Shield, null, Modifier.size(108.dp), tint = accent)
        }
    }
}
