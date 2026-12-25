package com.meteomontana.android.ui.screens.propose

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.LineNumbering
import com.meteomontana.android.domain.util.PhotoPlacement
import com.meteomontana.android.ui.components.TopoLine
import com.meteomontana.android.ui.components.TopoPhotoCanvas
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.readPhotoLocation
import com.meteomontana.android.ui.screens.schools.rememberLocatedCamera
import com.meteomontana.android.ui.components.rememberSelectorDeFoto
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.schools.PhotoSourceSheet
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor

internal fun BoulderBloqueForm.toTopoLine() = TopoLine(name, grade, startType, linePath)

/** Las fotos de la piedra: elegir una, añadir, ordenar y cambiarla; debajo, la elegida con sus líneas dibujadas. */
@Composable
internal fun FacesCard(editor: StoneFacesEditor, focus: EditorFocus) {
    val faces = editor.faces
    val selected = focus.face
    val onSelect = focus::open
    val onDraw = { focus.draw(null) }
    val face = faces.getOrNull(selected) ?: return
    var asking by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    PageCard(stringResource(R.string.pr_photos)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            faces.forEachIndexed { i, f -> FaceThumb(f, i, i == selected) { onSelect(i) } }
            AddFace { adding = true }
        }
        if (faces.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.pr_photo_of, selected + 1, faces.size), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            )
            if (selected > 0) FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(R.string.pr_photo_earlier), { editor.moveFace(selected, selected - 1); onSelect(selected - 1) })
            if (selected < faces.lastIndex) FloatingHeaderIcon(CumbreIcons.ChevronRight, stringResource(R.string.pr_photo_later), { editor.moveFace(selected, selected + 1); onSelect(selected + 1) })
            FloatingHeaderIcon(CumbreIcons.Trash, stringResource(R.string.pr_photo_remove), { removing = true }, tint = MaterialTheme.colorScheme.error)
        }
        if (face.photo == null) EmptyPhoto { asking = true } else {
            Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = stringResource(R.string.pr_draw), onClick = onDraw)) {
                TopoPhotoCanvas(
                    face.photo, face.lines.map { it.toTopoLine() }, firstNumber = editor.number(selected, 0), numberStep = LineNumbering.step(editor.descending)
                )
            }
            if (face.replaced) SheetNote(stringResource(R.string.pr_photo_replaced))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton(stringResource(R.string.pr_change_photo), { asking = true }, Modifier.weight(1f), WideButtonLook.Soft)
                if (face.lines.isNotEmpty()) WideButton(stringResource(R.string.pr_draw), onDraw, Modifier.weight(1.2f))
            }
        }
    }
    FacePhotoSource(asking, { asking = false }) { uri, aspect ->
        val first = face.photo == null
        editor.setPhoto(selected, uri, aspect)
        if (first) { onDraw(); focus.askFirst(editor) }
    }
    FacePhotoSource(adding, { adding = false }) { uri, aspect -> focus.addPhoto(editor, uri, aspect) }
    if (removing) ConfirmSheet(
        stringResource(R.string.pr_photo_remove), stringResource(R.string.pr_photo_remove_note), stringResource(R.string.pr_photo_remove),
        onConfirm = { editor.removeFace(selected); onSelect((selected - 1).coerceAtLeast(0)) }, onDismiss = { removing = false }
    )
}

/** Cámara o galería, igual al crear que al editar. La foto entra ya copiada: el permiso para leerla caduca al cerrar la app. */
@Composable
internal fun FacePhotoSource(asking: Boolean, onClose: () -> Unit, onPhoto: (Uri, String?) -> Unit) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val pick = rememberSelectorDeFoto(onError = { failed = true }) { uri ->
        failed = false
        if (uri != null) onPhoto(uri, readPhotoLocation(context, uri)?.cameraDegrees?.let { PhotoPlacement.aspectFromCameraDirection(it) })
    }
    val shoot = rememberLocatedCamera(onPhoto = { uri, where ->
        failed = false
        onPhoto(uri, where?.cameraDegrees?.let { PhotoPlacement.aspectFromCameraDirection(it) })
    })
    if (failed) Text(stringResource(R.string.pr_photo_unreadable), Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 13.5.sp)
    if (asking) PhotoSourceSheet(onDismiss = onClose, onCamera = { onClose(); shoot() }, onGallery = { onClose(); pick() })
}

private val ThumbShape = RoundedCornerShape(12.dp)

@Composable
private fun FaceThumb(face: EditorFace, index: Int, on: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.fl_photo_number, index + 1)
    Box(
        Modifier.size(66.dp, 56.dp).clip(ThumbShape).background(MaterialTheme.colorScheme.background)
            .border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, ThumbShape).clickable(role = Role.Tab, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (face.photo != null) AsyncImage(face.photo, contentDescription = label, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        else Icon(CumbreIcons.Photo, contentDescription = label, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "${index + 1}", Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 6.dp),
            color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        )
    }
}

@Composable
private fun AddFace(onClick: () -> Unit) = Box(
    Modifier.size(66.dp, 56.dp).clip(ThumbShape).background(softTerraColor()).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center
) { Icon(CumbreIcons.Plus, stringResource(R.string.pr_add_photo), Modifier.size(22.dp), tint = onSoftTerraColor()) }

@Composable
internal fun EmptyPhoto(onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(softTerraColor()).clickable(role = Role.Button, onClick = onClick).padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Icon(CumbreIcons.Camera, null, Modifier.size(28.dp), tint = onSoftTerraColor())
    Text(stringResource(R.string.pr_put_photo), color = onSoftTerraColor(), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
}

/** Las líneas de la foto elegida: tocar una abre sus datos. */
@Composable
internal fun LinesCard(editor: StoneFacesEditor, focus: EditorFocus) {
    val face = editor.faces.getOrNull(focus.face) ?: return
    PageCard(stringResource(if (editor.faces.size > 1) R.string.pr_lines_of_photo else R.string.pr_lines)) {
        if (editor.isWall && face.lines.size > 1) SheetNote(stringResource(if (editor.descending) R.string.pr_numbered_rtl else R.string.pr_numbered_ltr))
        face.lines.forEachIndexed { i, line ->
            val change = if (editor.keepsBlankLines) null else lineChange(editor.before(line), line)
            LineSummary(editor.number(focus.face, i), line, face.photo != null, change) { focus.line = line.id }
            if (i < face.lines.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
        WideButton(stringResource(R.string.pr_add_line), { focus.addLine(editor) }, Modifier.fillMaxWidth(), WideButtonLook.Soft, icon = CumbreIcons.Plus)
    }
}

/** La hoja de la línea abierta, igual desde el repaso que dibujando. */
@Composable
internal fun OpenLineSheet(editor: StoneFacesEditor, focus: EditorFocus) {
    val face = focus.face
    val current = editor.faces.getOrNull(face) ?: return
    val i = current.lines.indexOfFirst { it.id == focus.line }
    var deleting by remember { mutableStateOf<BoulderBloqueForm?>(null) }
    fun update(change: (MutableList<BoulderBloqueForm>) -> Unit) = editor.setLines(face, current.lines.toMutableList().also(change))
    val line = current.lines.getOrNull(i)
    if (line != null) LineSheet(editor.number(face, i), line, LineEdits(
        onChange = { changed -> update { it[i] = changed } },
        // Una línea que ya está publicada tiene detrás el diario de la gente: borrarla se confirma.
        onDelete = { focus.line = null; if (line.isBlank) update { it.removeAt(i) } else deleting = line },
        onUp = if (i > 0) ({ update { it.add(i - 1, it.removeAt(i)) } }) else null,
        onDown = if (i < current.lines.lastIndex) ({ update { it.add(i + 1, it.removeAt(i)) } }) else null,
        onDraw = if (current.photo != null && line.linePath.size < 2) ({ focus.draw(current.lines.first { it.linePath.size < 2 }.id) }) else null,
        onClose = { focus.closeLine(editor) }, onAnother = { focus.addLine(editor) }, undrawn = current.lines.count { it.linePath.size < 2 }
    ))
    deleting?.let { gone ->
        ConfirmSheet(
            stringResource(R.string.pr_delete_line), stringResource(if (gone.existingLineId != null) R.string.pr_delete_existing_note else R.string.pr_delete_new_note),
            stringResource(R.string.pr_delete_line), onConfirm = { editor.setLines(face, current.lines.filter { it.id != gone.id }) }, onDismiss = { deleting = null }
        )
    }
}
