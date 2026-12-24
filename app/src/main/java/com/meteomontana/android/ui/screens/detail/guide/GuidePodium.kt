package com.meteomontana.android.ui.screens.detail.guide

import com.meteomontana.android.domain.util.oneDecimal
import com.meteomontana.android.util.AppText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.detail.Center
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.screens.detail.SchoolBlocksViewModel
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans

private val Gold = Color(0xFFE0A92E)
private val Silver = Color(0xFFB4B4B4)
private val Bronze = Color(0xFFC07A45)
private const val PODIUM = 3

/** Las tres que más gente ha hecho (o las mejor valoradas), en podio: segunda, primera, tercera. */
@Composable
internal fun GuidePodium(top: List<LineSearchHit>, order: SchoolBlocksViewModel.Order, onOrder: (SchoolBlocksViewModel.Order) -> Unit, actions: GuideActions) {
    val repeated = order == SchoolBlocksViewModel.Order.Repeated
    Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().floatingCard().guideTarget("detail_blocks.podium").padding(horizontal = 10.dp, vertical = 12.dp)) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (repeated) R.string.fl_guide_repeated else R.string.fl_guide_rated), Modifier.weight(1f), style = rowTitle(16))
            Text(
                stringResource(if (repeated) R.string.fl_guide_show_rated else R.string.fl_guide_show_repeated),
                Modifier.clip(CircleShape).clickable { onOrder(if (repeated) SchoolBlocksViewModel.Order.Rated else SchoolBlocksViewModel.Order.Repeated) }.padding(horizontal = 6.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
            )
        }
        val podium = top.take(PODIUM)
        val places = if (podium.size == PODIUM) listOf(1, 0, 2) else podium.indices.toList()
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            places.forEach { place -> PodiumStep(podium[place], place, repeated, Modifier.weight(1f)) { actions.onOpen(podium[place].lineId, podium[place].blockId) } }
        }
    }
}

@Composable
private fun PodiumStep(h: LineSearchHit, place: Int, repeated: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val medal = when (place) { 0 -> Gold; 1 -> Silver; else -> Bronze }
    val side = if (place == 0) 88.dp else 74.dp
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.padding(bottom = 8.dp).size(side).border(3.dp, medal, CircleShape).padding(5.dp).clip(CircleShape)) {
                LineThumb(h.photoPath, h.linePath, h.grade, side = side)
            }
            Box(Modifier.size(22.dp).clip(CircleShape).background(medal), contentAlignment = Alignment.Center) {
                Text("${place + 1}", color = Color(0xFF1C1C1A), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, platformStyle = NoFontPadding))
            }
        }
        Text(
            h.lineName ?: stoneName(h.blockName), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        )
        GradePill(h.grade, lineId = h.lineId)
        val people = h.repetitions ?: 0
        Text(
            if (repeated) pluralStringResource(R.plurals.fl_people, people, people) else "★ " + oneDecimal(h.rating ?: 0.0, AppText.lang()),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.sp)
        )
    }
}
