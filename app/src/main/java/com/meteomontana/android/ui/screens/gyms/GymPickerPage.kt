package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FullPage
import com.meteomontana.android.ui.screens.profile.EmptyNotice
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.screens.profile.MenuRow
import com.meteomontana.android.ui.screens.profile.MenuTitle
import com.meteomontana.android.ui.components.rememberUserLocation

/** Elegir un rocódromo: los favoritos, los últimos y los de cerca a un toque, o cualquiera buscándolo. */
@Composable
internal fun GymPickerPage(
    onPick: (Gym) -> Unit, onDismiss: () -> Unit,
    /** Si se pasa, arriba sale «Boards», para apuntar sin rocódromo. */
    onSoloBoard: (() -> Unit)? = null, vm: GymPickerViewModel = hiltViewModel()
) {
    val st by vm.state.collectAsStateWithLifecycle()
    val loc = rememberUserLocation()
    LaunchedEffect(loc?.lat, loc?.lon) { vm.setOrigin(loc?.lat, loc?.lon) }
    FullPage(stringResource(R.string.wk_pick_title), onDismiss) {
        SheetField(st.query, vm::search, stringResource(R.string.gym_search_hint), Modifier.fillMaxWidth(), leading = {
            Icon(CumbreIcons.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        })
        if (st.query.isNotBlank()) {
            if (st.results.isEmpty()) EmptyNotice(CumbreIcons.Search, stringResource(R.string.wk_pick_none), null) else PickCard(null, st.results, onPick)
            return@FullPage
        }
        if (onSoloBoard != null) MenuCard { MenuRow(CumbreIcons.Grid, stringResource(R.string.wk_solo), onSoloBoard, detail = stringResource(R.string.wk_solo_detail)) }
        PickCard(stringResource(R.string.gym_pick_favorites), st.favorites, onPick)
        PickCard(stringResource(R.string.gym_pick_recent), st.recents, onPick)
        PickCard(stringResource(R.string.gym_pick_near), st.nearby, onPick)
    }
}

@Composable
private fun PickCard(title: String?, entries: List<PickerEntry>, onPick: (Gym) -> Unit) {
    if (entries.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        if (title != null) MenuTitle(title)
        MenuCard {
            entries.forEachIndexed { i, e ->
                if (i > 0) MenuLine()
                MenuRow(CumbreIcons.House, e.gym.name, { onPick(e.gym) }, detail = pickDetail(e))
            }
        }
    }
}

@Composable
private fun pickDetail(e: PickerEntry): String? = listOfNotNull(
    GymPresentation.distanceText(e.distanceKm), if (e.isTop) stringResource(R.string.gym_pick_yours) else null, e.daysAgo?.let { agoText(it) },
    if (e.distanceKm == null && e.daysAgo == null) listOf(e.gym.city, e.gym.province).filter { it.isNotBlank() }.distinct().joinToString(", ").ifEmpty { null } else null
).joinToString(" · ").ifEmpty { null }

@Composable
private fun agoText(days: Int): String = when {
    days <= 0 -> stringResource(R.string.gym_pick_today).lowercase()
    days < 14 -> pluralStringResource(R.plurals.gym_pick_ago_days, days, days)
    days < 60 -> pluralStringResource(R.plurals.gym_pick_ago_weeks, days / 7, days / 7)
    else -> pluralStringResource(R.plurals.gym_pick_ago_months, days / 30, days / 30)
}
