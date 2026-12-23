package com.meteomontana.android.ui.screens.detail.ascent

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.data.local.saveCelebrationToGallery
import com.meteomontana.android.ui.components.CumbreDropdownMenu
import com.meteomontana.android.ui.components.FeatureOffNotice
import com.meteomontana.android.ui.components.MentionSuggestions
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.detail.stone.SheetField
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor
import java.io.File

/** La foto y si sale en el feed. El texto solo aparece si se va a publicar. */
@Composable
internal fun AscentFeedCard(form: AscentForm, canShare: Boolean, offMessage: String?, onChange: (AscentForm) -> Unit) {
    Column(Modifier.fillMaxWidth().floatingCard().guideTarget("ascent.share").padding(horizontal = 14.dp, vertical = 4.dp)) {
        PhotoRow(form.photo) { onChange(form.withPhoto(it, canShare)) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().toggleable(form.share, enabled = canShare, role = Role.Switch) { onChange(form.copy(share = it)) }.defaultMinSize(minHeight = 50.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RowLabel(Icons.Outlined.DynamicFeed, stringResource(R.string.fl_share_feed), Modifier.weight(1f))
            Switch(
                form.share, onCheckedChange = null, enabled = canShare,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = terraFillColor(), checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = MaterialTheme.colorScheme.outline, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent
                )
            )
        }
        if (!canShare) FeatureOffNotice(offMessage, Modifier.padding(bottom = 10.dp))
        else if (form.photo != null && !form.share) SheetNote(stringResource(R.string.fl_photo_needs_feed))
        if (form.share) Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val write = { text: String -> if (text.length <= CAPTION_MAX) onChange(form.copy(caption = text)) }
            MentionSuggestions(text = form.caption, onReplace = write)
            SheetField(form.caption, write, stringResource(R.string.fl_caption_hint), maxLines = 5)
        }
    }
}

private const val CAPTION_MAX = 500

@Composable
private fun RowLabel(icon: ImageVector, label: String, modifier: Modifier) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
    }

/** «Añadir foto»: cámara o galería. Con foto puesta, su miniatura y cambiarla o quitarla. */
@Composable
private fun PhotoRow(photo: Uri?, onPhoto: (Uri?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val picker = rememberAscentPhoto(onPhoto)
    Box {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { menu = true }.defaultMinSize(minHeight = 50.dp).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RowLabel(Icons.Outlined.CameraAlt, stringResource(if (photo == null) R.string.fl_add_photo else R.string.fl_photo_set), Modifier.weight(1f))
            if (photo != null) AsyncImage(photo, stringResource(R.string.feed_celebration_photo), Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
        }
        CumbreDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.feed_take_photo)) }, { menu = false; picker.camera() }, leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) })
            DropdownMenuItem({ Text(stringResource(R.string.feed_pick_from_gallery)) }, { menu = false; picker.gallery() }, leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) })
            if (photo != null) DropdownMenuItem({ Text(stringResource(R.string.fl_remove_photo)) }, { menu = false; onPhoto(null) })
        }
    }
}

private class AscentPhotoPicker(val camera: () -> Unit, val gallery: () -> Unit)

/** La cámara del sistema sobre un fichero nuestro, o el selector de fotos. */
@Composable
private fun rememberAscentPhoto(onPhoto: (Uri?) -> Unit): AscentPhotoPicker {
    val context = LocalContext.current
    // Saveable: con la cámara abierta MIUI mata el proceso a menudo y se perdía la foto.
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pending
        if (ok && uri != null) {
            onPhoto(uri)
            saveCelebrationToGallery(context, uri) // Copia en el carrete, por si acaso.
        } else if (ok) Toast.makeText(context, R.string.feed_photo_failed, Toast.LENGTH_LONG).show()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) onPhoto(it) }
    return AscentPhotoPicker(
        camera = { newPhotoUri(context).let { pending = it; runCatching { camera.launch(it) } } },
        gallery = { runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
    )
}

private fun newPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "feed").apply { mkdirs() }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(dir, "celebration-${System.currentTimeMillis()}.jpg"))
}
