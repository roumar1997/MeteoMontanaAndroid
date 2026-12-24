package com.meteomontana.android.ui.screens.detail.ascent

import androidx.compose.ui.platform.LocalDensity
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.styleAttempts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Attempts
import com.meteomontana.android.domain.model.gym.AttemptsStyleLink
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.ui.components.ALL_GRADES
import com.meteomontana.android.ui.components.CumbreDropdownMenu
import com.meteomontana.android.ui.components.FlashBrown
import com.meteomontana.android.ui.components.FlashGoldEnd
import com.meteomontana.android.ui.components.FlashGoldStart
import com.meteomontana.android.ui.components.OnsightBlueEnd
import com.meteomontana.android.ui.components.OnsightBrush
import com.meteomontana.android.ui.components.OnsightNavy
import com.meteomontana.android.ui.components.SUFFIXES
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.gradeParts
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.detail.stone.gradeFill
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
internal fun AscentTitle(text: String, optional: Boolean = false) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val note = stringResource(R.string.fl_optional)
    Text(
        buildAnnotatedString {
            append(text)
            if (optional) withStyle(SpanStyle(color = soft, fontWeight = FontWeight.Normal, fontSize = 12.sp)) { append("  $note") }
        },
        color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WhenSection(date: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val yesterday = today.minusDays(1)
    val other = date.takeIf { it != today && it != yesterday }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AscentTitle(stringResource(R.string.fl_when))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoicePill(stringResource(R.string.w_today), date == today, { onPick(today) })
            ChoicePill(stringResource(R.string.w_yesterday), date == yesterday, { onPick(yesterday) })
            ChoicePill(other?.let { shortDay(it, today) } ?: stringResource(R.string.fl_other_day), other != null, { choosing = true })
        }
    }
    if (choosing) DayDialog(date, today, onPick = { choosing = false; onPick(it) }) { choosing = false }
}

/** «12/11», y con el año si no es el de ahora. */
internal fun shortDay(day: LocalDate, today: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d/M" else "d/M/yy"))

/** «Hecho el 12/11 · al flash»; sin la entrada del diario a mano, solo «Hecho». */
@Composable
internal fun ascentSummary(entry: JournalSession?): String {
    val today = remember { LocalDate.now() }
    val day = entry?.day()
    val whenText = when (day) {
        null -> stringResource(R.string.fl_done)
        today -> stringResource(R.string.fl_done_today)
        today.minusDays(1) -> stringResource(R.string.fl_done_yesterday)
        else -> stringResource(R.string.fl_done_on, shortDay(day, today))
    }
    val how = entry?.styleAttempts()?.let {
        if (it.onsight) stringResource(R.string.fl_done_onsight) else if (it.flash) stringResource(R.string.fl_done_flash)
        else it.attempts?.let { n -> pluralStringResource(R.plurals.fl_attempts, n, n) }
    }
    return listOfNotNull(whenText, how).joinToString(" · ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDialog(date: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val last = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = remember { object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= last } }
    )
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = {
        FloatingTextButton(stringResource(R.string.common_ok), onClick = {
            state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
        })
    }) { DatePicker(state) }
}

/** A vista, flash o los intentos, en una sola fila (con la letra grande, en dos). Nada viene elegido; tocar lo elegido lo quita. */
@Composable
internal fun HowSection(value: StyleAttempts, withOnsight: Boolean = true, onChange: (StyleAttempts) -> Unit) {
    val n = value.attempts?.takeIf { !value.flash && !value.onsight }
    val ink = MaterialTheme.colorScheme.onBackground
    Column(Modifier.guideTarget("ascent.how"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AscentTitle(stringResource(R.string.fl_how), optional = true)
        val styles: @Composable RowScope.() -> Unit = {
            if (withOnsight) AscentCell(stringResource(R.string.ascent_onsight), value.onsight, OnsightBrush, OnsightNavy, 1.7f, CumbreIcons.Eye, OnsightBlueEnd) {
                onChange(AttemptsStyleLink.setOnsight(value, !value.onsight))
            }
            AscentCell(stringResource(R.string.fl_flash), value.flash, Brush.horizontalGradient(listOf(FlashGoldStart, FlashGoldEnd)), FlashBrown, 1.55f, Icons.Outlined.FlashOn, FlashGoldEnd) {
                onChange(AttemptsStyleLink.setFlash(value, !value.flash))
            }
        }
        val numbers: @Composable RowScope.() -> Unit = {
            Attempts.QUICK.drop(1).forEach { k ->
                val label = pluralStringResource(R.plurals.fl_attempts, k, k)
                AscentCell("$k", n == k, SolidColor(ink), MaterialTheme.colorScheme.background, 1f, description = label) { onChange(AttemptsStyleLink.pick(value, if (n == k) null else k)) }
            }
            ManyAttempts(n) { onChange(AttemptsStyleLink.pick(value, it)) }
        }
        val gap = Arrangement.spacedBy(5.dp)
        if (LocalDensity.current.fontScale < LARGE_FONT) Row(horizontalArrangement = gap) { styles(); numbers() }
        else { Row(horizontalArrangement = gap, content = styles); Row(horizontalArrangement = gap, content = numbers) }
        Text(howText(value), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
    }
}

private const val LARGE_FONT = 1.15f

@Composable
private fun howText(value: StyleAttempts): String = when {
    value.onsight -> stringResource(R.string.fl_how_onsight)
    value.flash -> stringResource(R.string.fl_how_flash)
    else -> value.attempts?.let { pluralStringResource(R.plurals.fl_attempts, it, it) } ?: stringResource(R.string.fl_how_numbers)
}

/** «5+» abre la lista para decir cuántos; elegido, enseña el número. */
@Composable
private fun RowScope.ManyAttempts(selected: Int?, onPick: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val on = Attempts.isFivePlus(selected)
    Box(Modifier.weight(1f)) {
        Row {
            AscentCell(
                if (on) "$selected" else "5+", on, SolidColor(MaterialTheme.colorScheme.onBackground), MaterialTheme.colorScheme.background, 1f,
                description = stringResource(R.string.fl_five_or_more)
            ) { open = true }
        }
        CumbreDropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 280.dp)) {
            if (on) DropdownMenuItem({ Text(stringResource(R.string.fl_clear)) }, { open = false; onPick(null) })
            Attempts.MORE.forEach { k -> DropdownMenuItem({ Text("$k", fontWeight = if (k == selected) FontWeight.Bold else FontWeight.Normal) }, { open = false; onPick(k) }) }
        }
    }
}

/** Casilla de una fila de opciones: papel apagada, [fill] encendida. */
@Composable
private fun RowScope.AscentCell(
    label: String, on: Boolean, fill: Brush, onColor: Color, weight: Float, icon: ImageVector? = null, tint: Color = Color.Unspecified,
    outline: Color = Color.Transparent, description: String = label, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(13.dp)
    val color = if (on) onColor else MaterialTheme.colorScheme.onBackground
    Row(
        Modifier.weight(weight).clip(shape).background(if (on) fill else SolidColor(MaterialTheme.colorScheme.surface)).border(2.dp, if (on) Color.Transparent else outline, shape)
            .selectable(selected = on, role = Role.Button, onClick = onClick).semantics { contentDescription = description }.defaultMinSize(minHeight = 44.dp).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = if (on) onColor else tint)
        FitText(label, color, TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, platformStyle = NoFontPadding), Modifier.weight(1f, fill = false))
    }
}

/** El grado de la línea y sus vecinos; «Otro» los enseña todos. Se pueden elegir dos seguidos. */
@Composable
internal fun GradeSection(grade: String?, vote: String?, onPick: (String) -> Unit) {
    val near = remember(grade) { nearGrades(grade) }
    // Un voto que no está entre los cercanos obliga a enseñarlos todos: si no, parecería que no hay ninguno.
    var all by remember(vote == null) { mutableStateOf(gradeParts(vote).any { it !in near }) }
    val mine = gradeParts(vote)
    val showAll = all || near.isEmpty()
    Column(Modifier.guideTarget("ascent.grade"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AscentTitle(stringResource(R.string.fl_grade_you_give), optional = true)
        (if (showAll) ALL_GRADES.chunked(SUFFIXES.size) else listOf(near)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { g -> AscentGrade(g, g in mine) { onPick(g) } }
                if (!showAll) AscentCell(stringResource(R.string.fl_other_grade), false, SolidColor(Color.Transparent), Color.Unspecified, 1f) { all = true }
            }
        }
        if (all && near.isNotEmpty()) Row { AscentCell(stringResource(R.string.fl_less), false, SolidColor(Color.Transparent), Color.Unspecified, 1f) { all = false } }
    }
}

@Composable
private fun RowScope.AscentGrade(grade: String, on: Boolean, onClick: () -> Unit) {
    val fill = gradeFill(grade)
    // El negro de los octavos no se ve sobre fondo oscuro.
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val edge = if (dark && fill.luminance() < 0.05f) MaterialTheme.colorScheme.onSurfaceVariant else fill
    AscentCell(grade.uppercase(), on, SolidColor(fill), if (com.meteomontana.android.ui.theme.gradeChipStyle(grade).dark) Color(0xFF1C1C1A) else Color.White, 1f, outline = edge.copy(alpha = 0.6f), onClick = onClick)
}
