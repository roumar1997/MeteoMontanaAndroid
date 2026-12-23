package com.meteomontana.android.ui.meetups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.ui.components.floating.CumbreSwitch
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Spacing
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

/** Sí/no para material que no se cuenta (cuerda, grigri): lo llevas o no. */
@Composable
fun GearToggle(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        CumbreSwitch(checked, { onToggle() })
    }
}

@Composable
fun GearStepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            IconButton(
                onClick = onMinus,
                modifier = Modifier.size(32.dp),
                enabled = value > 0
            ) {
                Icon(CumbreIcons.Minus, stringResource(R.string.w_less), Modifier.size(18.dp))
            }
            Text("$value", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 28.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(
                onClick = onPlus,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(CumbreIcons.Plus, stringResource(R.string.w_more), Modifier.size(18.dp))
            }
        }
    }
}
