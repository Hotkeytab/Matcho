package com.example.mymatchapp.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

// Motif transmis à la modération : toujours la valeur française (stable côté serveur) ; seul le libellé
// affiché suit la langue de l'appli.
private const val OTHER = "Autre"
private val reasons = listOf(
    "Nudité ou contenu sexuel" to R.string.report_reason_nudity,
    "Menaces ou incitation à la violence" to R.string.report_reason_violence,
    "Racisme ou discrimination" to R.string.report_reason_racism,
    "Harcèlement ou insultes" to R.string.report_reason_harassment,
    "Personne mineure" to R.string.report_reason_minor,
    "Usurpation d’identité" to R.string.report_reason_impersonation,
    "Spam ou arnaque" to R.string.report_reason_spam,
    OTHER to R.string.report_reason_other,
)

@Composable
fun ReportDialog(
    name: String = stringResource(R.string.report_this_person),
    onDismiss: () -> Unit,
    onBlock: () -> Unit,
    onConfirm: suspend (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    if (sent) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.report_sent_title)) },
            text = {
                Text(stringResource(R.string.report_sent_block, name))
            },
            confirmButton = {
                TextButton(onClick = {
                    onDismiss()
                    onBlock()
                }) { Text(stringResource(R.string.action_block)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.report_dont_block)) } },
        )
        return
    }

    var choice by remember(name) { mutableStateOf<String?>(null) }
    var details by remember(name) { mutableStateOf("") }
    val reason = when (choice) {
        OTHER -> details.trim().takeIf { it.isNotEmpty() }?.let { "Autre – $it" }
        else -> choice
    }
    val scroll = rememberScrollState()
    LaunchedEffect(choice) {
        if (choice == OTHER) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        }
    }
    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        icon = { Icon(Icons.Rounded.Flag, null) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.report_title, name))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        text = {
            Column(Modifier.verticalScroll(scroll)) {
                Text(stringResource(R.string.report_intro),
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.selectableGroup()) {
                    reasons.forEach { (value, label) ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                enabled = !sending, selected = choice == value, role = Role.RadioButton, onClick = { choice = value },
                            ).heightIn(min = 48.dp).padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = choice == value, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(label))
                        }
                    }
                }
                if (choice == OTHER) {
                    OutlinedTextField(
                        enabled = !sending, value = details, onValueChange = { if (it.length <= 247) details = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.report_details)) },
                        supportingText = { Text(stringResource(R.string.report_counter, details.length)) }, minLines = 2, maxLines = 4,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !sending && reason != null, onClick = {
                if (reason == null || sending || sent) return@TextButton
                sending = true
                error = null
                scope.launch {
                    try {
                        onConfirm(reason)
                        sent = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.toUserMessage()
                    } finally {
                        sending = false
                    }
                }
            }) { Text(stringResource(if (sending) R.string.once_sending else R.string.action_report)) }
        },
        dismissButton = { TextButton(enabled = !sending, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
