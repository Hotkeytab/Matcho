@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.friends

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.Call
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import com.example.mymatchapp.ui.theme.MatchoGradients
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import com.example.mymatchapp.ui.components.highlightEdge
import androidx.compose.foundation.border
import com.example.mymatchapp.ui.theme.coin
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.example.mymatchapp.ui.theme.lettering
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.EncounterEntry
import com.example.mymatchapp.data.social.FriendGraph
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.chat.relativeTime
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.ProfileAvatar
import com.example.mymatchapp.ui.social.EncountersState
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import androidx.compose.ui.res.pluralStringResource

@Composable
fun FriendsScreen(
    graph: FriendGraph,
    members: Map<Long, MemberCard>,
    encounters: EncountersState,
    busy: Set<Long>,
    onLoadEncounters: () -> Unit,
    onMessage: (Long) -> Unit,
    onCall: (Long) -> Unit,
    onAnswer: (Long, Boolean) -> Unit,
    onCancel: (Long) -> Unit,
    onFavorite: (EncounterEntry) -> Unit,
    modifier: Modifier = Modifier,
    onVoiceCall: (Long) -> Unit = {},
    onFilterEncounters: (favoritesOnly: Boolean, likesOnly: Boolean) -> Unit = { _, _ -> },
    onMoreEncounters: () -> Unit = {},
    search: @Composable () -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Affichage en grille ou en liste, gardé sur le téléphone.
    val prefs = LocalContext.current.getSharedPreferences("friends_ui", android.content.Context.MODE_PRIVATE)
    var grid by remember { mutableStateOf(prefs.getBoolean("grid", false)) }
    LaunchedEffect(tab) { if (tab == 2) onLoadEncounters() }

    var premium by remember { mutableStateOf(false) }
    if (premium) {
        AlertDialog(
            onDismissRequest = { premium = false },
            icon = { Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.coin) },
            title = { Text(stringResource(R.string.premium_title)) },
            text = {
                Text(stringResource(R.string.premium_body))
            },
            confirmButton = { TextButton(onClick = { premium = false }) { Text(stringResource(R.string.action_got_it)) } },
        )
    }
    Column(modifier.fillMaxSize()) {
        val online = graph.friends.count { members[it]?.online == true }
        val labels = listOf(stringResource(R.string.friends_tab_friends) to Icons.Rounded.Group, stringResource(R.string.friends_tab_requests) to Icons.Rounded.PersonAdd, stringResource(R.string.friends_tab_meetings) to Icons.Rounded.History)
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(labels[tab].first, style = MaterialTheme.typography.displaySmall.copy(brush = MaterialTheme.colorScheme.lettering))
            Text(
                when (tab) {
                    0 -> pluralStringResource(R.plurals.friends_summary, graph.friends.size, online, graph.friends.size)
                    1 -> stringResource(R.string.friends_requests_summary, graph.incoming.size, graph.outgoing.size)
                    else -> stringResource(R.string.friends_meetings_summary)
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
            IconButton(onClick = { grid = !grid; prefs.edit().putBoolean("grid", grid).apply() }) {
                Icon(if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    stringResource(if (grid) R.string.friends_show_list else R.string.friends_show_grid), tint = MaterialTheme.colorScheme.primary)
            }
        }
        FriendsTabs(labels, tab, graph.incoming.size) { tab = it }
        if (tab == 0) search()
        AnimatedContent(
            tab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 5 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 5 * dir } + fadeOut())
            },
            label = "friendsTab",
            modifier = Modifier.weight(1f),
        ) { current ->
            // Sans cadre, comme Messages. Grille : cases adaptatives ; liste : une colonne avec séparateurs.
            PullGreeting { gesture ->
            LazyVerticalGrid(
                columns = if (grid) GridCells.Adaptive(150.dp) else GridCells.Fixed(1),
                modifier = gesture.fillMaxSize(),
                contentPadding = com.example.mymatchapp.ui.shell.LocalTabBarInset.current.let { bar ->
                    if (grid) PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp + bar)
                    else PaddingValues(top = 8.dp, bottom = 8.dp + bar)
                },
                verticalArrangement = Arrangement.spacedBy(if (grid) 8.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (current) {
                    0 -> friendsTab(graph.friends, members, grid, onMessage, onCall, onVoiceCall)
                    1 -> requestsTab(graph, members, busy, grid, onAnswer, onCancel)
                    else -> encountersTab(encounters, members, graph, busy, grid, onFavorite, onMessage, onFilterEncounters, onMoreEncounters) { premium = true }
                }
            }
            }
        }
    }
}

@Composable
private fun FriendsTabs(
    labels: List<Pair<String, ImageVector>>,
    current: Int,
    requests: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val selectedBrush = remember { MatchoGradients.brand() }
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp)) {
        // Le fond commence sous le sommet du disque, sans rogner son ombre.
        Box(Modifier.matchParentSize().padding(top = 14.dp)
            .shadow(8.dp, CircleShape, ambientColor = Color(0xFF812043), spotColor = Color(0xFF812043))
            .background(colors.surfaceContainerLowest, CircleShape))
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            labels.forEachIndexed { index, (label, icon) ->
                val selected = index == current
                val active = animateFloatAsState(
                    if (selected) 1f else 0f, tween(220), label = "friendsTabLift",
                )
                val tint = if (selected) colors.primary else colors.onSurfaceVariant
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(32.dp))
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(top = 2.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.matchParentSize().graphicsLayer {
                            alpha = active.value
                            scaleX = active.value
                            scaleY = active.value
                            translationY = (1f - active.value) * 8.dp.toPx()
                        }.shadow(7.dp, CircleShape, spotColor = MatchoGradients.BrandStrong.first())
                            .background(selectedBrush, CircleShape)
                            .border(1.dp, highlightEdge(), CircleShape))
                        BadgedBox(
                            modifier = Modifier.graphicsLayer {
                                translationY = (1f - active.value) * 8.dp.toPx()
                            },
                            badge = { if (index == 1 && requests > 0) Badge { Text("$requests") } },
                        ) {
                            Icon(icon, null, Modifier.size(24.dp), tint = if (selected) Color.White else tint)
                        }
                    }
                    Text(label, style = MaterialTheme.typography.labelLarge, color = tint,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private fun LazyGridScope.friendsTab(
    friends: List<Long>,
    members: Map<Long, MemberCard>,
    grid: Boolean,
    onMessage: (Long) -> Unit,
    onCall: (Long) -> Unit,
    onVoiceCall: (Long) -> Unit,
) {
    if (friends.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) { EmptyState(stringResource(R.string.friends_empty_title), stringResource(R.string.friends_empty_body)) }
        return
    }
    // En ligne d'abord.
    val sorted = friends.sortedWith(compareByDescending<Long> { members[it]?.online == true }.thenBy { members[it]?.username })
    items(sorted, key = { it }) { id ->
        val card = members[id]
        PersonCard(card, id, grid, Modifier.animateItem()) {
            FilledTonalIconButton(onClick = { onMessage(id) }) { Icon(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.action_write)) }
            FilledTonalIconButton(onClick = { onVoiceCall(id) }) { Icon(Icons.Rounded.Call, stringResource(R.string.call_voice), tint = MaterialTheme.colorScheme.primary) }
            FilledTonalIconButton(onClick = { onCall(id) }) { Icon(Icons.Rounded.Videocam, stringResource(R.string.call_video), tint = MaterialTheme.colorScheme.primary) }
        }
    }
}

private fun LazyGridScope.requestsTab(
    graph: FriendGraph,
    members: Map<Long, MemberCard>,
    busy: Set<Long>,
    grid: Boolean,
    onAnswer: (Long, Boolean) -> Unit,
    onCancel: (Long) -> Unit,
) {
    if (graph.incoming.isEmpty() && graph.outgoing.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) { EmptyState(stringResource(R.string.requests_empty_title), stringResource(R.string.requests_empty_body)) }
        return
    }
    if (graph.incoming.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.requests_received)) }
        items(graph.incoming, key = { "in$it" }) { id ->
            PersonCard(members[id], id, grid, Modifier.animateItem()) {
                if (id in busy) {
                    LoadingIndicator(Modifier.size(36.dp))
                } else {
                    IconButton(onClick = { onAnswer(id, false) }) { Icon(Icons.Rounded.Close, stringResource(R.string.action_decline)) }
                    FilledTonalIconButton(onClick = { onAnswer(id, true) }) { Icon(Icons.Rounded.Check, stringResource(R.string.action_accept), tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
    if (graph.outgoing.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.requests_sent)) }
        items(graph.outgoing, key = { "out$it" }) { id ->
            PersonCard(members[id], id, grid, Modifier.animateItem()) {
                OutlinedButton(onClick = { onCancel(id) }, enabled = id !in busy) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

private fun LazyGridScope.encountersTab(
    state: EncountersState,
    members: Map<Long, MemberCard>,
    graph: FriendGraph,
    busy: Set<Long>,
    grid: Boolean,
    onFavorite: (EncounterEntry) -> Unit,
    onMessage: (Long) -> Unit,
    onFilter: (Boolean, Boolean) -> Unit,
    onMore: () -> Unit,
    onPremium: () -> Unit,
) {
    item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.favoritesOnly,
                onClick = { onFilter(!state.favoritesOnly, state.likesOnly) },
                label = { Text(stringResource(R.string.meetings_favorites)) },
                leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.coin) },
            )
            FilterChip(
                selected = state.likesOnly,
                onClick = { onFilter(state.favoritesOnly, !state.likesOnly) },
                label = { Text(stringResource(R.string.meetings_liked)) },
                leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
            )
        }
    }
    if (state.loading && state.items.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
        return
    }
    if (state.items.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            if (state.favoritesOnly || state.likesOnly) {
                EmptyState(stringResource(R.string.meetings_none_filtered_title), stringResource(R.string.meetings_none_filtered_body))
            } else {
                EmptyState(stringResource(R.string.meetings_empty_title), stringResource(R.string.meetings_empty_body))
            }
        }
        return
    }
    items(state.items, key = { it.room }) { entry ->
        val card = members[entry.peer]
        val canWrite = entry.peer in graph.friends && (entry.matched || entry.direct)
        PersonCard(
            card, entry.peer, grid, Modifier.animateItem(),
            subtitle = listOfNotNull(
                when {
                    entry.direct -> stringResource(R.string.meeting_video_call)
                    canWrite -> stringResource(R.string.meeting_match)
                    entry.liked -> stringResource(R.string.meeting_heart_sent)
                    else -> stringResource(R.string.meeting_plain)
                },
                relativeTime(entry.startedAt).takeIf { it.isNotEmpty() },
            ).joinToString(" · "),
        ) {
            IconButton(onClick = { onFavorite(entry) }, enabled = entry.peer !in busy) {
                Icon(
                    if (entry.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    stringResource(if (entry.favorite) R.string.favorite_remove else R.string.favorite_add),
                    tint = if (entry.favorite) MaterialTheme.colorScheme.coin else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canWrite) {
                FilledTonalIconButton(onClick = { onMessage(entry.peer) }) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.action_write))
                }
            } else {
                FilledTonalIconButton(onClick = onPremium) {
                    BadgedBox(badge = {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.coin)
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.write_without_match))
                    }
                }
            }
        }
    }
    if (!state.endReached) {
        // Atteindre le bas de la liste charge la page suivante.
        item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
            LaunchedEffect(state.items.size) { onMore() }
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(36.dp)) }
        }
    }
}

/** Membre sans cadre : ligne à séparateur (comme Messages) ou case de grille centrée. */
@Composable
private fun PersonCard(
    card: MemberCard?,
    id: Long,
    grid: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable () -> Unit,
) {
    val name = card?.username ?: stringResource(R.string.member_number, id)
    val colors = MaterialTheme.colorScheme
    val verified = if (card?.selfiePassed == true) stringResource(if (card.photoMatched) R.string.verified_photo else R.string.verified_selfie) else null
    val status = subtitle ?: listOfNotNull(
        stringResource(if (card?.online == true) R.string.inbox_online else R.string.status_offline),
        card?.age?.let { pluralStringResource(R.plurals.register_age, it, it) },
        card?.country?.let(::flag),
    ).joinToString(" · ").ifEmpty { " " }
    if (grid) {
        Column(modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            ProfileAvatar(name, card?.photoUrl, 84.dp, online = card?.online == true)
            Spacer(Modifier.size(8.dp))
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center)
            if (verified != null) Text(verified, style = MaterialTheme.typography.labelSmall, color = colors.primary, maxLines = 1)
            Text(status, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.size(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { actions() }
        }
    } else {
        Row(modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(name, card?.photoUrl, 56.dp, online = card?.online == true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 14.dp)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (verified != null) Text(verified, style = MaterialTheme.typography.labelSmall, color = colors.primary)
                        Text(status, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { actions() }
                }
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = .36f), thickness = .5.dp)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
}

@Composable
private fun EmptyState(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.FavoriteBorder, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun FriendsPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground(intensity = 0.6f)
            FriendsScreen(
                graph = FriendGraph(incoming = listOf(4), friends = listOf(2, 3)),
                members = mapOf(
                    2L to MemberCard(2, "alice", age = 25, country = "FR", online = true, friend = true),
                    3L to MemberCard(3, "bob", age = 31, country = "BE", friend = true),
                    4L to MemberCard(4, "chloe", age = 22, country = "TN"),
                ),
                encounters = EncountersState(),
                busy = emptySet(),
                onLoadEncounters = {}, onMessage = {}, onCall = {}, onAnswer = { _, _ -> }, onCancel = {}, onFavorite = {},
            )
        }
    }
}
