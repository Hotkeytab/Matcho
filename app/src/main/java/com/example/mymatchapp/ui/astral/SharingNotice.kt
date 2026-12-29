package com.example.mymatchapp.ui.astral

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

@Composable
internal fun SharingNotice(session: AstralSession) {
    var dismissed by remember { mutableStateOf(false) }
    if (dismissed) return
    AlertDialog(
        onDismissRequest = { dismissed = true },
        title = { Text(stringResource(R.string.duo_title)) },
        text = { Text(stringResource(R.string.duo_body) + (session.error?.let { "\n$it" } ?: "")) },
        confirmButton = {
            TextButton(enabled = !session.busy, onClick = { session.act("shareWithFriends","1") }) {
                Text(stringResource(R.string.duo_yes))
            }
        },
        dismissButton = {
            TextButton(enabled = !session.busy, onClick = { session.act("shareWithFriends","0") }) {
                Text(stringResource(R.string.duo_no))
            }
        }
    )
}
