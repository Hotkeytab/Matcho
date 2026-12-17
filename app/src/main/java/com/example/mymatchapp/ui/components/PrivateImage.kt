package com.example.mymatchapp.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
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
import com.example.mymatchapp.ui.theme.SuccessGreen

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
    val bitmap by produceState<ImageBitmap?>(
        initialValue = path?.let { images?.cached(it, maxSide)?.asImageBitmap() },
        key1 = path, key2 = maxSide,
    ) {
        if (path != null && value == null && images != null) value = images.load(path, maxSide)?.asImageBitmap()
    }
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
                        brush = MatchoGradients.brand(),
                        fontSize = (size.value * 0.4f).sp,
                    ),
                )
            }
        }
        if (online) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.26f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(SuccessGreen)
            )
        }
    }
}
