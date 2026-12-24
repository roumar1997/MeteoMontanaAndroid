package com.meteomontana.android.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.ui.unit.dp

/** De qué año se ven las estadísticas. Con un solo año en el diario no hay nada que elegir. */
@Composable
internal fun YearPill(years: List<String>, ui: ProfileStatsUi) {
    if (years.size < 2) return
    var open by remember { mutableStateOf(false) }
    FloatingPill(ui.year ?: stringResource(R.string.pf_all_years), { open = true }, trailing = CumbreIcons.ChevronDown, minHeight = 36.dp)
    if (open) FloatingSheet(stringResource(R.string.pf_which_year), { open = false }) {
        (listOf<String?>(null) + years).forEach { y ->
            SheetAction(
                if (ui.year == y) CumbreIcons.CheckCircle else CumbreIcons.Circle, y ?: stringResource(R.string.pf_all_years), { ui.chooseYear(y); open = false }
            )
        }
    }
}
