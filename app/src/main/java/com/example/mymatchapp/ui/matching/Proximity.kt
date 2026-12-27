package com.example.mymatchapp.ui.matching

import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.Discovery
import com.example.mymatchapp.data.api.Place
import com.example.mymatchapp.ui.astral.WeatherSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** « À 12 km », « À moins de 2 km » ; rien si l'une des positions est inconnue. */
internal fun distanceLabel(km: Int?): String? = when {
    km == null || km <= 0 -> null
    km <= 2 -> AppText.get(R.string.distance_under_2)
    else -> AppText.get(R.string.distance_km, km)
}

internal const val MIN_RADIUS = 5
internal const val MAX_RADIUS = 200

/** Paliers du curseur : fins près de chez soi, plus larges au loin. */
internal val RADIUS_STEPS = listOf(5, 10, 15, 20, 30, 40, 50, 75, 100, 150, 200)

internal fun nearestStep(km: Int) = RADIUS_STEPS.minBy { kotlin.math.abs(it - km) }

/**
 * Synchronise la position approximative avec le serveur. Permission accordée : envoie la position du réseau
 * (arrondie à environ 1 km). Permission retirée : demande au serveur de l'oublier. Délai borné à 12 s ;
 * une panne laisse simplement le filtre par pays.
 */
internal suspend fun syncPlace(context: Context, api: Discovery, known: Place?): Place? = try {
    withTimeoutOrNull(12_000) {
        if (WeatherSource.permitted(context)) {
            WeatherSource.locate(context)?.let { api.locate(it.latitude, it.longitude) } ?: known ?: api.place()
        } else if (known?.located == true) api.forgetPlace() else known ?: api.place()
    }
} catch (e: CancellationException) { throw e } catch (_: Exception) { null }

/**
 * Pastille de distance en tête de Matching : « 📍 50 km » ouvre le choix du rayon ; sans permission,
 * « Près de moi » la demande. Refuser laisse le Matching par pays, sans insister.
 */
@Composable
internal fun DistanceChip(place: Place?, enabled: Boolean, onRadius: (Int) -> Unit, onPermission: (Boolean) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(WeatherSource.permitted(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        onPermission(it)
    }
    var open by remember { mutableStateOf(false) }
    val located = granted && place?.located == true
    val chipDescription = if (located) stringResource(R.string.distance_radius) else stringResource(R.string.distance_enable)
    val chipState = if (located) pluralStringResource(R.plurals.km_spoken, place.radius, place.radius) else stringResource(R.string.distance_by_country)
    AssistChip(
        onClick = { if (located) open = true else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
        enabled = enabled,
        label = { Text(if (located) stringResource(R.string.distance_chip, place.radius) else stringResource(R.string.distance_near_me)) },
        leadingIcon = {
            Icon(if (located) Icons.Rounded.NearMe else Icons.Rounded.LocationOff, null, Modifier.size(AssistChipDefaults.IconSize))
        },
        modifier = Modifier.semantics {
            contentDescription = chipDescription
            stateDescription = chipState
        },
    )
    if (open && place != null) RadiusDialog(place.radius, onDismiss = { open = false }) {
        open = false
        if (it != place.radius) onRadius(it)
    }
}

@Composable
private fun RadiusDialog(current: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val slider = remember {
        SliderState(
            value = RADIUS_STEPS.indexOf(nearestStep(current)).toFloat(),
            steps = RADIUS_STEPS.size - 2,
            trackRange = 0f..RADIUS_STEPS.lastIndex.toFloat(),
        )
    }
    val km = RADIUS_STEPS[slider.value.roundToInt().coerceIn(0, RADIUS_STEPS.lastIndex)]
    val kmSpoken = pluralStringResource(R.plurals.km_spoken, km, km)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.NearMe, null) },
        title = { Text(stringResource(R.string.distance_max)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.distance_up_to, km), style = MaterialTheme.typography.headlineSmall)
                Slider(state = slider, onValueChange = { slider.value = it }, modifier = Modifier.semantics { stateDescription = kmSpoken })
                Text(stringResource(R.string.distance_privacy),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(km) }) { Text(stringResource(R.string.action_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Branche la distance dans un écran : état, synchronisation au chargement et changement de rayon. */
internal class ProximityState(private val api: Discovery) {
    var place by mutableStateOf<Place?>(null)
        private set

    suspend fun sync(context: Context) {
        syncPlace(context, api, place)?.let { place = it }
    }

    suspend fun radius(km: Int): Boolean = try {
        place = api.radius(km.coerceIn(MIN_RADIUS, MAX_RADIUS))
        true
    } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
}

@Composable
internal fun rememberProximity(api: Discovery): ProximityState = remember(api) { ProximityState(api) }
