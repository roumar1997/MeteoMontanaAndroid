package com.meteomontana.android.data.api.dto

import kotlinx.serialization.Serializable

@Serializable
data class JournalSessionDto(
    val id: String,
    val schoolId: String? = null,
    val schoolName: String? = null,
    val sector: String? = null,
    val blockName: String,
    val grade: String? = null,
    val notes: String? = null,
    val date: String,
    val createdAt: String,
    val discipline: String = "BOULDER",
    val lineId: String? = null,
    val status: String = "DONE",     // DONE | PROJECT
    // Estilo de ascensión, independientes entre sí (Rodrigo, 2026-08-21).
    val aVista: Boolean = false,
    val alFlash: Boolean = false,
    /** Intentos (1 a 99) o null si no lo dijo; servidores antiguos no lo mandan. */
    val attempts: Int? = null,
    /** Desde cuándo era proyecto («AAAA-MM-DD») antes de salir; null si no lo era o si el servidor es antiguo. */
    val projectSince: String? = null
)

@Serializable
data class CreateJournalRequest(
    val schoolId: String? = null,
    val schoolName: String? = null,
    val sector: String? = null,
    val blockName: String,
    val grade: String? = null,
    val notes: String? = null,
    val date: String,
    val discipline: String? = null,  // BOULDER (bloque) / ROUTE (vía)
    val lineId: String? = null,      // id estable de la vía marcada
    val status: String? = null,      // DONE | PROJECT; default DONE si null
    // No-nulos (a diferencia de status/discipline): así el init generado
    // para Swift no expone KotlinBoolean?, que es incómodo de construir
    // desde las apps — false es un default seguro (Rodrigo, 2026-08-21).
    val aVista: Boolean = false,
    val alFlash: Boolean = false,
    /** Intentos (opcional): null = no lo dijo. */
    val attempts: Int? = null,
    /** Al pasar de proyecto a hecha: desde cuándo lo era («AAAA-MM-DD»). La entrada del proyecto se borra, y sin esto no quedaría rastro. */
    val projectSince: String? = null
)

/** [attempts]: null = no tocar los intentos, 0 = quitarlos, 1 a 99 = ponerlos. */
@Serializable
data class UpdateJournalStyleRequest(val aVista: Boolean, val alFlash: Boolean, val attempts: Int? = null)

@Serializable
data class JournalStatsDto(
    val blockCount: Int,
    val boulderCount: Int = 0,
    val routeCount: Int = 0,
    val schoolCount: Int,
    val maxGrade: String? = null,
    val maxBoulderGrade: String? = null,
    val maxRouteGrade: String? = null,
    val bySchool: List<SchoolStatsDto>,
    val projectCount: Int = 0,
    val projectBoulderCount: Int = 0,
    val projectRouteCount: Int = 0
)

@Serializable
data class SchoolStatsDto(
    val schoolName: String,
    val blockCount: Int,
    val maxGrade: String? = null
)

@Serializable
data class NoteDto(
    val id: String,
    val schoolId: String,
    val text: String,
    val author: String? = null,
    val uid: String,
    val createdAt: String,
    val upvotesCount: Int,
    val downvotesCount: Int,
    /** Voto del usuario que consulta: 1, -1 o 0. */
    val myVote: Int = 0,
    /** URL pública de la foto adjunta (Firebase Storage). Null si no hay foto. */
    val photoUrl: String? = null,
    /** Datos del autor para dibujar la nota como una publicacion del feed (aditivos). */
    val authorUsername: String? = null,
    val authorPhotoUrl: String? = null
)

@Serializable
data class CreateNoteRequest(val text: String, val photoUrl: String? = null)
