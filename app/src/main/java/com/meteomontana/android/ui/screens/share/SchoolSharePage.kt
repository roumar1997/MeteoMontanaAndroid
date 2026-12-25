package com.meteomontana.android.ui.screens.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.DayHours
import com.meteomontana.android.domain.util.hourOfDay
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.AppBuild
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.CatalogLabels
import kotlin.math.roundToInt

private val W = SHARE_WIDTH.dp
private const val HOURS = 10

/** Compartir una escuela: dónde está y, si hay previsión, cómo está hoy para escalar. */
@Composable
internal fun SchoolSharePage(school: School, forecast: Forecast?, onDismiss: () -> Unit) {
    var format by rememberSaveable { mutableStateOf(ShareFormat.STORY) }
    SharePage(format, schoolShareText(school, forecast), onDismiss, options = { ShareFormatChoices(format) { format = it } }) { SchoolCard(school, forecast, format) }
}

/** Historia o publicación. */
@Composable
internal fun ShareFormatChoices(format: ShareFormat, onPick: (ShareFormat) -> Unit) =
    ShareChoices(listOf(ShareFormat.STORY to stringResource(R.string.fl_share_story), ShareFormat.POST to stringResource(R.string.fl_share_post)), format, onPick = onPick)

/** El texto que acompaña a la imagen; los *asteriscos* son negrita en WhatsApp. */
internal fun schoolShareText(school: School, forecast: Forecast?): ShareText {
    val link = "${AppBuild.webBaseUrl}s/e/${school.id}"
    val lines = buildList {
        add(listOfNotNull("🧗 *${school.name}*", school.region?.let { CatalogLabels.region(it) }).joinToString(" · "))
        forecast?.let { f ->
            val c = f.current
            add(AppText.get(R.string.sh_school_score, c.score, CatalogLabels.scoreLabel(c.score)))
            f.bestWindow?.let { add(AppText.get(R.string.sh_school_best, it.start, it.end)) }
            add(AppText.get(R.string.sh_school_now, AppText.get(if (c.dryRock) R.string.schools_card_dry_rock else R.string.schools_card_wet_rock), c.temperature.roundToInt(), c.windSpeed.roundToInt()))
        }
        add(AppText.get(R.string.sh_school_link, link))
    }
    return ShareText(lines.joinToString("\n"), link)
}

@Composable
internal fun SchoolCard(school: School, forecast: Forecast?, format: ShareFormat) {
    val story = format == ShareFormat.STORY
    val h = format.height.dp
    val pin = if (forecast == null) h / 2 else if (story) 250.dp else 158.dp
    ShareMap(school.lat, school.lon, W, h, DpOffset(W / 2, pin), zoom = 14)
    ShareShade(0.75f, 0.1f, 0.85f)
    SharePin(Modifier.offset(W / 2 - 20.dp, pin - 20.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = if (story) 28.dp else 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ShareWords(school.name, if (school.name.length > 16) 26 else 34, serif = true)
        val about = listOfNotNull(school.region?.let { CatalogLabels.region(it) }, school.rockType?.let { CatalogLabels.rock(it) }).joinToString(" · ")
        if (about.isNotEmpty()) ShareWords(about, 13, alpha = 0.9f)
    }
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom)) {
        forecast?.let { Conditions(it) }
        ShareFooter("Cumbre", stringResource(R.string.sh_school_footer), null)
    }
    ShareMapCredit(Modifier.fillMaxSize().wrapContentSize(Alignment.BottomEnd))
}

@Composable
private fun Conditions(f: Forecast) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xE6FFFFFF)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)
) {
    val c = f.current
    val soft = Color(0xFF5A574F)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(scoreColor(c.score)).padding(horizontal = 13.dp, vertical = 7.dp)) { ShareWords("${c.score}", 32, serif = true) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ShareWords(CatalogLabels.scoreLabel(c.score), 17, color = scoreColor(c.score), bold = true)
            ShareWords(stringResource(R.string.sh_school_detail, stringResource(if (c.dryRock) R.string.schools_card_dry_rock else R.string.schools_card_wet_rock), c.temperature.roundToInt(), c.windSpeed.roundToInt()), 12, color = soft)
            f.bestWindow?.let { ShareWords(stringResource(R.string.detail_best_window, it.start, it.end), 12, color = soft) }
        }
    }
    val now = remember { nowInSpain() }
    HourStrip(f.hours.filterNot { DayHours.isPast(it, now) }.take(HOURS), soft)
}

@Composable
private fun HourStrip(hours: List<HourForecast>, soft: Color) {
    if (hours.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        hours.forEach { h ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(26.dp).background(scoreColor(h.score), RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) { ShareWords("${h.score}", 11, bold = true) }
                ShareWords("${h.hourOfDay}", 10, color = soft)
            }
        }
    }
}
