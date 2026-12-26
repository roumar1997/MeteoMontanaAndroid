@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
package com.meteomontana.android.ui.screens.propose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.domain.util.TourNext
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm

/**
 * Las líneas de una foto, antes de dibujarlas: se ven todas en una lista y se despliega la que se quiera rellenar o corregir.
 * Es la misma página al ir foto a foto que al volver a una desde el repaso.
 */
@Composable
internal fun PhotoLinesPage(editor: StoneFacesEditor, focus: EditorFocus, title: String, onKeep: (() -> Unit)?, onBack: () -> Unit) {
    val face = focus.face
    val current = editor.faces.getOrNull(face) ?: return
    val lines = current.lines
    var deleting by remember { mutableStateOf<BoulderBloqueForm?>(null) }
    fun update(change: (MutableList<BoulderBloqueForm>) -> Unit) = editor.setLines(face, lines.toMutableList().also(change))
    EditorPage(title, onBack, onKeep, footer = { PhotoLinesFooter(editor, focus, current) }) {
        // Con varias fotos se elige aquí cuál se rellena y se dibuja, sin tener que ir en orden.
        if (editor.faces.size > 1) PageCard {
            FaceStrip(editor.faces, face, { focus.visit(editor, it) })
            SheetNote(undrawnNote(editor) ?: stringResource(R.string.pr_all_drawn))
        } else if (current.photo != null) PageCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(current.photo, null, Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                Text(
                    stringResource(R.string.pr_photo_lines_note), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp)
                )
            }
        }
        PageCard(stringResource(if (editor.faces.size > 1) R.string.pr_lines_of_photo else R.string.pr_lines)) {
            lines.forEachIndexed { i, line ->
                key(line.id) {
                    val open = line.id == focus.line
                    Column(Modifier.fillMaxWidth().keepInSight(open)) {
                        LineSummary(
                            editor.number(face, i), line, current.photo != null, change = if (editor.keepsBlankLines) null else lineChange(editor.before(line), line), expanded = open,
                            // Una línea que ya está publicada tiene detrás el diario de la gente: borrarla se confirma.
                            onDelete = { if (line.isBlank) focus.delete(editor, line.id) else deleting = line },
                            onName = { name -> update { it[i] = line.copy(name = name) } }
                        ) { focus.toggle(line.id) }
                        if (open) Column(Modifier.padding(bottom = 12.dp)) {
                            LineForm(
                                line, onChange = { changed -> update { it[i] = changed } },
                                onUp = if (i > 0) ({ update { it.add(i - 1, it.removeAt(i)) } }) else null,
                                onDown = if (i < lines.lastIndex) ({ update { it.add(i + 1, it.removeAt(i)) } }) else null
                            )
                        }
                    }
                    if (i < lines.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
    deleting?.let { gone ->
        ConfirmSheet(
            stringResource(R.string.pr_delete_line), stringResource(if (gone.existingLineId != null) R.string.pr_delete_existing_note else R.string.pr_delete_new_note),
            stringResource(R.string.pr_delete_line), onConfirm = { focus.delete(editor, gone.id) }, onDismiss = { deleting = null }
        )
    }
}

/** Siempre a la vista: otra línea, dibujar las que falten y seguir. Lo que toca va en terra. */
@Composable
private fun PhotoLinesFooter(editor: StoneFacesEditor, focus: EditorFocus, face: EditorFace) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val lines = face.lines
    val undrawn = if (face.photo == null) emptyList() else lines.indices.filter { lines[it].linePath.size < 2 }
    val onward = stringResource(focus.next(editor).label)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WideButton(
            stringResource(R.string.pr_another_line), { focus.another(editor) }, Modifier.weight(1f), WideButtonLook.Soft, icon = CumbreIcons.Plus,
            enabled = lines.none { it.id == focus.line && it.isBlank }
        )
        if (undrawn.isEmpty()) WideButton(onward, { focus.advance(editor) }, Modifier.weight(1.2f))
        else WideButton(
            when {
                undrawn.size > 1 -> stringResource(R.string.pr_draw_all, undrawn.size)
                lines.size > 1 -> stringResource(R.string.pr_draw_next, editor.number(focus.face, undrawn.first()))
                else -> stringResource(R.string.pr_draw_it)
            },
            { focus.draw(lines[undrawn.first()].id) }, Modifier.weight(1.2f), icon = CumbreIcons.Pencil
        )
    }
    // Escribiendo, el teclado deja media pantalla: basta con una fila.
    if (undrawn.isNotEmpty() && !WindowInsets.isImeVisible) WideButton(onward, { focus.advance(editor) }, Modifier.fillMaxWidth(), WideButtonLook.Soft)
}

internal val TourNext.label: Int
    get() = when (this) {
        TourNext.NEXT_PHOTO -> R.string.pr_next_photo
        TourNext.SKIP_PHOTO -> R.string.pr_skip_photo
        TourNext.REVIEW -> R.string.pr_review
    }

/** Al desplegar una fila, la página se desliza hasta ella: la nueva va la última y quedaría por debajo del borde. */
@Composable
private fun Modifier.keepInSight(open: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val enough = with(LocalDensity.current) { 340.dp.toPx() }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        // Un par de fotogramas: la fila todavía no mide lo que va a medir.
        repeat(2) { withFrameNanos {} }
        requester.bringIntoView(Rect(0f, 0f, 1f, enough))
    }
    return bringIntoViewRequester(requester)
}
