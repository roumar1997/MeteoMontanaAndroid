package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.ui.theme.onSoftTerraColor
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.meteomontana.android.ui.components.floating.CumbreTextField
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
import com.meteomontana.android.domain.usecase.contributions.ProposalTextLimits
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

/**
 * Una línea en una fila: número, nombre, salida, si está dibujada y su grado. Tocarla la abre; en la lista que se despliega,
 * [expanded] dice si lo está, [onDelete] la borra desde aquí y con [onName] el nombre se escribe en su sitio al desplegarla.
 */
@Composable
internal fun LineSummary(
    number: Int, line: BoulderBloqueForm, hasPhoto: Boolean, change: LineChange?, expanded: Boolean? = null, onDelete: (() -> Unit)? = null,
    onName: ((String) -> Unit)? = null, onOpen: () -> Unit
) {
    // Tocar el nombre plegado es querer escribirlo.
    var naming by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.pr_edit_line), onClick = onOpen)
            .defaultMinSize(minHeight = 50.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LineNumber(number, line.grade)
        Column(Modifier.weight(1f)) {
            if (expanded == true && onName != null) NameInPlace(line.name, onName, focus = naming) { naming = false }
            else Text(
                line.name.trim().ifEmpty { stringResource(R.string.fl_unnamed) },
                if (onName == null) Modifier else Modifier.clickable(onClickLabel = stringResource(R.string.pp_line_name)) { naming = true; onOpen() },
                color = MaterialTheme.colorScheme.onBackground,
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
        onDelete?.let { FloatingHeaderIcon(CumbreIcons.Trash, stringResource(R.string.pr_delete_line), it, tint = MaterialTheme.colorScheme.error) }
        val arrow = when (expanded) { null -> CumbreIcons.ChevronRight; true -> CumbreIcons.ChevronUp; false -> CumbreIcons.ChevronDown }
        Icon(arrow, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** El nombre, escrito donde se lee; la raya dice que se puede tocar. */
@Composable
private fun NameInPlace(name: String, onChange: (String) -> Unit, focus: Boolean, onFocused: () -> Unit) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) { requester.requestFocus(); onFocused() } }
    Column(Modifier.fillMaxWidth().padding(end = 4.dp)) {
        CumbreTextField(
            name, { onChange(ProposalTextLimits.name(it)) }, stringResource(R.string.pp_line_name),
            TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground),
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 5.dp).focusRequester(requester),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Done)
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.primary)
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

/** Los datos de una línea, desplegada en la lista: lo que hace falta delante y lo demás, plegado. Mover es null en los extremos. */
@Composable
internal fun LineForm(line: BoulderBloqueForm, onChange: (BoulderBloqueForm) -> Unit, onUp: (() -> Unit)?, onDown: (() -> Unit)?) {
    var more by remember { mutableStateOf(!line.variant.isNullOrBlank() || !line.description.isNullOrBlank()) }
    FieldLabel(stringResource(R.string.pr_grade))
    GradeChipsGrid(line.grade) { onChange(line.copy(grade = it)) }
    FieldLabel(stringResource(R.string.pr_start))
    StartTypeChips(line.startType) { onChange(line.copy(startType = it)) }
    if (more) {
        FieldLabel(stringResource(R.string.pr_variant))
        SheetField(
            line.variant.orEmpty(), { if (it.length <= MAX_VARIANT) onChange(line.copy(variant = it.takeIf(String::isNotBlank))) }, stringResource(R.string.pr_variant_hint)
        )
        FieldLabel(stringResource(R.string.pr_description))
        SheetField(
            line.description.orEmpty(), { onChange(line.copy(description = ProposalTextLimits.lineDescription(it).takeIf(String::isNotBlank))) }, stringResource(R.string.pr_description_hint), maxLines = 5
        )
    } else WideButton(stringResource(R.string.pr_more_data), { more = true }, Modifier.fillMaxWidth().padding(top = 10.dp), WideButtonLook.Soft, icon = CumbreIcons.Plus)
    if (onUp != null || onDown != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
        onUp?.let { FloatingHeaderIcon(CumbreIcons.ChevronUp, stringResource(R.string.pr_move_up), it) }
        onDown?.let { FloatingHeaderIcon(CumbreIcons.ChevronDown, stringResource(R.string.pr_move_down), it) }
    }
}

private const val MAX_VARIANT = 60
