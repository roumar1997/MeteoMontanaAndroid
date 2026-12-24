package com.meteomontana.android.ui.screens.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.share.shareBaseUrl

/** Lo que cuenta la imagen: de quién es, de qué ([title] = «Mis bloques» o «Mis vías») y de cuándo ([year] null = siempre). */
internal data class StatsShot(val handle: String, val title: String, val year: String?, val ascents: Int, val stats: JournalStatsCalculator.Summary)

@Composable
internal fun StatsSharePage(shot: StatsShot, onDismiss: () -> Unit) {
    var format by rememberSaveable { mutableStateOf(ShareFormat.STORY) }
    val link = "${shareBaseUrl()}/s/u/${shot.handle}"
    SharePage(format, ShareText(stringResource(R.string.sh_stats_text, link), link), onDismiss, options = { ShareFormatChoices(format) { format = it } }) { StatsCard(shot, format) }
}

@Composable
internal fun StatsCard(shot: StatsShot, format: ShareFormat) {
    val story = format == ShareFormat.STORY
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2B2820), Color(0xFF15140F)))).padding(start = 22.dp, end = 22.dp, top = if (story) 36.dp else 18.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (story) 20.dp else 12.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ShareWords(shot.title, if (story) 34 else 26, serif = true)
            ShareWords(listOf("@${shot.handle}", shot.year ?: stringResource(R.string.sh_stats_always)).joinToString(" · "), 13, alpha = 0.85f)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("${shot.ascents}", stringResource(R.string.goal_ascents), Modifier.weight(1f))
            Figure("${shot.stats.daysOut}", stringResource(R.string.goal_days), Modifier.weight(1f))
            val best = shot.stats.pyramid.firstOrNull()?.first?.uppercase()
            // Un cero no se presume: si no ha caído ningún proyecto, el grado máximo.
            if (shot.stats.projectsFallen > 0 || best == null) Figure("${shot.stats.projectsFallen}", stringResource(R.string.sh_stats_projects), Modifier.weight(1f))
            else Figure(best, stringResource(R.string.sh_stats_max), Modifier.weight(1f))
        }
        GradeBars(shot.stats.pyramid.take(if (story) STORY_GRADES else POST_GRADES))
        Spacer(Modifier.weight(1f))
        ShareFooter("Cumbre", stringResource(R.string.pf_climb_with_me), null)
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) = Column(
    modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)).padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
) {
    ShareWords(value, 28, serif = true)
    ShareWords(label, 11, alpha = 0.85f)
}

/** De más duro a más fácil: el color del grado y cuántos. */
@Composable
private fun GradeBars(grades: List<Pair<String, Int>>) {
    val top = grades.maxOfOrNull { it.second } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        grades.forEach { (grade, count) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(52.dp)) { ShareGrade(grade, 14) }
                Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth((count.toFloat() / top).coerceAtLeast(MIN_BAR)).height(14.dp).background(lineColor(grade), CircleShape)) }
                Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterEnd) { ShareWords("$count", 15, bold = true) }
            }
        }
    }
}

private const val STORY_GRADES = 9
private const val POST_GRADES = 5
private const val MIN_BAR = 0.05f
