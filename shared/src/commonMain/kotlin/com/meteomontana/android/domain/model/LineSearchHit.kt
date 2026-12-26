package com.meteomontana.android.domain.model

/** Resultado del buscador GLOBAL de vías/bloques (pantalla de Escuelas). */
data class LineSearchHit(
    val schoolId: String,
    val schoolName: String,
    val blockId: String,
    val blockName: String,
    val lineId: String?,
    val lineName: String?,
    val grade: String?,
    val sectorName: String?,
    /** Foto de la cara de la vía (o portada de la piedra) — para el mini-topo. */
    val photoPath: String?,
    /** Trazo normalizado de la vía (null en piedras o backends viejos). */
    val linePath: String?,
    val startType: String?,
    /** Coordenadas de la PIEDRA (no de la escuela) — docs/BLOCK_SEARCH_DESIGN.md
     *  §1.4. Solo el modo "explorar" las rellena; null en la búsqueda de texto
     *  de siempre. */
    val lat: Double? = null,
    val lon: Double? = null,
    /** Aspecto votado por la comunidad (N/NE/.../NO), o null si nadie lo ha
     *  votado todavía — docs/BLOCK_SEARCH_DESIGN.md §8.1. Solo modo "explorar". */
    val orientation: String? = null,
    /** Modalidad de la piedra: "BOULDER" (bloque) o "ROUTE" (vía). null con
     *  backends viejos → los iconos caen al estilo de la escuela. */
    val discipline: String? = null,
    /** Media de estrellas (1-5), o null si nadie la ha valorado o no se pidieron. */
    val rating: Double? = null,
    /** Cuántas personas la han valorado (null si no se pidieron). */
    val ratingCount: Int? = null,
    /** Personas distintas que la tienen hecha en su diario (solo el total); null si no se pidió o es una piedra. */
    val repetitions: Int? = null,
    /** De esas repeticiones, las de gente de más / menos de 1,70 (la altura de su perfil). null con backends viejos. */
    val repetitionsTall: Int? = null,
    val repetitionsShort: Int? = null,
    /** Vídeos de beta de la vía (o de la piedra), con la altura de quien los subió. Vacío si no hay o no se pidieron. */
    val betaVideos: List<BetaVideo> = emptyList(),
    /** Sector (ZONE) de la piedra, o null si va suelta. */
    val sectorBlockId: String? = null,
    /** Restricción en vigor hoy sobre la piedra o su sector: null, "NOTICE", "REGULATED" o "CLOSED". */
    val restrictionLevel: String? = null,
    /** Comentario / beta de la vía (lo escribe quien la sube). Lo rellena la app con los datos de la piedra. */
    val lineDescription: String? = null,
    /** Qué puesto tiene en el dibujo de su piedra (cara a cara). Lo rellena la app con los datos de la piedra; null si no los tiene. */
    val drawnOrder: Int? = null
) {
    /** El tipo de restricción para pintar el "!", o null si no hay. */
    val restrictionKind: RestrictionKind? get() = restrictionLevel?.let { RestrictionKind.parse(it) }

    /**
     * "✓ 4 (3 +1,70 · 1 −1,70)": personas que la han hecho y, si alguna dijo su altura, cuántas de cada grupo. Igual en
     * las dos apps y en el PDF (no lleva palabras: vale en ES y EN). null si nadie la ha hecho.
     */
    /**
     * Las pastillas de la vía, en orden, iguales en las dos apps y en el PDF:
     * vídeos agrupados por altura (+1,70, −1,70, sin altura), luego «N de +1,70» y «N de −1,70».
     * Quien no ha marcado su altura cuenta para «más repetidos» pero no sale en las pastillas.
     */
    val communityBadges: List<CommunityBadge> get() = buildList {
        val groups = betaVideos.groupBy { it.height?.takeIf { h -> h == "TALL" || h == "SHORT" } }
        listOf("TALL", "SHORT", null).forEach { h -> groups[h]?.let { add(CommunityBadge.Video(h, it)) } }
        repetitionsTall?.takeIf { it > 0 }?.let { add(CommunityBadge.DoneByHeight("TALL", it)) }
        repetitionsShort?.takeIf { it > 0 }?.let { add(CommunityBadge.DoneByHeight("SHORT", it)) }
    }

    val repetitionsLabel: String? get() {
        val total = repetitions ?: 0
        if (total <= 0) return null
        val split = buildList {
            repetitionsTall?.takeIf { it > 0 }?.let { add("$it +1,70") }
            repetitionsShort?.takeIf { it > 0 }?.let { add("$it −1,70") }
        }
        return if (split.isEmpty()) "✓ $total" else "✓ $total (${split.joinToString(" · ")})"
    }
}
