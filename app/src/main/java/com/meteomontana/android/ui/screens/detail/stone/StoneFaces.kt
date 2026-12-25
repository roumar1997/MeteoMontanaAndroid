package com.meteomontana.android.ui.screens.detail.stone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.util.LineNumbering
import com.meteomontana.android.ui.components.CarouselPhoto

/** Una línea de la piedra: su número en toda la piedra y su posición dentro de su foto (la que usa el diario si no tiene nombre). */
internal data class StoneLine(val line: BlockLine, val number: Int, val indexInFace: Int)

/** El nombre de una línea en la ficha; sin él, «Vía N» con su posición en la foto, que es como sale en el diario. */
@Composable
internal fun lineTitle(block: Block, line: BlockLine): String = line.name.ifBlank {
    val position = remember(block, line.id) { block.facesOrDerived().firstNotNullOfOrNull { f -> f.lines.indexOfFirst { it.id == line.id }.takeIf { it >= 0 } } ?: 0 }
    stringResource(R.string.esc_line_n, position + 1)
}

/** Una foto de la piedra (o las líneas que no tienen ninguna) con sus líneas ya numeradas. */
internal data class StoneFace(val photo: String?, val lines: List<StoneLine>, val step: Int = 1)

/** Las fotos de la piedra en el orden en que se pusieron; los números siguen de una a otra, igual que en la guía. */
internal fun stoneFaces(block: Block): List<StoneFace> {
    val faces = block.facesOrDerived().sortedBy { it.sortOrder }
    val counts = faces.map { it.lines.size }
    val descending = LineNumbering.descends(block)
    return faces.mapIndexed { f, face ->
        StoneFace(
            face.photoPath?.takeIf { it.isNotBlank() },
            face.lines.mapIndexed { i, line -> StoneLine(line, LineNumbering.number(counts, f, i, descending), i) }, LineNumbering.step(descending)
        )
    }.filter { it.photo != null || it.lines.isNotEmpty() }
}

/** Las que tienen foto, listas para el carrusel. */
internal fun List<StoneFace>.photos(): List<CarouselPhoto> =
    filter { it.photo != null }.map { CarouselPhoto(it.photo, it.lines.firstOrNull()?.number ?: 1, it.lines.size, it.step) }

/** En qué página del carrusel está esa línea; null si su cara no tiene foto. */
internal fun List<StoneFace>.pageOf(lineId: String?): Int? =
    filter { it.photo != null }.indexOfFirst { f -> f.lines.any { it.line.id == lineId } }.takeIf { it >= 0 }
