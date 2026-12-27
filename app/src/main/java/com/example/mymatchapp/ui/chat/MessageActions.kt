package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.TextPolicy
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

internal val ACCOUNT_SHARING_WARNING: String
    get() = AppText.get(R.string.chat_no_account_sharing)

internal fun textWarning(text: String): String? = when {
    TextPolicy.sharesAccount(text) -> ACCOUNT_SHARING_WARNING
    TextPolicy.mask(text).length > 2_000 -> AppText.get(R.string.chat_too_long)
    else -> null
}

/** Indication pour le menu. Le serveur contrôle lui-même l’heure de l’envoi initial. */
internal fun remainingActionTime(message: DirectMessage, me: Long, now: Long): Long {
    if (message.id <= 0 || message.sender != me || message.kind == DirectMessage.WITHDRAWN) return 0
    val sent = parseInstant(message.sentAt) ?: return 0
    return (3_600_000L - (now - sent)).coerceIn(0L, 3_600_000L)
}

@Composable
internal fun ActionRow(label: String, icon: ImageVector, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color)
        Text(label, color = color, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun MessageOptions(message: DirectMessage, me: Long, serverTime: () -> Long?, select: (MessageChange) -> Unit) {
    val remaining = remember(message.id, message.sentAt, me) {
        serverTime()?.let { remainingActionTime(message, me, it) } ?: 0L
    }
    var allowed by remember(remaining) { mutableStateOf(remaining > 0) }
    LaunchedEffect(remaining) {
        delay(remaining)
        allowed = false
    }
    if (allowed && message.canReact && message.kind == DirectMessage.TEXT) {
        ActionRow(stringResource(R.string.action_edit), Icons.Rounded.Edit) { select(MessageChange.Edit(message.body)) }
    }
    ActionRow(stringResource(R.string.msg_delete_for_me), Icons.Rounded.Delete) { select(MessageChange.ForMe) }
    if (allowed) {
        ActionRow(stringResource(R.string.msg_delete_for_all), Icons.Rounded.DeleteForever, destructive = true) {
            select(MessageChange.ForEveryone)
        }
    }
}

@Composable
internal fun MessageChangeDialog(
    message: DirectMessage,
    change: MessageChange,
    onDismiss: () -> Unit,
    onConfirm: suspend (MessageChange) -> Unit,
) {
    val editing = change is MessageChange.Edit
    val everyone = change == MessageChange.ForEveryone
    var draft by remember(message.id) { mutableStateOf((change as? MessageChange.Edit)?.text.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val title = when (change) {
        is MessageChange.Edit -> stringResource(R.string.msg_edit_title)
        MessageChange.ForMe -> stringResource(R.string.msg_delete_for_me_title)
        MessageChange.ForEveryone -> stringResource(R.string.msg_delete_for_all_title)
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editing) {
                    OutlinedTextField(
                        value = draft, onValueChange = { if (it.length <= 2000) draft = it },
                        label = { Text(stringResource(R.string.msg_label)) }, maxLines = 6, enabled = !busy,
                        supportingText = { Text(stringResource(R.string.msg_counter, draft.length)) },
                    )
                } else {
                    Text(stringResource(if (everyone) R.string.msg_delete_all_body else R.string.msg_delete_me_body))
                    if (message.kind == DirectMessage.GIFT) Text(stringResource(R.string.msg_gift_unchanged))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && (!editing || (draft.isNotBlank() && draft.trim() != message.body)),
                onClick = {
                    if (editing) {
                        error = textWarning(draft.trim())
                        if (error != null) return@TextButton
                    }
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            onConfirm(if (editing) MessageChange.Edit(TextPolicy.mask(draft.trim())) else change)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = when ((e as? ApiException)?.code) {
                                422 -> ACCOUNT_SHARING_WARNING
                                410 -> AppText.get(R.string.msg_hour_passed)
                                404 -> AppText.get(R.string.msg_unavailable)
                                403 -> AppText.get(R.string.msg_not_allowed)
                                else -> e.toUserMessage()
                            }
                            busy = false
                        }
                    }
                },
            ) {
                Text(stringResource(if (busy) R.string.action_in_progress else if (editing) R.string.action_save else R.string.action_delete),
                    color = if (!editing && !busy) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
