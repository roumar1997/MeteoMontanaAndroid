package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.components.floating.FloatingSheet
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.foundation.clickable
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
    val onChange: (BoulderBloqueForm) -> Unit, val onDelete: () -> Unit, val onUp: (() -> Unit)?, val onDown: (() -> Unit)?,
    /** A dibujar; null si no hay foto o esta ya está dibujada. */
    val onDraw: (() -> Unit)?, val onClose: () -> Unit,
    /** Guardar esta y abrir otra: se meten los datos de todas y se dibujan al final. */
    val onAnother: () -> Unit,
    /** Cuántas faltan por dibujar en esta foto, con esta. */
    val undrawn: Int
)

/** Línea plegada: número, nombre, salida, si está dibujada y su grado. Tocarla la abre. */
@Composable
internal fun LineSummary(number: Int, line: BoulderBloqueForm, hasPhoto: Boolean, change: LineChange?, onOpen: () -> Unit) {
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
            change?.let {
                Text(
                    if (it is LineChange.Before) stringResource(R.string.pr_before, it.text) else stringResource(R.string.pr_line_new), color = onSoftTerraColor(),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 16.sp)
                )
            }
        }
        if (line.grade != null) GradePill(line.grade)
        Icon(CumbreIcons.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Qué ha cambiado en una línea de una piedra ya publicada. */
internal sealed interface LineChange {
    data object New : LineChange
    /** Cómo se llamaba o qué grado tenía. */
    data class Before(val text: String) : LineChange
}

/** Null si sigue igual en lo que se ve en la lista. */
internal fun lineChange(before: BoulderBloqueForm?, now: BoulderBloqueForm): LineChange? {
    if (before == null) return if (now.isBlank) null else LineChange.New
    val old = listOfNotNull(
        before.name.trim().takeIf { it != now.name.trim() }?.ifEmpty { "—" },
        (before.grade?.uppercase() ?: "—").takeIf { before.grade != now.grade }
    )
    return if (old.isEmpty()) null else LineChange.Before(old.joinToString(" · "))
}

/** Los datos de una línea, en su hoja: lo que hace falta delante y lo demás, plegado. */
@Composable
internal fun LineSheet(number: Int, line: BoulderBloqueForm, edits: LineEdits) {
    var more by remember { mutableStateOf(!line.variant.isNullOrBlank() || !line.description.isNullOrBlank()) }
    FloatingSheet(
        stringResource(R.string.pr_line_n, number), edits.onClose, footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton(stringResource(R.string.pr_another_line), edits.onAnother, Modifier.weight(1f), WideButtonLook.Soft, icon = CumbreIcons.Plus, enabled = !line.isBlank)
                val draw = if (edits.undrawn > 1) stringResource(R.string.pr_draw_all, edits.undrawn) else stringResource(R.string.pr_draw_it)
                edits.onDraw?.let { WideButton(draw, it, Modifier.weight(1.2f), icon = CumbreIcons.Pencil) }
                    ?: WideButton(stringResource(R.string.pr_line_ready), edits.onClose, Modifier.weight(1.2f))
            }
        }
    ) {
        FieldLabel(stringResource(R.string.pr_grade))
        GradeChipsGrid(line.grade) { edits.onChange(line.copy(grade = it)) }
        FieldLabel(stringResource(R.string.pr_start))
        StartTypeChips(line.startType) { edits.onChange(line.copy(startType = it)) }
        FieldLabel(stringResource(R.string.pr_name_optional))
        SheetField(line.name, { edits.onChange(line.copy(name = it)) }, stringResource(R.string.pr_line_name))
        if (more) {
            FieldLabel(stringResource(R.string.pr_variant))
            SheetField(
                line.variant.orEmpty(), { if (it.length <= MAX_VARIANT) edits.onChange(line.copy(variant = it.takeIf(String::isNotBlank))) }, stringResource(R.string.pr_variant_hint)
            )
            FieldLabel(stringResource(R.string.pr_description))
            SheetField(
                line.description.orEmpty(), { edits.onChange(line.copy(description = it.takeIf(String::isNotBlank))) }, stringResource(R.string.pr_description_hint), maxLines = 5
            )
        } else WideButton(stringResource(R.string.pr_more_data), { more = true }, Modifier.fillMaxWidth().padding(top = 10.dp), WideButtonLook.Soft, icon = CumbreIcons.Plus)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            edits.onUp?.let { FloatingHeaderIcon(CumbreIcons.ChevronUp, stringResource(R.string.pr_move_up), it) }
            edits.onDown?.let { FloatingHeaderIcon(CumbreIcons.ChevronDown, stringResource(R.string.pr_move_down), it) }
            FloatingHeaderIcon(CumbreIcons.Trash, stringResource(R.string.pr_delete_line), edits.onDelete, tint = MaterialTheme.colorScheme.error)
        }
    }
}

private const val MAX_VARIANT = 60
