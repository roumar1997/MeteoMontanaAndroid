package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.data.saved.toSchool
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.domain.util.startingAt
import com.meteomontana.android.domain.model.OfflineException
import com.meteomontana.android.util.AppText
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.approach.GetApproachesUseCase
import com.meteomontana.android.domain.usecase.blocks.GetBlocksUseCase
import com.meteomontana.android.domain.usecase.favorites.GetMyFavoritesUseCase
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.usecase.notes.GetNotesUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolByIdUseCase
import com.meteomontana.android.util.toUserMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import com.meteomontana.android.R

/** Nada de la ficha se espera más que esto: pasado el plazo, lo guardado o un error con «Reintentar». */
private const val LOAD_LIMIT_MS = 15_000L
private const val BLOCKS_LIMIT_MS = 25_000L

/**
 * Un reintento corto ante un fallo puntual de red (móvil cambiando de celda,
 * wifi que acaba de conectar). Nada más.
 *
 * HISTORIA — importante para no volver a subir esto: llegó a haber DOS
 * reintentos con esperas de 400ms y 1200ms porque "los bloques salían vacíos
 * al entrar en frío y bien al reentrar" (2026-08-13/14). Se atribuyó a una
 * conexión TLS inicial lenta y se descartó el token. **Era el token**: el
 * cliente HTTP esperaba SIN LÍMITE a que Firebase lo diera, incluso en rutas
 * públicas que no lo necesitan (ver `TOKEN_WAIT_MS` en `ApiHttpClient`, y la
 * medida: el backend responde en ~0,5 s siempre). Arreglada la causa, esperar
 * 1,6 s extra solo servía para disimular errores de verdad.
 *
 * Reintenta DOS veces (400 ms y 1200 ms) ante un fallo de red.
 *
 * Solo para los BLOQUES. Son el contenido de la pantalla: si fallan, la
 * escuela sale sin una sola piedra, sin sectores y sin parkings — y encima
 * sin ningún aviso, porque el fallo se convertía en lista vacía. Álvaro lo
 * pilló otra vez el 2026-08-24 ("sale Cabo Negro y ni una piedra ni sector");
 * es preferible tardar 1,6 s más en el caso malo que enseñar una escuela
 * vacía que parece rota.
 */
private suspend fun <T> retryTwice(block: suspend () -> T): Result<T> {
    val first = runCatching { block() }
    if (first.isSuccess) return first
    delay(400)
    val second = runCatching { block() }
    if (second.isSuccess) return second
    delay(1_200)
    return runCatching { block() }
}

/**
 * Carga del detalle de escuela: llamadas paralelas al backend + fallback al
 * snapshot offline + caché del forecast. Extraído de SchoolDetailViewModel
 * (SRP): construir el Success/Error es una responsabilidad completa en sí
 * misma; el VM solo publica el estado y encadena las cargas posteriores
 * (stats mensuales, refresco del snapshot).
 */
class SchoolDetailLoader @Inject constructor(
    private val getSchoolById: GetSchoolByIdUseCase,
    private val getForecast: GetForecastUseCase,
    private val getNotes: GetNotesUseCase,
    private val getMyFavorites: GetMyFavoritesUseCase,
    private val getBlocks: GetBlocksUseCase,
    private val savedSchoolRepo: SavedSchoolRepository,
    private val getMountainBulletin: com.meteomontana.android.domain.usecase.weather.GetMountainBulletinUseCase,
    private val db: com.meteomontana.db.MeteoMontanaDb,
    private val blockRepo: com.meteomontana.android.domain.repository.BlockRepository,
    private val getApproaches: GetApproachesUseCase,
    private val networkMonitor: com.meteomontana.android.domain.port.NetworkMonitor,
    private val outbox: com.meteomontana.android.data.outbox.OutboxRepository
) {

    /**
     * PREVIEW instantánea desde disco (stale-while-revalidate): escuela del
     * catálogo cacheado + bloques cacheados + último forecast. Se pinta al
     * abrir SIN esperar a la red (el flujo diario→piedra abre la ficha ya);
     * la carga real de [load] la sustituye al llegar. null = nunca visitada.
     */
    suspend fun loadCachedPreview(schoolId: String): SchoolDetailUiState.Success? {
        val row = runCatching {
            db.schemaQueries.cachedSchoolById(schoolId).executeAsOneOrNull()
        }.getOrNull() ?: return null
        val blocks = runCatching { blockRepo.getCachedBlocks(schoolId) }.getOrNull()
        val cachedForecast = runCatching { savedSchoolRepo.loadCachedForecast(schoolId) }.getOrNull()?.stillValid()
        return SchoolDetailUiState.Success(
            school = row.toSchool(),
            forecast = cachedForecast?.first,
            forecastError = null,
            notes = emptyList(),
            isFavorite = false,
            blocks = blocks ?: emptyList(),
            // Sin spinner de stats en la preview: la carga real lo gestiona.
            monthlyLoading = false,
            forecastCachedAt = cachedForecast?.second
        )
    }
    /** [fromNetwork] distingue el Success online del snapshot offline: solo el
     *  online encadena stats mensuales y refresco del guardado. */
    data class LoadResult(val state: SchoolDetailUiState, val fromNetwork: Boolean)

    /** Las piedras sin conexión: la última copia entera del servidor (con comentarios, orientación y muros) y, si no la hay, lo guardado a mano. */
    private suspend fun offlineBlocks(schoolId: String): List<com.meteomontana.android.domain.model.Block>? =
        blockRepo.getCachedBlocks(schoolId) ?: runCatching {
            savedSchoolRepo.loadOffline(schoolId)?.let { s -> s.blocks.map { b -> savedSchoolRepo.toBlock(b, s.lines, s.faces) } }
        }.getOrNull()

    /** Una previsión de hace días, desde hoy; null si ya no le queda nada. */
    private fun Pair<com.meteomontana.android.domain.model.Forecast, Long>.stillValid() = first.startingAt(nowInSpain())?.let { it to second }

    /** Contando lo marcado o quitado sin conexión, que aún no sabe el servidor. */
    private suspend fun isFavorite(schoolId: String): Boolean = when {
        runCatching { schoolId in outbox.pendingFavoriteDeleteIds() }.getOrDefault(false) -> false
        runCatching { schoolId in outbox.pendingFavoriteIds() }.getOrDefault(false) -> true
        else -> runCatching { getMyFavorites().any { it.id == schoolId } }.getOrDefault(false)
    }

    suspend fun load(schoolId: String): LoadResult {
        // Si hay copia offline, no tiene sentido esperar el timeout COMPLETO de
        // red (hasta 30s, ver ApiHttpClient) antes de enseñarla: con cobertura
        // mala-pero-no-nula (3G débil, por ejemplo) eso deja el spinner fijo en
        // pantalla el tiempo suficiente para parecer colgado. Con copia guardada,
        // 8s de margen es de sobra para una red que sí responde; sin copia no hay
        // a qué volver, así que ahí se deja el timeout normal — Álvaro, 2026-08-29
        // ("se queda cargando" con la escuela ya descargada y 3G débil).
        //
        // Si el propio SO ya dice que NO hay red EN ABSOLUTO (isOnline=false,
        // Álvaro 2026-09-30: "cuando no tienes conexion, absolutamente nada,
        // tarda en entrar"), ni lo intentamos: esos 8s no descubren nada que
        // NetworkMonitor no supiera ya. Con red mala-pero-presente (isOnline=true
        // aunque falle) seguimos esperando el margen de 8s, que es el caso real
        // que arregló el timeout de arriba.
        val cachedSnapshot = runCatching { savedSchoolRepo.loadOffline(schoolId) }.getOrNull()
        val schoolFromNet = runCatching {
            if (cachedSnapshot != null && !networkMonitor.isOnline.value) {
                throw OfflineException()
            } else if (cachedSnapshot != null) {
                withTimeoutOrNull(8_000) { getSchoolById(schoolId) }
                    ?: error("Sin respuesta del servidor a tiempo")
            } else {
                withTimeoutOrNull(LOAD_LIMIT_MS) { getSchoolById(schoolId) } ?: error("Sin respuesta del servidor a tiempo")
            }
        }
        if (schoolFromNet.isFailure) {
            val snapshot = cachedSnapshot ?: runCatching { savedSchoolRepo.loadOffline(schoolId) }.getOrNull()
            if (snapshot != null) {
                val savedForecast = snapshot.forecast?.startingAt(nowInSpain())
                return LoadResult(
                    SchoolDetailUiState.Success(
                        school = School(
                            id = snapshot.school.id, name = snapshot.school.name,
                            location = null, region = snapshot.school.region,
                            style = null, rockType = snapshot.school.rockType,
                            lat = snapshot.school.lat, lon = snapshot.school.lon,
                            source = null
                        ),
                        forecast = savedForecast,
                        forecastError = if (savedForecast == null)
                            AppText.get(R.string.school_detail_loader_v4_sin_conexion_y_sin_snapshot) else null,
                        notes = emptyList(), notesFailed = true,
                        isFavorite = isFavorite(schoolId),
                        blocks = offlineBlocks(schoolId).orEmpty(),
                        isSavedOffline = true,
                        monthlyLoading = false,
                        offlineSnapshotAt = snapshot.forecastFetchedAt
                    ),
                    fromNetwork = false
                )
            }
        }
        val state = try {
            val school = schoolFromNet.getOrThrow()
            // Llamadas independientes en paralelo: en serie eran ~5 round-trips
            // al backend (~350 ms cada uno en remoto). runCatching dentro de
            // cada async evita que un fallo individual cancele al resto.
            coroutineScope {
                val forecastD = async { runCatching { withTimeoutOrNull(LOAD_LIMIT_MS) { getForecast(schoolId) } ?: error("Tiempo sin respuesta") } }
                val notesD = async { runCatching { withTimeoutOrNull(LOAD_LIMIT_MS) { getNotes(schoolId) } }.getOrNull() }
                val isFavD = async { isFavorite(schoolId) }
                // Si los bloques FALLAN, no se pasa por "lista vacía" sin más:
                // eso pinta la escuela como si no tuviera nada. Se reintenta y,
                // en última instancia, se tira del snapshot guardado en disco
                // (aunque sea viejo, es infinitamente mejor que una escuela en
                // blanco) — Álvaro, 2026-08-24.
                val blocksD = async {
                    // Sin red en absoluto: ni lo intentamos, directos al snapshot
                    // guardado — mismo criterio que la escuela arriba (Álvaro, 2026-09-30).
                    if (!networkMonitor.isOnline.value) {
                        offlineBlocks(schoolId)?.let { return@async it }
                    }
                    val res = withTimeoutOrNull(BLOCKS_LIMIT_MS) { retryTwice { getBlocks(schoolId) } } ?: Result.failure(OfflineException())
                    res.onSuccess {
                        android.util.Log.i("Cumbre", "getBlocks($schoolId) OK: ${it.size} bloques")
                    }
                    res.getOrElse { fallo ->
                        // Se REGISTRA el motivo: al convertir el fallo en lista
                        // vacía no quedaba ni rastro de por qué una escuela
                        // salía sin nada, y hubo que diagnosticarlo dos veces a
                        // ciegas (2026-08-13 y 2026-08-24).
                        android.util.Log.w(
                            "Cumbre",
                            "getBlocks($schoolId) falló tras 3 intentos: " +
                                "${fallo::class.simpleName}: ${fallo.message}", fallo
                        )
                        offlineBlocks(schoolId).orEmpty()
                    }
                }
                val isSavedD = async { runCatching { savedSchoolRepo.loadOffline(schoolId) != null }.getOrDefault(false) }
                // Aproximaciones (parking → sector): lectura, admin-gated en
                // la UI (docs/APPROACH_DESIGN.md §2.6/§10 — pendiente revisión legal).
                val approachesD = async { runCatching { withTimeoutOrNull(LOAD_LIMIT_MS) { getApproaches(schoolId) } }.getOrNull().orEmpty() }
                // Boletín EN PARALELO con el resto — si se insertara tarde,
                // recoloca la LazyColumn y Compose destruye el diálogo del
                // deep-link del diario (bug del 2026-07-03).
                val bulletinD = async { runCatching { withTimeoutOrNull(LOAD_LIMIT_MS) { getMountainBulletin(school.lat, school.lon) } }.getOrNull() }
                val forecastResult = forecastD.await()
                val notes = notesD.await()
                // Forecast fresco → a la caché. Si la red falló → último
                // forecast cacheado, marcando su antigüedad para que la UI
                // avise de que son datos viejos.
                var forecast = forecastResult.getOrNull()
                var forecastCachedAt: Long? = null
                if (forecast != null) {
                    runCatching { savedSchoolRepo.cacheForecast(schoolId, forecast) }
                } else {
                    runCatching { savedSchoolRepo.loadCachedForecast(schoolId) }.getOrNull()?.stillValid()?.let { (cached, at) ->
                        forecast = cached
                        forecastCachedAt = at
                    }
                }
                SchoolDetailUiState.Success(
                    school = school,
                    forecast = forecast,
                    forecastError = if (forecast == null)
                        forecastResult.exceptionOrNull()?.toUserMessage() else null,
                    notes = notes.orEmpty(), notesFailed = notes == null, isFavorite = isFavD.await(), blocks = blocksD.await(),
                    isSavedOffline = isSavedD.await(),
                    monthlyLoading = true,
                    forecastCachedAt = forecastCachedAt,
                    mountainBulletin = bulletinD.await(),
                    approaches = approachesD.await()
                )
            }
        } catch (t: Throwable) {
            SchoolDetailUiState.Error(t.toUserMessage())
        }
        return LoadResult(state, fromNetwork = true)
    }
}
