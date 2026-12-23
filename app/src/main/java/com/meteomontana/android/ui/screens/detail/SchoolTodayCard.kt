package com.meteomontana.android.ui.screens.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.domain.model.ScoreFactor
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.ui.components.HourlyScoreGrid
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.ForecastText

/** Cuánto enseña la tarjeta de hoy: solo el veredicto, también las horas, o además el porqué. */
enum class TodayStage { FOLDED, HOURS, FULL }

/** A partir de esta nota se puede escalar. */
private const val GOOD_SCORE = 55
private val DRAG_TO_CHANGE = 26.dp

/**
 * La tarjeta de hoy sobre el mapa. Se arrastra arriba o abajo, o se usan las flechas; tocarla la pliega y despliega.
 * Con [onStage] null es fija (pestaña Tiempo): sin asa ni flechas.
 */
@Composable
internal fun SchoolTodayCard(
    forecast: Forecast,
    sectors: List<SectorHours>,
    stage: TodayStage,
    modifier: Modifier = Modifier,
    onStage: ((TodayStage) -> Unit)? = null
) {
    val current = forecast.current
    Column(modifier.fillMaxWidth().floatingCard().guideTarget("detail.hoy")) {
        Column(if (onStage == null) Modifier else Modifier.stageGestures(stage, onStage)) {
            if (onStage != null) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).size(width = 32.dp, height = 4.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
            Verdict(forecast, stage, onStage)
        }
        AnimatedVisibility(stage != TodayStage.FOLDED) {
            // Abierta del todo no pasa de media pantalla larga: el resto se desliza por dentro.
            val limit = (LocalConfiguration.current.screenHeightDp * 0.46f).dp
            Column(Modifier.heightIn(max = if (stage == TodayStage.FULL) limit else limit * 1.2f).verticalScroll(rememberScrollState())) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Box(Modifier.padding(vertical = 6.dp)) { HourlyScoreGrid(hours = forecast.hours, compact = true) }
                if (onStage != null) SectorHoursFold(sectors, current.dryRock, current.drying?.message, todayRainHours(forecast.hours))
                AnimatedVisibility(stage == TodayStage.FULL) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        WhyThisIndex(current, Modifier.padding(horizontal = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.stageGestures(stage: TodayStage, onStage: (TodayStage) -> Unit): Modifier {
    val now by rememberUpdatedState(stage)
    var dragged by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { DRAG_TO_CHANGE.toPx() }
    return this
        .draggable(
            rememberDraggableState { dragged += it }, Orientation.Vertical,
            onDragStarted = { dragged = 0f },
            onDragStopped = {
                val next = now.ordinal + if (dragged < -threshold) 1 else if (dragged > threshold) -1 else 0
                onStage(TodayStage.entries[next.coerceIn(0, TodayStage.entries.lastIndex)])
            }
        )
        .clickable { onStage(if (now == TodayStage.FOLDED) TodayStage.HOURS else TodayStage.FOLDED) }
}

@Composable
private fun Verdict(forecast: Forecast, stage: TodayStage, onStage: ((TodayStage) -> Unit)?) {
    val current = forecast.current
    val color = scoreColor(current.score)
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val big = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 23.sp, platformStyle = NoFontPadding)
        Text(stringResource(if (current.score >= GOOD_SCORE) R.string.detail_yes else R.string.detail_no), color = color, style = big)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${current.score}", color = color, style = big)
            Text("/100", Modifier.padding(start = 1.dp, bottom = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = TextStyle(fontFamily = Mono, fontSize = 9.sp, platformStyle = NoFontPadding))
        }
        Column(Modifier.weight(1f)) {
            Text(
                "● " + stringResource(if (current.dryRock) R.string.detail_rock_dry_caps else R.string.detail_rock_wet_caps),
                color = if (current.dryRock) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                style = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, platformStyle = NoFontPadding)
            )
            forecast.bestWindow?.let {
                Text(stringResource(R.string.detail_best_window, it.start, it.end), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = Sans, fontSize = 12.sp, platformStyle = NoFontPadding))
            }
        }
        if (onStage != null) {
            if (stage != TodayStage.FOLDED) StageArrow(Icons.Filled.KeyboardArrowDown, stringResource(R.string.fl_card_less)) { onStage(TodayStage.entries[stage.ordinal - 1]) }
            if (stage != TodayStage.FULL) StageArrow(Icons.Filled.KeyboardArrowUp, stringResource(R.string.fl_card_more)) { onStage(TodayStage.entries[stage.ordinal + 1]) }
        }
    }
}

@Composable
private fun StageArrow(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, description, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(21.dp)) }
}

/** De qué sale la nota: cada factor con su valor y si ayuda. */
@Composable
internal fun WhyThisIndex(current: Current, modifier: Modifier = Modifier, titleSize: Int = 14, titleFamily: androidx.compose.ui.text.font.FontFamily = Sans) {
    Column(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Text(stringResource(R.string.fl_why_index), color = MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = titleFamily, fontWeight = FontWeight.Bold, fontSize = titleSize.sp, platformStyle = NoFontPadding))
        val note = current.drying?.message ?: stringResource(if (current.dryRock) R.string.forecast_body_v3_lista_para_escalar else R.string.forecast_body_v3_mejor_esperar_a_que_seque)
        Text(note, Modifier.padding(top = 4.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
        current.factors.forEach { FactorLine(it) }
    }
}

@Composable
private fun FactorLine(factor: ScoreFactor) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp)
        Text(ForecastText.factorName(factor.name).lowercase().replaceFirstChar { it.uppercase() }, Modifier.weight(0.42f), color = MaterialTheme.colorScheme.onBackground, style = style)
        Text(
            ForecastText.factorDisplay(factor.display) + if (factor.passes) " ✓" else " ✕", Modifier.weight(0.58f), textAlign = TextAlign.End, style = style,
            color = if (factor.passes) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
        )
    }
}

/** Horas (0-23) de HOY con lluvia en la previsión; «hoy» = el día de la primera hora que trae. */
internal fun todayRainHours(hours: List<HourForecast>): Set<Int> {
    val day = hours.firstOrNull()?.time?.take(10) ?: return emptySet()
    return hours.filter { it.time.startsWith(day) && it.precipitation >= 0.1 }.mapNotNull { it.time.drop(11).take(2).toIntOrNull() }.toSet()
}
