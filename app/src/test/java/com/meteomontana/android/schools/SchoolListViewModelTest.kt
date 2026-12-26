package com.meteomontana.android.schools

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.util.toUserMessage
import app.cash.turbine.test
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.data.saved.CachedSchoolsRepository
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.model.FavoriteSchool
import com.meteomontana.android.domain.model.Inbox
import com.meteomontana.android.domain.model.RangeDayScore
import com.meteomontana.android.domain.model.RangeScore
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.usecase.favorites.GetMyFavoritesUseCase
import com.meteomontana.android.domain.usecase.notifications.GetMyNotificationsUseCase
import com.meteomontana.android.domain.model.SchoolCatalog
import com.meteomontana.android.domain.usecase.schools.GetSchoolCatalogUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import com.meteomontana.android.domain.usecase.schools.GetRangeScoresUseCase
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.ui.screens.schools.SchoolListUiState
import com.meteomontana.android.ui.screens.schools.SchoolListViewModel
import com.meteomontana.android.ui.screens.schools.SortBy
import com.meteomontana.android.ui.screens.schools.StyleFilter
import com.meteomontana.android.domain.chat.BlockedPeople
import com.meteomontana.android.domain.chat.ChatInbox
import com.meteomontana.android.domain.usecase.notifications.InboxActions
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SchoolListViewModelTest {
    init { EsTextSource.install() }


    private val testDispatcher = StandardTestDispatcher()

    private lateinit var getSchoolCatalog: GetSchoolCatalogUseCase
    private lateinit var etagStore: com.meteomontana.android.data.local.CatalogEtagStore
    private lateinit var getTodayScores: GetTodayScoresUseCase
    private lateinit var getRangeScores: GetRangeScoresUseCase
    private lateinit var getMyFavorites: GetMyFavoritesUseCase
    private lateinit var addFavorite: com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase
    private lateinit var removeFavorite: com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase
    private lateinit var getMyNotifications: GetMyNotificationsUseCase
    private lateinit var location: LocationProvider
    private lateinit var savedRepo: SavedSchoolRepository
    private lateinit var cachedRepo: CachedSchoolsRepository
    private lateinit var chatService: ChatService

    // A está a ~190 km de Madrid (queda fuera del radio por defecto de 50 km).
    private val schoolA = School(
        id = "A", name = "Albarracín", location = "Teruel", region = "Aragón",
        style = "Bloque", rockType = "Arenisca", lat = 40.408, lon = -1.444, source = null
    )
    // B está a ~40 km de Madrid (dentro del radio por defecto).
    private val schoolB = School(
        id = "B", name = "Pedriza", location = "Madrid", region = "Madrid",
        style = "Vía", rockType = "Granito", lat = 40.768, lon = -3.852, source = null
    )

    @Before fun setUp() {
        Dispatchers.setMain(testDispatcher)
        getSchoolCatalog = mockk()
        etagStore = mockk(relaxed = true)
        getTodayScores = mockk()
        getRangeScores = mockk(relaxed = true)
        chatService = mockk(relaxed = true)
        every { chatService.observeMyConversations() } returns emptyFlow()
        getMyFavorites = mockk()
        addFavorite = mockk(relaxed = true)
        removeFavorite = mockk(relaxed = true)
        getMyNotifications = mockk()
        location = mockk()
        savedRepo = mockk(relaxed = true)
        cachedRepo = mockk()
        coEvery { location.current() } returns null
        coEvery { getMyFavorites() } returns emptyList()
        coEvery { getMyNotifications(any()) } returns Inbox(unreadCount = 0, items = emptyList())
        coEvery { getTodayScores(any()) } returns emptyList()
        coEvery { cachedRepo.load() } returns emptyList()
        coJustRun { cachedRepo.replaceAll(any()) }
        coEvery { etagStore.get() } returns null
        coEvery {
            getSchoolCatalog(any())
        } returns SchoolCatalog(schools = listOf(schoolA, schoolB), etag = "abc123")
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    private val outbox: com.meteomontana.android.data.outbox.OutboxRepository = mockk(relaxed = true)
    private val getPublicProfile: com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase = mockk(relaxed = true)
    private val appContext: android.content.Context = mockk(relaxed = true)
    private val searchLines: com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase = mockk(relaxed = true)

    private val inboxActions = InboxActions(mockk(relaxed = true), kotlinx.coroutines.CoroutineScope(testDispatcher))

    private fun newVm() = SchoolListViewModel(
        getSchoolCatalog, getTodayScores, getRangeScores, getMyFavorites, addFavorite, removeFavorite,
        getMyNotifications, location, savedRepo, cachedRepo, etagStore, ChatInbox(chatService, BlockedPeople(mockk { every { getString(any()) } returns null }, mockk(relaxed = true), { 0 }) { null }), inboxActions,
        mockk(relaxed = true), outbox, getPublicProfile,
        searchLines, appContext, com.meteomontana.android.ui.screens.schools.PhotoProposalSeed(io.mockk.mockk(relaxed = true))
    )

    @Test fun `al quedar leidos los avisos baja el numero de la campana`() = runTest {
        coEvery { getMyNotifications(any()) } returns Inbox(unreadCount = 3, items = emptyList())
        val vm = newVm(); advanceUntilIdle()
        assertEquals(3L, vm.unreadCount.value)
        coEvery { getMyNotifications(any()) } returns Inbox(unreadCount = 0, items = emptyList())
        inboxActions.readAll(); advanceUntilIdle()
        assertEquals(0L, vm.unreadCount.value)
    }

    @Test fun `init baja el catalogo completo sin filtros y filtra en local`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("estado debe ser Success, era $state", state is SchoolListUiState.Success)
        // Con el radio por defecto de 50 km desde Madrid solo entra Pedriza.
        assertEquals(listOf("B"), (state as SchoolListUiState.Success).schools.map { it.id })
        // La red se pide UNA vez; sin caché previa no se manda ETag.
        coVerify(exactly = 1) { getSchoolCatalog(null) }
        // Y el catálogo fresco se persiste en la caché local.
        coVerify { cachedRepo.replaceAll(listOf(schoolA, schoolB)) }
    }

    @Test fun `con cache previa pinta datos aunque la red falle`() = runTest {
        coEvery { cachedRepo.load() } returns listOf(schoolB)
        coEvery { getSchoolCatalog(any()) } throws RuntimeException("sin red")
        val vm = newVm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("debe ser Success con datos de cache, era $state", state is SchoolListUiState.Success)
        assertEquals(listOf("B"), (state as SchoolListUiState.Success).schools.map { it.id })
    }

    @Test fun `fallback a Madrid si LocationProvider devuelve null`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        assertNull(vm.userLocation.value)
        val dPedriza = vm.distanceTo(40.768, -3.852)
        assertTrue("distance to Pedriza esperada >30 km, fue $dPedriza", dPedriza in 30.0..50.0)
    }

    @Test fun `onLocationGranted actualiza userLocation y refiltra sin red`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        // Usuario en Teruel: ahora la cercana es Albarracín, no Pedriza.
        coEvery { location.current() } returns UserLocation(40.40, -1.40)
        vm.onLocationGranted()
        advanceUntilIdle()

        assertEquals(UserLocation(40.40, -1.40), vm.userLocation.value)
        val schools = (vm.uiState.value as SchoolListUiState.Success).schools
        assertEquals(listOf("A"), schools.map { it.id })
        // El refiltrado es local: la red sigue habiéndose llamado solo una vez.
        coVerify(exactly = 1) { getSchoolCatalog(any()) }
    }

    @Test fun `setStyle Via filtra en local por estilo`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        vm.setDistance(null)   // sin límite para ver ambas
        vm.setStyle(StyleFilter.Via)
        advanceUntilIdle()

        assertEquals(StyleFilter.Via, vm.filters.value.style)
        val schools = (vm.uiState.value as SchoolListUiState.Success).schools
        assertEquals(listOf("B"), schools.map { it.id })
    }

    @Test fun `setDistance null muestra todas sin llamar a red`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        vm.setDistance(null)
        advanceUntilIdle()

        assertNull(vm.filters.value.maxDistanceKm)
        val schools = (vm.uiState.value as SchoolListUiState.Success).schools
        assertEquals(2, schools.size)
        coVerify(exactly = 1) { getSchoolCatalog(any()) }
    }

    @Test fun `toggleRock anyade y vuelve a togglear lo quita`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        vm.toggleRock("Granito")
        advanceUntilIdle()
        assertEquals(listOf("Granito"), vm.filters.value.rockTypes)

        vm.toggleRock("Granito")
        advanceUntilIdle()
        assertTrue(vm.filters.value.rockTypes.isEmpty())
    }

    @Test fun `setQuery filtra la lista por nombre o ubicacion`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        vm.setQuery("pedriza")
        advanceUntilIdle()

        val state = vm.uiState.value as SchoolListUiState.Success
        assertEquals(1, state.schools.size)
        assertEquals("B", state.schools.first().id)
    }

    @Test fun `tras llegar scores el sort por Score reordena`() = runTest {
        coEvery { getTodayScores(any()) } returns listOf(
            SchoolScore(id = "A", todayScore = 30, hourlyScores = emptyList(), dryRock = true),
            SchoolScore(id = "B", todayScore = 90, hourlyScores = emptyList(), dryRock = true)
        )
        val vm = newVm()
        advanceUntilIdle()

        vm.setDistance(null)   // sin límite para ver ambas
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state is SchoolListUiState.Success)
        val schools = (state as SchoolListUiState.Success).schools
        assertEquals("B", schools[0].id)
        assertEquals("A", schools[1].id)
        assertEquals(SortBy.Score, vm.filters.value.sortBy)
    }

    @Test fun `setSort Distance ordena por distancia desde el usuario`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        vm.setDistance(null)
        vm.setSort(SortBy.Distance)
        advanceUntilIdle()

        val schools = (vm.uiState.value as SchoolListUiState.Success).schools
        assertEquals("B", schools[0].id)
        assertEquals("A", schools[1].id)
    }

    @Test fun `setOnlyFavorites true filtra por ids favoritos`() = runTest {
        coEvery { getMyFavorites() } returns listOf(
            FavoriteSchool(id = "A", name = "Albarracín", region = null, rockType = null, isFavorite = true)
        )
        val vm = newVm()
        advanceUntilIdle()

        vm.setDistance(null)   // A está a >50 km del fallback Madrid
        vm.setOnlyFavorites(true)
        advanceUntilIdle()

        val schools = (vm.uiState.value as SchoolListUiState.Success).schools
        assertEquals(1, schools.size)
        assertEquals("A", schools.first().id)
    }

    @Test fun `304 reusa la cache local sin reemplazarla`() = runTest {
        coEvery { cachedRepo.load() } returns listOf(schoolB)
        coEvery { etagStore.get() } returns "abc123"
        coEvery { getSchoolCatalog("abc123") } returns SchoolCatalog(schools = null, etag = "abc123")
        val vm = newVm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("debe ser Success desde cache, era $state", state is SchoolListUiState.Success)
        assertEquals(listOf("B"), (state as SchoolListUiState.Success).schools.map { it.id })
        // Se mandó el ETag guardado y, al responder 304, la caché no se pisa.
        coVerify(exactly = 1) { getSchoolCatalog("abc123") }
        coVerify(exactly = 0) { cachedRepo.replaceAll(any()) }
    }

    @Test fun `error de red sin cache produce estado Error con mensaje`() = runTest {
        coEvery { getSchoolCatalog(any()) } throws RuntimeException("boom")
        val vm = newVm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("debe ser Error, fue $state", state is SchoolListUiState.Error)
        assertEquals(RuntimeException("boom").toUserMessage(), (state as SchoolListUiState.Error).message)
    }

    @Test fun `tocar un filtro tras el error no deja la pantalla cargando para siempre`() = runTest {
        coEvery { getSchoolCatalog(any()) } throws RuntimeException("boom")
        val vm = newVm()
        advanceUntilIdle()
        vm.setSort(SortBy.Distance)
        advanceUntilIdle()
        assertTrue(vm.uiState.value is SchoolListUiState.Error)
    }

    @Test fun `al volver a la app se repiden las notas que ya se tenian`() = runTest {
        coEvery { getSchoolCatalog(any()) } returns SchoolCatalog(schools = listOf(schoolB), etag = null)
        coEvery { getTodayScores(any()) } returns listOf(SchoolScore("B", 40, emptyList(), true))
        val vm = newVm()
        advanceUntilIdle()
        coEvery { getTodayScores(any()) } returns listOf(SchoolScore("B", 90, emptyList(), true))
        vm.refreshStaleScores()
        advanceUntilIdle()
        assertEquals(90, vm.scores.value["B"]?.todayScore)
    }

    private val today = java.time.LocalDate.now()
    private fun range(id: String, score: Int) = RangeScore(id, score, score, listOf(RangeDayScore(today.toString(), score, 0.0, 0, false)), 0, 0.0)
    private fun SchoolListViewModel.shown() = (uiState.value as SchoolListUiState.Success).schools.map { it.id }

    @Test fun `al volver al dia siguiente el dia elegido se quita y se vuelve a las notas de hoy`() = runTest {
        coEvery { getTodayScores(any()) } returns listOf(SchoolScore("B", 40, emptyList(), true))
        coEvery { getRangeScores(any(), any()) } returns listOf(range("B", 80))
        val vm = newVm(); advanceUntilIdle()
        val yesterday = today.minusDays(1).toString()
        vm.toggleDay(yesterday); advanceUntilIdle()
        assertEquals(setOf(yesterday), vm.selectedDays.value)
        coEvery { getTodayScores(any()) } returns listOf(SchoolScore("B", 90, emptyList(), true))
        vm.refreshStaleScores(); advanceUntilIdle()
        assertTrue(vm.selectedDays.value.isEmpty())
        assertTrue(vm.rangeScores.value.isEmpty())
        assertEquals(90, vm.scores.value["B"]?.todayScore)
    }

    @Test fun `con un dia pasado y otro por venir se piden solo las notas del que queda`() = runTest {
        coEvery { getRangeScores(any(), any()) } returns listOf(range("B", 80))
        val vm = newVm(); advanceUntilIdle()
        val tomorrow = today.plusDays(1).toString()
        vm.toggleDay(tomorrow); vm.toggleDay(today.minusDays(1).toString()); advanceUntilIdle()
        // La escuela que el servidor ya no manda se queda sin nota, no con la de antes.
        coEvery { getRangeScores(any(), any()) } returns emptyList()
        vm.refreshStaleScores(); advanceUntilIdle()
        assertEquals(setOf(tomorrow), vm.selectedDays.value)
        coVerify { getRangeScores(listOf("B"), listOf(tomorrow)) }
        assertNull(vm.rangeScores.value["B"])
    }

    @Test fun `lejos de todo no hay limite para la lista ni para las vias`() = runTest {
        val vm = newVm(); advanceUntilIdle()
        assertEquals(50.0, vm.reachKm.value)
        coEvery { location.current() } returns UserLocation(28.1, -15.4)   // Gran Canaria
        vm.onLocationGranted(); advanceUntilIdle()
        assertNull(vm.reachKm.value)
        assertEquals(2, vm.shown().size)
        vm.clearFilters(); advanceUntilIdle()
        assertNull(vm.filters.value.maxDistanceKm)
    }

    private fun saved(id: String) = com.meteomontana.db.SavedSchool(id, "Guardada $id", "Región", null, 40.4, -1.4, 0L)
    private fun saveOffline(vararg ids: String) { every { savedRepo.observeSaved() } returns kotlinx.coroutines.flow.flowOf(ids.map(::saved)) }

    @Test fun `las guardadas siguen el orden los filtros y los dias de siempre`() = runTest {
        saveOffline("A", "B")
        coEvery { getTodayScores(any()) } returns listOf(SchoolScore("A", 30, emptyList(), true), SchoolScore("B", 90, emptyList(), true))
        coEvery { getRangeScores(any(), any()) } returns listOf(range("A", 95), range("B", 10))
        val vm = newVm(); advanceUntilIdle()
        vm.setOnlySavedOffline(true); advanceUntilIdle()
        assertEquals("A está lejos y se ve igual", listOf("B", "A"), vm.shown())
        // Con las notas ya cargadas, cambiar el orden ordena.
        coEvery { location.current() } returns UserLocation(40.40, -1.40)
        vm.onLocationGranted(); vm.setSort(SortBy.Distance); advanceUntilIdle()
        assertEquals(listOf("A", "B"), vm.shown())
        vm.setSort(SortBy.Score); vm.toggleDay(today.toString()); advanceUntilIdle()
        assertEquals(95, vm.rangeScores.value["A"]?.combinedScore)
        assertEquals(listOf("A", "B"), vm.shown())
        vm.setStyle(StyleFilter.Via); advanceUntilIdle()
        assertEquals(listOf("B"), vm.shown())
        vm.setStyle(StyleFilter.All); vm.toggleRock("Arenisca"); advanceUntilIdle()
        assertEquals(listOf("A"), vm.shown())
    }

    @Test fun `sin conexion ni catalogo las guardadas salen de su copia`() = runTest {
        saveOffline("A")
        coEvery { getSchoolCatalog(any()) } throws RuntimeException("sin red")
        val vm = newVm(); advanceUntilIdle()
        vm.setOnlySavedOffline(true); advanceUntilIdle()
        assertEquals("Guardada A", (vm.uiState.value as SchoolListUiState.Success).schools.single().name)
    }

    @Test fun `al filtrar por favoritas sin conexion cuenta lo que espera en la cola`() = runTest {
        // Sin red, las favoritas salen de la última copia del servidor: todavía no sabe lo que se acaba de tocar.
        coEvery { getMyFavorites() } returns listOf(FavoriteSchool(id = "A", name = "Albarracín", region = null, rockType = null, isFavorite = true))
        coEvery { addFavorite(any()) } throws RuntimeException("sin red")
        coEvery { outbox.pendingFavoriteIds() } returns setOf("B")
        coEvery { outbox.pendingFavoriteDeleteIds() } returns setOf("A")
        val vm = newVm(); advanceUntilIdle()
        vm.setDistance(null); vm.setOnlyFavorites(true); advanceUntilIdle()
        assertEquals(setOf("B"), vm.favoriteIds.value)
        assertEquals(listOf("B"), vm.shown())
    }

    @Test fun `la que deja de ser favorita en su ficha sale de la lista al volver`() = runTest {
        coEvery { getMyFavorites() } returns listOf(FavoriteSchool(id = "B", name = "Pedriza", region = null, rockType = null, isFavorite = true))
        val vm = newVm(); advanceUntilIdle()
        vm.setOnlyFavorites(true); advanceUntilIdle()
        assertEquals(listOf("B"), vm.shown())
        coEvery { getMyFavorites() } returns emptyList()
        vm.refreshFavorites(); advanceUntilIdle()
        assertEquals(emptyList<String>(), vm.shown())
    }

    @Test fun `unreadCount se actualiza desde getMyNotifications`() = runTest {
        coEvery { getMyNotifications(any()) } returns Inbox(unreadCount = 7, items = emptyList())
        val vm = newVm()
        advanceUntilIdle()

        vm.unreadCount.test {
            assertEquals(7L, expectMostRecentItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
