package com.meteomontana.android.ui.components

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.Icons
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FileRef
import com.meteomontana.android.domain.model.Note


/** Una nota con el aspecto de una publicacion del feed: autor, texto, foto y «me gusta». */
@Composable
internal fun NoteCard(n: Note, onPhotoClick: () -> Unit, onVote: (Int) -> Unit,
                      canReport: Boolean, onReport: () -> Unit) {
    Column(Modifier.fillMaxWidth().floatingCard().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PersonAvatar(n.authorPhotoUrl, n.author, n.uid, 36.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(n.author ?: stringResource(R.string.notes_section_anonimo),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
                    VerifiedCheck(n.uid, 14.dp)
                }
                val handle = n.authorUsername?.let { "@$it · " }.orEmpty()
                Text(handle + relativeTime(n.createdAt), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (canReport) {
                Icon(CumbreIcons.Flag, stringResource(R.string.notes_section_v2_denunciar),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onReport).padding(11.dp).size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(n.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
        n.photoUrl?.let { url ->
            Spacer(Modifier.height(8.dp))
            AsyncImage(
                model = url, contentDescription = stringResource(R.string.notes_section_v2_foto_de_la_nota_tocar),
                modifier = Modifier.fillMaxWidth().height(180.dp)
                    .clip(RoundedCornerShape(12.dp)).clickable(onClick = onPhotoClick),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.height(4.dp))
        NoteLike(n.upvotesCount, liked = n.myVote == 1) { onVote(1) }
    }
}

/** «Me gusta» de una nota; tocarlo otra vez lo quita. */
@Composable
private fun NoteLike(count: Int, liked: Boolean, onClick: () -> Unit) {
    val tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 40.dp).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(if (liked) Icons.Filled.Favorite else CumbreIcons.Heart, stringResource(R.string.feed_like), Modifier.size(22.dp), tint = tint)
        if (count > 0) Text("$count", style = MaterialTheme.typography.labelLarge, color = tint)
    }
}

/** Tarjeta para escribir: el texto arriba y, abajo, la foto y «Guardar nota». */
@Composable
internal fun NoteComposer(schoolName: String?, onPublish: (String, FileRef?, (Boolean) -> Unit) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    var photoUri by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) photoUri = uri }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
            if (text.isEmpty()) Text(
                if (schoolName != null) stringResource(R.string.notes_write_hint, schoolName) else stringResource(R.string.notes_section_comparte_algo_util_orientacion),
                style = MaterialTheme.typography.bodyMedium, color = muted
            )
            BasicTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), maxLines = 8
            )
        }
        photoUri?.let { AttachedPhoto(it) { photoUri = null } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FloatingHeaderIcon(CumbreIcons.Camera, stringResource(R.string.notes_add_photo), { photoLauncher.launch("image/*") })
            Spacer(Modifier.weight(1f))
            val ready = text.isNotBlank() && !sending
            FloatingTextButton(stringResource(R.string.fl_save_note), enabled = ready) {
                sending = true
                onPublish(text.trim(), photoUri?.let { FileRef(it.toString()) }) { done ->
                    sending = false
                    if (done) { text = ""; photoUri = null; focus.clearFocus() }
                }
            }
        }
    }
}

@Composable
private fun AttachedPhoto(uri: android.net.Uri, onRemove: () -> Unit) {
    Box {
        AsyncImage(
            model = uri, contentDescription = stringResource(R.string.notes_section_v2_foto_adjunta), contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp))
        )
        Icon(
            CumbreIcons.Close, stringResource(R.string.sguide_clear), tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = onRemove).padding(6.dp)
        )
    }
}
