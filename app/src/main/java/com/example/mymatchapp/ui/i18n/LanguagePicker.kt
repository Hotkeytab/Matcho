package com.example.mymatchapp.ui.i18n

import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.R

/**
 * Liste Français / العربية / English, ancrée sous [anchor]. Chaque langue est
 * écrite dans sa propre langue pour rester reconnaissable quelle que soit la langue active.
 */
@Composable
private fun LanguageMenu(modifier: Modifier = Modifier, anchor: @Composable (current: AppLanguage.Option, open: () -> Unit) -> Unit) {
    val activity = LocalActivity.current ?: return
    val context = LocalContext.current
    val current = remember(context) { AppLanguage.current(context) }
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        anchor(current) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppLanguage.Option.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    trailingIcon = if (option == current) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                    onClick = {
                        open = false
                        if (option != current) AppLanguage.set(activity, option)
                    },
                )
            }
        }
    }
}

/** Bouton discret « Langue » (écran de connexion). */
@Composable
fun LanguagePicker(modifier: Modifier = Modifier) {
    val title = stringResource(R.string.language_title)
    LanguageMenu(modifier) { current, open ->
        TextButton(onClick = open, modifier = Modifier.semantics { contentDescription = title }) {
            Icon(Icons.Rounded.Translate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(current.label), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Ligne « Langue » des réglages du profil, même présentation que les autres liens. */
@Composable
fun LanguageSettingsRow(modifier: Modifier = Modifier) {
    LanguageMenu(modifier) { current, open ->
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = open).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Translate, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.language_title), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(current.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
