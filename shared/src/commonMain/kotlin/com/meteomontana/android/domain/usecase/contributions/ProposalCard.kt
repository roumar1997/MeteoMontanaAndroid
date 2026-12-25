package com.meteomontana.android.domain.usecase.contributions

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.util.StonePlace
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Con qué se reconoce una propuesta mía en la lista y a dónde lleva al tocarla.
 *
 * @property target cómo se llama hoy lo que cambia; null si es nuevo o no se sabe.
 * @property newName el nombre que se propone, si la propuesta pone o cambia uno.
 * @property lines cuántas líneas lleva; [lineNames] solo las que tienen nombre.
 * @property movedMeters cuánto se mueve de sitio.
 * @property blockId la piedra o el sector que se abre; null = la escuela.
 */
data class ProposalCard(
    val type: ProposalType,
    val photo: String?,
    val target: String?,
    val newName: String?,
    val lines: Int,
    val lineNames: List<String>,
    val movedMeters: Int?,
    val blockId: String?,
) {
    companion object {
        private val NAMING = setOf(ProposalType.Parking, ProposalType.Sector, ProposalType.Name, ProposalType.PlaceName)

        /** [block] = lo que se cambia, tal como está hoy, si este móvil lo tiene. */
        fun of(c: Contribution, block: Block?): ProposalCard {
            val type = ProposalType.of(c)
            val lines = linesOf(c.bloquesJson)
            val name = c.name?.trim()?.takeIf { it.isNotEmpty() }
            val lat = c.proposedLat
            val lon = c.proposedLon
            return ProposalCard(
                type = type,
                photo = c.photoUrl?.takeIf { it.isNotBlank() } ?: lines.firstNotNullOfOrNull { it.text("photoUrl") } ?: block?.photo(),
                target = block?.name?.trim()?.takeIf { it.isNotEmpty() } ?: name.takeIf { type !in NAMING && c.targetBlockId != null },
                newName = name.takeIf { type in NAMING },
                lines = lines.size,
                lineNames = lines.mapNotNull { it.text("name") },
                movedMeters = if (type == ProposalType.Position && lat != null && lon != null) StonePlace.meters(c.lat, c.lon, lat, lon) else null,
                blockId = (c.targetBlockId ?: c.createdBlockId)?.takeIf { it.isNotBlank() }
            )
        }

        private fun Block.photo(): String? = facesOrDerived().firstNotNullOfOrNull { it.photoPath }

        private fun linesOf(json: String?): List<JsonObject> =
            json?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() }.orEmpty().filterIsInstance<JsonObject>()

        private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }
}
