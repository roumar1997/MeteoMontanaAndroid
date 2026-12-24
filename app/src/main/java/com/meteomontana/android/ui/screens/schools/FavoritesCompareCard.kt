package com.meteomontana.android.ui.screens.schools

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import com.meteomontana.android.util.toUserMessage
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.floatingCard
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FavoriteRow
import com.meteomontana.android.domain.model.FavoritesGrid
import com.meteomontana.android.domain.usecase.favorites.GetFavoritesGridUseCase
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.CalendarLabels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class FavoritesWeek(val loading: Boolean = true, val grid: FavoritesGrid? = null, val error: String? = null)

@HiltViewModel
class FavoritesCompareViewModel @Inject constructor(private val getFavoritesGrid: GetFavoritesGridUseCase) : ViewModel() {
    private val _state = MutableStateFlow(FavoritesWeek())
    val state: StateFlow<FavoritesWeek> = _state.asStateFlow()

    suspend fun load() {
        _state.update { it.copy(loading = it.grid == null, error = null) }
        runCatching { getFavoritesGrid() }
            .onSuccess { _state.value = FavoritesWeek(loading = false, grid = it) }
            .onFailure { e -> if (e is CancellationException) throw e else _state.update { it.copy(loading = false, error = e.toUserMessage()) } }
    }
}

/** Tus favoritas, día a día: la nota de hoy, una barra por día y el mejor. Al marcar o quitar una estrella se pone al día. */
@Composable
internal fun FavoritesCompareCard(favorites: Set<String>, onOpen: (String) -> Unit, modifier: Modifier = Modifier, vm: FavoritesCompareViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(favorites) {
        // La estrella se marca al momento y se guarda justo después: hay que darle ese rato.
        if (state.grid != null) delay(900)
        vm.load()
    }
    val rows = state.grid?.rows.orEmpty().filter { it.schoolId in favorites }
    Column(modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.favs_card_title, state.grid?.days?.size ?: 7), color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp
        )
        rows.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            FavoriteCompareRow(row, state.grid?.days.orEmpty(), Modifier.clickable { onOpen(row.schoolId) })
        }
        if (rows.isEmpty()) WeekNotice(state.loading, state.error, stringResource(R.string.favs_card_empty)) { scope.launch { vm.load() } }
    }
}

@Composable
private fun WeekNotice(loading: Boolean, error: String?, empty: String, onRetry: () -> Unit) {
    if (loading) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); return }
    Text(error ?: empty, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp)
    if (error != null) FloatingTextButton(stringResource(R.string.common_retry), onClick = onRetry)
}

/** Una favorita: anillo con la nota de hoy, nombre, barras por día (la de hoy en negrita) y su mejor día. */
@Composable
private fun FavoriteCompareRow(row: FavoriteRow, days: List<String>, modifier: Modifier = Modifier) {
    val scores = row.cells.map { it.avgScore }
    val best = scores.indices.maxByOrNull { scores[it] } ?: 0
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreRing(scores.firstOrNull())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(row.schoolName, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
            Row(Modifier.fillMaxWidth().height(26.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom) {
                scores.forEachIndexed { i, v ->
                    val shape = RoundedCornerShape(3.dp)
                    Box(
                        Modifier.weight(1f)
                            .height((26f * v.coerceAtLeast(12) / 100f).coerceAtLeast(6f).dp)
                            .background(scoreColor(v), shape)
                            .then(if (i == best) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onBackground, shape)
                                  else Modifier)
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                scores.indices.forEach { i ->
                    Text(
                        if (i == 0) stringResource(R.string.cmp_today) else dayShort(days.getOrNull(i)),
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                        fontFamily = Sans, fontSize = 11.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == 0) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (scores.isNotEmpty()) {
                Text(
                    if (best == 0) stringResource(R.string.favs_card_best_today, scores[best])
                    else stringResource(R.string.favs_card_best_day, dayLong(days.getOrNull(best)), scores[best]),
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** "2026-10-30" → «vie». */
private fun dayShort(iso: String?): String = runCatching {
    CalendarLabels.daysShortMonFirst()[LocalDate.parse(iso).dayOfWeek.value - 1]
}.getOrDefault("")

/** "2026-10-30" → "viernes" en el idioma de la app. */
private fun dayLong(iso: String?): String = runCatching {
    CalendarLabels.daysLongMonFirst()[LocalDate.parse(iso).dayOfWeek.value - 1].lowercase()
}.getOrDefault(iso.orEmpty())
