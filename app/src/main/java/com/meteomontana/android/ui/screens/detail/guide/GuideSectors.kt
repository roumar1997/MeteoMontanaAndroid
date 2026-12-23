package com.meteomontana.android.ui.screens.detail.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.usecase.schools.GuideSector
import com.meteomontana.android.domain.usecase.schools.GuideView
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.MiniSatellite
import com.meteomontana.android.ui.components.RestrictionMarkButton
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.screens.detail.SchoolBlocksViewModel
import com.meteomontana.android.ui.screens.schools.explore.Muted
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.Ok

@Composable
fun sectorTitle(s: GuideSector): String =
    if (s.unknownFace) stringResource(R.string.sguide_unknown_face) else s.sector ?: stringResource(R.string.blocks_no_sector)

/** «7 piedras · 14 líneas · mejor de 12 a 17 h». */
@Composable
internal fun sectorSummary(s: GuideSector, hours: SectorHours?): String = listOfNotNull(
    pluralStringResource(R.plurals.fl_stones, s.blocks.size, s.blocks.size),
    pluralStringResource(R.plurals.fl_lines, s.lineCount, s.lineCount),
    hours?.let { h -> h.bestFrom?.let { from -> h.bestTo?.let { to -> stringResource(R.string.fl_best_hours, from, to + 1) } } }
).joinToString(" · ")

/** La marca de restricción (nidificación y similares) de un sector, si la hay. */
@Composable
internal fun SectorRestriction(s: GuideSector) {
    val ui = LocalSchoolRestrictions.current ?: return
    val id = ui.blocks.firstOrNull { it.type == "ZONE" && it.name == s.sector }?.id ?: return
    RestrictionMarkButton(ui.allInSector(id))
}

@Composable
internal fun SectorsCard(guide: GuideView, hours: List<SectorHours>, state: SchoolBlocksViewModel.UiState, onOpen: (GuideSector) -> Unit) {
    val named = guide.sectors.any { it.sector != null }
    Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().floatingCard().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(stringResource(if (named) R.string.fl_guide_sectors else R.string.fl_guide_all_stones), style = rowTitle(16))
        guide.sectors.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            SectorRow(s, hours.hoursOf(s, state.overviewBlocks), s.doneCount(state.doneIds)) { onOpen(s) }
        }
    }
}

/** La mejor hora de ese sector: la guía sabe su nombre y las horas van por su piedra-marca. */
internal fun List<SectorHours>.hoursOf(s: GuideSector, blocks: List<Block>): SectorHours? {
    val id = blocks.firstOrNull { it.type == "ZONE" && it.name == s.sector }?.id ?: return null
    return firstOrNull { it.sectorId == id }
}

@Composable
private fun SectorRow(s: GuideSector, hours: SectorHours?, done: Int, onOpen: () -> Unit) {
    val spots = s.blocks.filter { it.lat != null && it.lon != null }
    Row(
        Modifier.fillMaxWidth().testTag("guide_sector").clickable(onClick = onOpen).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (spots.isNotEmpty()) MiniSatellite(spots.map { it.lat!! }.average(), spots.map { it.lon!! }.average(), side = 70.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sectorTitle(s), Modifier.weight(1f, fill = false), style = rowTitle(16), maxLines = 2, overflow = TextOverflow.Ellipsis)
                SectorRestriction(s)
            }
            Muted(sectorSummary(s, hours), lines = 2)
            SectorProgress(done, s.lineCount)
            Muted(if (done > 0) stringResource(R.string.fl_done_of, done, s.lineCount) else stringResource(R.string.fl_done_none))
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun SectorProgress(done: Int, total: Int) {
    val share = if (total == 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(Ok))
    }
}
