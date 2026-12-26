package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.domain.util.BetaQuery
import com.meteomontana.android.domain.util.GradeSpan
import com.meteomontana.android.domain.util.LineRows
import com.meteomontana.android.domain.util.ExploreGroup
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.LineExploreCriteria
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.util.LineResults
import com.meteomontana.android.domain.usecase.schools.ExploreLinesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Lo que la pestaña «Vías/Bloques» toma de la lista de Escuelas: los filtros comunes (estilo, roca, distancia), dónde
 * estás y la nota de cada escuela (para «Mejores condiciones»). Lo pasa la pantalla: así ningún ViewModel depende del otro.
 */
data class ExploreContext(
    val style: StyleFilter = StyleFilter.All,
    val rockTypes: List<String> = emptyList(),
    val maxDistanceKm: Double? = null,
    val lat: Double = 40.4168,
    val lon: Double = -3.7038,
    /** Nota de HOY o del tramo de días elegido, por escuela (-1 = sin nota). */
    val scoreBySchool: Map<String, Int> = emptyMap()
)

/**
 * Pestaña «Vías/Bloques» de Escuelas (docs/BLOCK_SEARCH_DESIGN.md §4.1b): grado, orientación, ALTURA y QUÉ BUSCAS, orden,
 * resultados agrupados por escuela o en lista. Separado de [SchoolListViewModel] (lista de escuelas) el 2026-11-05: cada
 * uno con una sola razón para cambiar. Mismo nombre y reparto en iOS.
 */
@HiltViewModel
class ExploreLinesViewModel @Inject constructor(
    private val exploreLines: ExploreLinesUseCase,
    @ApplicationContext appContext: android.content.Context
) : ViewModel() {

    // El grado mín/máx se recuerda entre sesiones (Álvaro: «que se te queden guardados los últimos que has utilizado»).
    private val prefs = appContext.getSharedPreferences("explore_prefs", android.content.Context.MODE_PRIVATE)

    private val _tab = MutableStateFlow(ExploreTab.Schools)
    val tab: StateFlow<ExploreTab> = _tab.asStateFlow()

    private val _grades = MutableStateFlow(GradeSpan(prefs.getString("grade_min", null), prefs.getString("grade_max", null)).on(EXPLORE_GRADE_LADDER))
    val grades: StateFlow<GradeSpan> = _grades.asStateFlow()

    private val _orientations = MutableStateFlow<Set<String>>(emptySet())
    val orientations: StateFlow<Set<String>> = _orientations.asStateFlow()

    private val _sortBy = MutableStateFlow(ExploreSortBy.Distance)
    val sortBy: StateFlow<ExploreSortBy> = _sortBy.asStateFlow()

    /** ALTURA: null = da igual; "TALL" / "SHORT" = las que van bien a gente de esa altura ([BetaQuery]). */
    private val _height = MutableStateFlow<String?>(null)
    val height: StateFlow<String?> = _height.asStateFlow()

    /** Solo las que tienen vídeo, sea cual sea la altura elegida. */
    private val _withVideo = MutableStateFlow(false)
    val withVideo: StateFlow<Boolean> = _withVideo.asStateFlow()

    /** Con altura y sin pedir vídeo: contar solo los encadenes. */
    private val _sendsOnly = MutableStateFlow(false)
    val sendsOnly: StateFlow<Boolean> = _sendsOnly.asStateFlow()

    private val _grouped = MutableStateFlow(true)
    val grouped: StateFlow<Boolean> = _grouped.asStateFlow()

    private val _hits = MutableStateFlow<List<LineSearchHit>>(emptyList())

    /** Texto del buscador de la pestaña: filtra lo ya traído, sin volver al servidor. */
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Lo que se enseña: resultados del servidor que además casan con el texto. */
    val hits: StateFlow<List<LineSearchHit>> =
        combine(_hits, _query) { hits, q -> LineResults.matching(hits, q) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** La última búsqueda no llegó: no es lo mismo que «no hay ninguna». */
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    /** Los filtros de lo que hay en pantalla. */
    private var shown: LineExploreCriteria? = null

    private val _context = MutableStateFlow(ExploreContext())

    fun setTab(tab: ExploreTab) { _tab.value = tab; search() }
    fun tapGrade(g: String) = setGrades(_grades.value.tap(g, EXPLORE_GRADE_LADDER))
    private fun setGrades(span: GradeSpan) {
        _grades.value = span
        prefs.edit().putString("grade_min", span.from).putString("grade_max", span.to).apply()
        search()
    }
    fun toggleOrientation(o: String) { _orientations.update { if (o in it) it - o else it + o }; search() }
    /** «Más repetidos» cambia lo que se pide al servidor; los otros dos órdenes se resuelven aquí. */
    fun setSortBy(s: ExploreSortBy) { _sortBy.value = s; search() }
    fun setHeight(h: String?) { _height.value = h; search() }
    fun setWithVideo(on: Boolean) { _withVideo.value = on; search() }
    fun setSendsOnly(on: Boolean) { _sendsOnly.value = on; search() }
    fun clearOrientations() { _orientations.value = emptySet(); search() }
    fun setQuery(q: String) { _query.value = q }
    fun toggleGrouped() { _grouped.value = !_grouped.value }

    /**
     * Cambian los filtros comunes, la ubicación o las notas. Solo se vuelve a pedir al servidor si cambia algo de lo
     * que se le manda (las notas solo reordenan).
     */
    fun setContext(c: ExploreContext) {
        val old = _context.value
        _context.value = c
        if (old.copy(scoreBySchool = emptyMap()) != c.copy(scoreBySchool = emptyMap())) search()
    }

    /** Quita grado y orientación (sin salir de la pestaña): lo usa el «sin resultados» para empezar de cero. */
    fun clearCriteria() {
        _orientations.value = emptySet()
        setGrades(GradeSpan())
    }

    /** Botón BORRAR de la fila de filtros: además de grado y orientación, altura, vídeo y orden por defecto. */
    fun clearAll() {
        _height.value = null; _withVideo.value = false; _sendsOnly.value = false; _sortBy.value = ExploreSortBy.Distance
        clearCriteria()
    }

    private var job: Job? = null

    /** Resultado en vivo, sin botón «ver N vías»: espera ~300 ms al último cambio. */
    private fun search() {
        job?.cancel()
        if (_tab.value != ExploreTab.Blocks) { _hits.value = emptyList(); _loading.value = false; return }
        _loading.value = true
        job = viewModelScope.launch {
            delay(300)
            val c = _context.value
            val criteria = LineExploreCriteria(
                gradeMin = _grades.value.from, gradeMax = _grades.value.to,
                discipline = when (c.style) {
                    StyleFilter.Boulder -> "BOULDER"
                    StyleFilter.Via -> "ROUTE"
                    StyleFilter.All -> null
                },
                rockTypes = c.rockTypes.ifEmpty { null },
                schoolIds = null,
                orientations = _orientations.value.toList().ifEmpty { null },
                lat = c.lat, lon = c.lon,
                maxDistanceKm = c.maxDistanceKm,
                // «Mejores condiciones» no lo sabe el servidor (la nota del tiempo vive en la app): se pide por distancia
                // y se reordena en groups/sortedHits. «Más repetidos» SÍ lo ordena el servidor.
                sort = if (_sortBy.value == ExploreSortBy.MostRepeated) "MOST_REPEATED" else "DISTANCE",
                // Siempre: cada resultado enseña quién la ha hecho (por altura) y sus vídeos de beta.
                withRepetitions = true,
                beta = BetaQuery.code(_height.value, _withVideo.value, _sendsOnly.value)
            )
            // Una búsqueda cancelada por otra más nueva NO escribe nada (antes vaciaba la lista y apagaba el spinner de la nueva).
            try {
                _hits.value = exploreLines.all(criteria)
                shown = criteria
                _failed.value = false
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Lo de unos filtros anteriores no se deja puesto: parecería el resultado de los nuevos.
                if (criteria != shown) _hits.value = emptyList()
                _failed.value = true
            }
            _loading.value = false
        }
    }

    fun retry() = search()

    /** Las notas solo cuentan con «Mejor nota»; si no, manda el orden del servidor. */
    private fun scoresFor(sort: ExploreSortBy) = if (sort == ExploreSortBy.BestConditions) _context.value.scoreBySchool else null

    /** Agrupados por escuela en el orden del servidor (distancia), salvo «Mejores condiciones», que ordena por nota. */
    val groups: StateFlow<List<ExploreGroup>> =
        combine(hits, _sortBy, _context) { hits, sortBy, _ ->
            LineRows.bySchool(hits, scoresFor(sortBy))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Lista plana (sin agrupar) con el mismo criterio de orden. */
    val sortedHits: StateFlow<List<LineSearchHit>> =
        combine(hits, _sortBy, _context) { hits, sortBy, _ ->
            LineRows.sorted(hits, scoresFor(sortBy))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
