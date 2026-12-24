package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.usecase.gym.SearchBoardProblemsUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolsUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import com.meteomontana.android.domain.usecase.schools.SearchLinesUseCase
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.SearchText
import kotlinx.coroutines.CancellationException

data class SchoolChoice(val school: School, val km: Int?, val score: Int?)
data class BoardChoice(val board: BoardKind, val name: String, val grade: String, val angle: Int?)

/** Lo que se puede mandar a un chat: tus líneas o cualquiera que busques, escuelas, bloques de board y quedadas. */
class ChatSendables(
    private val getMyLines: GetMyLinesUseCase,
    private val searchLines: SearchLinesUseCase,
    private val getSchools: GetSchoolsUseCase,
    private val getTodayScores: GetTodayScoresUseCase,
    private val searchBoards: SearchBoardProblemsUseCase,
    private val getMeetups: GetMeetupsUseCase?
) {
    private var myLines: List<MyLine>? = null
    private var allSchools: List<SchoolChoice>? = null

    /** Sin escribir nada, tus proyectos y lo último que hiciste. */
    @Throws(Exception::class)
    suspend fun lines(query: String): List<MyLine> = query.trim().let { q ->
        if (q.length < MIN_CHARS) myLines ?: orEmpty { getMyLines() }.also { if (it.isNotEmpty()) myLines = it }
        else orEmpty { searchLines(q) }.filter { it.lineId != null }.map { MyLine(it, done = false) }
    }

    /** Las más cercanas primero si se sabe dónde está la persona. Aún sin la nota de hoy: ver [withScores]. */
    @Throws(Exception::class)
    suspend fun schools(query: String, lat: Double?, lon: Double?): List<SchoolChoice> {
        val all = allSchools ?: orEmpty { getSchools() }
            .map { s -> SchoolChoice(s, if (lat != null && lon != null) Geo.haversineKm(lat, lon, s.lat, s.lon).toInt() else null, null) }
            .sortedWith(compareBy({ it.km ?: Int.MAX_VALUE }, { it.school.name }))
            .also { if (it.isNotEmpty()) allSchools = it }
        return all.filter { it.school.name.plain().contains(query.plain()) }.take(MAX_SCHOOLS)
    }

    /** Las mismas con su nota de hoy; si no llega, se quedan como estaban. */
    @Throws(Exception::class)
    suspend fun withScores(shown: List<SchoolChoice>): List<SchoolChoice> {
        val missing = shown.filter { it.score == null }.map { it.school.id }
        if (missing.isEmpty()) return shown
        val scores = orEmpty { getTodayScores(missing) }.associate { it.id to it.todayScore }
        allSchools = allSchools?.map { it.copy(score = it.score ?: scores[it.school.id]) }
        return shown.map { it.copy(score = it.score ?: scores[it.school.id]) }
    }

    /** Sin escribir nada, los últimos que apuntaste. */
    @Throws(Exception::class)
    suspend fun boards(query: String): List<BoardChoice> = query.trim().let { q ->
        if (q.length < MIN_CHARS) searchBoards.recent().map { BoardChoice(it.problem.board, it.problem.name, it.problem.grade, null) }
        else BoardKind.selectable.flatMap { kind -> orEmpty { searchBoards.search(kind, q) }.map { BoardChoice(kind, it.name, it.grade, it.angle) } }
    }

    /** Primero a las que vas. */
    @Throws(Exception::class)
    suspend fun meetups(query: String): List<Meetup> =
        orEmpty { getMeetups?.execute().orEmpty() }.filter { (it.name + " " + (it.placeName ?: it.schoolName).orEmpty()).plain().contains(query.plain()) }
            .sortedByDescending { it.joined }

    private fun String.plain() = SearchText.normalize(trim())

    private suspend fun <T> orEmpty(load: suspend () -> List<T>): List<T> =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

    private companion object {
        const val MIN_CHARS = 2
        const val MAX_SCHOOLS = 25
    }
}

/** El mensaje que se manda por cada cosa: su pie y su enlace. */
object ChatCaptions {
    fun line(line: LineSearchHit, base: String): String =
        compose(ChatLink.Line(line.schoolId, line.lineId.orEmpty()), base, line.lineName, line.grade?.uppercase(), line.schoolName)

    fun school(school: School, base: String): String = compose(ChatLink.School(school.id), base, school.name)

    fun meetup(meetup: Meetup, base: String): String = compose(ChatLink.Meetup(meetup.id), base, meetup.name, meetup.placeName ?: meetup.schoolName)

    fun board(b: BoardChoice, base: String): String =
        compose(ChatLink.Board(b.board.wire, b.name, b.grade, b.angle), base, b.name, b.grade.uppercase(), boardName(b.board.wire))

    fun boardName(wire: String): String = wire.lowercase().replaceFirstChar { it.uppercase() }

    private fun compose(link: ChatLink, base: String, vararg caption: String?) =
        ChatLinks.compose(caption.filterNot { it.isNullOrBlank() }.joinToString(" · "), link, base)
}
