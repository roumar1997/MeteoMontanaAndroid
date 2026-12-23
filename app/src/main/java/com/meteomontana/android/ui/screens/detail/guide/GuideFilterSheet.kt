package com.meteomontana.android.ui.screens.detail.guide

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.schools.BetaHeights
import com.meteomontana.android.domain.usecase.schools.GuideView
import com.meteomontana.android.domain.usecase.schools.SchoolLinesExplorer
import com.meteomontana.android.ui.components.BETA_SOURCES
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FilterSection
import com.meteomontana.android.ui.components.floating.FloatingFilterSheet
import com.meteomontana.android.ui.screens.detail.SchoolBlocksViewModel

/** Lo demás por lo que se puede buscar en la guía: hacia dónde mira, lo que me falta y vídeos o encadenes por altura. */
@Composable
internal fun GuideFilterSheet(state: SchoolBlocksViewModel.UiState, guide: GuideView?, vm: SchoolBlocksViewModel, onDismiss: () -> Unit) {
    val count = guide?.lineCount ?: 0
    FloatingFilterSheet(
        title = stringResource(R.string.fl_more_filters),
        resultLabel = when {
            !state.isFiltering -> stringResource(R.string.fl_see_all)
            count == 0 -> stringResource(R.string.fl_none_like_this)
            else -> stringResource(R.string.fl_see, pluralStringResource(R.plurals.fl_lines, count, count))
        },
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = state.isFiltering,
        onClear = vm::clearFilters, onDismiss = onDismiss
    ) {
        FilterSection("face", stringResource(R.string.fl_faces_to)) {
            SchoolLinesExplorer.FACES.forEach { f -> ChoicePill(faceName(f), f in state.faces, { vm.toggleFace(f) }) }
        }
        FilterSection("mine", stringResource(R.string.fl_guide_mine)) {
            ChoicePill(stringResource(R.string.fl_not_done), state.onlyNotDone, vm::toggleNotDone)
        }
        FilterSection("height", stringResource(R.string.fl_height)) {
            BetaHeights.ALL.forEach { h ->
                ChoicePill(stringResource(if (h == BetaHeights.TALL) R.string.fl_height_tall else R.string.fl_height_short_people), h in state.betas, { vm.toggleBeta(h) })
            }
        }
        if (BetaHeights.ALL.any { it in state.betas }) FilterSection("source", stringResource(R.string.fl_beta_source)) {
            BETA_SOURCES.forEach { (source, label) -> ChoicePill(stringResource(label), state.betaSource == source, { vm.setBetaSource(source) }) }
        }
    }
}

@Composable
private fun faceName(f: String): String = stringResource(
    when (f) { "N" -> R.string.sguide_north; "E" -> R.string.sguide_east; "S" -> R.string.sguide_south; else -> R.string.sguide_west }
)
