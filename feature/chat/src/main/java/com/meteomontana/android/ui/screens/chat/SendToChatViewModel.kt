package com.meteomontana.android.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ChatLinks
import com.meteomontana.android.domain.chat.GetMyLinesUseCase
import com.meteomontana.android.domain.chat.MyLine
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.gym.SearchBoardProblemsUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolsUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.ui.share.shareBaseUrl
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.Normalizer
import javax.inject.Inject

data class SchoolChoice(val school: School, val km: Int?, val score: Int?)
data class BoardChoice(val board: BoardKind, val name: String, val grade: String, val angle: Int?)

/** null en una lista: aún se está cargando. */
data class SendToChatUi(
    val query: String = "",
    val lines: List<MyLine>? = null,
    val schools: List<SchoolChoice>? = null,
    val boards: List<BoardChoice>? = null,
    val meetups: List<Meetup>? = null
)

/** Lo que se puede mandar a un chat: tus líneas o cualquiera que busques, escuelas, bloques de board y quedadas. */
@HiltViewModel
class SendToChatViewModel @Inject constructor(
    private val getMyLines: GetMyLinesUseCase,
    private val searchLines: SearchLinesUseCase,
    private val getSchools: GetSchoolsUseCase,
    private val getTodayScores: GetTodayScoresUseCase,
    private val searchBoards: SearchBoardProblemsUseCase,
    private val getMeetups: GetMeetupsUseCase,
    private val location: LocationProvider
) : ViewModel() {
    private val _ui = MutableStateFlow(SendToChatUi())
    val ui: StateFlow<SendToChatUi> = _ui.asStateFlow()

    private var search: Job? = null
    private var myLines: List<MyLine>? = null
    private var allSchools: List<SchoolChoice>? = null

    /** Cambia lo escrito y busca; con [now] no espera a que se deje de teclear. */
    fun find(kind: SendKind, query: String, now: Boolean = false) {
        _ui.update { it.copy(query = query) }
        search?.cancel()
        search = viewModelScope.launch {
            if (!now) delay(PAUSE)
            when (kind) {
                SendKind.LINE -> _ui.value.query.trim().let { q -> val found = lines(q); _ui.update { it.copy(lines = found) } }
                SendKind.SCHOOL -> showSchools(query)
                SendKind.BOARD -> boards(query.trim()).let { found -> _ui.update { it.copy(boards = found) } }
                SendKind.MEETUP -> meetups(query).let { found -> _ui.update { it.copy(meetups = found) } }
            }
        }
    }

    private suspend fun lines(query: String): List<MyLine> =
        if (query.length < MIN_CHARS) myLines ?: orEmpty { getMyLines() }.also { myLines = it }
        else orEmpty { searchLines(query) }.filter { it.lineId != null }.map { MyLine(it, done = false) }

    private suspend fun showSchools(query: String) {
        val all = allSchools ?: loadSchools().also { allSchools = it }
        val shown = all.filter { it.school.name.plain().contains(query.plain()) }.take(MAX_SCHOOLS)
        _ui.update { it.copy(schools = shown) }
        val missing = shown.filter { it.score == null }.map { it.school.id }
        if (missing.isEmpty()) return
        val scores = orEmpty { getTodayScores(missing) }.associate { it.id to it.todayScore }
        allSchools = all.map { it.copy(score = it.score ?: scores[it.school.id]) }
        _ui.update { s -> s.copy(schools = shown.map { it.copy(score = it.score ?: scores[it.school.id]) }) }
    }

    private suspend fun loadSchools(): List<SchoolChoice> {
        val at = try { location.current() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        return orEmpty { getSchools() }.map { s -> SchoolChoice(s, at?.let { Geo.haversineKm(it.lat, it.lon, s.lat, s.lon).toInt() }, null) }
            .sortedWith(compareBy({ it.km ?: Int.MAX_VALUE }, { it.school.name }))
    }

    private suspend fun boards(query: String): List<BoardChoice> =
        if (query.length < MIN_CHARS) searchBoards.recent().map { BoardChoice(it.problem.board, it.problem.name, it.problem.grade, null) }
        else BoardKind.selectable.flatMap { kind -> orEmpty { searchBoards.search(kind, query) }.map { BoardChoice(kind, it.name, it.grade, it.angle) } }

    private suspend fun meetups(query: String): List<Meetup> =
        orEmpty { getMeetups.execute() }.filter { (it.name + " " + (it.placeName ?: it.schoolName).orEmpty()).plain().contains(query.plain()) }
            .sortedByDescending { it.joined }

    private suspend fun <T> orEmpty(load: suspend () -> List<T>): List<T> =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

    companion object {
        private const val PAUSE = 300L
        private const val MIN_CHARS = 2
        private const val MAX_SCHOOLS = 25

        private fun String.plain() = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")

        fun message(line: LineSearchHit): String = compose(
            ChatLink.Line(line.schoolId, line.lineId.orEmpty()), line.lineName, line.grade?.uppercase(), line.schoolName
        )

        fun message(school: School): String = compose(ChatLink.School(school.id), school.name)
        fun message(meetup: Meetup): String = compose(ChatLink.Meetup(meetup.id), meetup.name, meetup.placeName ?: meetup.schoolName)
        fun message(b: BoardChoice): String =
            compose(ChatLink.Board(b.board.wire, b.name, b.grade, b.angle), b.name, b.grade.uppercase(), boardName(b.board.wire))

        private fun compose(link: ChatLink, vararg caption: String?) =
            ChatLinks.compose(caption.filterNot { it.isNullOrBlank() }.joinToString(" · "), link, shareBaseUrl())
    }
}
