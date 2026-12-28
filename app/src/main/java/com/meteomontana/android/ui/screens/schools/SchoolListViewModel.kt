package com.meteomontana.android.ui.screens.schools
import com.meteomontana.android.util.toUserMessage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.favorites.GetMyFavoritesUseCase
import com.meteomontana.android.domain.usecase.notifications.GetMyNotificationsUseCase
import com.meteomontana.android.domain.model.RangeScore
import com.meteomontana.android.domain.usecase.schools.GetRangeScoresUseCase
import com.meteomontana.android.domain.usecase.schools.PickedDays
import com.meteomontana.android.domain.usecase.schools.SchoolFilterEngine
import com.meteomontana.android.domain.usecase.schools.GetSchoolCatalogUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import com.meteomontana.android.domain.util.Geo

@HiltViewModel
class SchoolListViewModel @Inject constructor(
    private val getSchoolCatalog: GetSchoolCatalogUseCase,
    private val getTodayScores: GetTodayScoresUseCase,
    private val getRangeScores: GetRangeScoresUseCase,
    private val getMyFavorites: GetMyFavoritesUseCase,
    private val addFavorite: com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase,
    private val removeFavorite: com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase,
    private val getMyNotifications: GetMyNotificationsUseCase,
    private val locationProvider: LocationProvider,
    private val savedSchoolRepo: com.meteomontana.android.data.saved.SavedSchoolRepository,
    private val cachedSchoolsRepo: com.meteomontana.android.data.saved.CachedSchoolsRepository,
    private val etagStore: com.meteomontana.android.data.local.CatalogEtagStore,
    private val chatInbox: com.meteomontana.android.domain.chat.ChatInbox,
    private val inboxActions: com.meteomontana.android.domain.usecase.notifications.InboxActions,
    private val chatMutes: com.meteomontana.android.domain.chat.ChatMutes,
    private val outbox: com.meteomontana.android.data.outbox.OutboxRepository,
    private val getPublicProfile: com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase,
    private val searchLines: com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    /** Foto elegida en "Enviar piedra", a la espera de que se abra su escuela. */
    val photoSeed: PhotoProposalSeed
) : ViewModel() {

    // Resultados del buscador GLOBAL de vías/bloques (el mismo campo de texto
    // busca escuelas en local y vías/bloques en el backend).
    private val _viaHits = MutableStateFlow<List<com.meteomontana.android.domain.model.LineSearchHit>>(emptyList())
    val viaHits: StateFlow<List<com.meteomontana.android.domain.model.LineSearchHit>> = _viaHits.asStateFlow()

    // Perfiles ya cacheados esta sesión (para no repetir la llamada en cada
    // emisión del observador de conversaciones). Ver warmChatProfiles().
    private val warmedProfileUids = mutableSetOf<String>()

    // Total de chats con mensajes sin leer → badge en el icono de mensajes del
    // header (como la campana de notificaciones).
    private val _chatUnread = MutableStateFlow(0L)
    val chatUnread: StateFlow<Long> = _chatUnread.asStateFlow()

    // Catálogo completo en memoria (stale-while-revalidate): se pinta desde la
    // caché SQLDelight al instante y se refresca desde red en segundo plano.
    // Los filtros (estilo, roca, distancia, texto) se aplican en local — misma
    // semántica que el backend (equalsIgnoreCase + haversine), pero sin red.
    private var allSchools: List<School> = emptyList()

    /**
     * Catálogo COMPLETO, sin los filtros de la pantalla.
     *
     * Lo usa "Aportar una piedra desde una foto": la escuela donde se hizo la
     * foto no tiene por qué estar entre las que el filtro deja ver. Con la lista
     * filtrada, una foto hecha en Valsaín acababa comparándose con Peña Pintada,
     * a 7 km — que es justo lo que vio Rodrigo.
     */
    fun catalogoCompleto(): List<School> = allSchools

    // Fallback Madrid si no hay permiso de ubicación; se sobreescribe al cargar.
    private var userLat: Double = 40.4168
    private var userLon: Double = -3.7038
    private val _userLocation = MutableStateFlow<UserLocation?>(null)
    val userLocation: StateFlow<UserLocation?> = _userLocation.asStateFlow()

    private val _filters = MutableStateFlow(SchoolFilters())
    val filters: StateFlow<SchoolFilters> = _filters.asStateFlow()

    /** El límite de distancia que de verdad se aplica: ninguno si dentro no hay escuelas. También vale para «Vías y bloques». */
    private val _reachKm = MutableStateFlow(_filters.value.maxDistanceKm)
    val reachKm: StateFlow<Double?> = _reachKm.asStateFlow()

    private val _uiState = MutableStateFlow<SchoolListUiState>(SchoolListUiState.Loading)
    val uiState: StateFlow<SchoolListUiState> = _uiState.asStateFlow()

    private val _unreadCount = MutableStateFlow(0L)
    val unreadCount: StateFlow<Long> = _unreadCount.asStateFlow()

    private val _scores = MutableStateFlow<Map<String, com.meteomontana.android.domain.model.SchoolScore>>(emptyMap())
    val scores: StateFlow<Map<String, com.meteomontana.android.domain.model.SchoolScore>> = _scores.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    // ── Selector de días (tramo) ──
    // Fechas elegidas (yyyy-MM-dd), con las reglas de [PickedDays].
    // Vacío = modo "hoy" (comportamiento de siempre con today-scores).
    private val _selectedDays = MutableStateFlow<Set<String>>(emptySet())
    val selectedDays: StateFlow<Set<String>> = _selectedDays.asStateFlow()

    private val _rangeScores = MutableStateFlow<Map<String, RangeScore>>(emptyMap())
    val rangeScores: StateFlow<Map<String, RangeScore>> = _rangeScores.asStateFlow()

    /** Los días elegidos, en orden. Vacío si no hay selección. */
    private fun targetDates(): List<String> = _selectedDays.value.sorted()

    /** Marca/desmarca un día (yyyy-MM-dd). Recalcula el tramo. */
    fun toggleDay(day: String) {
        pickDays(PickedDays.toggle(_selectedDays.value, day, LocalDate.now().toString()))
        load()
    }

    /** «Hoy»: quita los días elegidos. */
    fun clearDays() {
        pickDays(emptySet())
        load()
    }

    /** Con otros días, las notas de los de antes no valen. */
    private fun pickDays(days: Set<String>) {
        if (days == _selectedDays.value) return
        rangeJob?.cancel()
        _selectedDays.value = days
        _rangeScores.value = emptyMap()
    }

    /** true si el modo tramo está activo (hay días elegidos). */
    val rangeMode: Boolean get() = _selectedDays.value.isNotEmpty()

    /**
     * Filtros de la lista como de base (50 km, cualquier estilo y roca, todas las escuelas, por mejor nota). Lo usa el
     * botón BORRAR de la fila de filtros (que también limpia los de Vías/Bloques). Conserva lo escrito en el buscador.
     */
    fun clearAllFilters() {
        _filters.update { SchoolFilters(query = it.query) }
        load()
    }

    init {
        viewModelScope.launch {
            // 1) Pintar YA desde la caché local (si hay datos de una sesión anterior).
            allSchools = runCatching { cachedSchoolsRepo.load() }.getOrDefault(emptyList())
            if (allSchools.isNotEmpty()) load()

            // 2) Ubicación real (no bloquea: si no hay permiso, sigue con Madrid).
            runCatching { locationProvider.current() }.getOrNull()?.let { loc ->
                userLat = loc.lat
                userLon = loc.lon
                _userLocation.value = loc
                if (allSchools.isNotEmpty()) load()  // re-filtra distancias con la posición real
            }
            reconcileFavorites(fallback = emptySet())

            // 3) Refrescar el catálogo desde red y actualizar caché + pantalla.
            refreshFromNetwork()
            refreshUnread()
        }
        // Lo leído en la bandeja ya ha llegado al servidor: el número de la campana baja.
        viewModelScope.launch { inboxActions.changes().collect { refreshUnread() } }
        // Badge de chats sin leer: suma de unread de todas mis conversaciones.
        viewModelScope.launch {
            runCatching {
                chatInbox.conversations().collect { convs ->
                    _chatUnread.value = convs
                        .filterNot { com.meteomontana.android.domain.chat.ChatRows.isHidden(it) || chatMutes.isMuted(it.id) }
                        .sumOf { it.unreadCount }
                    warmChatProfiles(convs)
                }
            }
        }
    }

    /**
     * Pre-cachea (en disco) los perfiles de todos los participantes de mis
     * conversaciones, en segundo plano, con solo tener la app abierta online —
     * sin que entres a Chats. Así offline el chat ya muestra nombres/avatares
     * (estilo Instagram). Solo una vez por uid y sesión; getPublicProfile escribe
     * el caché y, al pintarse luego, Coil guarda el avatar en disco. Cachea
     * también mi propio uid (cubre "tu propia foto" offline).
     */
    private fun warmChatProfiles(convs: List<com.meteomontana.android.domain.port.ChatService.Conversation>) {
        val uids = convs.flatMap { it.participants }.distinct().filter { it !in warmedProfileUids }
        if (uids.isEmpty()) return
        uids.forEach { uid ->
            viewModelScope.launch {
                // Cachea el perfil (nombre/usuario) y PRE-DESCARGA el avatar al
                // disco de Coil, para que el chat se vea offline sin haber abierto
                // Chats. Solo marcamos el uid como "ya cacheado" si la llamada tuvo
                // éxito; si falla (p.ej. token aún no listo al arrancar) se reintenta
                // en la siguiente emisión del observador.
                val profile = runCatching { getPublicProfile(uid) }.getOrNull() ?: return@launch
                warmedProfileUids += uid
                val photo = profile.photoUrl
                if (!photo.isNullOrEmpty()) {
                    coil.Coil.imageLoader(appContext).enqueue(
                        coil.request.ImageRequest.Builder(appContext).data(photo).build()
                    )
                }
            }
        }
    }

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** Pull-to-refresh y botón REINTENTAR: recarga catálogo, scores y favoritos. */
    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching { getTodayScores.invalidate() }   // las notas guardadas (30 min) también
            _scores.value = emptyMap()   // fuerza scores frescos
            reconcileFavorites(fallback = _favoriteIds.value)
            refreshFromNetwork()
            refreshUnread()
            _isRefreshing.value = false
        }
    }

    /**
     * Baja el catálogo completo (sin filtros), lo cachea y re-emite la lista.
     * Manda el ETag guardado como If-None-Match: si el backend responde 304
     * (catálogo sin cambios), reusa la caché SQLDelight sin re-descargar.
     */
    private suspend fun refreshFromNetwork() {
        // Solo tiene sentido el condicional si hay caché que reusar en el 304.
        val etag = if (allSchools.isNotEmpty()) etagStore.get() else null
        runCatching {
            getSchoolCatalog(etag)
        }.onSuccess { catalog ->
            catalog.schools?.let { fresh ->
                allSchools = fresh
                runCatching { cachedSchoolsRepo.replaceAll(fresh) }
                etagStore.set(catalog.etag)
            }
            // Con 304 también re-emitimos: refresh() vació los scores y load()
            // dispara la recarga de los que falten.
            load()
        }.onFailure { t ->
            // Solo mostramos error si no teníamos nada que enseñar.
            if (allSchools.isEmpty()) _uiState.value = SchoolListUiState.Error(t.toUserMessage())
        }
    }

    /** Llamado tras conceder permiso de ubicación. Refresca con la nueva posición. */
    fun onLocationGranted() {
        viewModelScope.launch {
            locationProvider.current()?.let { loc ->
                userLat = loc.lat
                userLon = loc.lon
                _userLocation.value = loc
                load()
            }
        }
    }

    /**
     * Al volver a la app: los días elegidos que ya pasaron se quitan, las notas de hace rato no valen y las barras empiezan en la
     * hora de ahora. No vacía la lista.
     */
    fun refreshStaleScores() {
        pickDays(PickedDays.upcoming(_selectedDays.value, LocalDate.now().toString()))
        val shown = (_uiState.value as? SchoolListUiState.Success)?.schools?.map { it.id }.orEmpty()
        if (shown.isEmpty()) return
        val f = _filters.value
        val dates = targetDates()
        if (dates.isNotEmpty()) loadRangeScoresFor(shown, dates, force = true) { applySort(f) } else loadScoresFor(shown, force = true) { applySort(f) }
    }

    /** Al volver a verse la lista: la estrella puede haber cambiado en una ficha. */
    fun refreshFavorites() {
        viewModelScope.launch {
            reconcileFavorites(fallback = _favoriteIds.value)
            if (_filters.value.onlyFavorites) load()
        }
    }

    fun refreshUnread() {
        viewModelScope.launch {
            runCatching { getMyNotifications(limit = 1) }.onSuccess {
                _unreadCount.value = it.unreadCount
            }
        }
    }

    fun load() {
        val f = _filters.value
        viewModelScope.launch {
            _reachKm.value = SchoolFilterEngine.effectiveMaxDistanceKm(allSchools, userLat, userLon, f.maxDistanceKm)
            // «Guardadas» solo cambia de dónde se parte: el filtro, las notas y el orden son los de siempre.
            val base = if (!f.onlySavedOffline) allSchools else try {
                savedSchools()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = SchoolListUiState.Error(e.toUserMessage())
                return@launch
            }
            // Leerlas lleva un momento: si mientras tanto se ha cambiado el filtro, manda el nuevo.
            if (f != _filters.value) return@launch
            // Catálogo aún sin datos (primer arranque sin caché): spinner mientras
            // refreshFromNetwork() termina.
            if (allSchools.isEmpty() && !f.onlySavedOffline) {
                // Si ya falló, se queda el aviso con su «Reintentar»: nadie está bajando nada.
                if (_uiState.value !is SchoolListUiState.Error) _uiState.value = SchoolListUiState.Loading
                return@launch
            }
            // Filtrado 100% local sobre el catálogo en memoria — cero red.
            // Si hay BÚSQUEDA por texto, manda el nombre por encima de TODO: busca
            // en el catálogo completo ignorando distancia/estilo/roca/favoritos.
            // (Si escribes "Albarracín" debe salir aunque esté a 50 km y tengas
            // un radio menor; los filtros son para explorar, el texto para ir a lo
            // que sabes que existe.)
            val list = SchoolFilterEngine.filter(
                schools = base,
                query = f.query,
                styleApiValue = f.style.apiValue,
                rockTypes = f.rockTypes,
                // Las guardadas se ven todas, aunque estén lejos.
                maxDistanceKm = if (f.onlySavedOffline) null else _reachKm.value,
                onlyFavorites = f.onlyFavorites,
                favoriteIds = _favoriteIds.value,
                userLat = userLat, userLon = userLon
            )

            // Cargar scores en background para todas las visibles (lotes).
            // Modo tramo (días elegidos) → range-scores; si no, today-scores.
            val ids = list.map { it.id }
            val dates = targetDates()
            if (dates.isNotEmpty()) {
                loadRangeScoresFor(ids, dates) { applySort(f) }
            } else {
                loadScoresFor(ids) { applySort(f) }
            }

            _uiState.value = SchoolListUiState.Success(applySortInternal(list, f, _scores.value))
        }
    }

    /** Las guardadas para usar sin conexión: con los datos del catálogo o, si no ha llegado, con los de su copia. */
    private suspend fun savedSchools(): List<School> = savedSchoolRepo.observeSaved().first().map { row ->
        allSchools.firstOrNull { it.id == row.id } ?: School(
            id = row.id, name = row.name, location = null, region = row.region, style = null, rockType = row.rockType,
            lat = row.lat, lon = row.lon, source = null
        )
    }

    /** Reordena el estado actual sin volver a llamar al backend. */
    private fun applySort(f: SchoolFilters) {
        val cur = _uiState.value as? SchoolListUiState.Success ?: return
        _uiState.value = SchoolListUiState.Success(applySortInternal(cur.schools, f, _scores.value))
    }

    private fun applySortInternal(
        list: List<School>,
        f: SchoolFilters,
        scores: Map<String, com.meteomontana.android.domain.model.SchoolScore>
    ): List<School> = when (f.sortBy) {
        SortBy.Distance -> SchoolFilterEngine.sortByDistance(list, userLat, userLon)
        SortBy.Score -> SchoolFilterEngine.sortByScore(list, userLat, userLon) { id ->
            if (rangeMode) _rangeScores.value[id]?.combinedScore ?: -1
            else scores[id]?.todayScore ?: -1
        }
    }

    private var rangeJob: kotlinx.coroutines.Job? = null

    /** Carga los scores del tramo por lotes (≤60 ids/call). Van llegando y la
     *  lista se reordena progresivamente, igual que today-scores. */
    private fun loadRangeScoresFor(ids: List<String>, dates: List<String>, force: Boolean = false, onDone: () -> Unit = {}) {
        rangeJob?.cancel()
        val missing = if (force) ids else ids.filter { it !in _rangeScores.value }
        if (missing.isEmpty()) { onDone(); return }
        rangeJob = viewModelScope.launch {
            missing.chunked(60).forEach { batch ->
                runCatching { getRangeScores(batch, dates) }.onSuccess { results ->
                    // Una respuesta de los días de antes no se mezcla con los de ahora.
                    if (!isActive || dates != targetDates()) return@launch
                    // La que no viene se queda sin nota: no tiene previsión de esos días.
                    _rangeScores.update { it - batch.toSet() + results.associateBy { r -> r.id } }
                    onDone()
                }
            }
        }
    }

    private fun loadScoresFor(ids: List<String>, force: Boolean = false, onDone: () -> Unit = {}) {
        // Solo pedimos los que aún no tenemos: teclear en el buscador re-llama
        // a load() y sin esto cada letra disparaba una llamada de red + un
        // re-sort que hacía saltar la lista.
        val missing = if (force) ids else ids.filter { it !in _scores.value }
        if (missing.isEmpty()) { onDone(); return }
        viewModelScope.launch {
            // El backend acepta máximo 50 ids por petición → lotes EN PARALELO, y UNA sola
            // actualización (y un solo reorden/repintado del mapa) cuando han llegado todos.
            val fetched = kotlinx.coroutines.coroutineScope {
                missing.chunked(50).map { batch ->
                    async { runCatching { getTodayScores(batch) }.getOrDefault(emptyList()) }
                }.awaitAll().flatten()
            }
            if (fetched.isNotEmpty()) {
                _scores.update { it + fetched.associateBy { r -> r.id } }
                onDone()
            }
            // Offline (o ids que la red no devolvió): rellenar con el forecast
            // cacheado de cada escuela visitada/guardada, para que la lista pinte
            // el score guardado en vez de "—". El detalle ya lo mostraba.
            val stillMissing = ids.filter { it !in _scores.value }
            if (stillMissing.isNotEmpty()) {
                val fromCache = stillMissing.mapNotNull { id -> cachedScore(id)?.let { id to it } }
                if (fromCache.isNotEmpty()) {
                    _scores.update { it + fromCache.toMap() }
                    onDone()
                }
            }
        }
    }

    /** Construye un SchoolScore desde el forecast cacheado (offline), o null. */
    private suspend fun cachedScore(id: String): com.meteomontana.android.domain.model.SchoolScore? {
        val forecast = runCatching { savedSchoolRepo.loadCachedForecast(id)?.first }.getOrNull() ?: return null
        return com.meteomontana.android.domain.model.SchoolScore.fromSaved(id, forecast)
    }

    /** Distancia entre el usuario y una escuela en km (Haversine). */
    fun distanceTo(schoolLat: Double, schoolLon: Double): Double =
        Geo.haversineKm(userLat, userLon, schoolLat, schoolLon)

    // filterQuery / filtro / orden viven ahora en SchoolFilterEngine (shared,
    // testeado por SchoolFilterEngineTest).

    fun setStyle(style: StyleFilter)        { _filters.update { it.copy(style = style) }; load() }
    fun setDistance(km: Double?)            { _filters.update { it.copy(maxDistanceKm = km) }; load() }
    fun toggleRock(rock: String) {
        _filters.update {
            val newList = if (rock in it.rockTypes) it.rockTypes - rock else it.rockTypes + rock
            it.copy(rockTypes = newList)
        }
        load()
    }
    /** Chip "Todas" de tipo de roca: limpia la selección. */
    fun clearRocks() { _filters.update { it.copy(rockTypes = emptyList()) }; load() }
    /**
     * Marca/desmarca favorita desde la lista. Optimista: pinta ya. Si la red
     * falla (offline), NO revierte: encola la acción en el outbox para
     * sincronizarla al recuperar conexión (marcar+desmarcar offline se anulan).
     */
    fun toggleFavorite(schoolId: String) {
        val wasFavorite = schoolId in _favoriteIds.value
        val nowFavorite = !wasFavorite
        _favoriteIds.update { if (wasFavorite) it - schoolId else it + schoolId }
        viewModelScope.launch {
            runCatching {
                if (wasFavorite) removeFavorite(schoolId) else addFavorite(schoolId)
            }.onFailure {
                // Sin red: mantener el estado optimista y encolar para más tarde.
                runCatching { outbox.enqueueFavorite(schoolId, nowFavorite) }
            }
            // Si el filtro "solo favoritas" está activo, la lista visible cambia.
            if (_filters.value.onlyFavorites) load()
        }
    }

    /**
     * Recarga las favoritas del servidor y las reconcilia con el outbox: suma
     * las marcadas offline (FAVORITE pendiente) y resta las desmarcadas offline
     * (FAVORITE_DELETE pendiente). Si el servidor no responde (offline), parte de
     * [fallback] para no perder el estado en pantalla.
     */
    private suspend fun reconcileFavorites(fallback: Set<String>) {
        val server = runCatching { getMyFavorites().map { it.id }.toSet() }.getOrNull()
        val base = server ?: fallback
        val pendingAdd = runCatching { outbox.pendingFavoriteIds() }.getOrDefault(emptySet())
        val pendingDel = runCatching { outbox.pendingFavoriteDeleteIds() }.getOrDefault(emptySet())
        _favoriteIds.value = (base + pendingAdd) - pendingDel
    }

    fun setOnlyFavorites(v: Boolean) {
        viewModelScope.launch {
            if (v) reconcileFavorites(fallback = _favoriteIds.value)
            _filters.update { it.copy(onlyFavorites = v, onlySavedOffline = it.onlySavedOffline && !v) }
            load()
        }
    }
    fun setSort(s: SortBy)                  { _filters.update { it.copy(sortBy = s) }; load() }
    private var queryJob: kotlinx.coroutines.Job? = null
    fun setQuery(q: String) {
        // Debounce 200ms para evitar el efecto "terremoto" al teclear: la lista
        // ya no recarga en cada pulsación. Sí actualiza el filtro inmediato para
        // que la TextField siga responsiva.
        _filters.update { it.copy(query = q) }
        dispatchSearch()
    }

    private fun dispatchSearch() {
        queryJob?.cancel()
        queryJob = viewModelScope.launch {
            kotlinx.coroutines.delay(200)
            load()
            // Búsqueda global de vías/bloques EN PARALELO a las escuelas (un solo
            // buscador con dos secciones, estilo Spotlight; 300 ms más: red).
            val q = _filters.value.query.trim()
            if (q.length >= 2) {
                kotlinx.coroutines.delay(300)
                _viaHits.value = runCatching { searchLines(q) }.getOrDefault(emptyList())
            } else {
                _viaHits.value = emptyList()
            }
        }
    }
    fun setOnlySavedOffline(v: Boolean)     { _filters.update { it.copy(onlySavedOffline = v, onlyFavorites = it.onlyFavorites && !v) }; load() }

    // ── Selección para comparar (long-press en las cards, máx 3) ──
    private val _compareSelection = MutableStateFlow<Set<String>>(emptySet())
    val compareSelection: StateFlow<Set<String>> = _compareSelection.asStateFlow()

    fun toggleCompare(schoolId: String) {
        _compareSelection.update {
            when {
                schoolId in it -> it - schoolId
                it.size >= 3   -> it          // máximo 3
                else           -> it + schoolId
            }
        }
    }

    fun clearCompare() { _compareSelection.value = emptySet() }

    /** Botón "QUITAR FILTROS" del estado vacío: vuelve a los filtros por defecto sin límite de distancia. */
    fun clearFilters() {
        _filters.value = SchoolFilters(maxDistanceKm = null)
        load()
    }
}
