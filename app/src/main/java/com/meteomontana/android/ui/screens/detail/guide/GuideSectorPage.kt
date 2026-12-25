package com.meteomontana.android.ui.screens.detail.guide

import com.meteomontana.android.ui.components.BubbleRoom
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.usecase.schools.GuideSector
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.PhotoPlaceholder
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.screens.detail.BackIcon
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.screens.detail.SchoolBlocksViewModel
import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.screens.schools.explore.Muted
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.theme.Sans
import kotlinx.coroutines.launch

/** Un sector a pantalla completa: su foto aérea con las piedras, sus grados y cada piedra con sus líneas. */
@Composable
internal fun GuideSectorPage(sector: GuideSector, hours: SectorHours?, state: SchoolBlocksViewModel.UiState, vm: SchoolBlocksViewModel, actions: GuideActions) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var grade by rememberSaveable(sector.key) { mutableStateOf<String?>(null) }
    val ticks = rememberTicks(state, actions)
    val stones = remember(sector, grade) { sector.blocks.filter { b -> grade == null || b.lines.any { (it.grade ?: "?") == grade } } }
    val done = sector.doneCount(state.doneIds)
    val bars = LocalSheetInsets.current
    androidx.activity.compose.BackHandler { vm.openSector(null) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}) {
        LazyColumn(
            Modifier.fillMaxSize(), list, verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(start = Floating.Side, end = Floating.Side, top = bars.top + Floating.HeaderHeight + 16.dp, bottom = bars.bottom + BubbleRoom)
        ) {
            item(key = "map") {
                SectorAerial(sector, state, vm) { blockId ->
                    grade = null
                    scope.launch { list.animateScrollToItem(sector.blocks.indexOfFirst { it.blockId == blockId } + FIRST_STONE) }
                }
            }
            item(key = "summary") { SectorFacts(sectorSummary(sector, hours), done) { showSector(sector, state, vm, actions) } }
            item(key = "grades") { GradeChips(sector, grade) { grade = if (grade == it) null else it } }
            items(stones, key = { it.blockId }) { StoneCard(it, grade, ticks, actions) }
        }
        // Nada se lee por detrás del reloj ni asoma por encima de la cabecera.
        Box(Modifier.fillMaxWidth().height(bars.top + 6.dp + Floating.HeaderHeight / 2).background(MaterialTheme.colorScheme.background))
        FloatingHeader(Modifier.padding(top = bars.top + 6.dp).padding(horizontal = Floating.Side)) {
            BackIcon { vm.openSector(null) }
            Box(Modifier.weight(1f)) { FitText(sectorTitle(sector), MaterialTheme.colorScheme.onBackground, rowTitle(20)) }
            SectorRestriction(sector)
            HelpIcon("detail_blocks", Modifier.padding(end = 4.dp))
        }
    }
}

/** Cuántas filas van antes de la primera piedra (foto, resumen y grados). */
private const val FIRST_STONE = 3

/** «Verlo en el mapa»: el mapa vuela al sector; si no tiene marca, a su primera piedra. */
private fun showSector(sector: GuideSector, state: SchoolBlocksViewModel.UiState, vm: SchoolBlocksViewModel, actions: GuideActions) {
    val target = state.overviewBlocks.firstOrNull { it.type == "ZONE" && it.name == sector.sector }?.id ?: sector.blocks.firstOrNull()?.blockId ?: return
    vm.openSector(null)
    actions.onShowOnMap(target)
}

/** Foto aérea del sector; tocar una ficha baja hasta esa piedra. Sin red ni copia guardada, la foto de una piedra. */
@Composable
private fun SectorAerial(sector: GuideSector, state: SchoolBlocksViewModel.UiState, vm: SchoolBlocksViewModel, onStone: (String) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val frame = Modifier.fillMaxWidth().aspectRatio(SectorFrame.RATIO).clip(shape)
    val map = state.sectorMaps[sector.key]
    val ids = remember(sector) { sector.blocks.map { it.blockId }.toSet() }
    val stones = remember(ids, state.overviewBlocks) { state.overviewBlocks.filter { it.id in ids } }
    LaunchedEffect(sector.key, state.overviewBlocks.size) { if (state.overviewBlocks.isNotEmpty()) vm.loadSectorMap(sector) }
    when {
        map != null -> Image(
            remember(map) { map.asImageBitmap() }, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = frame.pointerInput(stones) { detectTapGestures { p -> SectorFrame.stoneAt(stones, p.x / size.width, p.y / size.height)?.let { onStone(it.id) } } }
        )
        sector.key !in state.sectorMapsTried && state.overviewBlocks.isNotEmpty() -> PhotoPlaceholder(frame)
        else -> sector.blocks.firstNotNullOfOrNull { it.photoPath }?.let { AsyncImage(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = frame) }
    }
}

@Composable
private fun SectorFacts(summary: String, done: Int, onMap: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Muted(summary, Modifier.weight(1f), lines = 3)
        if (done > 0) Text(pluralStringResource(R.plurals.fl_done_n, done, done), color = okColor(), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
        FloatingHeaderIcon(CumbreIcons.Expand, stringResource(R.string.fl_see_on_map), onMap)
    }
}

/** Cuántas hay de cada grado; tocar uno deja solo las piedras que lo tienen. */
@Composable
private fun GradeChips(sector: GuideSector, chosen: String?, onPick: (String) -> Unit) {
    val counts = remember(sector) { sector.linesByGrade().map { (g, lines) -> g to lines.size } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        counts.forEach { (g, n) ->
            val label = stringResource(R.string.fl_grade_count, g.uppercase(), n)
            Row(
                Modifier.clip(CircleShape).background(floatingCardColor())
                    .border(1.5.dp, if (g == chosen) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                    .clickable { onPick(g) }.semantics(mergeDescendants = true) { contentDescription = label }.padding(start = 6.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                GradePill(g)
                Text("$n", color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
            }
        }
    }
}
