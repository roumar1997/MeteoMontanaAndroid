package com.meteomontana.android.ui.meetups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.MeetupGearItem
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.ui.components.floating.CumbreSwitch
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Clave de `gearJson` (la de siempre) de cada material de [MeetupGearItem]. */
private fun legacyKey(item: String): String = when (item) {
    MeetupGearItem.ROPE -> "cuerda"
    MeetupGearItem.GRIGRI -> "grigri"
    MeetupGearItem.QUICKDRAWS -> "cintas"
    else -> "crashpads"
}

/** Material que se ofrece según el lugar y la modalidad (misma regla que al crear la quedada: `forPlace`). */
fun gearKeysForPlace(discipline: String?, gym: Boolean): List<String> =
    MeetupGearItem.forPlace(discipline, gym).map(::legacyKey)

private fun labelRes(key: String): Int = when (key) {
    "cuerda" -> R.string.gear_rope
    "grigri" -> R.string.gear_grigri
    "cintas" -> R.string.gear_quickdraws
    else -> R.string.gear_crashpad
}

/**
 * «¿Qué llevas tú?»: una fila por material con su interruptor (o contador si se cuenta) y cuántos del grupo lo llevan; lo
 * que no lleva nadie, en terracota. Solo se ofrece el material que tiene sentido para el lugar ([gearKeysForPlace]).
 */
@Composable
fun EditGearDialog(
    discipline: String?,
    currentGearJson: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    gym: Boolean = false,
    placeName: String? = null,
    members: List<MeetupMember> = emptyList(),
    myUid: String? = null
) {
    val keys = gearKeysForPlace(discipline, gym)
    val current = parseGear(currentGearJson)
    val mine = remember { mutableStateMapOf<String, Int>().apply { keys.forEach { put(it, current[it] ?: 0) } } }
    // Lo que llevan los DEMÁS: lo mío cambia con los interruptores.
    val others = members.filter { it.uid != myUid }
    FloatingSheet(stringResource(R.string.meetup_gear_sheet_title), onDismiss, subtitle = placeName, footer = if (keys.isEmpty()) null else ({
        WideButton(stringResource(R.string.common_save), { onSave(buildGearJson(mine)) }, Modifier.fillMaxWidth())
    })) {
        if (keys.isEmpty()) SheetNote(stringResource(R.string.meetup_gear_sheet_none))
        keys.forEachIndexed { i, key ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val groupPeople = others.count { (parseGear(it.gearJson)[key] ?: 0) > 0 }
            GearRow(key, mine[key] ?: 0, groupPeople, groupSize = members.size.coerceAtLeast(1)) { mine[key] = it }
        }
    }
}

@Composable
private fun GearRow(key: String, value: Int, groupPeople: Int, groupSize: Int, onChange: (Int) -> Unit) {
    val on = value > 0
    val carriers = groupPeople + if (on) 1 else 0
    val counted = !isBooleanGearKey(key)
    val tap = if (counted) Modifier else Modifier.toggleable(on, role = Role.Switch) { onChange(if (it) 1 else 0) }
    Row(
        Modifier.fillMaxWidth().then(tap).defaultMinSize(minHeight = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(labelRes(key)), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            val who = when {
                carriers == 0 -> stringResource(R.string.meetup_gear_sheet_nobody)
                carriers == 1 && on -> stringResource(R.string.meetup_gear_sheet_only_you)
                else -> stringResource(R.string.meetup_gear_sheet_group_of, carriers, groupSize)
            }
            Text(
                who, color = if (carriers == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans,
                fontSize = 13.sp
            )
        }
        if (!counted) return@Row CumbreSwitch(on, onChange = null)
        StepperButton("−", { onChange(value - 1) }.takeIf { on }, primary = false, description = "−", size = 38)
        Text(
            "$value", Modifier.widthIn(min = 32.dp), color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold,
            fontSize = 20.sp, textAlign = TextAlign.Center
        )
        StepperButton("+", { onChange((value + 1).coerceAtMost(MeetupGearItem.MAX_QTY)) }, primary = true, description = "+", size = 38)
    }
}
