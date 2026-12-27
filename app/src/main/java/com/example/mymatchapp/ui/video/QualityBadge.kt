package com.example.mymatchapp.ui.video

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.video.CallQuality
import com.example.mymatchapp.data.video.StreamQuality
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

private val StreamQuality.label: String get() = when (this) {
    StreamQuality.Unknown -> AppText.get(R.string.quality_measuring)
    StreamQuality.Good -> AppText.get(R.string.quality_good)
    StreamQuality.Fair -> AppText.get(R.string.quality_fair)
    StreamQuality.Poor -> AppText.get(R.string.quality_poor)
    StreamQuality.Paused -> AppText.get(R.string.quality_paused)
}

private val StreamQuality.tint: Color get() = when (this) {
    StreamQuality.Good -> Color(0xFF81F1BF)
    StreamQuality.Fair -> Color(0xFFFFD17B)
    StreamQuality.Poor -> Color(0xFFFFA29C)
    else -> Color.White
}

@Composable
internal fun QualityBadge(quality: CallQuality) {
    var details by remember { mutableStateOf(false) }
    Surface(
        onClick = { details = true },
        color = Color(0xE51C0F24),
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            if (quality.reconnecting) {
                Text(stringResource(R.string.quality_reconnecting), style = MaterialTheme.typography.labelMedium)
            } else {
                QualityLine(stringResource(R.string.quality_me), quality.outgoing, quality.outgoingHeight)
                QualityLine(stringResource(R.string.quality_them), quality.incoming, quality.incomingHeight)
            }
        }
    }
    if (details) {
        AlertDialog(
            onDismissRequest = { details = false },
            title = { Text(stringResource(R.string.quality_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.quality_explain))
                    Text(when {
                        quality.reconnecting -> stringResource(R.string.quality_interrupted)
                        quality.outgoing == StreamQuality.Poor && quality.incoming == StreamQuality.Poor ->
                            stringResource(R.string.quality_both_poor)
                        quality.outgoing == StreamQuality.Poor -> stringResource(R.string.quality_out_poor)
                        quality.incoming == StreamQuality.Poor -> stringResource(R.string.quality_in_poor)
                        else -> stringResource(R.string.quality_adapts)
                    })
                    quality.latencyMs?.let { Text(stringResource(R.string.quality_latency, it)) }
                    Text(stringResource(R.string.quality_no_blame))
                }
            },
            confirmButton = { TextButton(onClick = { details = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

@Composable
private fun QualityLine(name: String, level: StreamQuality, height: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, Modifier.widthIn(min = 50.dp), style = MaterialTheme.typography.labelMedium)
        Text(level.label, color = level.tint, style = MaterialTheme.typography.labelMedium)
        if (height != null) Text("${height}p", style = MaterialTheme.typography.labelSmall)
    }
}
