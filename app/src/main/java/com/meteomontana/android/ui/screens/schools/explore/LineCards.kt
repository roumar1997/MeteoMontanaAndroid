package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.util.LineResults
import com.meteomontana.android.domain.util.SchoolKind
import com.meteomontana.android.ui.components.CommunityBadgesRow
import com.meteomontana.android.ui.components.DayRangeRow
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.MiniSatellite
import com.meteomontana.android.ui.components.RestrictionMark
import com.meteomontana.android.ui.components.SchoolKindIcons
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.components.rainBlue
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.screens.detail.GradePill
import com.meteomontana.android.ui.screens.schools.EXPLORE_GRADE_LADDER
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.util.CatalogLabels

// Tarjetas de «Vías y bloques»: escuela, sus sectores y sus líneas. Cada una es una fila perezosa; juntas forman la tarjeta.

/** Trozo de tarjeta: redondea arriba si es el primero y abajo si es el último. */
@Composable
private fun Modifier.cardSlice(first: Boolean, last: Boolean): Modifier {
    val r = 20.dp
    val shape = RoundedCornerShape(if (first) r else 0.dp, if (first) r else 0.dp, if (last) r else 0.dp, if (last) r else 0.dp)
    // Sombra solo si es una tarjeta entera: en un trozo suelto se vería la junta.
    val shadow = if (first && last) Modifier.shadow(6.dp, shape, clip = false) else Modifier
    return this.padding(bottom = if (last) 10.dp else 0.dp).then(shadow).clip(shape).background(floatingCardColor())
}

@Composable
internal fun rowTitle(size: Int) = TextStyle(
    fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = size.sp, color = MaterialTheme.colorScheme.onBackground, platformStyle = NoFontPadding
)

@Composable
internal fun Muted(text: String, modifier: Modifier = Modifier, lines: Int = 1) = Text(
    text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp, maxLines = lines, overflow = TextOverflow.Ellipsis
)

@Composable
fun LineSchoolCard(
    row: LineRow.School,
    kind: SchoolKind,
    score: Int?,
    dry: Boolean?,
    range: com.meteomontana.android.domain.model.RangeScore?,
    distanceKm: Int?,
    onToggle: () -> Unit
) {
    // Con la letra del móvil grande, los grados bajan a su propia línea: al lado dejaban el nombre cortado.
    val bigText = LocalDensity.current.fontScale > 1.15f
    Column(Modifier.fillMaxWidth().cardSlice(first = true, last = row.last).clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScoreRing(score, wet = dry == false, diameter = 48.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(row.group.schoolName, Modifier.weight(1f, fill = false), style = rowTitle(17), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    SchoolKindIcons(kind, height = 14.dp)
                }
                Muted(listOfNotNull(distanceKm?.let { "$it km" }, linesText(row.group.hits, kind)).joinToString(" · "), lines = 2)
                if (bigText) SchoolGrades(row.group.hits, Modifier.padding(top = 4.dp))
                if (dry == false) Text(
                    stringResource(R.string.schools_card_wet_rock), color = rainBlue(), fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp
                )
            }
            if (!bigText) SchoolGrades(row.group.hits)
            Chevron(row.open)
        }
        if (range != null) DayRangeRow(range = range, modifier = Modifier.padding(top = 8.dp))
    }
}

/** El grado más fácil y el más difícil que hay. */
@Composable
private fun SchoolGrades(hits: List<LineSearchHit>, modifier: Modifier = Modifier) {
    val (min, max) = LineResults.gradeSpan(hits, EXPLORE_GRADE_LADDER) ?: return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        GradePill(min)
        if (max != min) GradePill(max)
    }
}

@Composable
private fun Chevron(open: Boolean) = Icon(
    if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp)
)

@Composable
fun LineSectorRow(row: LineRow.Sector, kind: SchoolKind, onToggle: () -> Unit) {
    val hits = row.bucket.hits
    Column(Modifier.fillMaxWidth().cardSlice(first = false, last = row.last)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val spots = hits.filter { it.lat != null && it.lon != null }
            if (spots.isNotEmpty()) MiniSatellite(spots.map { it.lat!! }.average(), spots.map { it.lon!! }.average())
            Column(Modifier.weight(1f)) {
                Text(row.bucket.name ?: stringResource(R.string.explore_sector_none), style = rowTitle(15), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val span = LineResults.gradeSpan(hits, EXPLORE_GRADE_LADDER)?.let { (min, max) -> if (min == max) min.uppercase() else stringResource(R.string.fl_grade_range, min.uppercase(), max.uppercase()) }
                Muted(listOfNotNull(linesText(hits, kind), span).joinToString(" · "))
            }
            Chevron(row.open)
        }
    }
}

@Composable
fun LineResultRow(row: LineRow.Line, showSchool: Boolean, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val h = row.hit
    Column(Modifier.fillMaxWidth().cardSlice(first = row.first, last = row.last)) {
        if (!row.first) HorizontalDivider(Modifier.padding(start = if (row.inSector) 24.dp else 12.dp), color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = if (row.inSector) 24.dp else 12.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LineThumb(h.photoPath, h.linePath, h.grade)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(h.lineName ?: h.blockName, Modifier.weight(1f, fill = false), style = rowTitle(15), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    // Cierre por nidificación y similares: el detalle se lee al abrir la escuela.
                    h.restrictionKind?.let { RestrictionMark(it, size = 14) }
                }
                val place = listOfNotNull(
                    if (showSchool) h.schoolName else null, stoneName(h.blockName).takeIf { h.lineName != null }, if (row.inSector) null else h.sectorName
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (place.isNotEmpty()) Muted(place, lines = 2)
                val detail = listOfNotNull(startTypeLabel(h.startType), h.orientation?.takeIf { it.isNotBlank() }?.let(CatalogLabels::aspect)).joinToString(" · ")
                if (detail.isNotEmpty()) Muted(detail)
                CommunityBadgesRow(h, Modifier.padding(top = 2.dp))
            }
            GradePill(h.grade, lineId = h.lineId)
            trailing?.invoke()
        }
    }
}

/** Título de una tarjeta de líneas: va arriba, pegado a sus filas. */
@Composable
fun LineGroupTitle(text: String) = Text(
    text, Modifier.fillMaxWidth().cardSlice(first = true, last = false).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp), style = rowTitle(16)
)

/** Muchas piedras se llaman solo «6»: suelto no se entiende. */
@Composable
internal fun stoneName(name: String): String = if (name.trim().toIntOrNull() != null) stringResource(R.string.fl_stone_n, name.trim()) else name

/** «523 líneas en 11 escuelas» y el cambio entre verlas por escuela o seguidas. */
@Composable
fun LinesCountBar(text: String, action: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(com.meteomontana.android.ui.components.floating.floatingBarColor())
            .clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Muted(text, Modifier.weight(1f), lines = 2)
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
        Text(action, color = MaterialTheme.colorScheme.primary, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}
