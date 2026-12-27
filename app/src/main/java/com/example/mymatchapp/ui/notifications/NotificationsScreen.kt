@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.notifications

import com.example.mymatchapp.ui.theme.accentText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.Notice
import com.example.mymatchapp.data.social.Reactions
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.chat.relativeTime
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.social.NoticesState
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoBlush
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MatchoEmber
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import java.util.Calendar
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import androidx.compose.ui.res.pluralStringResource
import com.example.mymatchapp.ui.i18n.AppText

/** Centre de notifications : regroupé par jour, avec la photo de la personne et une pastille de type. */
@Composable
fun NotificationsScreen(
    state: NoticesState,
    members: Map<Long, MemberCard>,
    onLoad: () -> Unit,
    onBack: () -> Unit,
    onOpen: (Notice) -> Unit,
    modifier: Modifier = Modifier,
    onLoadOlder: () -> Unit = {},
) {
    LaunchedEffect(Unit) { onLoad() }
    val unread = state.items.count { it.readAt == null }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.notifications_title), style = MaterialTheme.typography.headlineMedium)
                if (unread > 0) {
                    Text(
                        pluralStringResource(R.plurals.notifications_new, unread, unread),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.accentText,
                    )
                }
            }
        }
        when {
            state.loading && state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
            state.items.isEmpty() -> EmptyNotices()
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.items.groupBy { section(it.createdAt) }.forEach { (title, notices) ->
                    item(key = "section-$title") {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp).animateItem(),
                        )
                    }
                    items(notices, key = { it.id }) { notice ->
                        NoticeRow(notice, members, state.messages, onClick = { onOpen(notice) }, modifier = Modifier.animateItem())
                    }
                }
                // 50 alertes par page : le bas de liste charge les plus anciennes.
                if (!state.endReached && state.items.size >= 50) {
                    item(key = "older") {
                        LaunchedEffect(state.items.size) { onLoadOlder() }
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            LoadingIndicator(Modifier.size(36.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotices() {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(96.dp).background(MatchoGradients.brand(), MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.NotificationsNone, null, Modifier.size(44.dp), tint = Color.White)
        }
        Spacer(Modifier.size(18.dp))
        Text(stringResource(R.string.notifications_calm_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.notifications_calm_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Aujourd'hui, Hier, Cette semaine ou Plus tôt. */
private fun section(createdAt: String?): String {
    val at = parseInstant(createdAt) ?: return AppText.get(R.string.time_earlier)
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val day = 86_400_000L
    return when {
        at >= start -> AppText.get(R.string.time_today)
        at >= start - day -> AppText.get(R.string.time_yesterday)
        at >= start - 6 * day -> AppText.get(R.string.time_this_week)
        else -> AppText.get(R.string.time_earlier)
    }
}

private data class NoticeLook(
    val icon: ImageVector,
    val colors: List<Color>,
    val person: MemberCard?,
    val name: String?,
    val action: String,
    val preview: String?,
)

private fun look(notice: Notice, members: Map<Long, MemberCard>, messages: Map<Long, DirectMessage>): NoticeLook {
    val resource = notice.resourceId?.toLongOrNull()
    return when (notice.kind) {
        "REACTION" -> {
            val reaction = notice.reaction
            val peer = reaction?.member?.let(members::get)
            NoticeLook(Icons.Rounded.Favorite, MatchoGradients.BrandStrong, peer,
                peer?.username ?: AppText.get(R.string.someone),
                reaction?.let { AppText.get(R.string.notice_reacted_with, Reactions.glyph(it.emoji)) } ?: AppText.get(R.string.notice_reacted),
                if (reaction != null) AppText.get(R.string.notice_see_message) else null)
        }
        "CAPTURE" -> {
            val peer = resource?.let(members::get)
            NoticeLook(Icons.AutoMirrored.Rounded.Chat, MatchoGradients.BrandStrong, peer,
                peer?.username ?: AppText.get(R.string.chat_your_contact), AppText.get(R.string.notice_capture), null)
        }
        "MATCH" -> {
            val peer = resource?.let(members::get)
            NoticeLook(Icons.Rounded.Favorite, MatchoGradients.BrandStrong, peer, peer?.username ?: AppText.get(R.string.someone),
                AppText.get(R.string.notice_match), AppText.get(R.string.notice_match_hint))
        }
        "FRIEND" -> NoticeLook(Icons.Rounded.PersonAdd, listOf(MatchoEmber, MatchoRaspberryDeep), null, null,
            AppText.get(R.string.notice_friend), AppText.get(R.string.notice_friend_hint))
        "CALL" -> NoticeLook(Icons.Rounded.Videocam, listOf(Color(0xFF9A3412), MatchoEmber), null, null,
            AppText.get(R.string.notice_missed_call), AppText.get(R.string.notice_missed_call_hint))
        else -> {
            val message = resource?.let(messages::get)
            val sender = message?.sender?.let(members::get)
            NoticeLook(Icons.AutoMirrored.Rounded.Chat, MatchoGradients.BrandStrong.reversed(), sender,
                sender?.username, AppText.get(if (sender != null) R.string.notice_sent_message else R.string.notice_new_message),
                message?.let(::preview) ?: AppText.get(R.string.notice_tap_open))
        }
    }
}

private fun preview(message: DirectMessage) = when (message.kind) {
    DirectMessage.PHOTO -> AppText.get(R.string.alert_photo)
    DirectMessage.ONCE -> AppText.get(R.string.alert_once)
    DirectMessage.GIF -> "🎞️ GIF"
    DirectMessage.VOICE -> AppText.get(R.string.alert_voice)
    DirectMessage.COMPLIMENT -> AppText.get(R.string.compliment_title)
    DirectMessage.GIFT -> AppText.get(R.string.alert_gift_for_you)
    else -> AppText.get(R.string.alert_quote, message.body.take(120))
}

@Composable
private fun NoticeRow(
    notice: Notice,
    members: Map<Long, MemberCard>,
    messages: Map<Long, DirectMessage>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = look(notice, members, messages)
    val unread = notice.readAt == null
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = if (unread) colors.surfaceContainerHigh else colors.surfaceContainer.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            if (unread) Modifier.background(Brush.horizontalGradient(listOf(MatchoRaspberryDeep.copy(alpha = 0.10f), Color.Transparent))) else Modifier,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                // Photo de la personne (ou pictogramme en dégradé) + pastille du type d'alerte.
                Box(Modifier.size(56.dp)) {
                    if (look.person != null) {
                        MemberAvatar(look.person.username, look.person.photoUrl, 52.dp, ring = false)
                    } else {
                        Box(
                            Modifier.size(52.dp).background(Brush.linearGradient(look.colors), MaterialShapes.Cookie9Sided.toShape()),
                            contentAlignment = Alignment.Center,
                        ) { Icon(look.icon, null, Modifier.size(26.dp), tint = Color.White) }
                    }
                    if (look.person != null) {
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 2.dp, y = 2.dp)
                                .size(24.dp)
                                .border(2.5.dp, colors.surfaceContainerHigh, CircleShape)
                                .background(Brush.linearGradient(look.colors), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(look.icon, null, Modifier.size(13.dp), tint = Color.White) }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        buildAnnotatedString {
                            if (look.name != null) {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(look.name) }
                                append(" ")
                            }
                            withStyle(SpanStyle(fontWeight = if (look.name == null) FontWeight.SemiBold else FontWeight.Normal)) {
                                append(look.action)
                            }
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (look.preview != null) {
                        Text(
                            look.preview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        relativeTime(notice.createdAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (unread) colors.accentText else colors.onSurfaceVariant,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (unread) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(11.dp).background(MatchoGradients.brand(), CircleShape))
                }
            }
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun NotificationsPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
            NotificationsScreen(
                state = NoticesState(
                    items = listOf(
                        Notice(4, "MESSAGE", "40", "2026-12-17T20:12:00Z"),
                        Notice(3, "MATCH", "2", "2026-12-17T20:10:00Z"),
                        Notice(2, "FRIEND", null, "2026-12-16T18:00:00Z", readAt = "x"),
                        Notice(1, "CALL", "x", "2026-12-12T09:00:00Z", readAt = "x"),
                    ),
                    messages = mapOf(40L to DirectMessage(40, 2, 1, "On se voit ce soir ? 😄")),
                ),
                members = mapOf(2L to MemberCard(2, "alice")),
                onLoad = {}, onBack = {}, onOpen = {},
            )
        }
    }
}
