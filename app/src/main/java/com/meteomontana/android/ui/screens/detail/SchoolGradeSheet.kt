package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.ui.components.EasyGrade
import com.meteomontana.android.ui.components.GradePill
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.usecase.schools.BetaHeights
import com.meteomontana.android.domain.util.StoneFilter
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.domain.util.isStone
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingFilterSheet
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor
import com.meteomontana.android.util.AppText

/** Cuántas vías se enseñan dentro de la hoja; el resto se ve en el mapa y en la guía. */
private const val MAX_MATCHES = 30

/** «Filtrar por grado»: modalidad, rejilla de grados con cuántas hay de cada uno, vídeo de beta y lo que casa. Vale para el mapa y la guía. */
@Composable
internal fun SchoolGradeSheet(
    state: SchoolBlocksViewModel.UiState,
    blocks: List<Block>,
    viewModel: SchoolBlocksViewModel,
    onOpenLine: (Block, BlockLine) -> Unit,
    onDismiss: () -> Unit
) {
    val filter = state.stoneFilter
    val hits = remember(filter, blocks) { filter.hits(blocks) }
    FloatingFilterSheet(
        title = stringResource(R.string.fl_grade_title),
        resultLabel = when {
            !filter.isActive -> stringResource(R.string.fl_see_all)
            hits.isEmpty() -> stringResource(R.string.fl_none_like_this)
            else -> stringResource(R.string.fl_see, countLabel(hits.map { it.first }))
        },
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = filter.isActive || state.withBeta,
        onClear = viewModel::clearStoneFilter, onDismiss = onDismiss
    ) {
        val stones = blocks.filter { it.isStone && it.lines.isNotEmpty() }
        if (stones.map { it.discipline.uppercase() }.distinct().size > 1) {
            FloatingSegmented(
                listOf(
                    FloatingSegment("", stringResource(R.string.fl_all_m)),
                    FloatingSegment(StoneFilter.BOULDER, stringResource(R.string.fl_only_boulders)),
                    FloatingSegment(StoneFilter.ROUTE, stringResource(R.string.fl_only_routes))
                ),
                state.discipline ?: "", { viewModel.setDiscipline(it.ifEmpty { null }) }, Modifier.padding(top = 14.dp)
            )
        }
        GradeGrid(remember(blocks, state.discipline) { StoneFilter.gradeCounts(blocks, state.discipline) }, state.grades, viewModel::toggleGrade)
        BetaSwitch(state.withBeta) { viewModel.toggleBeta(BetaHeights.ANY) }
        if (filter.isActive) Matches(hits, onOpenLine)
    }
}

/** «12 bloques», «3 vías» o, si hay de las dos, «15 líneas». [stones] trae una piedra por cada vía. */
@Composable
private fun countLabel(stones: List<Block>): String {
    val kinds = stones.map { it.discipline.uppercase() }.distinct()
    return if (kinds.size == 1) AppText.lineCount(stones.size, kinds.first()) else AppText.plural(R.plurals.fl_lines, stones.size, stones.size)
}

@Composable
private fun GradeGrid(counts: Map<String, Int>, chosen: Set<String>, onToggle: (String) -> Unit) {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StoneFilter.gradeRows(counts.keys).flatMap { it.chunked(COLUMNS) }.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { g -> GradeCell(g, counts[g] ?: 0, g in chosen, Modifier.weight(1f)) { onToggle(g) } }
                repeat(COLUMNS - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

private const val COLUMNS = 6
private val CellShape = RoundedCornerShape(11.dp)

@Composable
private fun GradeCell(grade: String, count: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (argb, _, easy) = gradeArgb(grade)
    val own = if (easy) EasyGrade else Color(argb.toInt())
    val enabled = count > 0 || on
    val ink = if (on) (if (easy) Color.Black.copy(alpha = 0.8f) else Color.White) else MaterialTheme.colorScheme.onBackground
    Column(
        modifier.alpha(if (enabled) 1f else 0.38f).clip(CellShape)
            .background(if (on) own else if (enabled && !easy) own.copy(alpha = 0.16f) else MaterialTheme.colorScheme.background)
            .border(1.dp, if (enabled && !easy) own else MaterialTheme.colorScheme.outline, CellShape)
            .selectable(selected = on, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .defaultMinSize(minHeight = 44.dp).padding(vertical = 5.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        FitText(grade, ink, TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, platformStyle = NoFontPadding))
        if (enabled) Text("$count", color = ink.copy(alpha = 0.75f), style = TextStyle(fontFamily = Sans, fontSize = 11.sp, platformStyle = NoFontPadding))
    }
}

@Composable
private fun BetaSwitch(on: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).toggleable(value = on, role = Role.Switch) { onToggle() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.fl_with_beta_title), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp))
            Text(stringResource(R.string.fl_with_beta_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
        }
        Switch(on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = terraFillColor(), checkedThumbColor = Color.White,
            uncheckedTrackColor = MaterialTheme.colorScheme.outline, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
    }
}

@Composable
private fun Matches(hits: List<Pair<Block, BlockLine>>, onOpen: (Block, BlockLine) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        hits.take(MAX_MATCHES).forEach { (block, line) ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(block, line) }.defaultMinSize(minHeight = 48.dp).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(line.displayName.ifBlank { stoneName(block.name) }, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
                    Text(stoneName(block.name), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
                }
                GradePill(line.grade)
            }
        }
        if (hits.size > MAX_MATCHES) {
            Text(stringResource(R.string.fl_more_matches, hits.size - MAX_MATCHES), Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
        }
    }
}
