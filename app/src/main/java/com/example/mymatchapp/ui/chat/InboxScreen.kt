@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.InboxItem
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InboxScreen(
    inbox: List<InboxItem>?,
    friends: List<MemberCard>,
    myId: Long,
    onRefresh: suspend () -> Unit,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                runCatching { onRefresh() }
                refreshing = false
            }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    "Messages",
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).staggeredEnter(0),
                )
            }
            if (friends.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(bottom = 12.dp).staggeredEnter(1),
                    ) {
                        items(friends, key = { it.id }) { friend ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(68.dp).clip(RoundedCornerShape(16.dp)).clickable { onOpen(friend.id) },
                            ) {
                                MemberAvatar(friend.username, friend.photoUrl, 62.dp, online = friend.online == true)
                                Text(
                                    friend.username,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
            when {
                inbox == null -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                inbox.isEmpty() -> item { EmptyInbox(Modifier.staggeredEnter(2)) }
                else -> items(inbox, key = { it.peer }) { item ->
                    InboxRow(item, myId, onClick = { onOpen(item.peer) }, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun InboxRow(item: InboxItem, myId: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val name = item.card?.username ?: "Membre"
    val unread = item.unread > 0
    Surface(onClick = onClick, color = Color.Transparent, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            MemberAvatar(name, item.card?.photoUrl, 56.dp, online = item.card?.online == true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold),
                    maxLines = 1,
                )
                Text(
                    preview(item.last, myId),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    relativeTime(item.last?.sentAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (unread) {
                    Box(
                        Modifier.widthIn(min = 22.dp).background(MatchoGradients.brand(), CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (item.unread > 99) "99+" else item.unread.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyInbox(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Icon(Icons.Rounded.ChatBubbleOutline, null, Modifier.padding(24.dp).size(48.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text("Pas encore de conversation", style = MaterialTheme.typography.titleLarge)
        Text(
            "Un like réciproque après une rencontre vidéo, et vous pourrez vous écrire ici.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

internal fun preview(message: DirectMessage?, myId: Long): String {
    if (message == null) return "Nouvelle conversation"
    val mine = if (message.sender == myId) "Toi : " else ""
    return mine + when (message.kind) {
        DirectMessage.PHOTO -> "📷 Photo"
        DirectMessage.GIF -> "🎞️ GIF"
        DirectMessage.VOICE -> "🎤 Message vocal"
        DirectMessage.GIFT -> "🎁 ${giftLabel(message.body)}"
        else -> message.translation ?: message.body
    }
}

/** « 14:32 », « Hier », « lun. » ou « 12/11 ». */
internal fun relativeTime(instant: String?): String {
    val at = parseInstant(instant) ?: return ""
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    val offset = java.util.TimeZone.getDefault().getOffset(now)
    val day = (at + offset) / dayMs
    val today = (now + offset) / dayMs
    return when {
        day == today -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
        day == today - 1 -> "Hier"
        today - day < 7 -> SimpleDateFormat("EEE", Locale.FRENCH).format(Date(at))
        else -> SimpleDateFormat("dd/MM", Locale.FRENCH).format(Date(at))
    }
}

@Preview(showSystemUi = true)
@Composable
private fun InboxPreview() {
    val alice = MemberCard(2, "alice", online = true, friend = true)
    val bob = MemberCard(3, "bob", friend = true)
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
            InboxScreen(
                inbox = listOf(
                    InboxItem(2, alice, DirectMessage(10, 2, 1, "On se refait un appel ce soir ?", sentAt = "2026-12-16T20:10:00Z"), 2),
                    InboxItem(3, bob, DirectMessage(9, 1, 3, "heart", sentAt = "2026-12-14T10:00:00Z", kind = DirectMessage.GIFT), 0),
                ),
                friends = listOf(alice, bob),
                myId = 1,
                onRefresh = {},
                onOpen = {},
            )
        }
    }
}
