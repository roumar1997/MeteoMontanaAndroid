package com.meteomontana.android.data.cache

import com.meteomontana.android.data.api.dto.SchoolScoreDto
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.port.KeyValueStore
import kotlinx.datetime.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Notas de hoy de cada escuela, guardadas [TTL_MILLIS] (30 min: la nota sale de la previsión, que cambia cada hora), y nunca más allá de su hora: las barras empiezan en la de ahora.
 * Viven en memoria y en el [KeyValueStore], así «Todas» sale al instante también al reabrir la app.
 * Un fallo al leer o escribir se traga: la caché solo acelera, nunca debe tumbar la pantalla.
 */
class TodayScoresCache(
    private val store: KeyValueStore? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private var loaded = false
    private val entries = HashMap<String, Entry>()

    @Serializable
    private data class Entry(val savedAt: Long, val score: SchoolScoreDto)

    @Serializable
    private data class Stored(val entries: Map<String, Entry> = emptyMap())

    /** Las notas guardadas y aún frescas de [ids]. */
    fun fresh(ids: List<String>): Map<String, SchoolScore> {
        load()
        val limit = now() - TTL_MILLIS
        return ids.mapNotNull { id -> entries[id]?.takeIf { it.savedAt >= limit && it.savedAt / HOUR_MILLIS == now() / HOUR_MILLIS }?.let { id to it.score.toDomain() } }.toMap()
    }

    fun put(scores: List<SchoolScore>) {
        if (scores.isEmpty()) return
        load()
        val stamp = now()
        scores.forEach { entries[it.id] = Entry(stamp, it.toDto()) }
        entries.values.removeAll { it.savedAt < stamp - TTL_MILLIS }
        runCatching { store?.putString(KEY, JSON.encodeToString(Stored(entries))) }
    }

    fun clear() {
        entries.clear()
        loaded = true
        runCatching { store?.putString(KEY, JSON.encodeToString(Stored())) }
    }

    private fun load() {
        if (loaded) return
        loaded = true
        val raw = runCatching { store?.getString(KEY) }.getOrNull() ?: return
        runCatching { JSON.decodeFromString<Stored>(raw) }.getOrNull()?.let { entries.putAll(it.entries) }
    }

    private fun SchoolScore.toDto() = SchoolScoreDto(id, todayScore, hourlyScores, dryRock, rainMm, rainProb,
        hourlyRain, hourlyWind, hourlyGusts, hourlyWindDirection)

    companion object {
        const val HOUR_MILLIS = 3_600_000L
        const val TTL_MILLIS = 30 * 60 * 1000L
        private const val KEY = "today_scores_v1"
        private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    }
}
