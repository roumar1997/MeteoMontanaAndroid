package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.HeightGroup
import com.meteomontana.android.ui.components.floating.CumbreSwitch
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.meetups.gearItemsForDiscipline
import com.meteomontana.android.ui.meetups.isBooleanGearKey
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans

/** Mi material: lo que suelo llevar (de ahí sale el reparto de las quedadas) y mi altura. Se guarda solo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MyGearScreen(onBack: () -> Unit, vm: MyGearViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    FloatingPage(stringResource(R.string.pf_gear), onBack) {
        val gear = state.gear
        if (gear == null) {
            PageNote(stringResource(if (state.failed) R.string.pf_action_failed else R.string.pf_loading))
            if (state.failed) WideButton(stringResource(R.string.pf_retry), vm::load, Modifier.fillMaxWidth())
            return@FloatingPage
        }
        PageNote(stringResource(R.string.pf_gear_note))
        PageCard {
            gearItemsForDiscipline(null).forEachIndexed { i, (key, label) ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                GearRow(label, gear[key] ?: 0, isBooleanGearKey(key)) { vm.change(key, it) }
            }
        }
        PageCard(stringResource(R.string.pf_height)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(HeightGroup.TALL to R.string.pf_height_tall, HeightGroup.SHORT to R.string.pf_height_short, HeightGroup.UNSPECIFIED to R.string.pf_rather_not).forEach { (h, label) ->
                    ChoicePill(stringResource(label), state.height == h, { vm.setHeight(h) })
                }
            }
            Text(stringResource(R.string.pf_height_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp))
        }
        PageNote(stringResource(if (state.failed) R.string.pf_action_failed else R.string.pf_saves_itself))
    }
}

@Composable
private fun GearRow(label: String, count: Int, yesNo: Boolean, onChange: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically
) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
    if (yesNo) CumbreSwitch(count > 0, { onChange(if (it) 1 else 0) })
    else CountStepper("$count", label, canLess = count > 0, onLess = { onChange(count - 1) }, onMore = { onChange(count + 1) })
}
