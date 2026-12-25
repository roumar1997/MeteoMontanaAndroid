package com.meteomontana.android.ui.screens.detail.ascent

import android.net.Uri
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.domain.usecase.journal.styleAttempts
import java.time.LocalDate

/** La línea que se va a apuntar o, con [entry], la que ya estaba apuntada y se corrige. [index] es su posición dentro de su foto. */
internal data class PendingAscent(
    val block: Block, val line: BlockLine, val index: Int, val schoolName: String, val sectorName: String?,
    val wasProject: Boolean, val entry: JournalSession? = null,
    /** Ya está hecha: primero se pregunta qué se quiere. [entry] puede faltar si aún no se ha enviado. */
    val done: Boolean = false
) {
    val editing: Boolean get() = entry != null
}

/** Lo elegido en la página «Hecho». */
internal data class AscentForm(
    val date: LocalDate, val style: StyleAttempts = StyleAttempts(flash = false, attempts = null),
    /** null = aún no se ha tocado el grado (se enseña el voto que hubiera). */
    val vote: Vote? = null,
    /** Siempre empieza apagado: solo se publica lo que se enciende aquí. */
    val share: Boolean = false, val caption: String = "", val photo: Uri? = null
) {
    /** El grado que se vota; [grade] null = quitar la elección. */
    data class Vote(val grade: String?)

    companion object {
        fun of(ascent: PendingAscent, today: LocalDate): AscentForm {
            val entry = ascent.entry ?: return AscentForm(today)
            return AscentForm(entry.day() ?: today, entry.styleAttempts())
        }
    }
}

internal fun JournalSession.day(): LocalDate? = runCatching { LocalDate.parse(date.take(10)) }.getOrNull()