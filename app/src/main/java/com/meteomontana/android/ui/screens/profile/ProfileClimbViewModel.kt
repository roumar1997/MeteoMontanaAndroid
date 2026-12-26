package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.domain.model.gym.GymOrder
import com.meteomontana.android.domain.usecase.gym.GetGymFavoritesUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymBreakdown
import com.meteomontana.android.domain.model.gym.GymSummary
import com.meteomontana.android.domain.model.gym.HomeGym
import com.meteomontana.android.domain.usecase.gym.MyGymPreferences
import com.meteomontana.android.domain.usecase.gym.GetCachedGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymStatsUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymSummaryUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyJournalUseCase
import com.meteomontana.android.domain.usecase.journal.GetUserJournalUseCase
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileClimbState(
    val summary: GymSummary = GymSummary(),
    /** Días distintos en roca (diario); null mientras no se sabe. */
    val rockDays: Int? = null,
    val homeGym: HomeGym? = null,
    /** Orden de las categorias de Ascensiones («BOARDS,BLOCKS,ROUTES»): el mio (movil + servidor) o el que eligio la otra persona. */
    val ascentOrder: String? = null,
    /** Orden de rocodromos (ids «5,3,9»): el mio (movil + servidor) o el de la otra persona; ya aplicado a [summary].byGym. */
    val gymOrder: String? = null,
    /** Mis rocodromos favoritos: van primero mientras no se haya ordenado a mano. */
    val favorites: Set<Long> = emptySet(),
    val streakWeeks: Int = 0,
    /** Grado máximo en roca y nº de escuelas del diario (para la línea «Roca» de Estadísticas). */
    val rockMax: String? = null,
    val schools: Int = 0,
    /** Roca del diario: bloques y vías hechos y el grado máximo de cada modalidad (mitad «Roca» de la tarjeta). */
    val rockBoulders: Int = 0,
    val rockRoutes: Int = 0,
    val rockMaxBoulder: String? = null,
    val rockMaxRoute: String? = null,
    /** false = aún no ha llegado, o sin red y sin copia guardada del resumen de rocódromo: la pantalla enseña «—», nunca un 0 falso. */
    val summaryKnown: Boolean = false,
    /** Color (hex) de cada presa que se apunta por color, según las escalas de los rocódromos conocidos. */
    val colors: Map<String, String> = emptyMap()
) {
    /** Días escalando en total: roca + sesiones de rocódromo (un día en cada sitio cuenta aparte). */
    val totalDays: Int get() = (rockDays ?: 0) + summary.sessions
}

/**
 * Lo del rocódromo en el perfil, propio o de otra persona. Propio: primero lo que hay en el móvil y luego el resumen del
 * servidor (que tiene todo el historial). Ajeno: el del servidor (la privacidad la pone él). La lógica de cálculo vive en
 * `shared` ([GymBreakdown]).
 */
@HiltViewModel
class ProfileClimbViewModel @Inject constructor(
    private val getSummary: GetGymSummaryUseCase,
    private val getCachedGyms: GetCachedGymsUseCase,
    private val getStats: GetGymStatsUseCase,
    private val getMyJournal: GetMyJournalUseCase,
    private val getUserJournal: GetUserJournalUseCase,
    private val getMyStats: com.meteomontana.android.domain.usecase.journal.GetMyJournalStatsUseCase,
    private val getUserStats: com.meteomontana.android.domain.usecase.journal.GetUserStatsUseCase,
    private val prefs: MyGymPreferences,
    private val getFavorites: GetGymFavoritesUseCase,
    /** Copia local de las stats del diario: sin conexión el perfil enseña lo último que se vio, no ceros. */
    private val profileCache: com.meteomontana.android.data.local.ProfileCache
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileClimbState())
    val state: StateFlow<ProfileClimbState> = _state

    /** De quién es lo que hay en [state]. */
    private var shown: String? = null

    /** [uid] null = el perfil propio ([myUid] es mi uid para pedir el resumen al servidor). */
    fun load(uid: String?, myUid: String?): Job {
        val own = uid == null || uid == myUid
        val gyms = getCachedGyms().associateBy { it.id }
        val person = if (own) myUid else uid
        // De otra persona no vale ni lo que se veía ni que ya se supiera.
        if (person != shown) { shown = person; _state.value = ProfileClimbState() }
        val copy = if (own) myCopy(myUid) else null
        if (own) _state.update { build(if (myUid != null) getSummary.offline(myUid) { gyms[it]?.name } else getSummary.local { gyms[it]?.name }, it.rockDays, gyms, own = true, it.favorites).copy(rockMax = it.rockMax, schools = it.schools, rockBoulders = it.rockBoulders, rockRoutes = it.rockRoutes, rockMaxBoulder = it.rockMaxBoulder, rockMaxRoute = it.rockMaxRoute, summaryKnown = it.summaryKnown || myUid?.let(getSummary::hasOfflineCopy) == true || it.summary.sessions > 0) }
        return viewModelScope.launch {
            val favs = runCatching { getFavorites.execute() }.getOrDefault(_state.value.favorites)
            val rock = async { runCatching { if (own) getMyJournal() else getUserJournal(uid!!) }.getOrNull()?.let { JournalStatsCalculator.rockDays(it) } }
            val jstats = async { runCatching { if (own) getMyStats() else getUserStats(uid!!) }.getOrNull() }
            if (own) runCatching { getSummary.refresh() }
            val target = if (own) myUid else uid
            val remote = target?.let { runCatching { getSummary.remote(it) }.getOrNull() }
            val summary = remote?.let { r -> r.copy(byGym = r.byGym.map { g -> g.copy(name = g.name ?: gyms[g.gymId]?.name) }) }
                ?: if (own && target != null) getSummary.offline(target) { gyms[it]?.name } else if (own) getSummary.local { gyms[it]?.name } else GymSummary()
            if (own && remote != null) prefs.sync(remote)
            // Sin conexión las llamadas fallan: lo propio cae a la última copia guardada (antes salían ceros).
            val js = jstats.await() ?: copy?.stats
            val rockDays = rock.await()?.also { if (own) runCatching { profileCache.saveRockDays(it) } }
                ?: copy?.let { runCatching { profileCache.loadRockDays() }.getOrNull() }
            // Perfil ajeno sin respuesta del servidor: no se pinta «0 sesiones» como si fuera real ni se pisa lo que ya había.
            if (!own && remote == null) return@launch
            val known = remote != null || summary.sessions > 0 || (target != null && getSummary.hasOfflineCopy(target))
            _state.update { build(summary, rockDays ?: it.rockDays, gyms, own, favs).copy(
                summaryKnown = known,
                rockMax = js?.maxGrade ?: it.rockMax, schools = js?.schoolCount ?: it.schools, rockBoulders = js?.boulderCount ?: it.rockBoulders,
                rockRoutes = js?.routeCount ?: it.rockRoutes, rockMaxBoulder = js?.maxBoulderGrade ?: it.rockMaxBoulder, rockMaxRoute = js?.maxRouteGrade ?: it.rockMaxRoute
            ) }
        }
    }

    /** La última copia de mi perfil, si es de esta cuenta. */
    private fun myCopy(myUid: String?) = runCatching { profileCache.load() }.getOrNull()?.takeIf { it.profile.uid == myUid }

    /** Color (hex) de la escala de cualquier rocódromo conocido con ese nombre de color. */
    fun colorHex(key: String): String? =
        getCachedGyms().firstNotNullOfOrNull { it.scale?.takeIf { s -> s.isColors }?.levelNamed(key)?.hex }

    /** Color (hex) de un nivel de la escala de ESE rocódromo; si no se conoce su escala, el de cualquier rocódromo con ese nombre. */
    fun colorHexFor(gymId: Long, key: String): String? =
        gym(gymId)?.scale?.takeIf { it.isColors }?.levelNamed(key)?.hex ?: colorHex(key)

    /** Guarda mi orden de categorias: se ve ya, queda en el movil y se sube al servidor (si no hay red, se sube mas tarde). */
    fun setAscentOrder(order: String) {
        _state.update { it.copy(ascentOrder = order) }
        viewModelScope.launch { prefs.saveAscentOrder(order) }
    }

    /** Guarda mi orden de rocodromos (ids completos, en el orden elegido): se ve ya, queda en el movil y se sube. */
    fun setGymOrder(ids: List<Long>) {
        val order = GymOrder.serialize(ids)
        _state.update { it.copy(gymOrder = order, summary = it.summary.copy(byGym = GymOrder.sort(it.summary.byGym, ids, it.favorites))) }
        viewModelScope.launch { prefs.saveGymOrder(order) }
    }

    fun gym(id: Long): Gym? = getCachedGyms().firstOrNull { it.id == id }

    private fun build(summary: GymSummary, rockDays: Int?, gyms: Map<Long, Gym>, own: Boolean, favorites: Set<Long>): ProfileClimbState {
        val colorHex = { key: String -> gyms.values.firstNotNullOfOrNull { it.scale?.takeIf { s -> s.isColors }?.levelNamed(key)?.hex } }
        val gymOrder = if (own) prefs.gymOrder() ?: summary.gymOrder else summary.gymOrder
        val sorted = summary.copy(byGym = GymOrder.sort(summary.byGym, GymOrder.parse(gymOrder), favorites))
        return ProfileClimbState(
            summary = sorted,
            colors = GymBreakdown.byColor(summary.items).mapNotNull { a -> colorHex(a.key)?.let { a.key to it } }.toMap(),
            gymOrder = gymOrder, favorites = favorites, rockDays = rockDays,
            homeGym = summary.homeGym ?: if (own) prefs.homeGymId()?.let { gyms[it] }?.let { HomeGym(it.id, it.name, it.city) } else null,
            ascentOrder = if (own) prefs.ascentOrder() ?: summary.ascentOrder else summary.ascentOrder,
            streakWeeks = if (own) getStats.cached().streakWeeks else 0
        )
    }
}
