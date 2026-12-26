package com.meteomontana.android.domain.usecase.schools

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockFace
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.LineSearchHit

/**
 * Pasa las piedras de una escuela (las que la app guarda para usar sin conexión) a las vías que pinta la guía.
 *
 * - [fromBlocks]: SIN conexión la guía sale de aquí, entera y con sus fotos (si se descargaron). No trae lo que
 *   solo sabe el buscador del servidor: estrellas, repeticiones y orientación votada.
 * - [withBlockData]: CON conexión, añade a lo que manda el buscador el comentario de cada vía y su puesto en el dibujo,
 *   que solo vienen en los datos de la piedra.
 */
object GuideLines {

    fun fromBlocks(schoolId: String, schoolName: String, blocks: List<Block>): List<LineSearchHit> {
        val sectorNames = blocks.filter { it.type.uppercase() == "ZONE" }.associate { it.id to it.name }
        return blocks
            .filter { it.type.uppercase() !in setOf("ZONE", "PARKING") }
            .flatMap { b ->
                drawn(b).mapIndexed { i, (face, l) ->
                    LineSearchHit(
                        schoolId = schoolId,
                        schoolName = schoolName,
                        blockId = b.id,
                        blockName = b.name,
                        lineId = l.id,
                        lineName = l.displayName,
                        grade = l.grade,
                        sectorName = b.sectorBlockId?.let { sectorNames[it] },
                        photoPath = l.photoPath ?: face.photoPath ?: b.photoPath,
                        linePath = l.linePath,
                        startType = l.startType,
                        lat = b.lat,
                        lon = b.lon,
                        discipline = b.discipline,
                        sectorBlockId = b.sectorBlockId,
                        lineDescription = descriptionOf(l),
                        drawnOrder = i
                    )
                }
            }
    }

    /** Las vías de una piedra como se dibujaron: cara a cara y, en cada una, por su orden. */
    private fun drawn(b: Block): List<Pair<BlockFace, BlockLine>> =
        b.facesOrDerived().sortedBy { it.sortOrder }.flatMap { face -> face.lines.sortedBy { it.sortOrder }.map { face to it } }

    private fun descriptionOf(l: BlockLine): String? = l.lineDescription?.trim()?.takeIf { it.isNotEmpty() }

    fun withBlockData(hits: List<LineSearchHit>, blocks: List<Block>): List<LineSearchHit> {
        val byLine = blocks.flatMap { b -> drawn(b).mapIndexed { i, (_, l) -> l.id to (i to descriptionOf(l)) } }.toMap()
        return hits.map { h ->
            val (order, description) = h.lineId?.let { byLine[it] } ?: return@map h
            h.copy(lineDescription = description ?: h.lineDescription, drawnOrder = order)
        }
    }
}
