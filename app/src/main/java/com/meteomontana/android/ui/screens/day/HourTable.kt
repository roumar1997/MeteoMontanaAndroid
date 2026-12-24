package com.meteomontana.android.ui.screens.day

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.domain.util.DayHours
import com.meteomontana.android.domain.util.Daylight
import com.meteomontana.android.domain.util.WindGuide
import com.meteomontana.android.domain.util.hourOfDay
import com.meteomontana.android.ui.components.WindArrow
import com.meteomontana.android.ui.components.WmoWeatherIcon
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.rainBlue
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import kotlin.math.roundToInt

private val SUN = Color(0xFFD79A10)

/** Hasta aquí el cielo se ve: de noche se pinta la luna. */
private const val CLEAR_SKY_CODES = 3

/** Anchos relativos de las columnas: así caben en un móvil estrecho y con letra grande. */
private object Col {
    const val HOUR = 1.1f
    const val SCORE = 0.95f
    const val SKY = 0.7f
    const val TEMP = 0.9f
    const val RAIN = 1.25f
    const val WIND = 1.6f
    const val GUST = 0.95f
}

/** Las 24 horas del día: nota, cielo, temperatura, lluvia y viento. Las mejores van resaltadas y las pasadas, apagadas. */
@Composable
internal fun HourTable(view: DayView, lat: Double, lon: Double, rows: List<BringIntoViewRequester>, flashed: Int?) =
    Column(Modifier.fillMaxWidth().floatingCard().padding(vertical = 6.dp)) {
        TableHeader()
        view.hours.forEach { h ->
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outline)
            val hour = h.hourOfDay
            val into = rows.getOrNull(hour)?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier
            HourRow(h, night = Daylight.isNight(h.time, lat, lon), best = view.best?.contains(hour) == true, flashed = flashed == hour,
                modifier = into.alpha(if (DayHours.isPast(h, view.now)) PAST else 1f))
        }
    }

@Composable
private fun TableHeader() = TableRow(Modifier) {
    HeadCell(R.string.rt_hour, Col.HOUR, TextAlign.Start)
    HeadCell(R.string.rt_score, Col.SCORE, TextAlign.Center)
    Box(Modifier.weight(Col.SKY))
    HeadCell(R.string.rt_temp, Col.TEMP)
    HeadCell(R.string.rt_rain, Col.RAIN)
    HeadCell(R.string.rt_wind, Col.WIND)
    HeadCell(R.string.rt_gust, Col.GUST)
}

@Composable
private fun RowScope.HeadCell(label: Int, weight: Float, align: TextAlign = TextAlign.End) =
    Cell(stringResource(label), weight, MaterialTheme.colorScheme.onSurfaceVariant, 11.5f, align = align)

@Composable
private fun HourRow(h: HourForecast, night: Boolean, best: Boolean, flashed: Boolean, modifier: Modifier) {
    val back by animateColorAsState(
        when {
            flashed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            best -> okColor().copy(alpha = 0.14f)
            else -> Color.Transparent
        }, label = "fila"
    )
    val ink = MaterialTheme.colorScheme.onBackground
    TableRow(modifier.background(back)) {
        Cell(stringResource(R.string.rt_hour_label, h.time.drop(11).take(2)), Col.HOUR, ink, weightOfText = FontWeight.SemiBold, align = TextAlign.Start)
        Box(Modifier.weight(Col.SCORE), Alignment.Center) { ScoreTag(h.score, Modifier.size(width = 34.dp, height = 27.dp)) }
        Box(Modifier.weight(Col.SKY), Alignment.Center) { Sky(h.weatherCode, night) }
        Cell("${h.temperature.roundToInt()}°", Col.TEMP, ink)
        Cell(rainText(h.precipitation), Col.RAIN, if (h.precipitation >= 0.05) rainBlue() else MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.weight(Col.WIND), Arrangement.spacedBy(3.dp, Alignment.End), Alignment.CenterVertically) {
            WindArrow(h.windDirection, 13.dp, ink)
            FitText("${h.windSpeed.roundToInt()} km/h", ink, cellStyle(13f), Modifier.weight(1f, fill = false))
        }
        val gust = h.windGust?.roundToInt()
        val strong = gust != null && WindGuide.isStrongGust(gust)
        Cell(gust?.toString() ?: "—", Col.GUST, if (strong) MaterialTheme.colorScheme.primary else ink, weightOfText = if (strong) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun Sky(code: Int, night: Boolean) {
    if (night && code <= CLEAR_SKY_CODES) Icon(Icons.Outlined.DarkMode, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
    else WmoWeatherIcon(code, size = 20.dp, tint = if (code <= CLEAR_SKY_CODES) SUN else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TableRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 5.dp),
    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically, content = content
)

@Composable
private fun RowScope.Cell(text: String, weight: Float, color: Color, size: Float = 13f, weightOfText: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.End) =
    Box(
        Modifier.weight(weight),
        when (align) { TextAlign.Start -> Alignment.CenterStart; TextAlign.Center -> Alignment.Center; else -> Alignment.CenterEnd }
    ) { FitText(text, color, cellStyle(size).copy(fontWeight = weightOfText)) }

private fun cellStyle(size: Float) = TextStyle(fontFamily = Sans, fontSize = size.sp, fontFeatureSettings = "tnum", platformStyle = NoFontPadding)
