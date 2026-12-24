package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.trayCount
import com.meteomontana.android.domain.util.GeoSpot
import com.meteomontana.android.ui.screens.schools.OutlinedCumbreButton
import com.meteomontana.android.ui.components.floating.floatingBar
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.screens.gyms.GymsViewModel
import com.meteomontana.android.ui.theme.Sans

/** Pestaña «Rocódromos»: puntos agrupados si están muy juntos y su lista por cercanía. */
@Composable
internal fun rememberGymsTab(
    vm: GymsViewModel, userLat: Double?, userLon: Double?, selected: String?, hasLocation: Boolean,
    onRequestLocation: () -> Unit, onOpenGym: (Long) -> Unit, onAddWall: () -> Unit
): TrayTab {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(userLat, userLon) { vm.setOrigin(userLat, userLon) }
    // Al volver de una ficha, el favorito puede haber cambiado allí.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshFavorites() }
    val items = state.items
    val radius = state.filters.maxDistanceKm
    val pins = remember(items, selected) { SchoolsPins.gyms(items, selected?.toLongOrNull()) }
    val frame = remember(items, userLat, userLon) { trayFrame(items.map { GeoSpot(it.gym.lat, it.gym.lon) }, userLat, userLon) }
    val empty = state.all.isEmpty()
    val count = trayCount(state.loading && empty, state.loadFailed && empty) { pluralStringResource(R.plurals.fl_gyms, items.size, items.size) }
    return TrayTab(
        pins = pins, frame = frame, frameKey = "gyms|$radius|${userLat != null}|${items.map { it.gym.id }.sorted().hashCode()}",
        countText = count, summary = items.firstOrNull()?.gym?.name ?: stringResource(R.string.fl_mini_tap),
        lead = if (hasLocation) emptyList() else listOf(TrayItem("location") { LocationCard(onRequestLocation) }),
        cardIndex = { id -> items.indexOfFirst { it.gym.id.toString() == id } }, clustered = true
    ) {
        when {
            state.loading && state.all.isEmpty() -> skeletonCards()
            state.loadFailed && state.all.isEmpty() -> message(R.string.gym_load_error, R.string.gym_retry, vm::refresh)
            items.isEmpty() -> message(R.string.gym_empty, R.string.gym_clear_filters, vm::clearFilters)
            else -> items.forEach { item ->
                trayItem("gym-${item.gym.id}", "gym") {
                    GymCard(item, item.gym.openStatusNow(), item.gym.id in state.favorites, { onOpenGym(item.gym.id) }, { vm.toggleFavorite(item.gym.id) })
                }
            }
        }
        trayItem("add-wall", "add") {
            Box(Modifier.fillMaxWidth().floatingBar(CircleShape).clickable(onClick = onAddWall).padding(horizontal = 16.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.gym_add_missing), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.message(text: Int, action: Int, onAction: () -> Unit) = trayItem("message", "state") {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 12.dp))
        OutlinedCumbreButton(text = stringResource(action), onClick = onAction)
    }
}
