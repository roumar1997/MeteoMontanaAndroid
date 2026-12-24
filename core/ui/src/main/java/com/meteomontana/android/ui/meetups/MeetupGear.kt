package com.meteomontana.android.ui.meetups

import androidx.compose.foundation.layout.size
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.util.AppText

// Material de una quedada: leer y sumar el de cada persona, la sección, el diálogo para editarlo y sus controles.

fun parseGear(json: String?): Map<String, Int> {
    if (json.isNullOrBlank()) return emptyMap()
    return try {
        json.trim('{', '}').split(",").mapNotNull { pair ->
            val parts = pair.split(":")
            if (parts.size == 2) {
                val key = parts[0].trim().trim('"')
                val value = parts[1].trim().toIntOrNull() ?: 0
                if (value > 0) key to value else null
            } else null
        }.toMap()
    } catch (_: Exception) { emptyMap() }
}

fun buildGearJson(gear: Map<String, Int>): String {
    val entries = gear.filter { it.value > 0 }
    if (entries.isEmpty()) return "{}"
    return "{" + entries.entries.joinToString(",") { "\"${it.key}\":${it.value}" } + "}"
}

fun gearItemsForDiscipline(discipline: String?): List<Pair<String, String>> = when (discipline) {
    "BOULDER" -> listOf("crashpads" to AppText.get(R.string.gear_crashpads))
    "ROUTE" -> listOf("cintas" to AppText.get(R.string.gear_quickdraws), "cuerda" to AppText.get(R.string.gear_ropes), "grigri" to AppText.get(R.string.gear_grigri))
    else -> listOf("crashpads" to AppText.get(R.string.gear_crashpads), "cintas" to AppText.get(R.string.gear_quickdraws),
        "cuerda" to AppText.get(R.string.gear_ropes), "grigri" to AppText.get(R.string.gear_grigri))
}

fun gearLabel(key: String, count: Int = 2): String = when (key) {
    "crashpads" -> AppText.get(if (count == 1) R.string.gear_one_crashpad else R.string.gear_many_crashpads)
    "cintas" -> AppText.get(if (count == 1) R.string.gear_one_quickdraw else R.string.gear_many_quickdraws)
    "cuerda" -> AppText.get(if (count == 1) R.string.gear_one_rope else R.string.gear_many_ropes)
    "grigri" -> AppText.get(R.string.gear_grigri).lowercase()
    else -> key
}

/**
 * Cuerda y grigri son "sí/no" por persona (o los llevas o no); cintas y
 * crashpads son cantidad (cuántas llevas). Al sumar entre miembros de una
 * quedada, cada "sí" cuenta como 1 → "5 cuerdas" si 5 personas dijeron que sí.
 */
fun isBooleanGearKey(key: String): Boolean = key == "cuerda" || key == "grigri"

/** Suma el material de todos los miembros. */
fun totalGear(members: List<MeetupMember>): Map<String, Int> {
    val totals = mutableMapOf<String, Int>()
    members.forEach { m ->
        parseGear(m.gearJson).forEach { (k, v) ->
            totals[k] = (totals[k] ?: 0) + v
        }
    }
    return totals.filter { it.value > 0 }
}

/** Texto compacto del material de un miembro (e.g. "2 crashpads, 12 cintas"). */
fun gearSummaryText(gearJson: String?): String {
    val gear = parseGear(gearJson)
    if (gear.isEmpty()) return ""
    return gear.entries.joinToString(" · ") { "${it.value} ${gearLabel(it.key, it.value)}" }
}

/** Texto compacto del total (para el banner del chat). */
fun totalGearSummary(members: List<MeetupMember>): String {
    val totals = totalGear(members)
    if (totals.isEmpty()) return ""
    return totals.entries.joinToString(" · ") { "${it.value} ${gearLabel(it.key, it.value)}" }
}

// ── Gear section composable ─────────────────────────────────────────────────
