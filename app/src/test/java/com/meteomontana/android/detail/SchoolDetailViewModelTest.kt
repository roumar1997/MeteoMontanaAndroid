package com.meteomontana.android.detail

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.util.toUserMessage
import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.data.outbox.QueuedStone
import com.meteomontana.android.data.outbox.SendState
import com.meteomontana.android.ui.screens.detail.FaceToSend
import com.meteomontana.android.domain.model.FavoriteSchool
import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.port.FileReader
import com.meteomontana.android.domain.port.PhotoUploader
import com.meteomontana.android.domain.model.Note
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.blocks.GetBlocksUseCase
import com.meteomontana.android.domain.usecase.contributions.SubmitContributionUseCase
import com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase
import com.meteomontana.android.domain.usecase.favorites.GetMyFavoritesUseCase
import com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.usecase.notes.CreateNoteUseCase
import com.meteomontana.android.domain.usecase.notes.GetNotesUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolByIdUseCase
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.detail.SchoolDetailUiState
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SchoolDetailViewModelTest {
    init { EsTextSource.install() }


    private val testDispatcher = StandardTestDispatcher()

    private lateinit var getSchoolById: GetSchoolByIdUseCase
    private lateinit var getForecast: GetForecastUseCase
    private lateinit var getNotes: GetNotesUseCase
    private val voteNote = mockk<com.meteomontana.android.domain.usecase.notes.VoteNoteUseCase>(relaxed = true)
    private lateinit var createNote: CreateNoteUseCase
    private lateinit var getMyFavorites: GetMyFavoritesUseCase
    private lateinit var addFavorite: AddFavoriteUseCase
    private lateinit var removeFavorite: RemoveFavoriteUseCase
    private lateinit var getBlocks: GetBlocksUseCase
    private lateinit var submitContribution: SubmitContributionUseCase
    private lateinit var photoUploader: PhotoUploader
    private lateinit var fileReader: FileReader
    private lateinit var monthlyStatsRepo: com.meteomontana.android.data.stats.MonthlyStatsRepository
    private lateinit var savedSchoolRepo: com.meteomontana.android.data.saved.SavedSchoolRepository
    private lateinit var offlineTiles: com.meteomontana.android.data.map.OfflineTileManager
    private lateinit var outboxRepo: com.meteomontana.android.data.outbox.OutboxRepository
    private lateinit var networkMonitor: com.meteomontana.android.domain.port.NetworkMonitor

    private val rateLine: com.meteomontana.android.domain.usecase.blocks.RateLineUseCase = mockk()
    private val schoolId = "s1"
    private val school = School(
        id = schoolId, name = "Pedriza", location = "Madrid", region = "Madrid",
        style = "Bloque", rockType = "Granito", lat = 40.768, lon = -3.852, source = null
    )

    private fun savedState() = SavedStateHandle(mapOf("schoolId" to schoolId))

    private val forecast = Forecast(
        schoolId = schoolId, schoolName = "Pedriza", lat = 40.768, lon = -3.852,
        current = Current(
            time = "2026-06-06T10:00", temperature = 20.0, humidity = 50.0,
            windSpeed = 5.0, precipitation = 0.0, precipitationProbability = 0,
            cloudCover = 10, dewPoint = 8.0, precip24h = 0.0, precip72h = 0.0,
            dryRock = true, score = 80, scoreLabel = "Bueno", factors = emptyList()
        ),
        hours = emptyList(), days = emptyList(), bestDay = null, bestWindow = null
    )

    @Before fun setUp() {
        Dispatchers.setMain(testDispatcher)
        getSchoolById = mockk()
        getForecast = mockk()
        getNotes = mockk()
        createNote = mockk()
        getMyFavorites = mockk()
        addFavorite = mockk()
        removeFavorite = mockk()
        getBlocks = mockk()
        submitContribution = mockk()
        photoUploader = mockk()
        fileReader = mockk()
        monthlyStatsRepo = mockk(relaxed = true)
        savedSchoolRepo = mockk(relaxed = true)
        // relaxed devolvería un snapshot-mock no nulo y el VM entraría en modo
        // offline; sin escuela guardada lo correcto es null.
        coEvery { savedSchoolRepo.loadOffline(any()) } returns null
        coEvery { savedSchoolRepo.loadCachedForecast(any()) } returns null
        offlineTiles = mockk(relaxed = true)
        outboxRepo = mockk(relaxed = true)
        networkMonitor = mockk {
            every { isOnline } returns kotlinx.coroutines.flow.MutableStateFlow(true)
        }

        coEvery { getSchoolById(schoolId) } returns school
        coEvery { getForecast(schoolId) } returns forecast
        coEvery { getNotes(schoolId) } returns emptyList()
        coEvery { getMyFavorites() } returns emptyList()
        coEvery { getBlocks(schoolId) } returns emptyList()
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    // El VM es ahora una FACHADA: se cablean sus colaboradores reales con los
    // mocks de siempre (mismo patrón que los tests del FeedService troceado).
    private fun newVm(): SchoolDetailViewModel {
        val loader = com.meteomontana.android.ui.screens.detail.SchoolDetailLoader(
            getSchoolById, getForecast, getNotes, getMyFavorites, getBlocks,
            savedSchoolRepo,
            mockk<com.meteomontana.android.domain.usecase.weather.GetMountainBulletinUseCase>(relaxed = true),
            mockk<com.meteomontana.db.MeteoMontanaDb>(relaxed = true),  // preview: sin catalogo cacheado
            mockk(relaxed = true) { every { getCachedBlocks(any()) } returns null },
            mockk<com.meteomontana.android.domain.usecase.approach.GetApproachesUseCase>(relaxed = true),
            networkMonitor, outboxRepo
        )
        val journal = com.meteomontana.android.ui.screens.detail.JournalTickController(
            mockk(relaxed = true),  // getMyJournal
            mockk(relaxed = true),  // journalOutbox
            mockk(relaxed = true),  // deleteJournalEntry
            mockk(relaxed = true),  // editAscent
            mockk<com.meteomontana.android.data.local.JournalDoneStore>(relaxed = true) {
                every { keys } returns kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
            },
            mockk<com.meteomontana.android.data.local.JournalProjectStore>(relaxed = true) {
                every { keys } returns kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
            },
            outboxRepo, networkMonitor
        )
        val contributions = com.meteomontana.android.ui.screens.detail.SchoolContributionSender(
            com.meteomontana.android.data.outbox.ContributionQueue(
                null, mockk(relaxed = true), { networkMonitor.isOnline.value }, { school, req -> submitContribution(school, req) },
                { bytes, school -> photoUploader.uploadBoulderPhoto(bytes, "image/jpeg", school) }
            ),
            mockk(relaxed = true)
        )
        val tickFeed = com.meteomontana.android.ui.screens.detail.TickFeedPublisher(
            mockk(relaxed = true),  // publishFeedPost (feed Comunidad)
            mockk(relaxed = true),  // uploadFeedPhoto (foto de celebración)
            fileReader,
            mockk(relaxed = true)  // removeAscentPosts
        )
        return SchoolDetailViewModel(
            savedState(), loader, journal, contributions, tickFeed,
            getNotes, addFavorite, removeFavorite,
            monthlyStatsRepo, savedSchoolRepo, offlineTiles,
            mockk(relaxed = true),  // cacheFotos — fotos de la escuela guardada
            outboxRepo,
            voteNote,
            rateLine,
            com.meteomontana.android.ui.screens.schools.PhotoProposalSeed(io.mockk.mockk(relaxed = true)),
            com.meteomontana.android.ui.screens.detail.ProcessionaryActions(mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)),
            com.meteomontana.android.ui.screens.detail.SchoolNoteSender(createNote, photoUploader, fileReader, outboxRepo, networkMonitor)
        )
    }

    @Test fun `load con todo OK produce Success con forecast y sin error`() = runTest {
        val vm = newVm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue("debe ser Success, fue $state", state is SchoolDetailUiState.Success)
        val s = state as SchoolDetailUiState.Success
        assertEquals(schoolId, s.school.id)
        assertNotNull(s.forecast)
        assertNull(s.forecastError)
        assertFalse(s.isFavorite)
    }

    private fun stone(line: com.meteomontana.android.domain.model.BlockLine) = com.meteomontana.android.domain.model.Block(
        "b1", schoolId, "BLOCK", "Piedra", 40.7, -3.8, "a.jpg", null, "u", "", listOf(line),
        faces = listOf(com.meteomontana.android.domain.model.BlockFace("a.jpg", 0, listOf(line)))
    )

    @Test fun `las estrellas dadas siguen al volver a abrir la piedra y se van al quitarlas`() = runTest {
        val line = com.meteomontana.android.domain.model.BlockLine("l1", "Uno", null, null, null, 0)
        coEvery { getBlocks(schoolId) } returns listOf(stone(line))
        coEvery { rateLine.rate("b1", "l1", 4) } returns com.meteomontana.android.domain.usecase.blocks.RatingResult(4.5f, 2, 4)
        coEvery { rateLine.unrate("b1", "l1") } returns com.meteomontana.android.domain.usecase.blocks.RatingResult(0f, 0, 0)
        val vm = newVm(); advanceUntilIdle()
        fun shown() = (vm.uiState.value as SchoolDetailUiState.Success).blocks.single().faces.single().lines.single()
        vm.rateLine("b1", "l1", 4)
        assertEquals(4 to 4.5f, shown().myStars to shown().avgStars)
        vm.unrateLine("b1", "l1")
        assertEquals(null to null, shown().myStars to shown().avgStars)
    }

    @Test fun `load con forecast error mantiene Success y rellena forecastError`() = runTest {
        coEvery { getForecast(schoolId) } throws RuntimeException("forecast caído")
        val vm = newVm()
        advanceUntilIdle()

        val s = vm.uiState.value as SchoolDetailUiState.Success
        assertNull(s.forecast)
        assertEquals(RuntimeException("forecast caído").toUserMessage(), s.forecastError)
    }

    @Test fun `load con escuela inexistente produce Error`() = runTest {
        coEvery { getSchoolById(schoolId) } throws RuntimeException("not found")
        val vm = newVm()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state is SchoolDetailUiState.Error)
        assertEquals(RuntimeException("not found").toUserMessage(), (state as SchoolDetailUiState.Error).message)
    }

    @Test fun `isFavorite true cuando la escuela está en favoritos`() = runTest {
        coEvery { getMyFavorites() } returns listOf(
            FavoriteSchool(id = schoolId, name = "Pedriza", region = null, rockType = null, isFavorite = true)
        )
        val vm = newVm()
        advanceUntilIdle()

        assertTrue((vm.uiState.value as SchoolDetailUiState.Success).isFavorite)
    }

    @Test fun `toggleFavorite añade y refleja en el estado`() = runTest {
        coEvery { addFavorite(schoolId) } just Runs
        coEvery { removeFavorite(schoolId) } just Runs

        val vm = newVm()
        advanceUntilIdle()

        vm.toggleFavorite()
        advanceUntilIdle()

        coVerify { addFavorite(schoolId) }
        assertTrue((vm.uiState.value as SchoolDetailUiState.Success).isFavorite)

        vm.toggleFavorite()
        advanceUntilIdle()
        coVerify { removeFavorite(schoolId) }
        assertFalse((vm.uiState.value as SchoolDetailUiState.Success).isFavorite)
    }

    @Test fun `publishNote llama a createNote y refresca la lista de notas`() = runTest {
        val newNote = Note(
            id = "n1", schoolId = schoolId, text = "hola", author = "Rodrigo",
            uid = "u1", createdAt = "2026-06-06", upvotesCount = 0, downvotesCount = 0
        )
        coEvery { createNote(schoolId, "hola") } returns newNote
        coEvery { getNotes(schoolId) } returnsMany listOf(emptyList(), listOf(newNote))

        val vm = newVm()
        advanceUntilIdle()

        vm.publishNote("hola")
        advanceUntilIdle()

        coVerify { createNote(schoolId, "hola") }
        val notes = (vm.uiState.value as SchoolDetailUiState.Success).notes
        assertEquals(1, notes.size)
        assertEquals("hola", notes.first().text)
    }

    @Test fun `al entrar en notas salen las nuevas, y el corazon se quita si no llega`() = runTest {
        val note = Note(id = "n1", schoolId = schoolId, text = "hola", author = "Ana", uid = "u1", createdAt = "2026-06-06", upvotesCount = 2, downvotesCount = 0)
        coEvery { getNotes(schoolId) } returnsMany listOf(emptyList(), listOf(note))
        coEvery { voteNote("n1", 1) } throws RuntimeException("500")
        val vm = newVm()
        advanceUntilIdle()
        vm.refreshNotes()
        advanceUntilIdle()
        fun shown() = (vm.uiState.value as SchoolDetailUiState.Success).notes.single()
        vm.voteNote(note, 1)
        assertEquals(3 to 1, shown().upvotesCount to shown().myVote)
        advanceUntilIdle()
        assertEquals(2 to 0, shown().upvotesCount to shown().myVote)
    }

    @Test fun `una nota que no se envia avisa y no se da por hecha`() = runTest {
        coEvery { createNote(schoolId, "hola") } throws RuntimeException("500")
        val vm = newVm()
        advanceUntilIdle()

        var done: Boolean? = null
        vm.publishNote("hola") { done = it }
        advanceUntilIdle()

        assertEquals(false, done)
        assertNotNull(vm.notice.value)
    }

    @Test fun `sin conexion la nota queda en cola pero con foto se pide conexion`() = runTest {
        every { networkMonitor.isOnline } returns kotlinx.coroutines.flow.MutableStateFlow(false)
        val vm = newVm()
        advanceUntilIdle()

        var done: Boolean? = null
        vm.publishNote("hola") { done = it }
        advanceUntilIdle()
        assertEquals(true, done)
        coVerify(exactly = 1) { outboxRepo.enqueue(any(), schoolId, any()) }

        vm.publishNote("hola", com.meteomontana.android.domain.model.FileRef("foto")) { done = it }
        advanceUntilIdle()
        assertEquals(false, done)
        coVerify(exactly = 1) { outboxRepo.enqueue(any(), schoolId, any()) }
    }

    @Test fun `una favorita que no llega al servidor se queda marcada y en cola`() = runTest {
        coEvery { addFavorite(schoolId) } throws RuntimeException("sin red")
        val vm = newVm()
        advanceUntilIdle()

        vm.toggleFavorite()
        advanceUntilIdle()

        assertTrue((vm.uiState.value as SchoolDetailUiState.Success).isFavorite)
        coVerify { outboxRepo.enqueueFavorite(schoolId, true) }
    }

    @Test fun `submitContribution PARKING llama a submitContribution con request correcto`() = runTest {
        val req = ContributionRequest(
            type = "PARKING", name = "Parking del río", lat = 40.0, lon = -3.0,
            notes = null, description = null, proposedLat = null, proposedLon = null,
            correctionReason = null, targetBlockId = null,
            photoUrl = null, bloquesJson = null, topoLinesJson = null
        )
        val captured = slot<ContributionRequest>()
        coEvery { submitContribution(eq(schoolId), capture(captured)) } returns dummyContribution()

        val vm = newVm()
        advanceUntilIdle()

        assertEquals(SendState.SENT, vm.submitContribution(req).state)
        assertNotNull("sin ella, un reenvío sería otra propuesta", captured.captured.clientKey)
        assertEquals(req, captured.captured.copy(clientKey = null))
    }

    @Test fun `una piedra sin foto no llama a storage`() = runTest {
        val captured = slot<ContributionRequest>()
        coEvery { submitContribution(eq(schoolId), capture(captured)) } returns dummyContribution()

        val vm = newVm()
        advanceUntilIdle()

        val lines = listOf(BoulderBloqueForm(name = "Directa", grade = "6c", startType = "PIE"))
        val result = vm.submitStone(QueuedStone(lat = 40.0, lon = -3.0, name = "La Piedra", clientKey = "k1"), listOf(FaceToSend(null, null, lines)))

        assertEquals(SendState.SENT, result.state)
        coVerify(exactly = 0) { photoUploader.uploadBoulderPhoto(any(), any(), any()) }
        assertEquals("BOULDER", captured.captured.type)
        assertEquals("La Piedra", captured.captured.name)
        assertEquals("k1", captured.captured.clientKey)
        assertNull(captured.captured.photoUrl)
        assertNotNull(captured.captured.bloquesJson)
    }

    @Test fun `los cambios de una piedra dicen cual es y no llevan portada`() = runTest {
        val captured = slot<ContributionRequest>()
        coEvery { submitContribution(eq(schoolId), capture(captured)) } returns dummyContribution()

        val vm = newVm()
        advanceUntilIdle()

        val lines = listOf(BoulderBloqueForm(name = "Variante", grade = "7a", startType = "SIT", existingLineId = "l1"))
        val result = vm.submitStone(
            QueuedStone(lat = 40.0, lon = -3.0, targetBlockId = "b1", discipline = "ROUTE"), listOf(FaceToSend(null, "https://p/1.jpg", lines))
        )

        assertEquals(SendState.SENT, result.state)
        assertEquals("ROUTE", captured.captured.discipline)
        assertEquals("b1", captured.captured.targetBlockId)
        assertNull(captured.captured.photoUrl)
        assertTrue(captured.captured.bloquesJson!!.contains("https://p/1.jpg"))
        assertTrue(captured.captured.bloquesJson!!.contains("\"targetLineId\":\"l1\""))
    }

    private fun dummyContribution() = Contribution(
        id = "c1", type = "BOULDER", status = "PENDING", schoolId = schoolId,
        schoolName = "Pedriza", name = null, lat = 0.0, lon = 0.0, notes = null,
        description = null, submittedByName = null, reviewReason = null,
        createdAt = null, reviewedAt = null, photoUrl = null, bloquesJson = null,
        topoLinesJson = null, targetBlockId = null
    )
}
