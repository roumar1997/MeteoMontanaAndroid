package com.meteomontana.android.ui.screens.radar

import com.meteomontana.android.domain.model.ScoredSchools
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.RadarBounds
import com.meteomontana.android.domain.usecase.radar.GetRadarFramesUseCase
import com.meteomontana.android.domain.util.RadarFilm
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.ui.screens.weather.ScoredSchoolsSource
import com.meteomontana.android.util.AppText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class RadarUiState(
    val day: RadarDay = RadarDay.HOY,
    /** Se está pidiendo la lista de imágenes y no hay nada que enseñar todavía. */
    val loading: Boolean = true,
    /** Quedan imágenes por bajar: la película espera a tenerlas todas para no dar saltos. */
    val framesLoading: Boolean = false,
    val error: String? = null,
    val bounds: RadarBounds? = null,
    /** En orden; el tamaño no cambia mientras se descargan. */
    val frames: List<RadarFrameUi> = emptyList(),
    /** La última imagen es de hace nada. */
    val upToDate: Boolean = false,
    val onMap: ScoredSchools = ScoredSchools()
) {
    val ready: Boolean get() = !framesLoading && frames.isNotEmpty()
}

/**
 * El radar de lluvia de AEMET: las imágenes de un día y las escuelas para situarse. Cada día se recuerda aparte, cambiar de
 * día anula lo que se estuviera bajando y, al volver a la pestaña, se piden las imágenes nuevas.
 */
@HiltViewModel
class RadarViewModel @Inject constructor(
    private val getRadarFrames: GetRadarFramesUseCase,
    private val store: RadarFrameStore,
    private val scoredSchools: ScoredSchoolsSource
) : ViewModel() {
    private val _state = MutableStateFlow(RadarUiState())
    val state: StateFlow<RadarUiState> = _state.asStateFlow()

    /** Lo ya bajado de cada fecha, para ir y volver entre hoy y ayer sin esperar. */
    private val seen = mutableMapOf<LocalDate, List<RadarFrameUi>>()
    private var loadedAt: Pair<LocalDate, LocalDateTime>? = null
    private var job: Job? = null
    private var schoolsJob: Job? = null

    /** Al mirar el radar: si hace poco que se bajó, no se repite. */
    fun refresh() {
        if (schoolsJob?.isActive != true) schoolsJob = viewModelScope.launch {
            scoredSchools.load().collect { fresh ->
                _state.update { s -> s.copy(onMap = if (fresh.scores.isEmpty()) fresh.copy(scores = s.onMap.scores) else fresh) }
            }
        }
        val fresh = loadedAt?.let { (date, at) -> date == dateOf(_state.value.day) && at.isAfter(now().minusMinutes(FRESH_MINUTES)) } == true
        if (!fresh && job?.isActive != true) load(_state.value.day)
    }

    fun choose(day: RadarDay) {
        if (day != _state.value.day) load(day)
    }

    fun retry() = load(_state.value.day)

    private fun load(day: RadarDay) {
        job?.cancel()
        val date = dateOf(day)
        val known = seen[date].orEmpty()
        _state.update { it.copy(day = day, frames = known, loading = known.isEmpty(), framesLoading = false, error = null, upToDate = day == RadarDay.HOY && known.isNow()) }
        job = viewModelScope.launch {
            try {
                val film = getRadarFrames(date = date.format(FILE_DATE))
                val kept = film.frames.filterIndexed { i, _ -> RadarFilm.keeps(i, film.frames.size) }.map { RadarFrameUi(it.ts, it.capturedAt) }
                val frames = mergeFrames(kept, known)
                _state.update {
                    it.copy(loading = false, framesLoading = frames.any { f -> f.bitmap == null }, bounds = film.bounds, frames = frames, upToDate = day == RadarDay.HOY && frames.isNow())
                }
                val complete = download(film.radar, frames)
                // Las que no han llegado se quitan: la barra solo recorre lo que se puede ver.
                seen.keys.retainAll(setOf(dateOf(RadarDay.HOY), dateOf(RadarDay.AYER)))
                seen[date] = complete
                loadedAt = date to now()
                val failed = frames.isNotEmpty() && complete.isEmpty()
                _state.update { it.copy(framesLoading = false, frames = complete, error = if (failed) AppText.get(R.string.rt_radar_failed) else null) }
                store.prune()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, framesLoading = false, error = AppText.get(R.string.rt_radar_failed).takeIf { _ -> known.isEmpty() }) }
            }
        }
    }

    /** De la más nueva a la más vieja, que lo primero que se mira es ahora. Se enseñan por tandas: de una en una daba tirones. */
    private suspend fun download(radar: String, frames: List<RadarFrameUi>): List<RadarFrameUi> = coroutineScope {
        val done = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
        fun merged() = frames.map { f -> if (f.bitmap == null) f.copy(bitmap = done[f.ts]) else f }
        val painter = launch {
            while (isActive) {
                delay(PAINT_EVERY_MS)
                if (done.isNotEmpty()) _state.update { it.copy(frames = merged()) }
            }
        }
        val gate = Semaphore(DOWNLOADS)
        frames.filter { it.bitmap == null }.reversed().map { f ->
            async { gate.withPermit { store.load(radar, f.ts)?.let { done[f.ts] = it } } }
        }.awaitAll()
        painter.cancel()
        merged().filter { it.bitmap != null }
    }

    private fun List<RadarFrameUi>.isNow() = lastOrNull()?.let { RadarFilm.isNow(it.capturedAt, nowInSpain()) } == true

    private fun dateOf(day: RadarDay): LocalDate = now().toLocalDate().let { if (day == RadarDay.HOY) it else it.minusDays(1) }

    private fun now(): LocalDateTime = LocalDateTime.now(SPAIN)

    private companion object {
        val SPAIN: ZoneId = ZoneId.of("Europe/Madrid")
        val FILE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        const val FRESH_MINUTES = 5L
        const val PAINT_EVERY_MS = 200L
        const val DOWNLOADS = 4
    }
}
