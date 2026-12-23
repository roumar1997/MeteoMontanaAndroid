package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.detail.GradeChipsGrid
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.screens.detail.StartTypeChips
import com.meteomontana.android.ui.screens.detail.guide.LineNumber
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans

/** Lo que se puede hacer con una línea del editor. Mover es null en los extremos. */
internal class LineEdits(
    val onClose: () -> Unit, val onChange: (BoulderBloqueForm) -> Unit, val onDelete: () -> Unit,
    val onUp: (() -> Unit)?, val onDown: (() -> Unit)?
)

/** Línea plegada: número, nombre, salida, si está dibujada y su grado. Tocarla la abre. */
@Composable
internal fun LineSummary(number: Int, line: BoulderBloqueForm, hasPhoto: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.pr_edit_line), onClick = onOpen)
            .defaultMinSize(minHeight = 50.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LineNumber(number, line.grade)
        Column(Modifier.weight(1f)) {
            Text(
                line.name.trim().ifEmpty { stringResource(R.string.fl_unnamed) }, color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp)
            )
            val start = startTypeLabel(line.startType)
            val drawn = line.linePath.size >= 2
            val facts = listOfNotNull(line.variant?.takeIf { it.isNotBlank() }, start, if (hasPhoto) stringResource(if (drawn) R.string.pr_drawn else R.string.pr_not_drawn) else null)
            if (facts.isNotEmpty()) Text(
                facts.joinToString(" · "), color = if (drawn) okColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp)
            )
        }
        if (line.grade != null) GradePill(line.grade)
        Icon(CumbreIcons.ChevronDown, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Línea abierta: todos sus datos. Solo hay una abierta a la vez. */
@Composable
internal fun LineForm(number: Int, line: BoulderBloqueForm, edits: LineEdits, reveal: Boolean = false) {
    val head = remember { BringIntoViewRequester() }
    // Recién añadida o abierta: la anterior se cierra y todo se mueve, así que se lleva la vista a su nombre.
    LaunchedEffect(Unit) { if (reveal) head.bringIntoView() }
    Column(
        Modifier.bringIntoViewRequester(head).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.background).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineNumber(number, line.grade)
            Text(
                stringResource(if (line.existingLineId == null) R.string.pr_line_new else R.string.pr_line_existing), Modifier.weight(1f).padding(start = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            )
            edits.onUp?.let { FloatingHeaderIcon(CumbreIcons.ChevronUp, stringResource(R.string.pr_move_up), it) }
            edits.onDown?.let { FloatingHeaderIcon(CumbreIcons.ChevronDown, stringResource(R.string.pr_move_down), it) }
            FloatingHeaderIcon(CumbreIcons.Trash, stringResource(R.string.pr_delete_line), edits.onDelete, tint = MaterialTheme.colorScheme.error)
        }
        SheetField(line.name, { edits.onChange(line.copy(name = it)) }, stringResource(R.string.pr_line_name))
        FieldLabel(stringResource(R.string.pr_grade))
        GradeChipsGrid(line.grade) { edits.onChange(line.copy(grade = it)) }
        FieldLabel(stringResource(R.string.pr_start))
        StartTypeChips(line.startType) { edits.onChange(line.copy(startType = it)) }
        FieldLabel(stringResource(R.string.pr_variant))
        SheetField(line.variant.orEmpty(), { if (it.length <= MAX_VARIANT) edits.onChange(line.copy(variant = it.takeIf(String::isNotBlank))) }, stringResource(R.string.pr_variant_hint))
        FieldLabel(stringResource(R.string.pr_description))
        SheetField(line.description.orEmpty(), { edits.onChange(line.copy(description = it.takeIf(String::isNotBlank))) }, stringResource(R.string.pr_description_hint), maxLines = 5)
        WideButton(stringResource(R.string.pr_line_ready), edits.onClose, Modifier.fillMaxWidth().padding(top = 6.dp), WideButtonLook.Soft)
    }
}

private const val MAX_VARIANT = 60
