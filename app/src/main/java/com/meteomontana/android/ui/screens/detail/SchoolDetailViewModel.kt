package com.meteomontana.android.ui.screens.detail

import kotlinx.coroutines.async
import com.meteomontana.android.domain.usecase.blocks.withRating
import com.meteomontana.android.domain.usecase.blocks.RatingResult
import com.meteomontana.android.R
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.toUserMessage
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.data.outbox.QueuedStone
import com.meteomontana.android.data.outbox.SendOutcome
import com.meteomontana.android.data.stats.MonthlyStatsRepository
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.FileRef
import com.meteomontana.android.domain.util.FotosDeEscuela
import com.meteomontana.android.domain.model.Note
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase
import com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase
import com.meteomontana.android.domain.usecase.notes.GetNotesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * FACHADA del detalle de escuela: publica el estado y delega el trabajo en sus
 * colaboradores (SRP — antes esta clase hacía las 4 cosas ella misma, ~1000
 * líneas y 28 dependencias):
 *  - [SchoolDetailLoader]     → carga paralela + fallback offline
 *  - [JournalTickController]  → ✓ hecho/proyecto del diario + cola offline
 *  - [SchoolContributionSender] → las variantes de proponer/corregir
 *  - [TickFeedPublisher]      → publicar el tick en el feed Comunidad
 * La API pública hacia la UI no cambia.
 */
@HiltViewModel
class SchoolDetailViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val loader: SchoolDetailLoader,
    private val journal: JournalTickController,
    private val contributions: SchoolContributionSender,
    private val tickFeed: TickFeedPublisher,
    private val getNotes: GetNotesUseCase,
    private val addFavorite: AddFavoriteUseCase,
    private val removeFavorite: RemoveFavoriteUseCase,
    private val monthlyStatsRepo: MonthlyStatsRepository,
    private val savedSchoolRepo: SavedSchoolRepository,
    private val offlineTiles: com.meteomontana.android.data.map.OfflineTileManager,
    private val cacheFotos: com.meteomontana.android.data.photos.CacheFotosOffline,
    private val outboxRepo: com.meteomontana.android.data.outbox.OutboxRepository,
    private val voteNoteUseCase: com.meteomontana.android.domain.usecase.notes.VoteNoteUseCase,
    private val rateLineUseCase: com.meteomontana.android.domain.usecase.blocks.RateLineUseCase,
    /** Foto de "Enviar piedra" a la espera de que se abra su escuela. */
    private val photoProposal: com.meteomontana.android.ui.screens.schools.PhotoProposalSeed,
    private val processionary: ProcessionaryActions,
    private val noteSender: SchoolNoteSender,
) : ViewModel() {

    private val schoolId: String = checkNotNull(savedStateHandle["schoolId"])

    /**
     * Foto de "Enviar piedra" que esperaba a esta escuela, si la hay.
     *
     * Se consume: si se quedara puesta, volver a entrar en la escuela reabriria
     * el flujo de proponer sin que nadie lo haya pedido.
     */
    fun takePhotoSeed(): com.meteomontana.android.ui.screens.schools.PhotoProposalSeed.Seed? =
        photoProposal.take(schoolId)

    /** Lo que se dejó a medias y se ha pedido seguir desde «Mis propuestas». Se abre una vez. */
    val draftToOpen: DraftRef? get() = DraftRef.of(savedStateHandle["draft"])
    fun draftOpened() { savedStateHandle["draft"] = null }

    // ── Deep-links ─────────────────────────────────────────────────────────

    // Deep-link desde el diario: vía a abrir (se despliega el mapa y se abre la
    // piedra que la contiene). One-shot: se consume al abrirla.
    private val _autoOpenVia = MutableStateFlow(
        savedStateHandle.get<String>("via")?.takeIf { it.isNotBlank() }
    )
    val autoOpenVia: StateFlow<String?> = _autoOpenVia.asStateFlow()
    fun consumeAutoOpenVia() {
        _autoOpenVia.value = null; _autoOpenViaId.value = null
        // Si Android recrea la app, lo ya abierto no se vuelve a pedir.
        savedStateHandle["via"] = null; savedStateHandle["viaId"] = null
    }

    /** Buscador de vías/bloques del detalle: abre la piedra que la contiene. */
    fun openVia(lineId: String?, name: String?) {
        _autoOpenViaId.value = lineId
        _autoOpenVia.value = name
    }

    // Deep-link por id ESTABLE de la vía (Fase 8): preferente sobre el nombre —
    // aguanta renombres, reordenes y muros. null = deep-link antiguo por nombre.
    private val _autoOpenViaId = MutableStateFlow(
        savedStateHandle.get<String>("viaId")?.takeIf { it.isNotBlank() }
    )
    val autoOpenViaId: StateFlow<String?> = _autoOpenViaId.asStateFlow()

    // Deep-link por id de PIEDRA (posts "piedra nueva" del feed, sin vía):
    // abre la ficha de esa piedra directamente.
    private val _autoOpenBlockId = MutableStateFlow(
        savedStateHandle.get<String>("blockId")?.takeIf { it.isNotBlank() }
    )
    val autoOpenBlockId: StateFlow<String?> = _autoOpenBlockId.asStateFlow()
    fun consumeAutoOpenBlock() { _autoOpenBlockId.value = null; savedStateHandle["blockId"] = null }

    /** La GUÍA abre una piedra sin vía conocida: la ficha la abre en cuanto haya bloques. */
    fun openBlock(blockId: String) { _autoOpenBlockId.value = blockId }

    /** «Ver en mapa» desde la GUÍA: el mapa se centra en esa piedra SIN abrir su ficha. */
    private val _focusBlockId = MutableStateFlow<String?>(null)
    val focusBlockId: StateFlow<String?> = _focusBlockId.asStateFlow()
    fun focusBlock(blockId: String) { _focusBlockId.value = blockId }
    fun consumeFocusBlock() { _focusBlockId.value = null }


    // ── Diario ✓ hecho/proyecto (delegado en JournalTickController) ────────

    val myJournal: StateFlow<List<com.meteomontana.android.domain.model.JournalSession>> = journal.myJournal

    val doneViaKeys: StateFlow<Set<String>> =
        journal.doneViaKeys().stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val projectViaKeys: StateFlow<Set<String>> =
        journal.projectViaKeys().stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun refreshJournal() {
        viewModelScope.launch { journal.refresh() }
    }

    /** Marca/DESMARCA una vía como hecha. Ver [JournalTickController.toggleLine]. */
    suspend fun toggleLine(
        block: Block,
        line: com.meteomontana.android.domain.model.BlockLine,
        index: Int,
        schoolName: String,
        sectorName: String?,
        markDone: Boolean? = null,
        sessionDate: String? = null,
        aVista: Boolean = false,
        alFlash: Boolean = false,
        attempts: Int? = null,
        again: Boolean = false
    ): Result<Boolean> = journal.toggleLine(
        block, line, index, schoolName, sectorName, markDone,
        doneViaKeys.value, projectViaKeys.value, sessionDate, aVista, alFlash, attempts, again
    )

    /** Cuántas veces está apuntada una línea. */
    fun timesDone(block: Block, line: com.meteomontana.android.domain.model.BlockLine, index: Int): Int =
        journal.timesDone(block.schoolId, line.id, line.name.ifBlank { "Vía ${index + 1}" }).size

    /** Quita una línea hecha del diario y, si se compartió, su publicación del feed. */
    suspend fun removeAscent(block: Block, line: com.meteomontana.android.domain.model.BlockLine, index: Int, schoolName: String, sectorName: String?) {
        toggleLine(block, line, index, schoolName, sectorName, markDone = false)
        tickFeed.removePosts(line.id)
    }

    /** Cambia el día y cómo salió un ascenso ya apuntado. */
    suspend fun editAscent(
        entry: com.meteomontana.android.domain.model.JournalSession, date: String, style: com.meteomontana.android.domain.model.gym.StyleAttempts
    ): Result<Unit> = journal.edit(entry, date, style)

    /** Marca/DESMARCA una vía como PROYECTO. Ver [JournalTickController.toggleProject]. */
    suspend fun toggleProject(
        block: Block,
        line: com.meteomontana.android.domain.model.BlockLine,
        index: Int,
        schoolName: String,
        sectorName: String?,
        markProject: Boolean? = null
    ): Result<Boolean> = journal.toggleProject(
        block, line, index, schoolName, sectorName, markProject,
        doneViaKeys.value, projectViaKeys.value
    )

    /** Publica el tick en el feed Comunidad (fire-and-forget). */
    fun publishTickToFeed(
        block: Block,
        line: com.meteomontana.android.domain.model.BlockLine,
        wasProject: Boolean,
        caption: String? = null,
        photoUri: String? = null,
        onPhotoUploadFailed: (() -> Unit)? = null,
        onPublishFailed: (() -> Unit)? = null,
        onFeatureOff: ((String?) -> Unit)? = null
    ) {
        viewModelScope.launch {
            tickFeed.publish(block, line, wasProject, caption, photoUri,
                onPhotoUploadFailed, onPublishFailed, onFeatureOff)
        }
    }

    // ── Carga del detalle ──────────────────────────────────────────────────

    private val _uiState = MutableStateFlow<SchoolDetailUiState>(SchoolDetailUiState.Loading)
    val uiState: StateFlow<SchoolDetailUiState> = _uiState.asStateFlow()

    private val _settled = MutableStateFlow(false)
    /** Ya ha terminado la carga de verdad (no la copia de disco): lo que no esté aquí es que no está. */
    val settled: StateFlow<Boolean> = _settled.asStateFlow()

    /** Lo que se pidió abrir desde fuera ya no existe o ha cambiado: se dice en vez de quedarse esperando. */
    fun requestedNotFound() {
        consumeAutoOpenBlock()
        consumeAutoOpenVia()
        _notice.value = AppText.get(R.string.esc_stone_gone)
    }

    init {
        refreshJournal()
        load()
    }

    /** Lo que propone un admin o alguien de confianza se publica al momento: hay que recargar para verlo. */
    fun showIfPublished() { if (com.meteomontana.android.domain.usecase.contributions.ContributionOutcome.publishedDirectly) load() }

    fun load() {
        // PREVIEW instantánea desde disco (si la escuela ya se visitó): la ficha
        // abre al momento con lo cacheado y la red la sustituye al llegar —
        // fix de raíz del "diario→piedra tarda" (stale-while-revalidate).
        // Solo en el arranque: los reload posteriores (aprobar/borrar/editar)
        // NO deben degradar el estado fresco a la caché vieja.
        val wasLoading = _uiState.value is SchoolDetailUiState.Loading
        // Recarga con la ficha ya en pantalla (aprobar/borrar/editar): no se tira a «cargando»; se sustituye al llegar.
        val before = _uiState.value as? SchoolDetailUiState.Success
        if (!wasLoading && before == null) _uiState.value = SchoolDetailUiState.Loading
        viewModelScope.launch {
            if (wasLoading) {
                val preview = runCatching { loader.loadCachedPreview(schoolId) }.getOrNull()
                if (preview != null && _uiState.value is SchoolDetailUiState.Loading) {
                    _uiState.value = preview
                }
            }
            val result = loader.load(schoolId)
            // Si la carga falla y ya hay ficha (de antes o de disco), se conserva en vez de sustituirla por el error.
            val shown = before ?: _uiState.value as? SchoolDetailUiState.Success
            _uiState.value = if (shown != null && result.state !is SchoolDetailUiState.Success) shown else result.state.keepingNotesOf(shown)
            _settled.value = true
            val success = result.state as? SchoolDetailUiState.Success ?: return@launch
            if (!result.fromNetwork) return@launch  // snapshot offline: sin cargas extra
            viewModelScope.launch { loadMonthlyStats(success.school) }
            // Si el sitio está guardado offline, refresca su snapshot con lo
            // recién bajado (bloques + forecast) para que SIN conexión nunca
            // se vean datos viejos tras una modificación. Paridad con iOS.
            if (success.isSavedOffline && success.blocks.isNotEmpty()) {
                viewModelScope.launch {
                    runCatching {
                        savedSchoolRepo.saveOffline(success.school, success.blocks, success.forecast)
                    }
                    // Fotos nuevas en SILENCIO, igual que iOS (`refreshOffline`):
                    // `descargar` salta las que ya están, así que solo baja lo
                    // que alguien añadió desde la última vez (Álvaro,
                    // 2026-10-02: "me gusta la descarga silenciosa").
                    runCatching {
                        cacheFotos.descargar(FotosDeEscuela.urlsParaGuardar(success.blocks))
                    }
                }
            }
        }
    }

    private suspend fun loadMonthlyStats(school: School) {
        val stats = runCatching {
            monthlyStatsRepo.get(school.id, school.lat, school.lon, school.rockType)
        }.getOrNull()
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        _uiState.value = cur.copy(monthlyStats = stats ?: cur.monthlyStats, monthlyLoading = false)
    }

    // ── Notas ──────────────────────────────────────────────────────────────

    /** Una recarga que no trae las notas no borra las que ya se veían. */
    private fun SchoolDetailUiState.keepingNotesOf(shown: SchoolDetailUiState.Success?): SchoolDetailUiState =
        if (this is SchoolDetailUiState.Success && notesFailed && shown?.notes?.isNotEmpty() == true) copy(notes = shown.notes, notesFailed = false) else this

    /** Voto de utilidad en una nota (1/-1; repetir retira). Actualiza en local. */
    fun voteNote(note: com.meteomontana.android.domain.model.Note, value: Int) {
        viewModelScope.launch {
            val newVote = runCatching { voteNoteUseCase(note.id, value) }.onFailure(::report).getOrNull() ?: return@launch
            (_uiState.value as? SchoolDetailUiState.Success)?.let { s ->
                _uiState.value = s.copy(notes = s.notes.map { nte ->
                    if (nte.id != note.id) nte else {
                        val dUp = (if (newVote == 1) 1 else 0) - (if (nte.myVote == 1) 1 else 0)
                        val dDown = (if (newVote == -1) 1 else 0) - (if (nte.myVote == -1) 1 else 0)
                        nte.copy(upvotesCount = nte.upvotesCount + dUp,
                            downvotesCount = nte.downvotesCount + dDown, myVote = newVote)
                    }
                })
            }
        }
    }

    /** [onDone] dice si lo escrito ya se puede quitar de la pantalla (enviado o en cola). */
    fun publishNote(text: String, photoRef: FileRef? = null, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            when (val outcome = noteSender.send(schoolId, text, photoRef)) {
                is SchoolNoteSender.Outcome.Failed -> { _notice.value = outcome.message; onDone(false) }
                is SchoolNoteSender.Outcome.Queued -> { _notice.value = outcome.message; onDone(true) }
                SchoolNoteSender.Outcome.Sent -> {
                    onDone(true)
                    runCatching { getNotes(schoolId) }.onSuccess { notes -> change { copy(notes = notes, notesFailed = false) } }
                }
            }
        }
    }

    /** Lo que hay que contar de una acción que no ha salido (o que sale más tarde). */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()
    fun dismissNotice() { _notice.value = null }

    private fun report(e: Throwable) {
        if (e is CancellationException) throw e
        _notice.value = e.toUserMessage()
    }

    /** Cambia la ficha partiendo de lo que hay AHORA: entre medias puede haber llegado una recarga. */
    private fun change(edit: SchoolDetailUiState.Success.() -> SchoolDetailUiState.Success) =
        _uiState.update { (it as? SchoolDetailUiState.Success)?.edit() ?: it }

    // ── Guardado offline / favoritas ───────────────────────────────────────

    /**
     * Quitar de guardadas borra también sus fotos; guardar PREGUNTA antes de
     * descargarlas (puede ir por datos, y el usuario agradece decidir).
     */
    fun toggleSaveOffline() {
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        if (cur.isSavingOffline || cur.descargaFotos != null) return
        viewModelScope.launch {
            if (cur.isSavedOffline) {
                val fotos = FotosDeEscuela.urlsParaGuardar(cur.blocks)
                savedSchoolRepo.remove(cur.school.id)
                runCatching { offlineTiles.removeFor(cur.school.id) }
                runCatching { cacheFotos.borrar(fotos) }
                change { copy(isSavedOffline = false) }
            } else {
                // Los DATOS (piedras, vías, trazados) se guardan ya: pesan poco
                // y son lo mínimo para que la escuela abra sin cobertura.
                change { copy(isSavingOffline = true) }
                runCatching { savedSchoolRepo.saveOffline(cur.school, cur.blocks, cur.forecast) }.onFailure {
                    change { copy(isSavingOffline = false) }
                    return@launch report(it)
                }
                runCatching { offlineTiles.downloadFor(cur.school.id, cur.school.lat, cur.school.lon) }
                val fotos = FotosDeEscuela.urlsParaGuardar(cur.blocks)
                change { copy(
                    isSavedOffline = true, isSavingOffline = false,
                    // Las FOTOS se preguntan aparte: sin ellas el topo no sirve
                    // de nada en la roca, pero son casi todo el peso.
                    ofertaFotosOffline = fotos.takeIf { it.isNotEmpty() }
                        ?.let { OfertaFotosOffline(it.size, FotosDeEscuela.pesoEstimadoBytes(it)) }
                ) }
            }
        }
    }

    /** Cuántas fotos de la escuela no están guardadas en el móvil. */
    suspend fun missingPhotos(blocks: List<Block>): Int = withContext(Dispatchers.IO) { FotosDeEscuela.urlsParaGuardar(blocks).count { cacheFotos.rutaLocal(it) == null } }

    /** El usuario dijo que sí a bajarse las fotos de la escuela guardada. */
    fun descargarFotosOffline() {
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        val fotos = FotosDeEscuela.urlsParaGuardar(cur.blocks)
        _uiState.value = cur.copy(ofertaFotosOffline = null, descargaFotos = 0f)
        viewModelScope.launch {
            val fallos = cacheFotos.descargar(fotos) { hechas, total ->
                val estado = _uiState.value as? SchoolDetailUiState.Success ?: return@descargar
                _uiState.value = estado.copy(
                    descargaFotos = if (total == 0) 1f else hechas.toFloat() / total
                )
            }
            val estado = _uiState.value as? SchoolDetailUiState.Success ?: return@launch
            _uiState.value = estado.copy(
                descargaFotos = null,
                // Se avisa solo si falló algo: callar sería prometer unas fotos
                // que luego no están, y eso se descubre ya sin cobertura.
                fotosOfflineFallidas = fallos.takeIf { it > 0 }
            )
        }
    }

    /** Dijo que no: la escuela queda guardada solo con datos. */
    fun rechazarFotosOffline() {
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        _uiState.value = cur.copy(ofertaFotosOffline = null)
    }

    fun limpiarAvisoFotos() {
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        _uiState.value = cur.copy(fotosOfflineFallidas = null)
    }

    /** Se ve al momento. Si no llega al servidor queda en cola, igual que desde la lista de escuelas. */
    fun toggleFavorite() {
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        val on = !cur.isFavorite
        change { copy(isFavorite = on) }
        viewModelScope.launch {
            try {
                if (on) addFavorite(schoolId) else removeFavorite(schoolId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                outboxRepo.enqueueFavorite(schoolId, on)
            }
        }
    }

    // ── Procesionaria (delegada en ProcessionaryActions): los cuatro botones, todos se pueden deshacer ──
    fun confirmProcessionary() = updateSchool { processionary.confirm(schoolId, it) }
    fun retractProcessionary() = updateSchool { processionary.retract(schoolId, it) }
    fun reportProcessionaryActiveNow() = updateSchool { processionary.reportActiveNow(schoolId, it) }
    fun clearProcessionaryActiveNow() = updateSchool { processionary.clearActiveNow(schoolId, it) }

    /** Cambia la escuela del detalle con lo que devuelva [send] (null = nada que hacer); si falla, se queda como estaba. */
    private fun updateSchool(send: suspend (com.meteomontana.android.domain.model.School) -> com.meteomontana.android.domain.model.School?) {
        val cur = _uiState.value as? SchoolDetailUiState.Success ?: return
        viewModelScope.launch {
            runCatching { send(cur.school) }.onFailure(::report).getOrNull()?.let { school -> change { copy(school = school) } }
        }
    }

    // ── Contribuciones (delegadas en SchoolContributionSender) ─────────────

    private val schoolName: String? get() = (_uiState.value as? SchoolDetailUiState.Success)?.school?.name

    suspend fun submitContribution(req: ContributionRequest): SendOutcome = contributions.submit(schoolId, schoolName, req)

    /** Una piedra nueva o cambiada: [stone] sin sus fotos, que van en [faces]. */
    suspend fun submitStone(stone: QueuedStone, faces: List<FaceToSend>): SendOutcome =
        contributions.submitStone(stone.copy(schoolId = schoolId, schoolName = schoolName), faces)

    /** Valora una vía (1-5 estrellas). Devuelve el resultado actualizado o null si falla. */
    suspend fun rateLine(blockId: String, lineId: String, stars: Int) =
        rated(blockId, lineId) { rateLineUseCase.rate(blockId, lineId, stars) }

    /** Borra la valoración de una vía. */
    suspend fun unrateLine(blockId: String, lineId: String) =
        rated(blockId, lineId) { rateLineUseCase.unrate(blockId, lineId) }

    /** Las estrellas se quedan en la piedra: al cerrarla (aunque aún se estén mandando) y volver a abrirla, siguen ahí. */
    private suspend fun rated(blockId: String, lineId: String, send: suspend () -> RatingResult): Result<RatingResult> = viewModelScope.async {
        runCatching { send() }.onSuccess { rating ->
            change { copy(blocks = blocks.map { if (it.id == blockId) it.withRating(lineId, rating) else it }) }
        }.onFailure(::report)
    }.await()
}
