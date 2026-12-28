package com.meteomontana.android.ui.components

import com.meteomontana.android.domain.util.CardHours
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.oneDecimal
import com.meteomontana.android.ui.theme.scoreInk
import com.meteomontana.android.util.CatalogLabels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.util.WindGuide
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor

/**
 * Tarjeta de una escuela en la lista (Álvaro, 2026-12-28, propuesta E; gemela de SchoolCard.swift):
 *
 *   ╭──────────────────────────────────────────╮
 *   │ (79) Peña pintada      [Mejor: 14 h (88)] ☆│
 *   │      Muy bueno · Granito · 28 km · Viento…│
 *   │      Seca hasta el martes · Empeora mié…  │
 *   │ 11 h  12 h  13 h [14 h] 15 h              │
 *   ╰──────────────────────────────────────────╯
 *
 * Con días elegidos, el anillo es la nota del tramo y abajo van los cuadraditos de cada día.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SchoolListItem(
    school: School,
    todayScore: Int? = null,
    hourlyScores: List<Int>? = null,
    /** Lluvia y viento de esas mismas horas (null o vacío: no se pintan). */
    wind: SchoolScore? = null,
    distanceKm: Double? = null,
    dry: Boolean? = null,
    range: com.meteomontana.android.domain.model.RangeScore? = null,
    isFavorite: Boolean = false,
    selectedForCompare: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** Seca o mojada con la previsión (si no se pasa, el texto simple). */
    dryLine: (@Composable () -> Unit)? = null,
    /** La hora de España; las pruebas la fijan. */
    now: String = nowInSpain()
) {
    val value = range?.combinedScore ?: todayScore
    val shape = RoundedCornerShape(20.dp)
    // Lo que ACABAS de tocar en la ficha manda sobre lo que trajo el catálogo (Álvaro, 2026-09-05).
    val overrides by com.meteomontana.android.domain.util.ProcessionaryOverrideStore.observe()
        .collectAsState(initial = com.meteomontana.android.domain.util.ProcessionaryOverrideStore.currentValue())
    val processionaryAlertActive = overrides[school.id] ?: school.processionaryAlertActive

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Propuesta A (Álvaro): tarjeta blanca con sombra suave, sin borde gris (solo al elegir para comparar).
            .shadow(2.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(shape)
            .background(schoolCardBg())
            .let { if (selectedForCompare) it.border(2.dp, MaterialTheme.colorScheme.primary, shape) else it }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val hours = hourlyScores?.take(HOURS).orEmpty()
        // La hora y las etiquetas se calculan una vez por lista de notas (no en cada recomposición).
        val card = remember(hours, school.id) { CardHours.of(hours, school.lat, school.lon, now) }
        Row(
            Modifier.padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScoreRing(value, wet = range == null && dry == false, diameter = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Si el nombre y la mejor hora no caben juntos, la hora baja a su propia línea.
                    FlowRow(
                        Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        SchoolName(school)
                        card.best?.takeIf { range == null }?.let { BestHourPill(card.hours[it], hours[it], isNow = it == 0) }
                    }
                    // Procesionaria: solo si ya se sabe Y estamos en su temporada (Álvaro, 2026-09-05).
                    if (processionaryAlertActive) {
                        Box(
                            Modifier.padding(start = 6.dp).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error),
                            contentAlignment = Alignment.Center
                        ) { ProcessionaryIcon(tint = Color.White, modifier = Modifier.size(12.dp)) }
                    }
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) stringResource(R.string.school_list_item_quitar_de_favoritos)
                                             else stringResource(R.string.school_list_item_anadir_a_favoritos),
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp).clip(CircleShape)
                            .let { m -> if (onToggleFavorite != null) m.clickable(onClick = onToggleFavorite) else m }
                            .padding(6.dp)
                    )
                }
                val meta = schoolMeta(school, distanceKm, value, if (range == null) wind?.hourlyWind.orEmpty() else emptyList())
                if (meta.isNotEmpty()) Text(meta, style = LineStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (range == null && dry != null) {
                    if (dryLine != null) dryLine()
                    else ColoredLine(
                        stringResource(if (dry) R.string.schools_card_dry_rock else R.string.schools_card_wet_rock) to if (dry) okColor() else rainBlue()
                    )
                }
            }
        }
        if (range != null) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                DayRangeRow(range = range, modifier = Modifier.weight(1f))
                RainSummaryTag(range)
            }
        } else if (hours.isNotEmpty()) {
            HourStrip(hours, card.hours, wind, card.best)
        }
    }
}

private const val HOURS = 10
private val LineStyle = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
private fun SchoolName(school: School) = Row(
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    Text(
        text = school.name,
        style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp),
        color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false)
    )
    val kind = com.meteomontana.android.domain.util.SchoolKind.from(school.style)
    if (!kind.isEmpty) SchoolKindIcons(kind)
}

/** «Mejor: 14 h (88)»; al lector de pantalla se le dice la frase entera. */
@Composable
private fun BestHourPill(hour: Int, score: Int, isNow: Boolean) {
    val spoken = if (isNow) stringResource(R.string.schools_card_best_now, score) else stringResource(R.string.schools_card_best_at, hour, score)
    val primary = MaterialTheme.colorScheme.primary
    SoftPill(
        if (isNow) stringResource(R.string.schools_card_best_now_short, score) else stringResource(R.string.schools_card_best_at_short, hour, score),
        primary, primary.copy(alpha = 0.14f), Modifier.semantics { contentDescription = spoken }
    )
}

/** Textos de colores seguidos: «Seca hasta el martes · Empeora miércoles». */
@Composable
internal fun ColoredLine(vararg parts: Pair<String, Color>) = Text(
    buildAnnotatedString {
        parts.forEachIndexed { i, (text, color) ->
            if (i > 0) append(" · ")
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(text) }
        }
    },
    style = LineStyle, color = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Fondo de las tarjetas: un punto más claro que el fondo de la pantalla (espejo de iOS 0xFBFAF6 / 0x211F19). */
@Composable
private fun schoolCardBg(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color.White else Color(0xFF211F19)




/** «BUENO» → «Bueno», «MUY BUENO» → «Muy bueno». */
private fun niceScoreLabel(score: Int): String =
    CatalogLabels.scoreLabel(score)

/** «Muy bueno · Granito · 26 km · Viento 9 km/h» (la comunidad si no hay distancia); si sopla fuerte, el viento va resaltado. */
@Composable
private fun schoolMeta(school: School, distanceKm: Double?, score: Int?, hourlyWind: List<Int>): AnnotatedString {
    val parts = buildList {
        if (score != null) add(niceScoreLabel(score))
        school.rockType?.takeIf { it.isNotBlank() }?.let { add(CatalogLabels.rock(it)) }
        if (distanceKm != null) add("${distanceKm.toInt()} km")
        else school.region?.takeIf { it.isNotBlank() }?.let { add(CatalogLabels.region(it)) }
    }
    val kmh = WindGuide.cardSpeed(hourlyWind.take(HOURS))
    val strong = kmh != null && WindGuide.isStrongSpeed(kmh)
    val wind = kmh?.let { stringResource(if (strong) R.string.wind_card_strong else R.string.wind_card_calm, it) }
    val primary = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append(parts.joinToString(" · "))
        if (wind == null) return@buildAnnotatedString
        if (parts.isNotEmpty()) append(" · ")
        if (strong) withStyle(SpanStyle(color = primary, fontWeight = FontWeight.Bold)) { append(wind) } else append(wind)
    }
}

/** Pastilla suave (fondo tintado, sin borde). */
@Composable
private fun SoftPill(text: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1,
        modifier = modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/**
 * Fila por día del tramo elegido: una celda por día con su score (color) y la inicial del día debajo. Los días con
 * lluvia llevan la inicial en rojo. Reutilizada también por el modo "Vías/Bloques" del buscador por grado.
 */
@Composable
fun DayRangeRow(
    range: com.meteomontana.android.domain.model.RangeScore,
    modifier: Modifier = Modifier
) {
    val letters = remember(range) { range.days.map { weekdayLetter(it.date) } }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        range.days.forEachIndexed { i, d ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(width = 26.dp, height = 22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(scoreColor(d.score).copy(alpha = 0.18f))
                        .border(
                            1.dp,
                            if (d.rainy) MaterialTheme.colorScheme.error else scoreColor(d.score),
                            RoundedCornerShape(2.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = d.score.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold, fontSize = 11.sp
                        ),
                        color = scoreInk(d.score)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = letters[i],
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = if (d.rainy) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Resumen de lluvia del tramo: qué días llueve (iniciales) y máximo de mm. */
@Composable
private fun RainSummaryTag(range: com.meteomontana.android.domain.model.RangeScore) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (range.rainDays == 0) {
            Text(
                text = stringResource(R.string.school_list_item_v3_sin_lluvia),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = okColor()
            )
        } else {
            val rainyDays = remember(range) { range.days.filter { it.rainy }.joinToString(" ") { weekdayLetter(it.date) } }
            Text(
                text = stringResource(R.string.school_rain_days, rainyDays),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.error
            )
            if (range.maxRainMm > 0.0) {
                Text(
                    text = stringResource(R.string.school_rain_max, oneDecimal(range.maxRainMm, AppText.lang())),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun weekdayLetter(iso: String): String = com.meteomontana.android.domain.util.DayLetters.of(iso, AppText.lang())
