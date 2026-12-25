package com.meteomontana.android.ui.components

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** Foto redonda con la aureola de su titulo. Debajo va la inicial: se ve si no hay foto, mientras llega y si no se puede traer. */
@Composable
fun PersonAvatar(photoUrl: String?, name: String?, uid: String?, size: androidx.compose.ui.unit.Dp) {
    // Quien solo sabe de quién es (un comentario) no trae la foto: la pone la misma llamada que la aureola.
    val photo = photoUrl ?: rememberUserBadge(uid)?.photoUrl
    Box((if (photo != null) Modifier.userRing(uid, size) else Modifier).size(size).clip(CircleShape).background(PEOPLE_LIGHT[personIndex(uid)]), contentAlignment = Alignment.Center) {
        Text(name?.trim()?.trimStart('@')?.firstOrNull()?.uppercase().orEmpty(), style = MaterialTheme.typography.titleSmall, color = Color.White)
        if (photo != null) AsyncImage(
            model = photo, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

private val PEOPLE_LIGHT = listOf(0xFFC2410C, 0xFF2F7D6B, 0xFF3D67B8, 0xFF8A4FA8, 0xFF96700F).map { Color(it) }
private val PEOPLE_DARK = listOf(0xFFF0A27A, 0xFF7CC9B6, 0xFF8FB2F2, 0xFFCFA0E6, 0xFFE0BC5E).map { Color(it) }

private fun personIndex(uid: String?) = uid.hashCode().mod(PEOPLE_LIGHT.size)

/** Color del nombre de una persona en un chat: siempre el mismo para la misma, y a juego con su inicial. */
@Composable
fun personColor(uid: String): Color =
    (if (MaterialTheme.colorScheme.background.luminance() < 0.5f) PEOPLE_DARK else PEOPLE_LIGHT)[personIndex(uid)]
