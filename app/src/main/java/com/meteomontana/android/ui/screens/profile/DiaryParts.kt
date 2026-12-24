package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.styleAttempts
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.detail.ascent.HowSection
import com.meteomontana.android.ui.screens.detail.ascent.WhenSection
import com.meteomontana.android.ui.screens.detail.ascent.day
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.gradeChipStyle
import com.meteomontana.android.ui.theme.terraFillColor
import java.time.LocalDate

/** Un trozo de tarjeta dentro de una lista larga: cada fila se pinta sola y juntas parecen una sola tarjeta. */
@Composable
internal fun CardSlice(first: Boolean = false, last: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val top = if (first) CardCorner else 0.dp
    val bottom = if (last) CardCorner else 0.dp
    Column(
        Modifier.fillMaxWidth().background(floatingCardColor(), RoundedCornerShape(top, top, bottom, bottom))
            .padding(horizontal = 14.dp).padding(top = if (first) 10.dp else 0.dp, bottom = if (last) 8.dp else 0.dp),
        content = content
    )
}

private val CardCorner = 20.dp

/** Una tarjeta de filas en una lista larga, con su cabecera si la tiene. */
internal fun <T> LazyListScope.cardOf(
    key: String, rows: List<T>, rowKey: (T) -> Any, header: (@Composable () -> Unit)? = null, row: @Composable (T) -> Unit
) {
    if (rows.isEmpty()) return
    if (header != null) item(key = "$key-top", contentType = "card-top") { CardSlice(first = true) { header() } }
    itemsIndexed(rows, key = { _, r -> "$key-${rowKey(r)}" }, contentType = { _, _ -> "card-row" }) { i, r ->
        CardSlice(first = i == 0 && header == null, last = i == rows.lastIndex) {
            if (i > 0) MenuLine()
            row(r)
        }
    }
    item(key = "$key-gap", contentType = "gap") { Box(Modifier.padding(top = 10.dp)) }
}

/** «Noviembre 2»: el nombre del grupo y cuánto hay. */
@Composable
internal fun GroupTitle(title: String, count: Int, modifier: Modifier = Modifier) = Row(
    modifier.padding(top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom
) {
    Text(title, Modifier.weight(1f, fill = false), style = rowTitle(18))
    Text("$count", Modifier.padding(bottom = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
}

/** Filtro de grado: el nombre en su color y, elegido, relleno de él. */
@Composable
internal fun GradeFilterPill(grade: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val style = gradeChipStyle(grade)
    val fill = gradeBarColor(grade)
    Box(
        Modifier.clip(CircleShape).background(if (selected) fill else MaterialTheme.colorScheme.surface).selectable(selected = selected, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 36.dp).padding(horizontal = 13.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val color = if (selected) (if (style.dark) InkOnLight else Color.White) else if (style.dark) MaterialTheme.colorScheme.onBackground else fill
        Text(label, color = color, maxLines = 1, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp, platformStyle = NoFontPadding))
    }
}

private val InkOnLight = Color(0xFF1C1C1A)

/** Lo que se ve mientras llega, si falla (con reintento) o si no hay nada. */
@Composable
internal fun DiaryNotice(state: DiaryState, icon: ImageVector, emptyTitle: String, emptyNote: String?, onRetry: () -> Unit) {
    if (state.loading) return Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = terraFillColor()) }
    if (state.error == null) return EmptyNotice(icon, emptyTitle, emptyNote)
    EmptyNotice(CumbreIcons.Refresh, stringResource(R.string.dy_failed), state.error)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { WideButton(stringResource(R.string.dy_retry), onRetry, Modifier.widthIn(max = 240.dp), look = WideButtonLook.Soft) }
}

/** Cargando una lista o, si ha fallado, el motivo con «Reintentar». */
@Composable
internal fun DiaryNotice(loading: Boolean, error: String?, onRetry: () -> Unit) =
    DiaryNotice(DiaryState(loading = loading, error = error), CumbreIcons.Refresh, "", null, onRetry)

/** Una sola frase cuando no hay nada en la lista. */
@Composable
internal fun EmptyNotice(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
)

@Composable
internal fun EmptyNotice(icon: ImageVector, title: String, note: String?) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Icon(icon, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(title, style = rowTitle(18).copy(textAlign = TextAlign.Center))
    if (note != null) Text(
        note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
    )
}

/** «Abrir ›» a la derecha del nombre de una escuela. */
@Composable
internal fun OpenLink(onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically
) {
    Text(stringResource(R.string.dy_open), color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
    Icon(CumbreIcons.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
}

/** Un ascenso o proyecto del diario; en el mío, los tres puntos abren lo que se puede hacer con él. */
@Composable
internal fun DiaryRow(e: JournalSession, state: DiaryState, detail: String, onOpen: () -> Unit, onMore: (() -> Unit)? = null) = AscentRow(
    e, state.info[e.id], if (e.schoolId != null) onOpen else null, detail = detail,
    trailing = onMore?.let { more ->
        {
            IconButton(more, Modifier.size(32.dp)) {
                Icon(CumbreIcons.More, stringResource(R.string.dy_more, e.blockName), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
)

/** Editar o borrar un ascenso apuntado. Si falla se dice por qué y no se cierra. */
@Composable
internal fun DiaryEntryActions(e: JournalSession, state: DiaryState, vm: DiaryViewModel, onClose: () -> Unit) {
    var step by remember(e.id) { mutableStateOf(EntryStep.MENU) }
    val close = { vm.dismissFailure(); onClose() }
    when (step) {
        EntryStep.MENU -> FloatingSheet(e.blockName, close, subtitle = ascentPlace(e, state.info[e.id])) {
            SheetAction(CumbreIcons.Pencil, stringResource(R.string.dy_edit), { step = EntryStep.EDIT })
            SheetAction(CumbreIcons.Trash, stringResource(R.string.dy_delete), { step = EntryStep.DELETE }, tint = MaterialTheme.colorScheme.error)
        }
        EntryStep.EDIT -> EditEntry(e, state, vm, close)
        EntryStep.DELETE -> if (state.failure == null) ConfirmSheet(
            stringResource(R.string.dy_delete_title, e.blockName), stringResource(R.string.dy_delete_note), stringResource(R.string.dy_delete_yes), { vm.delete(e, close) }, close
        ) else FloatingSheet(stringResource(R.string.dy_delete_failed), close) { SheetNote(state.failure) }
    }
}

private enum class EntryStep { MENU, EDIT, DELETE }

@Composable
private fun EditEntry(e: JournalSession, state: DiaryState, vm: DiaryViewModel, onClose: () -> Unit) {
    val today = remember { LocalDate.now() }
    var date by remember(e.id) { mutableStateOf(e.day() ?: today) }
    var style by remember(e.id) { mutableStateOf(e.styleAttempts()) }
    FloatingSheet(e.blockName, onClose, subtitle = stringResource(R.string.dy_edit), footer = {
        WideButton(stringResource(if (state.busy) R.string.dy_saving else R.string.dy_save), { vm.edit(e, date, style, onClose) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            WhenSection(date, today) { date = it }
            HowSection(style) { style = it }
            state.failure?.let { SheetNote(stringResource(R.string.dy_save_failed, it)) }
        }
    }
}
