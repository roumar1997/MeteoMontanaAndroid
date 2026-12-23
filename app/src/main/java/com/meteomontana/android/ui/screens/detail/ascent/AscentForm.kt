package com.meteomontana.android.ui.screens.detail.ascent

import android.net.Uri
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.domain.usecase.journal.styleAttempts
import com.meteomontana.android.ui.components.ALL_GRADES
import com.meteomontana.android.ui.components.gradeParts
import com.meteomontana.android.ui.components.nextGradeVote
import java.time.LocalDate

/** La línea que se va a apuntar o, con [entry], la que ya estaba apuntada y se corrige. [index] es su posición dentro de su foto. */
internal data class PendingAscent(
    val block: Block, val line: BlockLine, val index: Int, val schoolName: String, val sectorName: String?,
    val wasProject: Boolean, val entry: JournalSession? = null
) {
    val editing: Boolean get() = entry != null
}

/** Lo elegido en la página «Hecho». */
internal data class AscentForm(
    val date: LocalDate, val style: StyleAttempts = StyleAttempts(flash = false, attempts = null),
    /** null = aún no se ha tocado el grado (se enseña el voto que hubiera). */
    val vote: Vote? = null,
    val share: Boolean = false, val caption: String = "", val photo: Uri? = null
) {
    /** El grado que se vota; [grade] null = quitar la elección. */
    data class Vote(val grade: String?)

    /** Una foto solo existe en el feed: ponerla enciende «Compartir», si se puede publicar. */
    fun withPhoto(uri: Uri?, canShare: Boolean) = copy(photo = uri, share = share || (uri != null && canShare))

    companion object {
        fun of(ascent: PendingAscent, today: LocalDate, share: Boolean): AscentForm {
            val entry = ascent.entry ?: return AscentForm(today, share = share)
            // Al corregir, el feed sale apagado: ya se decidió en su día.
            return AscentForm(entry.day() ?: today, entry.styleAttempts())
        }
    }
}

internal fun JournalSession.day(): LocalDate? = runCatching { LocalDate.parse(date.take(10)) }.getOrNull()

/** El grado de la línea y sus dos vecinos; vacío si no tiene uno conocido (sin grado o doble). */
internal fun nearGrades(grade: String?): List<String> {
    val i = ALL_GRADES.indexOf(grade?.trim()?.lowercase())
    return if (i < 0) emptyList() else (i - 1..i + 1).mapNotNull { ALL_GRADES.getOrNull(it) }
}

/** Voto que queda al pulsar [g]: como [nextGradeVote], pero pulsar el único elegido lo quita. */
internal fun nextAscentVote(g: String, current: String?): String? {
    val parts = gradeParts(current)
    return if (parts.size == 1 && g in parts) null else nextGradeVote(g, current)
}

/** El último ascenso apuntado de cada línea de la piedra. Las entradas antiguas no llevan línea: se buscan por nombre. */
internal fun ascentsByLine(block: Block, journal: List<JournalSession>): Map<String, JournalSession> {
    val done = journal.filter { it.status != "PROJECT" && it.schoolId == block.schoolId }.sortedByDescending { it.date }
    return block.lines.mapNotNull { line ->
        val entry = done.firstOrNull { it.lineId == line.id }
            ?: done.firstOrNull { it.lineId == null && line.name.isNotBlank() && it.blockName.trim().equals(line.name.trim(), ignoreCase = true) }
        entry?.let { line.id to it }
    }.toMap()
}
