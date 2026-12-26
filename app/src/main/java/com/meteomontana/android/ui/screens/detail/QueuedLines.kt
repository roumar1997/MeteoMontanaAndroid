package com.meteomontana.android.ui.screens.detail

import androidx.compose.ui.geometry.Offset
import com.meteomontana.android.data.outbox.QueuedFace
import com.meteomontana.android.data.outbox.QueuedLine
import com.meteomontana.android.data.outbox.StoneEditMerge

// Las fotos y las líneas del formulario, en el formato común con iOS: el de la cola y el de mezclar un borrador.

internal fun BoulderBloqueForm.toQueued() = QueuedLine(
    name = name, grade = grade, startType = startType, points = linePath.map { listOf(it.x.toDouble(), it.y.toDouble()) },
    targetLineId = existingLineId, description = description, variant = variant
)

private fun QueuedLine.toForm(id: String?) = BoulderBloqueForm(
    name = name, grade = grade, startType = startType, linePath = points.map { Offset(it[0].toFloat(), it[1].toFloat()) }, existingLineId = targetLineId,
    description = description?.takeIf { it.isNotBlank() }, variant = variant?.takeIf { it.isNotBlank() }
).let { if (id == null) it else it.copy(id = id) }

/** [draft] puesto al día con la piedra de ahora ([current]): ver [StoneEditMerge]. [base] = las líneas que tenía al empezar. */
internal fun mergeEdit(draft: List<EditFace>, base: List<BoulderBloqueForm>?, current: List<EditFace>): List<EditFace> {
    val merged = StoneEditMerge.merge(
        // La foto nueva no se toca: basta con saber de cuál de las del borrador es.
        draft.mapIndexed { i, f -> QueuedFace(i.toString().takeIf { _ -> f.newPhotoUri != null }, f.existingPhotoPath, f.bloques.map { it.toQueued() }) },
        base?.map { it.toQueued() },
        current.map { f -> QueuedFace(null, f.existingPhotoPath, f.bloques.map { it.toQueued() }) }
    )
    // Con la identidad de las de ahora, una línea que no ha cambiado es igual que la publicada.
    val ids = current.flatMap { it.bloques }.associate { it.existingLineId to it.id }
    return merged.map { f ->
        EditFace(f.existingPhotoPath, f.localPhotoPath?.let { draft[it.toInt()].newPhotoUri }, f.vias.map { l -> l.toForm(l.targetLineId?.let(ids::get)) })
    }.ifEmpty { listOf(EditFace(null, null, listOf(BoulderBloqueForm()))) }
}
