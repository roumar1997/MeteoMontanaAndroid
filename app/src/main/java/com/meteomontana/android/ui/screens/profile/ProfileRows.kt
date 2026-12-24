package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.ViaCatalogInfo
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.CalendarLabels
import java.time.LocalDate

/** «15 oct», y con el año si no es este. */
internal fun shortDay(iso: String, today: LocalDate = LocalDate.now()): String {
    val d = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull() ?: return iso
    val day = "${d.dayOfMonth} ${CalendarLabels.monthsShort()[d.monthValue - 1].lowercase()}"
    return if (d.year == today.year) day else "$day ${d.year}"
}

/** «Julio», y con el año si no es este. */
internal fun monthName(key: String, today: LocalDate = LocalDate.now()): String {
    val month = key.substringAfter('-').toIntOrNull()?.takeIf { it in 1..12 } ?: return key
    val name = CalendarLabels.monthsLong()[month - 1].lowercase().replaceFirstChar { it.uppercase() }
    return if (key.substringBefore('-') == today.year.toString()) name else "$name ${key.substringBefore('-')}"
}

/** Dónde y cuándo: «Albarracín · Piedra 6 · Techos · 15 oct · 3 intentos». */
internal fun ascentPlace(e: JournalSession, info: ViaCatalogInfo?, withSchool: Boolean = true, withDate: Boolean = true): String = listOfNotNull(
    e.schoolName?.takeIf { withSchool },
    info?.boulderNumber?.let { n -> if (n.any(Char::isDigit) && n.length <= 4) AppText.get(R.string.pf_stone, n) else n },
    (info?.sector ?: e.sector)?.takeIf { it.isNotBlank() },
    if (withDate) shortDay(e.date) else null,
    e.attempts?.takeIf { it > 1 }?.let { AppText.get(R.string.pf_attempts, it) },
    if (info?.deleted == true) AppText.get(R.string.pf_line_gone) else null
).joinToString(" · ")

/** Una vía o bloque del diario: foto con su trazo, nombre, dónde y cuándo, y su grado. */
@Composable
internal fun AscentRow(
    e: JournalSession, info: ViaCatalogInfo?, onClick: (() -> Unit)?, modifier: Modifier = Modifier, detail: String = ascentPlace(e, info),
    trailing: (@Composable () -> Unit)? = null
) {
    val grade = info?.grade ?: e.grade
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .alpha(if (info?.deleted == true) 0.55f else 1f).padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        LineThumb(info?.photoUrl, info?.linePath, grade, side = 46.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                e.blockName, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, platformStyle = NoFontPadding)
            )
            Text(
                detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp)
            )
            AscentStyleTags(e)
        }
        GradePill(grade)
        trailing?.invoke()
    }
}

/** Al flash y a vista, si lo apuntó así. */
@Composable
private fun AscentStyleTags(e: JournalSession) {
    if (!e.alFlash && !e.aVista) return
    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (e.alFlash) com.meteomontana.android.ui.components.FlashBadge()
        if (e.aVista) com.meteomontana.android.ui.components.OnsightBadge()
    }
}
