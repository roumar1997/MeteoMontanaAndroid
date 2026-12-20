package com.meteomontana.android.ui.components

import com.meteomontana.android.domain.util.WindGuide
import kotlin.math.roundToInt
import com.meteomontana.android.util.AppText
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.Forecast

/**
 * Bloque de scoring/forecast reutilizable — envoltorio perezoso para pantallas
 * con LazyColumn (pestaña Tiempo). La ÚNICA implementación del layout es
 * [ForecastBodyColumn]: cualquier cambio futuro se hace ahí y ambas pantallas
 * lo heredan (no hay dos copias que mantener a la par).
 */
fun LazyListScope.forecastBody(
    forecast: Forecast,
    afterCurrentWeather: (@Composable () -> Unit)? = null,
    onDayClick: ((Int) -> Unit)? = null
) {
    item { ForecastBodyColumn(forecast, afterCurrentWeather, onDayClick) }
}

/**
 * Versión NO perezosa (Column) del bloque de forecast — para pantallas eager
 * como el detalle de escuela (paridad con el ScrollView de iOS: todo se
 * compone al entrar, los deep-links a piedras/vías abren sin esperar a que
 * el usuario scrollee). La pestaña Tiempo sigue usando la versión LazyListScope.
 */
@Composable
fun ForecastBodyColumn(
    forecast: Forecast,
    afterCurrentWeather: (@Composable () -> Unit)? = null,
    onDayClick: ((Int) -> Unit)? = null
) {
    var factorsExpanded by rememberSaveable { mutableStateOf(false) }
    Column {
        HeroSection(forecast)
        RockStatusBand(forecast.current)
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            HourlyHeatmap(hours = forecast.hours)
        }
        FactorsAccordion(
            current = forecast.current,
            expanded = factorsExpanded,
            onToggle = { factorsExpanded = !factorsExpanded }
        )
        CurrentWeather(forecast.current)
        afterCurrentWeather?.invoke()
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SectionTitle(stringResource(R.string.detail_next_hours))
        Box(modifier = Modifier.padding(vertical = 8.dp)) {
            HourlyScoreGrid(hours = forecast.hours)
        }
        ConditionsGrid(forecast.current)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SectionTitle(stringResource(R.string.detail_next_days))
        forecast.days.take(7).forEachIndexed { i, d ->
            // Cada día ya es una tarjeta: sin línea divisoria entre ellos.
            DayRow(day = d, dayIndex = i, onClick = onDayClick?.let { { it(i) } })
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun HeroSection(forecast: Forecast) {
    val cur = forecast.current
    val verdict = if (cur.score >= 55) stringResource(R.string.detail_yes) else stringResource(R.string.detail_no)
    val window = forecast.bestWindow

    // Tarjeta redondeada, como las de Escuelas (espejo de HeroSection en iOS).
    val heroShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth()
            .clip(heroShape).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, heroShape)
            .padding(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            verdict,
            fontFamily = com.meteomontana.android.ui.theme.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 56.sp,
            color = if (cur.score >= 55) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.padding(start = 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.forecast_body_puedo_escalar_hoy),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (window != null) {
                Text(stringResource(R.string.forecast_body_v2_optimo_entre_1_s_2, window.start, window.end),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(R.string.detail_index),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(cur.score.toString(),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary)
                Text("/100",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

/**
 * Franja con el estado de la roca (seca/húmeda) y, si llovió, la estimación
 * de secado del backend. Verde si está lista, rojo si conviene esperar.
 * Fondo y borde tintados con el color de acento a baja opacidad para no
 * pelearse con el papel del tema.
 */
@Composable
fun RockStatusBand(cur: Current) {
    val dry = cur.dryRock
    val accent = if (dry) MaterialTheme.colorScheme.secondary
                 else MaterialTheme.colorScheme.error
    val subtitle = cur.drying?.message
        ?: if (dry) stringResource(R.string.forecast_body_v3_lista_para_escalar) else stringResource(R.string.forecast_body_v3_mejor_esperar_a_que_seque)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(accent.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                if (dry) stringResource(R.string.forecast_body_v3_roca_seca) else stringResource(R.string.forecast_body_v3_roca_humeda),
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FactorsAccordion(current: Current, expanded: Boolean, onToggle: () -> Unit, alwaysOpen: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (alwaysOpen) {
            // Dentro de la tarjeta HOY: sin desplegable, siempre abierto y con el título llamativo (Álvaro, 2026-10-18).
            Text(stringResource(R.string.detail_why_index),
                fontFamily = com.meteomontana.android.ui.theme.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.detail_why_index),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AnimatedVisibility(expanded || alwaysOpen) { FactorList(current.factors) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
}

@Composable
fun CurrentWeather(cur: Current) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${cur.temperature.toInt()}°",
            fontFamily = com.meteomontana.android.ui.theme.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 56.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(cloudCoverLabel(cur.cloudCover),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground)
            Text(currentWindLine(cur),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** «VIENTO 17 km/h NO · RACHAS 31 km/h · HUM 67%»; sin rachas ni dirección, la línea de siempre. */
@Composable
private fun currentWindLine(cur: Current): String {
    val gust = cur.windGust
    val from = cur.windDirection
    if (gust == null || from == null) {
        return stringResource(R.string.forecast_body_v2_viento_1_s_km_h, cur.windSpeed.toInt(), cur.humidity.toInt())
    }
    return stringResource(R.string.wind_now_line, cur.windSpeed.roundToInt(), compassLabel(from), gust.roundToInt(),
        cur.humidity.toInt())
}

@Composable
fun ConditionsGrid(cur: Current) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        SectionTitle(stringResource(R.string.forecast_body_v3_condiciones_ahora))
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConditionCell(stringResource(R.string.w_humidity_caps), "${cur.humidity.toInt()}", "%", Modifier.weight(1f))
            ConditionCell(stringResource(R.string.w_wind_caps), "${cur.windSpeed.toInt()}", "km/h", Modifier.weight(1f))
            ConditionCell(stringResource(R.string.forecast_body_v3_lluvia_24h), "${cur.precip24h}", "mm", Modifier.weight(1f))
            ConditionCell(stringResource(R.string.w_clouds_caps), "${cur.cloudCover}", "%", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConditionCell(stringResource(R.string.forecast_body_v3_lluvia_72h), "${cur.precip72h}", "mm", Modifier.weight(1f))
            ConditionCell(stringResource(R.string.forecast_body_v3_rocio), cur.dewPoint?.let { "${it.toInt()}" } ?: "—", "°", Modifier.weight(1f))
            ConditionCell(stringResource(R.string.forecast_body_v3_prob_lluvia), "${cur.precipitationProbability}", "%", Modifier.weight(1f))
            ConditionCell(stringResource(R.string.w_rock_caps), if (cur.dryRock) stringResource(R.string.schools_rock_dry) else stringResource(R.string.forecast_body_v3_hum), "", Modifier.weight(1f))
        }
    }
}

@Composable
private fun ConditionCell(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Text(unit, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
        }
    }
}

@Composable
fun BestDayBar(forecast: Forecast) {
    val best = forecast.bestDay ?: return
    // El estado de la roca se muestra ahora arriba (RockStatusBand); aquí
    // solo queda el mejor día próximo.
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(stringResource(R.string.detail_best_day),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.forecast_body_v2_en_1_sd_2_s, best.daysFromToday, best.score),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun cloudCoverLabel(cover: Int): String = when {
    cover < 20 -> AppText.get(R.string.w_clear_sky)
    cover < 50 -> AppText.get(R.string.forecast_body_v4_parcialmente_nublado)
    cover < 80 -> AppText.get(R.string.forecast_body_v4_mayormente_nublado)
    else       -> AppText.get(R.string.w_overcast)
}
