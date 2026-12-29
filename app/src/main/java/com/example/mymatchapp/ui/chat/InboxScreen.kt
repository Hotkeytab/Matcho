@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import com.example.mymatchapp.ui.theme.success
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import com.example.mymatchapp.ui.astral.canPlay
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.mymatchapp.ui.components.ProfileAvatar
import com.example.mymatchapp.ui.components.ReportDialog
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

private enum class InboxFilter(@param:StringRes val label: Int) {
    All(R.string.inbox_all), Unread(R.string.inbox_unread), Online(R.string.inbox_online)
}

private enum class Confirmation { Clear, Block, Report }

@Composable
fun InboxScreen(
    inbox: List<InboxItem>?,
    friends: List<MemberCard>,
    myId: Long,
    onRefresh: suspend () -> Unit,
    onOpen: (Long) -> Unit,
    onClear: (Long, Long) -> Unit,
    onMute: (Long, Boolean) -> Unit,
    onBlock: (Long) -> Unit,
    onReport: suspend (Long, String) -> Unit,
    modifier: Modifier = Modifier,
    busy: Set<Long> = emptySet(),
    /** Faux seulement quand la page est préparée hors écran par le pager des onglets (jamais visible). */
    secure: Boolean = true,
    /** Contacts en train d'écrire : « écrit… » remplace l'aperçu. */
    typing: Set<Long> = emptySet(),
) {
    // Liste des discussions protégée comme les conversations (aperçus des derniers messages).
    com.example.mymatchapp.ui.components.SecureWindow(secure)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var selected by remember(myId) { mutableStateOf<InboxItem?>(null) }
    var confirmation by remember(myId) { mutableStateOf<Confirmation?>(null) }
    selected?.let { row ->
        val name = row.card?.username ?: stringResource(R.string.inbox_this_member)
        val dismiss = { selected = null; confirmation = null }
        when (confirmation) {
            null -> ModalBottomSheet(onDismissRequest = dismiss) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                    Text(name, style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                    ActionRow(
                        stringResource(if (row.muted) R.string.inbox_unmute else R.string.inbox_mute),
                        if (row.muted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                    ) {
                        dismiss()
                        onMute(row.peer, !row.muted)
                    }
                    ActionRow(stringResource(R.string.inbox_clear), Icons.Rounded.Delete, destructive = true) {
                        confirmation = Confirmation.Clear
                    }
                    ActionRow(stringResource(R.string.action_block), Icons.Rounded.Block) { confirmation = Confirmation.Block }
                    ActionRow(stringResource(R.string.action_report), Icons.Rounded.Flag) { confirmation = Confirmation.Report }
                }
            }
            Confirmation.Clear -> ConfirmDialog(stringResource(R.string.inbox_clear_title),
                stringResource(R.string.inbox_clear_body, name),
                stringResource(R.string.action_clear), dismiss) {
                dismiss()
                onClear(row.peer, row.lastId)
            }
            Confirmation.Block -> ConfirmDialog(stringResource(R.string.inbox_block_title, name),
                stringResource(R.string.inbox_block_body), stringResource(R.string.action_block), dismiss) {
                dismiss()
                onBlock(row.peer)
            }
            Confirmation.Report -> ReportDialog(name, onDismiss = dismiss, onBlock = { onBlock(row.peer) }) { reason ->
                onReport(row.peer, reason)
            }
        }
    }
    var filter by remember(myId) { mutableStateOf(InboxFilter.All) }
    var searching by remember(myId) { mutableStateOf(false) }
    var query by remember(myId) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    fun closeSearch() { query = ""; searching = false }
    BackHandler(searching) { closeSearch() }
    val conversations = remember(inbox, filter, query) {
        inbox?.filter { row ->
            (query.isBlank() || row.card?.username?.contains(query.trim(), ignoreCase = true) == true) &&
                when (filter) {
                    InboxFilter.All -> true
                    InboxFilter.Unread -> row.unread > 0
                    InboxFilter.Online -> row.card?.online == true
                }
        }
    }
    val colors = MaterialTheme.colorScheme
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
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + com.example.mymatchapp.ui.shell.LocalTabBarInset.current)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (searching) {
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        TextField(value = query, onValueChange = { query = it.take(80) }, singleLine = true,
                            placeholder = { Text(stringResource(R.string.inbox_search_hint)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = { IconButton(onClick = ::closeSearch) { Icon(Icons.Rounded.Close, stringResource(R.string.inbox_search_close)) } },
                            shape = RoundedCornerShape(20.dp),
                            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent),
                            modifier = Modifier.weight(1f).focusRequester(focus))
                    } else {
                        Text(stringResource(R.string.inbox_title), style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).staggeredEnter(0))
                        IconButton(onClick = { searching = true }, modifier = Modifier.background(
                            colors.surfaceContainerHighest.copy(alpha = .65f), CircleShape)) {
                            Icon(Icons.Rounded.Search, stringResource(R.string.inbox_search))
                        }
                    }
                }
            }
            if (friends.isNotEmpty() && !searching && filter == InboxFilter.All) {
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
                                InboxAvatar(friend.username, friend.photoUrl, 56.dp, friend.online == true)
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
            if (!inbox.isNullOrEmpty()) item {
                LazyRow(Modifier.fillMaxWidth().selectableGroup(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(InboxFilter.entries) { option ->
                        val selectedFilter = option == filter
                        val count = if (option == InboxFilter.Unread) inbox.count { it.unread > 0 } else 0
                        Box(Modifier.selectable(selectedFilter, role = Role.Tab) { filter = option }
                            .padding(vertical = 6.dp)
                            .background(if (selectedFilter) colors.primary else colors.surfaceContainerHighest.copy(.56f), CircleShape)
                            .padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(stringResource(option.label) + if (count > 0) " ($count)" else "",
                                style = MaterialTheme.typography.labelLarge, fontSize = 14.sp,
                                color = if (selectedFilter) colors.onPrimary else colors.onSurfaceVariant)
                        }
                    }
                }
            }
            when {
                inbox == null -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                inbox.isEmpty() -> item { EmptyInbox(Modifier.staggeredEnter(2)) }
                conversations.isNullOrEmpty() -> item {
                    Text(when {
                        query.isNotBlank() -> stringResource(R.string.inbox_none_found)
                        filter == InboxFilter.Unread -> stringResource(R.string.inbox_all_read)
                        else -> stringResource(R.string.inbox_none_online)
                    }, Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center,
                        color = colors.onSurfaceVariant)
                }
                else -> items(conversations, key = { it.peer }) { item ->
                    InboxRow(item, myId, busy = item.peer in busy, typing = item.peer in typing, onClick = { onOpen(item.peer) },
                        onLongClick = { selected = item }, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun InboxRow(
    item: InboxItem,
    myId: Long,
    busy: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    typing: Boolean = false,
) {
    val name = item.card?.username ?: stringResource(R.string.inbox_member)
    val unread = item.unread > 0
    val unreadCount = item.unread.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val unreadLabel = pluralStringResource(R.plurals.inbox_unread_count, unreadCount, unreadCount)
    val colors = MaterialTheme.colorScheme
    val accent = if (unread && !item.muted) colors.primary else colors.onSurfaceVariant
    val last = item.last
    val mediaIcon = when (last?.kind) {
        DirectMessage.PHOTO -> Icons.Rounded.Image
        DirectMessage.ONCE -> Icons.Rounded.Timer
        DirectMessage.VOICE -> Icons.Rounded.Mic
        DirectMessage.GIF -> Icons.Rounded.Gif
        DirectMessage.COMPLIMENT -> Icons.Rounded.Favorite
        DirectMessage.GIFT -> Icons.Rounded.CardGiftcard
        else -> null
    }
    Row(modifier.fillMaxWidth().combinedClickable(enabled = !busy, onClick = onClick,
        onLongClick = onLongClick, onLongClickLabel = stringResource(R.string.inbox_actions))
        .padding(start = 18.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        InboxAvatar(name, item.card?.photoUrl, 56.dp, item.card?.online == true, onLongClick)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Column(Modifier.padding(vertical = 15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontSize = 17.sp, fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.muted) Icon(Icons.Rounded.NotificationsOff, stringResource(R.string.inbox_muted),
                        Modifier.padding(start = 5.dp).size(15.dp), tint = colors.onSurfaceVariant)
                    Text(relativeTime(last?.sentAt), Modifier.padding(start = 6.dp),
                        style = MaterialTheme.typography.labelMedium, color = accent)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (typing) TypingLabel(Modifier.weight(1f).padding(vertical = 1.dp))
                    else {
                    if (last?.sender == myId && last.kind != DirectMessage.WITHDRAWN) {
                        Icon(if (last.readAt != null) Icons.Rounded.DoneAll else Icons.Rounded.Check,
                            stringResource(if (last.readAt != null) R.string.msg_seen else R.string.msg_sent), Modifier.size(17.dp),
                            tint = if (last.readAt != null) colors.primary else colors.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                    }
                    if (mediaIcon != null) {
                        Icon(mediaIcon, null, Modifier.size(17.dp), tint = accent)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(preview(last, myId).replace('\n',' '), Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium, fontSize = 15.sp,
                        color = if (unread) colors.onSurface else colors.onSurfaceVariant,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (busy) LoadingIndicator(Modifier.size(22.dp))
                    else if (unread) {
                        Box(Modifier.padding(start = 8.dp).widthIn(min = 22.dp)
                            .background(if (item.muted) colors.onSurfaceVariant else colors.primary, CircleShape)
                            .semantics { contentDescription = unreadLabel }
                            .padding(horizontal = 6.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
                            Text(if (item.unread > 99) "99+" else item.unread.toString(),
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                color = if (item.muted) colors.surface else colors.onPrimary)
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = .36f), thickness = .5.dp)
        }
    }
}

@Composable
private fun InboxAvatar(name: String, url: String?, size: Dp, online: Boolean, onHold: (() -> Unit)? = null) {
    if (!url.isNullOrBlank()) {
        ProfileAvatar(name, url, size, online = online, ring = false, onLongClick = onHold)
        return
    }
    val colors = MaterialTheme.colorScheme
    val onlineLabel = stringResource(R.string.inbox_online)
    val tint = when (Math.floorMod(name.hashCode(), 4)) {
        0 -> colors.primary
        1 -> colors.tertiary
        2 -> colors.success
        else -> colors.secondary
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(colors.surfaceContainer, CircleShape)
            .background(tint.copy(.14f), CircleShape), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = tint, style = MaterialTheme.typography.titleLarge)
        }
        if (online) Box(Modifier.align(Alignment.BottomEnd).size(16.dp)
            .background(colors.surface, CircleShape).padding(2.dp).background(colors.success, CircleShape)
            .semantics { contentDescription = onlineLabel })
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
            if (com.example.mymatchapp.ui.astral.LocalSky.current?.canPlay == true) {
                val angle = remember { androidx.compose.animation.core.Animatable(-20f) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    angle.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = .25f))
                }
                Text("📬", Modifier.padding(24.dp).graphicsLayer { rotationZ = angle.value },
                    style = MaterialTheme.typography.displaySmall)
            } else Icon(Icons.Rounded.ChatBubbleOutline, null, Modifier.padding(24.dp).size(48.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(stringResource(R.string.inbox_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.inbox_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

internal fun preview(message: DirectMessage?, myId: Long): String {
    if (message == null) return AppText.get(R.string.preview_new)
    if (message.kind == DirectMessage.WITHDRAWN) return AppText.get(R.string.preview_deleted)
    val mine = if (message.sender == myId && message.kind == DirectMessage.TEXT) AppText.get(R.string.preview_you) else ""
    return mine + when (message.kind) {
        DirectMessage.PHOTO -> AppText.get(R.string.preview_photo)
        DirectMessage.ONCE -> AppText.get(R.string.preview_once)
        DirectMessage.GIF -> "GIF"
        DirectMessage.VOICE -> AppText.get(R.string.preview_voice)
        DirectMessage.COMPLIMENT -> AppText.get(com.example.mymatchapp.ui.astral.compliments[message.body] ?: R.string.compliment_title)
        DirectMessage.GIFT -> giftLabel(message.body)
        else -> message.translation ?: message.body
    }
}

/** « 14:32 », « Hier », « lun. » ou « 12/11 ». */
internal fun localDay(at: Long): Long = (at + java.util.TimeZone.getDefault().getOffset(at)) / 86_400_000L

internal fun relativeTime(instant: String?): String {
    val at = parseInstant(instant) ?: return ""
    val now = System.currentTimeMillis()
    val day = localDay(at)
    val today = localDay(now)
    return when {
        day == today -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
        day == today - 1 -> AppText.get(R.string.time_yesterday)
        today - day < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(at))
        else -> SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(at))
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
                onOpen = {}, onClear = { _, _ -> }, onMute = { _, _ -> }, onBlock = {}, onReport = { _, _ -> },
            )
        }
    }
}
