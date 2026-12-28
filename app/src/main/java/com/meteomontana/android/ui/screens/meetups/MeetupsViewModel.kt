package com.meteomontana.android.ui.screens.meetups

import java.time.LocalDate
import com.meteomontana.android.domain.usecase.meetups.MeetupFilterDays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.meteomontana.android.util.toUserMessage
import com.meteomontana.android.ui.meetups.parseGear
import com.meteomontana.android.util.AppText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.FeatureDisabledException
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.CreateMeetupRequest
import com.meteomontana.android.domain.usecase.meetups.CreateMeetupUseCase
import com.meteomontana.android.domain.usecase.meetups.DeleteMeetupUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.meetups.JoinMeetupUseCase
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.meetups.GetMeetupAlertUseCase
import com.meteomontana.android.domain.usecase.meetups.KickMeetupMemberUseCase
import com.meteomontana.android.domain.model.MeetupAlertState
import com.meteomontana.android.domain.usecase.meetups.ReportMeetupUseCase
import com.meteomontana.android.domain.usecase.meetups.LeaveMeetupUseCase
import com.meteomontana.android.domain.usecase.meetups.MeetupListing
import com.meteomontana.android.domain.usecase.meetups.MeetupSpot
import com.meteomontana.android.domain.usecase.meetups.UpdateMeetupUseCase
import com.meteomontana.android.domain.usecase.meetups.UpdateMyGearUseCase
import com.meteomontana.android.domain.usecase.schools.GetRangeScoresUseCase
import com.meteomontana.android.domain.usecase.schools.SearchSchoolsUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import android.content.Context
import android.content.SharedPreferences
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.port.PhotoUploader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.meteomontana.android.R

/** Aviso de función en pausa; [message] null = el texto de siempre. */
data class FeatureNotice(val message: String?)

data class MeetupsUiState(
    val meetups: List<Meetup> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val filterSchoolId: String? = null,
    val filterSchoolName: String? = null,
    val filterDate: String? = null,
    val filterRelation: String? = null,   // "following" | null (all)
    val filterPrivacy: String? = null,    // "OPEN" | "FOLLOWERS" | "WOMEN" | null
    val maxDistanceKm: Int? = null,       // null = sin límite de distancia
    val filterDays: Set<String> = emptySet(),  // ISO dates, empty = any day
    val filterDiscipline: String? = null  // BOULDER | ROUTE | BOTH | null

)

data class MeetupDetailUiState(
    val meetup: Meetup? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val joining: Boolean = false,
    val leaving: Boolean = false,
    /** Enlace de invitación (solo miembros): permite unirse sin relación de
     *  follows. Espejo de MeetupDetailView.swift — Android no lo cargaba y el
     *  texto de compartir se quedaba en "búscala en Cumbre" (Álvaro,
     *  2026-08-24: paridad con iOS). */
    val inviteLink: String? = null,
    /** Se ha salido de una que ya no se puede volver a ver: se vuelve a la lista. */
    val gone: Boolean = false
)

@HiltViewModel
class MeetupsViewModel @Inject constructor(
    private val getMeetups: GetMeetupsUseCase,
    private val getMeetup: GetMeetupUseCase,
    private val createMeetup: CreateMeetupUseCase,
    private val joinMeetup: JoinMeetupUseCase,
    private val leaveMeetup: LeaveMeetupUseCase,
    private val deleteMeetupUseCase: DeleteMeetupUseCase,
    private val updateMeetup: UpdateMeetupUseCase,
    private val kickMeetupMember: KickMeetupMemberUseCase,
    private val reportMeetup: ReportMeetupUseCase,
    private val getMeetupAlert: GetMeetupAlertUseCase,
    private val updateMyGearUseCase: UpdateMyGearUseCase,
    private val searchSchoolsUseCase: SearchSchoolsUseCase,
    private val getRangeScores: GetRangeScoresUseCase,
    private val getMyProfile: GetMyProfileUseCase,
    private val locationProvider: LocationProvider,
    private val photoUploader: PhotoUploader,
    private val fileReader: com.meteomontana.android.domain.port.FileReader,
    private val getCachedGyms: com.meteomontana.android.domain.usecase.gym.GetCachedGymsUseCase,
    private val getInviteLink: com.meteomontana.android.domain.usecase.meetups.GetMeetupInviteLinkUseCase,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("meetup_filters", Context.MODE_PRIVATE)

    private val _list = MutableStateFlow(loadSavedFilters())
    private val _userLat = MutableStateFlow<Double?>(null)
    private val _userLon = MutableStateFlow<Double?>(null)
    val userLat = _userLat.asStateFlow()
    val userLon = _userLon.asStateFlow()
    val listState = _list.asStateFlow()

    private val _detail = MutableStateFlow(MeetupDetailUiState())
    val detailState = _detail.asStateFlow()

    private val _createError = MutableStateFlow<String?>(null)
    val createError = _createError.asStateFlow()

    /** Crear quedada está en pausa: aviso del servidor (puede ser null = texto de siempre); null = no hay aviso. */
    private val _createPaused = MutableStateFlow<FeatureNotice?>(null)
    val createPaused = _createPaused.asStateFlow()

    // RC3: gate de género (No Mixto exige perfil Mujer). En vez de un texto de
    // error críptico, las pantallas muestran un DIÁLOGO explicativo con botón a
    // Editar perfil. Se activa al crear/unirse y lo consume la UI.
    private val _genderGate = MutableStateFlow(false)
    val genderGate = _genderGate.asStateFlow()
    fun clearGenderGate() { _genderGate.value = false }

    private val _myGender = MutableStateFlow<String?>(null)
    val myGender = _myGender.asStateFlow()

    /** Mi mochila del perfil (JSON): cuenta como material disponible en las quedadas donde estoy. */
    private val _myMochila = MutableStateFlow<String?>(null)
    val myMochila = _myMochila.asStateFlow()

    init {
        loadMeetups(relation = _list.value.filterRelation)
        refreshMe()
        refreshLocation()
    }

    /** Mi género y mi mochila: se vuelven a leer al volver, que se cambian en Editar perfil. */
    fun refreshMe() {
        viewModelScope.launch {
            try { val me = getMyProfile(); _myGender.value = me.gender; _myMochila.value = me.gearJson }
            catch (_: Exception) {}
        }
    }

    /** Al abrir y cuando se acaba de dar el permiso. */
    fun refreshLocation() {
        viewModelScope.launch {
            try {
                val loc = locationProvider.current()
                if (loc != null) { _userLat.value = loc.lat; _userLon.value = loc.lon }
            } catch (_: Exception) {}
        }
    }

    private var loading: Job? = null

    /** Con qué filtros del servidor se pidió lo que se ve. */
    private var shownFor: List<String?> = emptyList()

    fun loadMeetups(
        schoolId: String? = _list.value.filterSchoolId,
        schoolName: String? = _list.value.filterSchoolName,
        date: String? = _list.value.filterDate,
        relation: String? = _list.value.filterRelation
    ) {
        val asked = listOf(schoolId, date, relation)
        _list.update { it.copy(isLoading = true, error = null, filterSchoolId = schoolId,
            filterSchoolName = schoolName, filterDate = date, filterRelation = relation) }
        // Solo vale la última: la respuesta de un filtro ya quitado no puede pisar la de ahora.
        loading?.cancel()
        loading = viewModelScope.launch {
            try {
                val result = getMeetups.execute(schoolId, date, relation)
                shownFor = asked
                _list.update { it.copy(meetups = result, isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Si falla con un filtro nuevo, lo que se veía no lo cumple: no se puede quedar en pantalla.
                _list.update { it.copy(meetups = if (shownFor == asked) it.meetups else emptyList(), isLoading = false, error = e.toUserMessage()) }
            }
        }
    }

    /** Al volver a la lista (tras crear, apuntarse o borrar una): se pone al día sin vaciarla ni avisar si falla. */
    fun refreshQuietly() {
        val now = _list.value
        if (now.isLoading) return
        viewModelScope.launch {
            val fresh = runCatching { getMeetups.execute(now.filterSchoolId, now.filterDate, now.filterRelation) }.getOrNull() ?: return@launch
            // Si entretanto se ha cambiado un filtro, esta respuesta ya no vale.
            val asked = listOf(now.filterSchoolId, now.filterDate, now.filterRelation)
            _list.update {
                if (it.isLoading || listOf(it.filterSchoolId, it.filterDate, it.filterRelation) != asked) return@launch
                it.copy(meetups = fresh, error = null)
            }
            shownFor = asked
        }
    }

    fun loadMeetup(id: String) {
        _detail.update { it.copy(isLoading = true, error = null, inviteLink = null) }
        viewModelScope.launch {
            try {
                getMeetup.saved(id)?.let { saved -> _detail.update { if (it.meetup == null) it.copy(meetup = saved) else it } }
                val result = checkNotNull(getMeetup.execute(id)) { "Quedada sin datos" }
                _detail.update { it.copy(meetup = result, isLoading = false) }
                // Enlace de invitación (si somos miembros): para el botón de
                // compartir. Igual que iOS: se pide aparte y en silencio, no
                // bloquea la carga de la quedada si falla.
                if (result.joined) {
                    val link = runCatching { getInviteLink.execute(id) }.getOrNull()
                    _detail.update { it.copy(inviteLink = link) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sin red vale la copia y no se llega aquí: es que ya no existe o no se puede ver.
                _detail.update { it.copy(meetup = null, isLoading = false, error = e.toUserMessage()) }
            }
        }
    }

    /** Al volver a la ficha: quién va puede haber cambiado. Sin avisar si falla. */
    fun refreshDetail() {
        val now = _detail.value
        val id = now.meetup?.id ?: return
        if (now.isLoading || now.joining || now.leaving) return
        viewModelScope.launch {
            val fresh = runCatching { getMeetup.execute(id) }.getOrNull() ?: return@launch
            _detail.update { if (it.meetup?.id == id && !it.joining && !it.leaving) it.copy(meetup = fresh) else it }
        }
    }

    fun join(id: String) {
        _detail.update { it.copy(joining = true) }
        viewModelScope.launch {
            try {
                var updated = joinMeetup.execute(id)
                // Autorrelleno del material desde el perfil: si tienes algo
                // configurado (cuerda/grigri/cintas/crashpads), se copia solo al
                // unirte — no hace falta que lo pongas a mano. Sigue siendo
                // editable después desde "MI MATERIAL" en la quedada. Si falla
                // (o no tienes nada configurado) no bloquea el join.
                runCatching {
                    val myGear = getMyProfile().gearJson
                    if (!myGear.isNullOrBlank() && parseGear(myGear).isNotEmpty()) {
                        updated = updateMyGearUseCase.execute(id, myGear)
                    }
                }
                _detail.update { it.copy(meetup = updated, joining = false) }
                runCatching { getInviteLink.execute(id) }.getOrNull()?.let { link -> _detail.update { it.copy(inviteLink = link) } }
                // Actualizar también en la lista
                _list.update { s ->
                    s.copy(meetups = s.meetups.map { m -> if (m.id == id) updated else m })
                }
            } catch (e: Exception) {
                if (e.message?.contains("GENDER_REQUIRED") == true) {
                    _genderGate.value = true   // RC3: diálogo con CTA a Editar perfil
                    _detail.update { it.copy(joining = false) }
                } else {
                    val msg = when {
                        e.message?.contains("FOLLOW_REQUIRED") == true ->
                            AppText.get(R.string.meetups_view_model_v4_solo_puedes_unirte_si_sigues)
                        e.message?.contains("MEETUP_FULL") == true ->
                            AppText.get(R.string.meetups_view_model_v4_la_quedada_esta_completa)
                        else -> e.toUserMessage()
                    }
                    _detail.update { it.copy(joining = false, error = msg) }
                }
            }
        }
    }

    fun leave(id: String) {
        val prev = _detail.value.meetup
        _detail.update { it.copy(leaving = true) }
        viewModelScope.launch {
            try {
                leaveMeetup.execute(id)
                // Se vuelve a pedir: así quien sale deja de verse en la lista de personas. Si ya no se puede ver, no hay ficha.
                val fresh = runCatching { getMeetup.execute(id) }.getOrNull()
                _detail.update { it.copy(meetup = fresh ?: it.meetup, leaving = false, inviteLink = null, gone = fresh == null) }
                _list.update { s -> s.copy(meetups = s.meetups.mapNotNull { m -> if (m.id == id) fresh else m }) }
            } catch (e: Exception) {
                _detail.update { it.copy(meetup = prev, leaving = false, error = e.toUserMessage()) }
            }
        }
    }

    private val _savingDescription = MutableStateFlow(false)
    val savingDescription = _savingDescription.asStateFlow()

    /** Editar la descripción (solo el organizador). Actualiza el detalle al volver. */
    fun updateDescription(meetupId: String, description: String?) {
        _savingDescription.value = true
        viewModelScope.launch {
            try {
                val updated = updateMeetup.execute(meetupId, description)
                _detail.update { it.copy(meetup = updated) }
                _list.update { s ->
                    s.copy(meetups = s.meetups.map { m -> if (m.id == meetupId) updated else m })
                }
            } catch (e: Exception) {
                _detail.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _savingDescription.value = false
            }
        }
    }

    fun kick(meetupId: String, targetUid: String) {
        viewModelScope.launch {
            try {
                kickMeetupMember.execute(meetupId, targetUid)
                // Refrescar detalle
                loadMeetup(meetupId)
            } catch (e: Exception) {
                _detail.update { it.copy(error = e.toUserMessage()) }
            }
        }
    }

    fun deleteMeetup(meetupId: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                deleteMeetupUseCase.execute(meetupId)
                _list.update { s -> s.copy(meetups = s.meetups.filter { it.id != meetupId }) }
                onSuccess()
            } catch (e: Exception) {
                _detail.update { it.copy(error = e.toUserMessage()) }
            }
        }
    }

    fun create(req: CreateMeetupRequest, onSuccess: (Meetup) -> Unit, onError: () -> Unit = {}) {
        _createError.value = null
        _createPaused.value = null
        viewModelScope.launch {
            try {
                val meetup = createMeetup.execute(req)
                // La mochila del organizador cuenta desde el principio (igual que al unirse).
                runCatching {
                    val myGear = getMyProfile().gearJson
                    if (!myGear.isNullOrBlank() && parseGear(myGear).isNotEmpty()) updateMyGearUseCase.execute(meetup.id, myGear)
                }
                loadMeetups()
                onSuccess(meetup)
            } catch (e: FeatureDisabledException) {
                _createPaused.value = FeatureNotice(e.message)   // el servidor acaba de decir que está en pausa
                onError()
            } catch (e: Exception) {
                if (e.message?.contains("GENDER_REQUIRED") == true) {
                    _genderGate.value = true   // RC3: diálogo con CTA a Editar perfil
                } else {
                    _createError.value = e.toUserMessage()
                }
                onError()
            }
        }
    }

    fun report(meetupId: String, reportedUid: String?, reason: String, context: String?,
               onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                reportMeetup.execute(meetupId, reportedUid, reason, context)
                onSuccess()
            } catch (e: Exception) {
                _detail.update { it.copy(error = e.toUserMessage()) }
            }
        }
    }

    // ── Alerta de quedada nueva ──────────────────────────────────────────────

    private val _alertState = MutableStateFlow<MeetupAlertState?>(null)
    val alertState = _alertState.asStateFlow()

    fun loadAlertState() {
        viewModelScope.launch {
            try { _alertState.value = getMeetupAlert.execute() }
            catch (_: Exception) {}
        }
    }

    private val _schoolResults = MutableStateFlow<List<School>>(emptyList())
    val schoolResults = _schoolResults.asStateFlow()

    private var schoolSearch: Job? = null

    fun searchSchools(query: String) {
        // Una respuesta lenta de lo que se escribió antes no puede pisar la de ahora.
        schoolSearch?.cancel()
        if (query.length < 2) { _schoolResults.value = emptyList(); return }
        schoolSearch = viewModelScope.launch {
            try { _schoolResults.value = searchSchoolsUseCase(query, 8) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) {}
        }
    }

    fun clearSchoolSearch() { schoolSearch?.cancel(); _schoolResults.value = emptyList() }

    private val _uploadingPhoto = MutableStateFlow(false)
    val uploadingPhoto = _uploadingPhoto.asStateFlow()

    /** Sube una foto para la quedada (temporal: usa "new" como ID; el backend usará la URL tal cual). */
    fun uploadMeetupPhoto(uri: String, onResult: (String) -> Unit) {
        _uploadingPhoto.value = true
        _createError.value = null
        viewModelScope.launch {
            try {
                // readImageCompressed HORNEA la rotación EXIF en los píxeles; antes
                // se subían los bytes crudos y las fotos verticales salían de lado.
                val bytes = fileReader.readImageCompressed(
                    com.meteomontana.android.domain.model.FileRef(uri))
                val url = photoUploader.uploadMeetupPhoto(bytes, "image/jpeg", "new_${System.currentTimeMillis()}")
                onResult(url)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // La que hubiera se queda, y se dice: antes se borraba sin avisar.
                _createError.value = AppText.get(R.string.feed_photo_failed)
            } finally {
                _uploadingPhoto.value = false
            }
        }
    }

    fun updateMyGear(meetupId: String, gearJson: String) {
        viewModelScope.launch {
            try {
                val updated = updateMyGearUseCase.execute(meetupId, gearJson)
                _detail.update { it.copy(meetup = updated) }
                _list.update { s ->
                    s.copy(meetups = s.meetups.map { m -> if (m.id == meetupId) updated else m })
                }
            } catch (e: Exception) {
                _detail.update { it.copy(error = e.toUserMessage()) }
            }
        }
    }

    fun clearError() {
        _list.update { it.copy(error = null) }
        _detail.update { it.copy(error = null) }
        _createError.value = null
    }

    fun setFilterRelation(relation: String?) {
        if (relation == _list.value.filterRelation) return
        loadMeetups(relation = relation)
        saveFilters()
    }

    fun setFilterDate(date: String?) {
        loadMeetups(date = date)
    }

    fun setFilterSchool(schoolId: String?, schoolName: String?) {
        if (schoolId == _list.value.filterSchoolId) return
        loadMeetups(schoolId = schoolId, schoolName = schoolName)
    }

    fun setFilterPrivacy(privacy: String?) {
        _list.update { it.copy(filterPrivacy = privacy) }
        saveFilters()
    }

    fun setMaxDistance(km: Int?) {
        _list.update { it.copy(maxDistanceKm = km) }
        saveFilters()
    }

    fun toggleFilterDay(day: String) {
        _list.update { s ->
            val new = if (s.filterDays.contains(day)) s.filterDays - day else s.filterDays + day
            s.copy(filterDays = new)
        }
        // Los días NO se persisten (cambian cada día)
    }

    /** Los días elegidos que ya han pasado se quitan: no tienen pastilla con la que quitarlos y dejan la lista vacía. */
    fun dropPastDays(today: String = LocalDate.now().toString()) {
        _list.update { it.copy(filterDays = MeetupFilterDays.upcoming(it.filterDays, today)) }
    }

    /** Quita todos los filtros con una sola petición, y solo si cambia lo que filtra el servidor. */
    fun clearFilters() {
        val before = _list.value
        _list.update { it.copy(filterPrivacy = null, maxDistanceKm = null, filterDiscipline = null, filterDays = emptySet()) }
        if (before.filterRelation != null || before.filterSchoolId != null) loadMeetups(schoolId = null, schoolName = null, relation = null)
        saveFilters()
    }

    fun clearFilterDays() {
        _list.update { it.copy(filterDays = emptySet()) }
    }

    fun setFilterDiscipline(discipline: String?) {
        _list.update { it.copy(filterDiscipline = discipline) }
        saveFilters()
    }

    fun getUserLat(): Double? = _userLat.value
    fun getUserLon(): Double? = _userLon.value

    private fun listing() = MeetupListing(gymCoords().mapValues { (_, c) -> MeetupSpot(c.first, c.second) })

    fun spotOf(meetup: Meetup): MeetupSpot? = listing().spotOf(meetup)

    fun distanceToMeetup(meetup: Meetup): Double? {
        val lat = _userLat.value ?: return null
        val lon = _userLon.value ?: return null
        return listing().distanceKm(meetup, MeetupSpot(lat, lon))
    }

    // ── Scores de días para el formulario de crear quedada ─────────────────
    private val _dayScores = MutableStateFlow<Map<String, Int>>(emptyMap())
    val dayScores = _dayScores.asStateFlow()

    fun loadMeetupDayScores(schoolId: String, days: Collection<String>) {
        if (schoolId.isBlank() || days.isEmpty()) { _dayScores.value = emptyMap(); return }
        viewModelScope.launch {
            try {
                val results = getRangeScores(listOf(schoolId), days.toList())
                val school = results.firstOrNull() ?: return@launch
                _dayScores.value = school.days.associate { it.date to it.score }
            } catch (_: Exception) {}
        }
    }

    fun loadAllDayScores(schoolIds: List<String>, days: List<String>) {
        if (schoolIds.isEmpty() || days.isEmpty()) { _dayScores.value = emptyMap(); return }
        viewModelScope.launch {
            try {
                val results = getRangeScores(schoolIds, days)
                val map = mutableMapOf<String, Int>()
                results.forEach { school ->
                    school.days.forEach { day ->
                        map["${school.id}_${day.date}"] = day.score
                    }
                }
                _dayScores.value = map
            } catch (_: Exception) {}
        }
    }

    /** Coordenadas de los rocódromos (copia local del catálogo) para pintar y filtrar por distancia sus quedadas. */
    fun gymCoords(): Map<Long, Pair<Double, Double>> = getCachedGyms().associate { it.id to (it.lat to it.lon) }

    fun clearDayScores() { _dayScores.value = emptyMap() }

    // ── Persistir filtros ────────────────────────────────────────────────────

    private fun saveFilters() {
        val s = _list.value
        prefs.edit()
            .putString("relation", s.filterRelation)
            .putString("privacy", s.filterPrivacy)
            .putInt("maxDistanceKm", s.maxDistanceKm ?: -1)
            .putString("discipline", s.filterDiscipline)
            .apply()
    }

    private fun loadSavedFilters(): MeetupsUiState {
        val relation = prefs.getString("relation", null)
        val privacy = prefs.getString("privacy", null)
        val distRaw = prefs.getInt("maxDistanceKm", -1)
        // Sin elegir nada, todas: un límite puesto de serie escondía quedadas sin decirlo.
        val dist = distRaw.takeIf { it > 0 }
        val discipline = prefs.getString("discipline", null)
        return MeetupsUiState(
            filterRelation = relation,
            filterPrivacy = privacy,
            maxDistanceKm = dist,
            filterDiscipline = discipline
        )
    }
}
