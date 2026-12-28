package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.FullScreenPhotoDialog
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.userRing
import com.meteomontana.android.ui.icons.CumbreIcons

/** La foto del perfil. La mía se toca para cambiarla o verla; la de otra persona, para verla. */
@Composable
internal fun ProfilePhoto(p: ProfilePerson, onChanged: () -> Unit, size: Dp = 58.dp, animated: Boolean = false) {
    val vm: ProfilePhotoViewModel = hiltViewModel()
    val uploading by vm.uploading.collectAsStateWithLifecycle()
    val failed by vm.failed.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    val pick = rememberProfilePhotoPicker { vm.change(it, onChanged) }
    val canChange = p.own && !p.offline
    val onTap = { if (canChange) menu = true else if (p.photoUrl != null) zoom = true }

    Box {
        Avatar(p, size, animated, enabled = canChange || p.photoUrl != null, onTap)
        if (uploading) Box(Modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        }
        // Una cámara pequeña: que se vea que la foto se puede tocar.
        if (canChange) Box(
            Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center
        ) { Icon(CumbreIcons.Camera, null, tint = Color.White, modifier = Modifier.size(11.dp)) }
    }
    if (menu) FloatingSheet(stringResource(R.string.profile_photo_title), { menu = false }) {
        SheetAction(CumbreIcons.Photo, stringResource(R.string.profile_photo_change), { menu = false; pick() })
        if (p.photoUrl != null) SheetAction(CumbreIcons.Expand, stringResource(R.string.profile_photo_view), { menu = false; zoom = true })
    }
    if (zoom) p.photoUrl?.let { FullScreenPhotoDialog(it) { zoom = false } }
    if (failed) FloatingSheet(stringResource(R.string.profile_photo_error_title), vm::dismissError) { SheetNote(stringResource(R.string.profile_photo_error_body)) }
}

@Composable
private fun Avatar(p: ProfilePerson, size: Dp, animated: Boolean, enabled: Boolean, onTap: () -> Unit) {
    val description = stringResource(R.string.profile_photo_title)
    val frame = Modifier.size(size).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(enabled = enabled, onClick = onTap)
    if (p.photoUrl == null) {
        Box(Modifier.semantics { contentDescription = description }.clickable(enabled = enabled, onClick = onTap)) { PersonAvatar(null, p.name, p.uid, size) }
        return
    }
    // La foto nueva se sube a la misma dirección: no se lee de la memoria para no enseñar la de antes.
    key(p.photoUrl) {
        AsyncImage(
            ImageRequest.Builder(LocalContext.current).data(p.photoUrl).memoryCachePolicy(CachePolicy.WRITE_ONLY).crossfade(200).build(),
            description, Modifier.userRing(p.uid, size, animated).then(frame)
        )
    }
}
