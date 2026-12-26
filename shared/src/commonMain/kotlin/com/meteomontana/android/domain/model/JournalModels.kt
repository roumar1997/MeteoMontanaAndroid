package com.meteomontana.android.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class JournalSession(
    val id: String,
    val schoolId: String?,
    val schoolName: String?,
    val sector: String?,
    val blockName: String,
    val grade: String?,
    val notes: String?,
    val date: String,
    val createdAt: String,
    val discipline: String = "BOULDER",  // BOULDER (bloque) / ROUTE (vía)
    val lineId: String? = null,          // id estable de la vía (null = antiguo/offline → match por nombre)
    // DONE (hecho) | PROJECT (proyecto: lo estás probando, aún no te ha salido).
    val status: String = "DONE",
    // Estilo de ascensión, independientes entre sí: se puede marcar a vista,
    // al flash, las dos o ninguna (Rodrigo, 2026-08-21).
    val aVista: Boolean = false,
    val alFlash: Boolean = false,
    // Intentos que costo (opcional; 1 = flash). null = no lo dijo.
    val attempts: Int? = null,
    /** Desde cuándo era proyecto («AAAA-MM-DD») antes de salir. null = no lo era, o se apuntó con una versión que no lo decía. */
    val projectSince: String? = null
) {
    /** Era un proyecto y ha caído: salió el mismo día o después de empezarlo. */
    val wasProject: Boolean get() = projectSince?.let { it.take(DAY) <= date.take(DAY) } == true

    private companion object { const val DAY = 10 }
}

data class JournalStats(
    val blockCount: Int,                 // total (bloques + vías), por compat
    val boulderCount: Int = 0,           // nº de bloques
    val routeCount: Int = 0,             // nº de vías
    val schoolCount: Int,
    val maxGrade: String?,               // grado máx global
    val maxBoulderGrade: String? = null, // grado máx de bloque
    val maxRouteGrade: String? = null,   // grado máx de vía
    val bySchool: List<SchoolStats>,
    val projectCount: Int = 0,           // nº total de proyectos (probando, aún no hecho)
    val projectBoulderCount: Int = 0,
    val projectRouteCount: Int = 0
)

data class SchoolStats(val schoolName: String, val blockCount: Int, val maxGrade: String?)
