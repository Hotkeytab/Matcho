package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.astral.compliments

internal data class Emblem(val icon: ImageVector, val color: Color)

internal fun emblem(key: String) = when (key) {
    "kind" -> Emblem(Icons.Rounded.Favorite, Color(0xFFFF527E))
    "fun" -> Emblem(Icons.Rounded.EmojiEmotions, Color(0xFFFF9138))
    "respect" -> Emblem(Icons.Rounded.Verified, Color(0xFF28C7AD))
    "talk" -> Emblem(Icons.Rounded.Forum, Color(0xFF409BFF))
    "culture" -> Emblem(Icons.Rounded.AutoStories, Color(0xFFA875FF))
    "sun" -> Emblem(Icons.Rounded.WbSunny, Color(0xFFFFBB28))
    else -> Emblem(Icons.Rounded.Star, Color(0xFFFFBC54))
}

@Composable
internal fun complimentLabel(key: String) = stringResource(compliments[key] ?: R.string.compliment_title)

@Composable
internal fun complimentCaption(key: String, mine: Boolean, peer: String) =
    stringResource(if (mine) R.string.compliment_sent else R.string.compliment_received, peer, complimentLabel(key))

@Composable
internal fun Medallion(badge: Emblem, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        val gold = Brush.linearGradient(listOf(Color.White, Color(0xFFFFC45B), Color.White))
        Box(Modifier.fillMaxSize(.84f)
            .background(Brush.linearGradient(listOf(badge.color, Color(0xFF311547))), CircleShape)
            .border(3.dp, gold, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize(.84f).border(1.dp, Color.White.copy(alpha = .45f), CircleShape))
            Icon(badge.icon, null, Modifier.fillMaxSize(.6f), tint = Color.White)
        }
        Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.TopEnd).fillMaxSize(.26f), tint = Color(0xFFFFDA82))
    }
}
