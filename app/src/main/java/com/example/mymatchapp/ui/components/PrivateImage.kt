package com.example.mymatchapp.ui.components

import com.example.mymatchapp.ui.theme.success
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import com.example.mymatchapp.ui.astral.PhotoGreeting
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import com.example.mymatchapp.ui.astral.canPlay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mymatchapp.data.media.PrivateImages
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.lettering
import com.example.mymatchapp.ui.theme.SuccessGreen
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

/** Chargeur d'images privées fourni par MainActivity (null en preview). */
val LocalPrivateImages = staticCompositionLocalOf<PrivateImages?> { null }

/** Charge une image privée (JWT requis) ; affiche [placeholder] tant qu'elle n'est pas prête. */
@Composable
fun PrivateImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxSide: Int = 720,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit = {},
) {
    val images = LocalPrivateImages.current
    val bitmap by key(images, path, maxSide) { produceState<ImageBitmap?>(
        initialValue = path?.let { images?.cached(it, maxSide)?.asImageBitmap() },
        key1 = path, key2 = maxSide,
    ) {
        if (path != null && value == null && images != null) value = images.load(path, maxSide)?.asImageBitmap()
    } }
    Crossfade(bitmap, modifier, label = "privateImage") { image ->
        if (image != null) {
            Image(image, contentDescription, Modifier.fillMaxSize(), contentScale = contentScale)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { placeholder() }
        }
    }
}

/**
 * Avatar d'un membre : sa photo (si le serveur la rend visible), sinon son initiale en dégradé.
 * Anneau dégradé de marque et pastille verte si [online].
 */
@Composable
fun MemberAvatar(
    name: String,
    photoUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    online: Boolean = false,
    ring: Boolean = true,
) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    Box(modifier.size(size)) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (ring) Modifier.border(2.dp, MatchoGradients.brand(), CircleShape).padding(3.dp) else Modifier)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            PrivateImage(photoUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), maxSide = px.coerceAtLeast(96)) {
                Text(
                    name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        brush = MaterialTheme.colorScheme.lettering,
                        fontSize = (size.value * 0.4f).sp,
                    ),
                )
            }
        }
        if (online) {
            val pulse = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
            val effects = com.example.mymatchapp.ui.astral.LocalSky.current?.canPlay == true
            androidx.compose.runtime.LaunchedEffect(effects) {
                pulse.snapTo(1f)
                if (effects) repeat(2) {
                    pulse.animateTo(1.15f, androidx.compose.animation.core.tween(450))
                    pulse.animateTo(1f, androidx.compose.animation.core.tween(450))
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.26f)
                    .graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.success)
            )
        }
    }
}

/** Une photo privée ouvre sa version non recadrée. Une initiale laisse le clic à la ligne. */
@Composable
fun ProfileAvatar(
    name: String,
    photoUrl: String?,
    size: Dp,
    online: Boolean = false,
    ring: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    var expanded by remember(photoUrl, name) { mutableStateOf(false) }
    val action = if (photoUrl.isNullOrBlank()) Modifier else Modifier.combinedClickable(
        onClickLabel = stringResource(R.string.photo_enlarge_of, name),
        onClick = { expanded = true },
        onLongClick = onLongClick,
    )
    MemberAvatar(name, photoUrl, size, action, online, ring)
    if (!expanded || photoUrl.isNullOrBlank()) return
    PortraitDialog(name, photoUrl) { expanded = false }
}

@Composable
internal fun PortraitDialog(name: String, photoUrl: String, own: Boolean = false, dismiss: () -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        val images = LocalPrivateImages.current
        var attempt by remember { mutableStateOf(0) }
        var loading by remember { mutableStateOf(true) }
        val bitmap by produceState<ImageBitmap?>(null, images, photoUrl, attempt) {
            loading = true
            value = images?.load(photoUrl, 1600)?.asImageBitmap()
            loading = false
        }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            val photo = bitmap
            when {
                photo != null -> Image(photo, stringResource(R.string.photo_of, name), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                loading -> CircularProgressIndicator(color = Color.White)
                else -> androidx.compose.material3.Button(onClick = { attempt++ }) {
                    Text(stringResource(R.string.photo_unavailable_retry))
                }
            }
            if (own && photo != null) PhotoGreeting()
            IconButton(onClick = dismiss, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.photo_close), tint = Color.White)
            }
        }
    }
}
