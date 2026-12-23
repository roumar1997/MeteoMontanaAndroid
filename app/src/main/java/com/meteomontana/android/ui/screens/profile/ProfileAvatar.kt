package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.ui.components.userRing
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PrivateProfile

/** Avatar del perfil propio (foto con aureola, cambiar foto, subida). Se dibuja en la capa sin recorte de [com.meteomontana.android.ui.components.UnclippedAvatarHost]. */
@Composable
internal fun ProfileAvatar(p: PrivateProfile, canChangePhoto: Boolean, onPhotoChanged: () -> Unit) {
    // Foto a pantalla completa con zoom al tocar el avatar.
    var zoomPhoto by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    zoomPhoto?.let { url ->
        com.meteomontana.android.ui.components.FullScreenPhotoDialog(url) { zoomPhoto = null }
    }
    // Tocar tu foto: menú «Cambiar foto / Ver foto» → selector → recorte → se sube (Álvaro, 2026-10-23; espejo de iOS).
    val photoVm: ProfilePhotoViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val uploading by photoVm.uploading.collectAsStateWithLifecycle()
    val photoFailed by photoVm.failed.collectAsStateWithLifecycle()
    var photoMenu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val openPicker = rememberProfilePhotoPicker { uri -> photoVm.change(uri, onPhotoChanged) }
    if (photoFailed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = photoVm::dismissError,
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = photoVm::dismissError) { Text(stringResource(android.R.string.ok)) }
            },
            title = { Text(stringResource(R.string.profile_photo_error_title)) },
            text = { Text(stringResource(R.string.profile_photo_error_body)) }
        )
    }
        // Avatar centrado (algo más pequeño: que el diario y ESTADÍSTICAS se vean sin bajar).
        val onAvatarTap = {
            if (canChangePhoto) photoMenu = true else if (p.photoUrl != null) zoomPhoto = p.photoUrl
        }
        Box {
            if (p.photoUrl != null) {
                androidx.compose.runtime.key(p.photoUrl) {
                    AsyncImage(
                        model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                            .data(p.photoUrl)
                            .memoryCachePolicy(coil.request.CachePolicy.WRITE_ONLY)
                            .crossfade(200)
                            .build(),
                        contentDescription = stringResource(R.string.profile_photo_title),
                        modifier = Modifier.userRing(p.uid, 76.dp).size(76.dp).clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable(onClick = onAvatarTap)
                    )
                }
            } else {
                Image(
                    painter = painterResource(com.meteomontana.android.core.designsystem.R.drawable.logo_cumbre),
                    contentDescription = stringResource(R.string.profile_photo_title),
                    modifier = Modifier.size(76.dp).clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable(enabled = canChangePhoto, onClick = onAvatarTap)
                )
            }
            if (uploading) {
                Box(
                    Modifier.size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp)) }
            }
            if (canChangePhoto) {
                // Icono de cámara: que se vea que la foto se puede tocar.
                Box(
                    Modifier.align(Alignment.BottomEnd).size(24.dp)
                        .clip(CircleShape).background(MaterialTheme.colorScheme.background)
                        .padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Filled.PhotoCamera, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(12.dp)
                    )
                }
            }
            com.meteomontana.android.ui.components.CumbreDropdownMenu(expanded = photoMenu, onDismissRequest = { photoMenu = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.profile_photo_change)) },
                    onClick = { photoMenu = false; openPicker() }
                )
                if (p.photoUrl != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.profile_photo_view)) },
                        onClick = { photoMenu = false; zoomPhoto = p.photoUrl }
                    )
                }
            }
        }
}
