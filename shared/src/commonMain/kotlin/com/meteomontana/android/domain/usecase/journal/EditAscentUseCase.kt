package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.domain.repository.JournalRepository

/** Cómo salió un ascenso ya apuntado, en la misma forma que lo elige la pantalla «Hecho». */
fun JournalSession.styleAttempts(): StyleAttempts = StyleAttempts(flash = alFlash && !aVista, attempts = attempts, onsight = aVista)

/** Cambia el día y cómo salió un ascenso ya apuntado. Solo manda al servidor lo que de verdad cambió. */
class EditAscentUseCase(private val repo: JournalRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(entry: JournalSession, date: String, style: StyleAttempts) {
        val before = entry.styleAttempts()
        if (date != entry.date.take(ISO_DAY)) repo.updateJournalDate(entry.id, date)
        if (style == before) return
        // Para el servidor null = no tocar los intentos y 0 = quitarlos.
        val attempts = if (style.attempts == before.attempts) null else style.attempts ?: 0
        repo.updateJournalStyle(entry.id, style.onsight, style.flash, attempts)
    }

    private companion object {
        const val ISO_DAY = 10
    }
}
