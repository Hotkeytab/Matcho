@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.mymatchapp.ui.friends

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.social.EncountersState
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoPink
import com.example.mymatchapp.ui.theme.MyMatchappTheme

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
    onInvite: (Long) -> Unit,
    onLike: (EncounterEntry) -> Unit,
    onFavorite: (EncounterEntry) -> Unit,
    modifier: Modifier = Modifier,
    onFilterEncounters: (favoritesOnly: Boolean, likesOnly: Boolean) -> Unit = { _, _ -> },
    onMoreEncounters: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tab) { if (tab == 2 && !encounters.loaded) onLoadEncounters() }

    Column(modifier.fillMaxSize()) {
        Text("Amis", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            val labels = listOf("Amis" to Icons.Rounded.Group, "Demandes" to Icons.Rounded.PersonAdd, "Rencontres" to Icons.Rounded.History)
            labels.forEachIndexed { index, (label, icon) ->
                SegmentedButton(
                    selected = tab == index,
                    onClick = { tab = index },
                    shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                    icon = {
                        if (index == 1 && graph.incoming.isNotEmpty()) {
                            BadgedBox(badge = { Badge { Text("${graph.incoming.size}") } }) { Icon(icon, null, Modifier.size(18.dp)) }
                        } else {
                            Icon(icon, null, Modifier.size(18.dp))
                        }
                    },
                ) { Text(label, maxLines = 1) }
            }
        }
        AnimatedContent(
            tab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 5 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 5 * dir } + fadeOut())
            },
            label = "friendsTab",
            modifier = Modifier.weight(1f),
        ) { current ->
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (current) {
                    0 -> friendsTab(graph.friends, members, onMessage, onCall)
                    1 -> requestsTab(graph, members, busy, onAnswer, onCancel)
                    else -> encountersTab(encounters, members, graph, busy, onInvite, onLike, onFavorite, onMessage, onFilterEncounters, onMoreEncounters)
                }
            }
        }
    }
}

private fun LazyListScope.friendsTab(
    friends: List<Long>,
    members: Map<Long, MemberCard>,
    onMessage: (Long) -> Unit,
    onCall: (Long) -> Unit,
) {
    if (friends.isEmpty()) {
        item { EmptyState("Pas encore d'amis", "Like les personnes que tu rencontres en vidéo : si c'est réciproque, vous devenez amis.") }
        return
    }
    // En ligne d'abord.
    val sorted = friends.sortedWith(compareByDescending<Long> { members[it]?.online == true }.thenBy { members[it]?.username })
    items(sorted, key = { it }) { id ->
        val card = members[id]
        PersonCard(card, id, Modifier.animateItem()) {
            FilledTonalIconButton(onClick = { onMessage(id) }) { Icon(Icons.AutoMirrored.Rounded.Chat, "Écrire") }
            FilledTonalIconButton(onClick = { onCall(id) }) { Icon(Icons.Rounded.Videocam, "Appel vidéo", tint = MatchoPink) }
        }
    }
}

private fun LazyListScope.requestsTab(
    graph: FriendGraph,
    members: Map<Long, MemberCard>,
    busy: Set<Long>,
    onAnswer: (Long, Boolean) -> Unit,
    onCancel: (Long) -> Unit,
) {
    if (graph.incoming.isEmpty() && graph.outgoing.isEmpty()) {
        item { EmptyState("Aucune demande", "Les invitations reçues et envoyées apparaîtront ici.") }
        return
    }
    if (graph.incoming.isNotEmpty()) {
        item { SectionTitle("Reçues") }
        items(graph.incoming, key = { "in$it" }) { id ->
            PersonCard(members[id], id, Modifier.animateItem()) {
                if (id in busy) {
                    LoadingIndicator(Modifier.size(36.dp))
                } else {
                    IconButton(onClick = { onAnswer(id, false) }) { Icon(Icons.Rounded.Close, "Refuser") }
                    FilledTonalIconButton(onClick = { onAnswer(id, true) }) { Icon(Icons.Rounded.Check, "Accepter", tint = MatchoPink) }
                }
            }
        }
    }
    if (graph.outgoing.isNotEmpty()) {
        item { SectionTitle("Envoyées") }
        items(graph.outgoing, key = { "out$it" }) { id ->
            PersonCard(members[id], id, Modifier.animateItem()) {
                OutlinedButton(onClick = { onCancel(id) }, enabled = id !in busy) { Text("Annuler") }
            }
        }
    }
}

private fun LazyListScope.encountersTab(
    state: EncountersState,
    members: Map<Long, MemberCard>,
    graph: FriendGraph,
    busy: Set<Long>,
    onInvite: (Long) -> Unit,
    onLike: (EncounterEntry) -> Unit,
    onFavorite: (EncounterEntry) -> Unit,
    onMessage: (Long) -> Unit,
    onFilter: (Boolean, Boolean) -> Unit,
    onMore: () -> Unit,
) {
    item(key = "filters") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.favoritesOnly,
                onClick = { onFilter(!state.favoritesOnly, state.likesOnly) },
                label = { Text("Favoris") },
                leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(18.dp), tint = MatchoAmber) },
            )
            FilterChip(
                selected = state.likesOnly,
                onClick = { onFilter(state.favoritesOnly, !state.likesOnly) },
                label = { Text("Likés") },
                leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp), tint = MatchoPink) },
            )
        }
    }
    if (state.loading && state.items.isEmpty()) {
        item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
        return
    }
    if (state.items.isEmpty()) {
        item {
            if (state.favoritesOnly || state.likesOnly) {
                EmptyState("Rien ici", "Aucune rencontre ne correspond à ces filtres.")
            } else {
                EmptyState("Aucune rencontre", "Tes rencontres vidéo passées s'afficheront ici, pour liker après coup.")
            }
        }
        return
    }
    items(state.items, key = { it.room }) { entry ->
        val card = members[entry.peer]
        PersonCard(
            card, entry.peer, Modifier.animateItem(),
            subtitle = listOfNotNull(
                if (entry.direct) "Appel entre amis" else "Rencontre aléatoire",
                relativeTime(entry.startedAt).takeIf { it.isNotEmpty() },
            ).joinToString(" · "),
        ) {
            IconButton(onClick = { onFavorite(entry) }, enabled = entry.peer !in busy) {
                Icon(
                    if (entry.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (entry.favorite) "Retirer des favoris" else "Ajouter aux favoris",
                    tint = if (entry.favorite) MatchoAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                entry.friend -> FilledTonalIconButton(onClick = { onMessage(entry.peer) }) { Icon(Icons.AutoMirrored.Rounded.Chat, "Écrire") }
                entry.liked -> Icon(Icons.Rounded.Favorite, "Liké", tint = MatchoPink, modifier = Modifier.padding(12.dp))
                else -> IconButton(onClick = { onLike(entry) }, enabled = entry.peer !in busy) {
                    Icon(Icons.Rounded.FavoriteBorder, "Liker", tint = MatchoPink)
                }
            }
            if (!entry.friend && entry.peer !in graph.outgoing && entry.peer !in graph.incoming) {
                FilledTonalButton(onClick = { onInvite(entry.peer) }, enabled = entry.peer !in busy, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Rounded.PersonAdd, null, Modifier.size(18.dp))
                }
            }
        }
    }
    if (!state.endReached) {
        // Atteindre le bas de la liste charge la page suivante.
        item(key = "more") {
            LaunchedEffect(state.items.size) { onMore() }
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(36.dp)) }
        }
    }
}

@Composable
private fun PersonCard(
    card: MemberCard?,
    id: Long,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable () -> Unit,
) {
    val name = card?.username ?: "Membre #$id"
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MemberAvatar(name, card?.photoUrl, 52.dp, online = card?.online == true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle ?: listOfNotNull(
                        if (card?.online == true) "En ligne" else null,
                        card?.age?.let { "$it ans" },
                        card?.country?.let(::flag),
                    ).joinToString(" · ").ifEmpty { " " },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { actions() }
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
                onLoadEncounters = {}, onMessage = {}, onCall = {}, onAnswer = { _, _ -> }, onCancel = {}, onInvite = {}, onLike = {}, onFavorite = {},
            )
        }
    }
}
