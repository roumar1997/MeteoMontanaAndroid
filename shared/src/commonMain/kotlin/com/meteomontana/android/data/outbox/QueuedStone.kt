package com.meteomontana.android.data.outbox

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/**
 * Una piedra, nueva o cambiada, tal como espera a salir. Todo lleva valor por defecto: tiene que seguir leyéndose lo que guardaron
 * versiones anteriores de las dos apps.
 */
@Serializable
data class QueuedStone(
    val schoolId: String = "",
    val lat: Double,
    val lon: Double,
    val name: String? = null,
    val sectorBlockId: String? = null,
    val discipline: String? = null,
    val geometry: String? = null,
    val pathJson: String? = null,
    val direction: String? = null,
    val orientationsJson: String? = null,
    /** La piedra que se cambia; null si es nueva. */
    val targetBlockId: String? = null,
    val faces: List<QueuedFace> = emptyList(),
    val clientKey: String? = null,
    /** Solo para enseñarla mientras espera. */
    val schoolName: String? = null,
    val placeName: String? = null,
    /** Las líneas que tenía la piedra al empezar a cambiarla; null si es nueva o de versiones anteriores. */
    val baseLines: List<QueuedLine>? = null,
)

/** Una foto con sus líneas. */
@Serializable
data class QueuedFace(
    /** La copia propia que hay que subir. */
    val localPhotoPath: String? = null,
    /** La que ya tenía en el servidor. */
    val existingPhotoPath: String? = null,
    val vias: List<QueuedLine> = emptyList(),
    /** Ya subida: si el envío se corta después, no se sube otra vez. */
    val uploadedUrl: String? = null,
)

@Serializable
data class QueuedLine(
    val name: String = "",
    val grade: String? = null,
    val startType: String? = null,
    /** Puntos normalizados, como [x, y]. */
    val points: List<List<Double>> = emptyList(),
    val targetLineId: String? = null,
    val description: String? = null,
    val variant: String? = null,
    /** Así los llamaban versiones anteriores de iOS. */
    val line: List<List<Double>> = emptyList(),
    val descriptionText: String? = null,
)

/** Las líneas de todas las fotos, en orden, cada una con la foto a la que pertenece: es como las agrupa el servidor. */
internal fun QueuedStone.bloquesJson(photos: List<String?>): String = buildJsonArray {
    var idx = 0
    val before = baseLines.orEmpty().associateBy { it.targetLineId }
    faces.forEachIndexed { i, face ->
        face.vias.forEach { via ->
            val old = via.targetLineId?.let(before::get)
            addJsonObject {
                put("idx", idx++)
                if (old == null) put("name", via.name) else edited("name", via.name, old.name)
                text("grade", via.grade)
                text("startType", via.startType)
                put("linePath", via.pathJson())
                text("photoUrl", photos[i])
                text("targetLineId", via.targetLineId)
                edited("description", via.description ?: via.descriptionText, old?.description)
                edited("variant", via.variant, old?.variant)
            }
        }
    }
}.toString()

private fun QueuedLine.pathJson(): String = buildJsonArray {
    points.ifEmpty { line }.filter { it.size >= 2 }.forEach { p -> addJsonObject { put("x", p[0]); put("y", p[1]) } }
}.toString()

/** Un texto que se ha vaciado va como "", que es borrarlo; null es no tocarlo. */
private fun JsonObjectBuilder.edited(key: String, value: String?, before: String?) {
    if (value.isNullOrBlank() && !before.isNullOrBlank()) put(key, "") else text(key, value?.trim())
}

private fun JsonObjectBuilder.text(key: String, value: String?) {
    if (value.isNullOrEmpty()) put(key, JsonNull) else put(key, value)
}
