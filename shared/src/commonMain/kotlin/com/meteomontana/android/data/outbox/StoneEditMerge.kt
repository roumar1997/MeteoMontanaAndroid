package com.meteomontana.android.data.outbox

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Seguir otro día unos cambios a medias sin deshacer lo que otros hayan hecho mientras en la misma piedra. Se comparan tres versiones:
 * lo que se dejó escrito, cómo estaba la piedra al empezar y cómo está ahora. Lo cambiado aquí manda; lo demás se pone al día.
 */
object StoneEditMerge {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val facesFormat = ListSerializer(QueuedFace.serializer())
    private val linesFormat = ListSerializer(QueuedLine.serializer())

    /** [base] = las líneas que tenía al empezar; null en borradores de versiones anteriores, que no lo guardaban. */
    fun merge(draft: List<QueuedFace>, base: List<QueuedLine>?, current: List<QueuedFace>): List<QueuedFace> {
        val now = current.flatMap { it.vias }.byId()
        val before = base.orEmpty().byId()
        val photos = photosOf(draft, current)
        val mine = draft.mapIndexedNotNull { i, face ->
            val lines = face.vias.mapNotNull { line ->
                val id = line.targetLineId ?: return@mapNotNull line
                // La ha borrado otro: mandarla la volvería a crear.
                val today = now[id] ?: return@mapNotNull null
                before[id]?.let { line.updated(it, today) } ?: line
            }
            val gone = lines.isEmpty() && face.vias.isNotEmpty() && face.localPhotoPath == null
            if (gone) null else face.copy(existingPhotoPath = photos[i], vias = lines)
        }
        // Sin saber cómo estaba al empezar, lo que falta puede ser de otro: mejor enseñarlo de más que borrarlo.
        val seen = before.keys + draft.flatMap { it.vias }.mapNotNull { it.targetLineId }
        return current.fold(mine) { faces, face -> faces.adding(face, face.vias.filter { it.targetLineId != null && it.targetLineId !in seen }) }
    }

    /** Lo mismo con las fotos y las líneas ya escritas en JSON, que es como las prepara iOS. Si algo no se entiende, el borrador tal cual. */
    fun mergeJson(draft: String, base: String?, current: String): String = runCatching {
        val merged = merge(json.decodeFromString(facesFormat, draft), base?.let { json.decodeFromString(linesFormat, it) }, json.decodeFromString(facesFormat, current))
        json.encodeToString(facesFormat, merged)
    }.getOrDefault(draft)

    private fun List<QueuedLine>.byId(): Map<String, QueuedLine> = mapNotNull { l -> l.targetLineId?.let { it to l } }.toMap()

    /** La foto de cada una: la suya si la piedra la sigue teniendo; si no, la que tengan hoy sus líneas y, en último caso, la de su puesto. */
    private fun photosOf(draft: List<QueuedFace>, current: List<QueuedFace>): List<String?> {
        val known = current.mapNotNull { it.existingPhotoPath }.toSet()
        val ofLine = current.flatMap { f -> f.vias.mapNotNull { it.targetLineId }.map { it to f.existingPhotoPath } }.toMap()
        val sure = draft.map { f -> f.existingPhotoPath?.takeIf { it in known } ?: f.vias.firstNotNullOfOrNull { ofLine[it.targetLineId] } }
        return draft.mapIndexed { i, f ->
            sure[i] ?: f.existingPhotoPath?.let { own -> current.getOrNull(i)?.existingPhotoPath?.takeIf { it !in sure } ?: own }
        }
    }

    /** Las líneas nuevas de otros, en su foto; si aquí se quitó, vuelve con ellas. */
    private fun List<QueuedFace>.adding(face: QueuedFace, lines: List<QueuedLine>): List<QueuedFace> {
        if (lines.isEmpty()) return this
        val ids = face.vias.mapNotNull { it.targetLineId }.toSet()
        val at = indexOfFirst { if (face.existingPhotoPath != null) it.existingPhotoPath == face.existingPhotoPath else it.vias.any { l -> l.targetLineId in ids } }
        return if (at < 0) this + face.copy(vias = lines) else mapIndexed { i, f -> if (i == at) f.copy(vias = f.vias + lines) else f }
    }

    /** Lo que no se tocó aquí se queda como esté hoy. */
    private fun QueuedLine.updated(before: QueuedLine, today: QueuedLine): QueuedLine = copy(
        name = if (name.trim() == before.name.trim()) today.name else name,
        grade = if (grade == before.grade) today.grade else grade,
        startType = if (startType == before.startType) today.startType else startType,
        points = if (points == before.points) today.points else points,
        description = if (description.sameAs(before.description)) today.description else description,
        variant = if (variant.sameAs(before.variant)) today.variant else variant,
    )

    private fun String?.sameAs(other: String?) = orEmpty().trim() == other.orEmpty().trim()
}
