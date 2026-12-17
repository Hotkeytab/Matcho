@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.notifications

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.Notice
import com.example.mymatchapp.ui.chat.relativeTime
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.social.NoticesState
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoCyan
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoPink
import com.example.mymatchapp.ui.theme.MatchoViolet
import com.example.mymatchapp.ui.theme.MyMatchappTheme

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
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text("Notifications", style = MaterialTheme.typography.headlineMedium)
        }
        when {
            state.loading && state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
            state.items.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.NotificationsNone, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Text("Tout est calme", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Matchs, invitations, messages et appels apparaîtront ici.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.items, key = { it.id }) { notice ->
                    NoticeRow(notice, members, onClick = { onOpen(notice) }, modifier = Modifier.animateItem())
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

private data class NoticeLook(val icon: ImageVector, val color: Color, val title: String, val text: String)

private fun look(notice: Notice, members: Map<Long, MemberCard>): NoticeLook {
    val peer = notice.resourceId?.toLongOrNull()?.let(members::get)?.username
    return when (notice.kind) {
        "MATCH" -> NoticeLook(Icons.Rounded.Favorite, MatchoPink, "C'est un match !", "${peer ?: "Quelqu'un"} t'a liké aussi. Écris-lui !")
        "FRIEND" -> NoticeLook(Icons.Rounded.PersonAdd, MatchoViolet, "Nouvelle demande d'ami", "Quelqu'un veut t'ajouter.")
        "CALL" -> NoticeLook(Icons.Rounded.Videocam, MatchoCyan, "Appel vidéo", "Un ami a essayé de t'appeler.")
        else -> NoticeLook(Icons.AutoMirrored.Rounded.Chat, MatchoAmber, "Nouveau message", "Tu as reçu un message privé.")
    }
}

@Composable
private fun NoticeRow(notice: Notice, members: Map<Long, MemberCard>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val look = look(notice, members)
    val unread = notice.readAt == null
    val peer = if (notice.kind == "MATCH") notice.resourceId?.toLongOrNull()?.let(members::get) else null
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (unread) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                if (peer != null) {
                    MemberAvatar(peer.username, peer.photoUrl, 48.dp)
                } else {
                    Box(Modifier.size(48.dp).background(look.color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(look.icon, null, tint = look.color)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(look.title, style = MaterialTheme.typography.titleSmall)
                Text(look.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(relativeTime(notice.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (unread) {
                    Spacer(Modifier.size(6.dp))
                    Box(Modifier.size(10.dp).background(MatchoGradients.brand(), CircleShape))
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
                        Notice(3, "MATCH", "2", "2026-12-16T20:10:00Z"),
                        Notice(2, "FRIEND", null, "2026-12-16T18:00:00Z", readAt = "x"),
                        Notice(1, "MESSAGE", "12", "2026-12-15T09:00:00Z", readAt = "x"),
                    ),
                ),
                members = mapOf(2L to MemberCard(2, "alice")),
                onLoad = {}, onBack = {}, onOpen = {},
            )
        }
    }
}
