package com.meteomontana.android.data.api.dto

import kotlinx.serialization.Serializable

@Serializable
data class ContributionRequest(
    val type: String,
    val name: String? = null,
    val lat: Double,
    val lon: Double,
    val notes: String? = null,
    val description: String? = null,
    val proposedLat: Double? = null,
    val proposedLon: Double? = null,
    val correctionReason: String? = null,
    val targetBlockId: String? = null,
    val targetLineId: String? = null,
    val sectorBlockId: String? = null,
    val photoUrl: String? = null,
    val bloquesJson: String? = null,
    val topoLinesJson: String? = null,
    val discipline: String? = null,  // BOULDER (bloque) / ROUTE (vía) al proponer piedra
    val geometry: String? = null,    // POINT / LINE (muro)
    val path: String? = null,        // polilínea JSON si LINE
    val direction: String? = null,   // "LTR"/"RTL"
    /** F: orientación del AUTOR al crear la piedra (opcional):
     *  {"block":"NE","faces":{"0":"N"}} → su primer voto al aprobarse. */
    val orientationsJson: String? = null,
    /** Lo pone el móvil y no cambia entre reintentos: si la respuesta se pierde, el servidor sabe que es la misma y no la duplica. */
    val clientKey: String? = null,
    /** Al cambiar una piedra, las líneas que tenía al empezar: solo se borran las de aquí que ya no vengan, nunca las que otros hayan añadido. */
    val baseLineIds: List<String>? = null
)

@Serializable
data class ContributionDto(
    val id: String,
    val type: String,
    val status: String,
    val schoolId: String,
    val schoolName: String,
    val name: String? = null,
    val lat: Double,
    val lon: Double,
    val notes: String? = null,
    val description: String? = null,
    val submittedByName: String? = null,
    val reviewReason: String? = null,
    val createdAt: String? = null,
    val reviewedAt: String? = null,
    val photoUrl: String? = null,
    val bloquesJson: String? = null,
    val topoLinesJson: String? = null,
    val targetBlockId: String? = null,
    val targetLineId: String? = null,
    val sectorBlockId: String? = null,
    val proposedLat: Double? = null,
    val proposedLon: Double? = null,
    val correctionReason: String? = null,
    val discipline: String? = null,  // BOULDER (bloque) / ROUTE (vía) si la propuesta es de piedra
    val geometry: String? = null,    // POINT / LINE (muro)
    val path: String? = null,        // polilínea JSON si LINE
    val direction: String? = null,   // "LTR"/"RTL"
    val submittedByUid: String? = null,
    val submittedByPhotoPath: String? = null,
    val reviewedByUid: String? = null,
    val reviewedByName: String? = null,
    /** Bloque resultante si esta mejora CREÓ una piedra/sector/parking nuevo
     *  (Álvaro, 2026-09-30: historial → "MODIFICAR"). */
    val createdBlockId: String? = null
)
