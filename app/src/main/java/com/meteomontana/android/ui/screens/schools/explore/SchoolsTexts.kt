package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.util.ExploreSectors
import com.meteomontana.android.domain.util.SchoolKind
import com.meteomontana.android.ui.screens.schools.ExploreSortBy
import com.meteomontana.android.ui.screens.schools.SortBy
import com.meteomontana.android.ui.screens.schools.StyleFilter

/** «4 bloques», «12 vías» o, si hay de las dos, «16 líneas». */
@Composable
internal fun linesText(hits: List<LineSearchHit>, kind: SchoolKind): String {
    val style = when { !kind.isSingle -> null; kind.hasBoulders -> "BOULDER"; else -> "ROUTE" }
    val res = when {
        ExploreSectors.allBoulders(hits, style) -> R.plurals.fl_boulders
        ExploreSectors.allRoutes(hits, style) -> R.plurals.fl_routes
        else -> R.plurals.fl_lines
    }
    return pluralStringResource(res, hits.size, hits.size)
}

@Composable
internal fun linesCount(n: Int): String = pluralStringResource(R.plurals.fl_lines, n, n)

@Composable
internal fun inSchools(what: String, schools: Int): String =
    if (schools == 1) stringResource(R.string.fl_in_schools_one, what) else stringResource(R.string.fl_in_schools_other, what, schools)

internal val SortBy.shortLabel: Int get() = if (this == SortBy.Score) R.string.fl_sort_score else R.string.fl_sort_near

internal val ExploreSortBy.shortLabel: Int get() = when (this) {
    ExploreSortBy.Distance -> R.string.fl_sort_near
    ExploreSortBy.BestConditions -> R.string.fl_sort_score
    ExploreSortBy.MostRepeated -> R.string.fl_sort_repeated
}

internal val StyleFilter.shortLabel: Int get() = if (this == StyleFilter.All) R.string.fl_all_m else labelRes
