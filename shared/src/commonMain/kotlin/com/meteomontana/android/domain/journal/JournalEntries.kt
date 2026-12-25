package com.meteomontana.android.domain.journal

import com.meteomontana.android.domain.model.JournalSession

/** Qué entradas del diario tocan al apuntar, repetir o quitar una línea. Lo usan las dos apps y sus colas sin conexión. */
object JournalEntries {
    private const val PROJECT = "PROJECT"

    /**
     * Las entradas de una línea (hechas o, con [project], en proyecto): las suyas por su id y las antiguas sin él que se llamen igual.
     * Nunca la de otra línea que solo comparta el nombre.
     */
    fun ofLine(journal: List<JournalSession>, schoolId: String, lineId: String?, viaName: String, project: Boolean = false): List<JournalSession> {
        val byName = journalViaKey(schoolId, null, viaName)
        return journal.filter { e ->
            (e.status == PROJECT) == project && (
                (!lineId.isNullOrBlank() && e.lineId == lineId) || (e.lineId.isNullOrBlank() && journalViaKey(e.schoolId, null, e.blockName) == byName)
            )
        }
    }

    /** Ya está apuntada ese mismo día: subirla otra vez la duplicaría. Otro día es otra repetición, y un proyecto no es un «hecho». */
    fun isRepeated(journal: List<JournalSession>, key: String, date: String, status: String?): Boolean =
        matching(journal, key).any { (it.status == PROJECT) == (status == PROJECT) && (status == PROJECT || it.date.take(10) == date.take(10)) }

    /** Al subir un «hecho», los proyectos de esa línea que quedan atrás. */
    fun projectsLeftBehind(journal: List<JournalSession>, key: String, status: String?): List<JournalSession> =
        if (status == PROJECT) emptyList() else matching(journal, key).filter { it.status == PROJECT }

    /** Lo que borra un «quitar» que esperaba conexión: todas las veces que está hecha o, si solo era un proyecto, el proyecto. */
    fun toDelete(journal: List<JournalSession>, key: String): List<JournalSession> {
        val all = matching(journal, key)
        return all.filter { it.status != PROJECT }.ifEmpty { all }
    }

    private fun matching(journal: List<JournalSession>, key: String) = journal.filter { journalViaKey(it.schoolId, it.lineId, it.blockName) == key }
}
