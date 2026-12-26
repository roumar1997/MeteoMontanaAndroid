package com.meteomontana.android.domain.model.gym

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Todo el historial de rocodromo de una persona (totales, por rocodromo, por clave y por mes). Igual en iOS y Android. */
data class GymSummary(
    val sessions: Int = 0,
    val gyms: Int = 0,
    val ascents: Int = 0,
    /** Grado frances mas alto entre vias, boards y bloques por grado (los colores no tienen grado). */
    val maxGrade: String? = null,
    val byGym: List<GymSummaryGym> = emptyList(),
    /** Lo hecho por clave (colores, grados, vias, boards), de mas a menos. */
    val items: List<GymAscent> = emptyList(),
    /** Ultimos 12 meses, del mas antiguo al actual: «2026-11» y cuantas ascensiones. */
    val byMonth: List<GymSummaryMonth> = emptyList(),
    /** Su rocódromo habitual («Tu rocódromo»), si lo ha elegido. */
    val homeGym: HomeGym? = null,
    /** Orden de las categorias de sus Ascensiones («BOARDS,BLOCKS,ROUTES»); null si no lo cambio (vale [AscentTabOrder.default]). */
    val ascentOrder: String? = null,
    /** Orden de sus rocodromos (ids «5,3,9»); null si no lo cambio (vale [GymOrder]: favoritos y luego por ascensiones). */
    val gymOrder: String? = null,
    /** Bloques de board con nombre de todo el historial (mas recientes primero; para buscar por nombre). */
    val boardProblems: List<NamedBoardProblem> = emptyList(),
    /** Lo hecho en boards por dia y clave (con y sin rocodromo), para listar los bloques SIN nombre junto a los nombrados. */
    val boardAscents: List<BoardAscentRow> = emptyList()
) {
    val isEmpty: Boolean get() = sessions == 0
}

/** Rocódromo habitual de una persona, con lo justo para pintarlo y abrir su ficha. */
data class HomeGym(val id: Long, val name: String, val city: String? = null)

/**
 * Lo de una persona en UN rocodromo: sus claves ([items], cada rocodromo con su escala: colores o grados) y sus dias
 * ([days], el mas reciente primero). Servidores antiguos no los mandan: quedan vacios.
 */
data class GymSummaryGym(
    val gymId: Long, val name: String?, val sessions: Int, val ascents: Int, val maxGrade: String?,
    val items: List<GymAscent> = emptyList(),
    val days: List<GymSummaryDay> = emptyList()
)

/** Un dia en un rocodromo: «2026-11-18», cuantas ascensiones y cuales ([items]; vacio si el servidor es antiguo). */
data class GymSummaryDay(val date: String, val ascents: Int, val items: List<GymAscent> = emptyList(), val boardProblems: List<BoardProblem> = emptyList())

@Serializable
data class GymSummaryMonth(val month: String, val ascents: Int)

/** Qué ascensiones se miran en la pantalla de detalle: todas o solo bloques, vias o boards. */
enum class AscentFilter { ALL, BLOCKS, ROUTES, BOARDS }

/**
 * Calculo puro del resumen y sus desgloses. Se usa con las sesiones del movil y para filtrar lo que manda el servidor.
 * Las vias en proyecto siguen en las claves (`items`), para poder verlas, pero no suman en totales, meses, grados ni maximo.
 */
object GymBreakdown {

    /** Resumen calculado con las sesiones locales (sin red). [name] da el nombre de cada rocodromo si se conoce. */
    fun summarize(sessions: List<GymSession>, today: LocalDate, name: (Long) -> String? = { null }): GymSummary {
        val perGym = LinkedHashMap<Long, IntArray>()
        val keysByGym = HashMap<Long, LinkedHashMap<String, Int>>()
        val daysByGym = HashMap<Long, MutableList<GymSummaryDay>>()
        val maxByGym = HashMap<Long, String?>()
        val byKey = LinkedHashMap<String, Int>()
        val named = mutableListOf<NamedBoardProblem>()
        val boardRows = mutableListOf<BoardAscentRow>()
        val byMonth = HashMap<String, Int>()
        var max: String? = null
        var total = 0
        for (s in sessions) {
            boardRows += s.ascents.filter { GymAscentKeys.parse(it.key) is AscentKey.Board }.map { BoardAscentRow(s.gymId, s.date.toString(), it.key, it.count, it.attempts) }
            if (!s.hasGym) { soloBoard(s, byKey, named, byMonth); total += s.totalAscents; max = GymAscentKeys.harder(max, maxGrade(s.ascents)); continue }
            val row = perGym.getOrPut(s.gymId) { IntArray(2) }
            row[0]++
            row[1] += s.totalAscents
            total += s.totalAscents
            daysByGym.getOrPut(s.gymId) { mutableListOf() }.add(GymSummaryDay(s.date.toString(), s.totalAscents, s.ascents, s.boardProblems))
            s.boardProblems.forEach { named += NamedBoardProblem(s.gymId, s.date.toString(), it) }
            val monthKey = monthKey(s.date)
            byMonth[monthKey] = (byMonth[monthKey] ?: 0) + s.totalAscents
            for (a in s.ascents) {
                byKey[a.key] = (byKey[a.key] ?: 0) + a.count
                val gymKeys = keysByGym.getOrPut(s.gymId) { LinkedHashMap() }
                gymKeys[a.key] = (gymKeys[a.key] ?: 0) + a.count
            }
            val hardest = maxGrade(s.ascents)
            max = GymAscentKeys.harder(max, hardest)
            maxByGym[s.gymId] = GymAscentKeys.harder(maxByGym[s.gymId], hardest)
        }
        val byGym = perGym.map { (id, r) -> GymSummaryGym(id, name(id), r[0], r[1], maxByGym[id], sortedItems(keysByGym[id]), daysByGym[id].orEmpty().sortedByDescending { it.date }.take(MAX_DAYS)) }
            .sortedWith(compareByDescending<GymSummaryGym> { it.ascents }.thenByDescending { it.sessions })
        val items = byKey.map { GymAscent(it.key, it.value) }.sortedByDescending { it.count }
        val months = (11 downTo 0).map { back ->
            val key = monthKey(shiftMonths(today, -back))
            GymSummaryMonth(key, byMonth[key] ?: 0)
        }
        return GymSummary(sessions.count { it.hasGym }, perGym.size, total, max, byGym, items, months, boardProblems = named.sortedByDescending { it.date }, boardAscents = boardRows.sortedByDescending { it.date })
    }

    private const val MAX_DAYS = 60

    /** «Solo board»: suma a los totales, claves, meses y nombres (gymId 0), pero a ningun rocodromo. */
    private fun soloBoard(s: GymSession, byKey: MutableMap<String, Int>, named: MutableList<NamedBoardProblem>, byMonth: MutableMap<String, Int>) {
        s.boardProblems.forEach { named += NamedBoardProblem(s.gymId, s.date.toString(), it) }
        byMonth[monthKey(s.date)] = (byMonth[monthKey(s.date)] ?: 0) + s.totalAscents
        for (a in s.ascents) byKey[a.key] = (byKey[a.key] ?: 0) + a.count
    }

    private fun sortedItems(m: Map<String, Int>?): List<GymAscent> =
        m.orEmpty().map { GymAscent(it.key, it.value) }.sortedByDescending { it.count }

    /** Los rocodromos de [summary] con SOLO lo que entra en [filter] (los que se quedan sin nada, fuera); cada uno con su propia escala. */
    fun gymsFiltered(summary: GymSummary, filter: AscentFilter): List<GymSummaryGym> =
        summary.byGym.mapNotNull { g ->
            val items = filter(g.items, filter)
            if (items.isEmpty()) null else g.withItems(items)
        }

    /**
     * Como [gymsFiltered] pero SIN boards en «Todo»: un problema de Kilter, MoonBoard, Tension o System es el mismo en cualquier
     * rocodromo, asi que los boards no se reparten por rocodromo (van juntos en la pantalla Boards).
     */
    fun gymsFilteredWithoutBoards(summary: GymSummary, filter: AscentFilter): List<GymSummaryGym> =
        if (filter != AscentFilter.ALL) gymsFiltered(summary, filter)
        else summary.byGym.mapNotNull { g ->
            val items = withoutBoards(g.items)
            if (items.isEmpty()) null else g.withItems(items)
        }

    /** Las claves de [items] que NO son de un board. */
    fun withoutBoards(items: List<GymAscent>): List<GymAscent> = items.filterNot { GymAscentKeys.parse(it.key) is AscentKey.Board }

    /** La visita a UN rocodromo sin sus boards (van juntos en la pantalla Boards); si el servidor no manda claves, tal cual. */
    fun visitWithoutBoards(g: GymSummaryGym): GymSummaryGym {
        if (g.items.isEmpty()) return g
        val items = withoutBoards(g.items)
        return g.withItems(items)
    }

    private fun GymSummaryGym.withItems(items: List<GymAscent>) = copy(items = items, ascents = climbedCount(items), maxGrade = maxGrade(items))

    /** Las claves de lo que esta HECHO (sin las vias en proyecto). */
    fun climbed(items: List<GymAscent>): List<GymAscent> = items.filterNot { GymAscentKeys.isProject(it.key) }

    fun climbedCount(items: List<GymAscent>): Int = climbed(items).sumOf { it.count }

    /** Cuantas vias en proyecto hay en [items]: se dicen aparte. */
    fun projectCount(items: List<GymAscent>): Int = items.filter { GymAscentKeys.isProject(it.key) }.sumOf { it.count }

    /** El grado mas dificil de [items] (un doble cuenta por su grado alto); null si no hay ninguno (p. ej. solo colores). */
    fun maxGrade(items: List<GymAscent>): String? =
        climbed(items).fold<GymAscent, String?>(null) { acc, a -> GymAscentKeys.harder(acc, GymAscentKeys.gradeOfKey(a.key)) }

    /** Cuantas ascensiones de board hay en [items] (todos los rocodromos juntos). */
    fun boardCount(items: List<GymAscent>): Int = items.filter { (GymAscentKeys.parse(it.key) as? AscentKey.Board)?.board?.visible == true }.sumOf { it.count }

    /** ¿El servidor mando el desglose por rocodromo? (si no, solo hay el total: se pinta como antes). */
    fun hasGymBreakdown(summary: GymSummary): Boolean = summary.byGym.any { it.items.isNotEmpty() }

    /** Boards agrupados por tablero (Kilter, MoonBoard...), el que mas se uso primero; dentro, lo de cada grado. */
    fun boardsByKind(items: List<GymAscent>): List<Pair<BoardKind, List<GymAscent>>> =
        BoardKind.selectable.mapNotNull { kind -> GymAscentKeys.boards(items, kind).takeIf { it.isNotEmpty() }?.let { kind to it } }
            .sortedByDescending { (_, list) -> list.sumOf { it.count } }

    /** Las claves de [items] que entran en el [filter]. */
    fun filter(items: List<GymAscent>, filter: AscentFilter): List<GymAscent> = when (filter) {
        AscentFilter.ALL -> items
        AscentFilter.BLOCKS -> GymAscentKeys.blocks(items)
        AscentFilter.ROUTES -> GymAscentKeys.routes(items)
        AscentFilter.BOARDS -> items.filter { GymAscentKeys.parse(it.key) is AscentKey.Board }
    }

    /** Suma por grado (uno doble cuenta por el alto: 6b+/6c es 6c) de las claves HECHAS con grado; los colores se devuelven aparte por nombre. */
    fun byGrade(items: List<GymAscent>): List<Pair<String, Int>> {
        val sums = LinkedHashMap<String, Int>()
        for (a in climbed(items)) {
            val g = GymAscentKeys.gradeOfKey(a.key) ?: continue
            sums[g] = (sums[g] ?: 0) + a.count
        }
        return sums.entries.sortedBy { GymAscentKeys.gradeRank(it.key) }.map { it.key to it.value }
    }

    /** Las claves que son colores de una escala (bloques sin grado), con su cantidad. */
    fun byColor(items: List<GymAscent>): List<GymAscent> =
        GymAscentKeys.blocks(items).filter { GymAscentKeys.gradeOfKey(it.key) == null }

    private fun monthKey(d: LocalDate): String = "${d.year}-${d.monthNumber.toString().padStart(2, '0')}"

    private fun shiftMonths(d: LocalDate, delta: Int): LocalDate {
        val idx = d.year * 12 + (d.monthNumber - 1) + delta
        return LocalDate(idx / 12, idx % 12 + 1, 1)
    }
}
