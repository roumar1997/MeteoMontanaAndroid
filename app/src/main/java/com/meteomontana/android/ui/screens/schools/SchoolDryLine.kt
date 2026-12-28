package com.meteomontana.android.ui.screens.schools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.forecast.RockDryOutlook
import com.meteomontana.android.ui.components.ColoredLine
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.rainBlue

/**
 * Seca o mojada en la lista de escuelas, con la previsión de `shared` ([RockDryOutlook]):
 * «Mojada · seca en ~6 h», «Seca hasta el viernes · Empeora sábado». Mientras llega la previsión, «Roca seca».
 */
@Composable
internal fun SchoolDryLine(schoolId: String, dry: Boolean) {
    val vm: RockDryOutlookViewModel = hiltViewModel()
    val outlook by produceState(vm.cached(schoolId), schoolId) { value = vm.outlook(schoolId) }
    val o = outlook
    val blue = rainBlue()
    val green = okColor()
    if (o == null) {
        ColoredLine(stringResource(if (dry) R.string.schools_card_dry_rock else R.string.schools_card_wet_rock) to if (dry) green else blue)
        return
    }
    val state = rockDryTexts(o).first to if (o.wet) blue else green
    val worsens = o.worsensOnDate?.takeIf { !o.wet }
    if (worsens == null) ColoredLine(state)
    else ColoredLine(state, stringResource(R.string.dry_chip_worsens, dayName(worsens)) to blue)
}
