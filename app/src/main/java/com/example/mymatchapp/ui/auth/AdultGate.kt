package com.example.mymatchapp.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.R
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.chat.ConfirmDialog
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.settings.AccountScreen

/** Même règle que le serveur : 18 ans révolus d'après la date déclarée. Sans date, rien n'est ouvert. */
fun Me.isAdult(): Boolean = dateOfBirth != null && age?.let { it in 18..120 } == true

/**
 * Compte connecté sans majorité déclarée : le serveur refuse tout le social (403, X-Matcho-Restriction: adult).
 * On n'affiche pas l'appli, on propose seulement de déclarer sa date (si absente), de supprimer le compte
 * ou de se déconnecter. Le flux temps réel et la présence restent coupés tant que cet écran est actif.
 */
@Composable
fun AdultGate(
    me: Me,
    action: ActionState,
    onRefreshMe: () -> Unit,
    onDelete: () -> Unit,
    onLogout: () -> Unit,
) {
    val hub = (LocalContext.current.applicationContext as MatchoApplication).social
    DisposableEffect(hub) {
        hub.setRestricted(true)
        onDispose { hub.setRestricted(false) }
    }

    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Date enregistrée : l'écran se referme de lui-même (état relu par onRefreshMe).
    val missing = me.dateOfBirth == null
    LaunchedEffect(missing) { if (!missing) editing = false }

    AnimatedContent(editing && missing, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "adultGate") { edit ->
        if (edit) {
            BackHandler { editing = false }
            AccountScreen(me, onBack = { editing = false }, onSaved = onRefreshMe, modifier = Modifier.fillMaxSize())
        } else {
            Box(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(
                            if (missing) Icons.Rounded.Cake else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            stringResource(R.string.adult_gate_title),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            stringResource(if (missing) R.string.adult_gate_missing else R.string.adult_gate_minor),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (missing) GradientButton(
                            stringResource(R.string.adult_gate_declare),
                            onClick = { editing = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !action.busy,
                            icon = Icons.Rounded.Cake,
                        )
                        action.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        }
                        TextButton(onClick = { confirmDelete = true }, enabled = !action.busy) {
                            Text(stringResource(R.string.adult_gate_delete), color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = onLogout, enabled = !action.busy) {
                            Text(stringResource(R.string.action_logout))
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.adult_gate_delete_title),
            text = stringResource(R.string.adult_gate_delete_body),
            action = stringResource(R.string.adult_gate_delete_confirm),
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() },
        )
    }
}
