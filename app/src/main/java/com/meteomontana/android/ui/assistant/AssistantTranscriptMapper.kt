package com.meteomontana.android.ui.assistant

import com.meteomontana.android.presentation.assistant.AssistantLabels
import com.meteomontana.android.presentation.assistant.*
import com.meteomontana.android.data.api.dto.AssistantSnapshotCodec
import com.meteomontana.android.domain.model.AssistantMessagePayload
import com.meteomontana.android.domain.model.AssistantUnderstood
import com.meteomontana.android.util.CatalogLabels

/** Pasa la conversación del asistente a lo que se guarda en el móvil y de vuelta (con sus tarjetas). */
internal object AssistantTranscriptMapper {

    /** Los mensajes guardados como mensajes del chat; [newId] da un id nuevo a cada uno. */
    fun restore(saved: StoredAssistantConversation, newId: () -> Long): List<AssistantMessage> = saved.messages.map { m ->
        val payload = m.payload?.let { runCatching { AssistantSnapshotCodec.decode(it) }.getOrNull() }
        AssistantMessage(
            id = newId(), isUser = m.isUser, text = m.text, chips = m.chips,
            recommendation = payload?.recommendation, breakdown = payload?.breakdown, weather = payload?.weather,
            hits = payload?.hits.orEmpty(), hitsTotal = payload?.hitsTotal ?: 0,
            createdAt = m.createdAt, restored = true
        )
    }

    /** La conversación (textos, etiquetas y tarjetas) lista para guardarse unas horas, solo en el móvil. */
    fun toStored(uid: String, messages: List<AssistantMessage>, previous: AssistantUnderstood?) = StoredAssistantConversation(
        uid = uid, savedAt = System.currentTimeMillis(),
        messages = messages.map { StoredAssistantConversation.Message(it.isUser, it.text, it.chips, payload(it), it.createdAt) },
        previous = previous?.let { StoredAssistantConversation.Understood.from(it) }
    )

    /** Tarjetas del mensaje como texto (null si no tiene). Se guardan TODAS las vías que se enseñan (hasta 300). */
    private fun payload(m: AssistantMessage): String? {
        if (!m.hasCards) return null
        val p = AssistantMessagePayload(m.recommendation, m.breakdown, m.hits.take(300), m.hitsTotal, m.weather)
        return runCatching { AssistantSnapshotCodec.encode(p) }.getOrNull()
    }
}

/** Etiquetas del catálogo (roca, región, orientación) en el idioma de la app, para el presentador. */
internal object CatalogLabelsAdapter : AssistantLabels {
    override fun rock(raw: String) = CatalogLabels.rock(raw)
    override fun region(raw: String) = CatalogLabels.region(raw)
    override fun aspect(code: String) = CatalogLabels.aspect(code)
}
