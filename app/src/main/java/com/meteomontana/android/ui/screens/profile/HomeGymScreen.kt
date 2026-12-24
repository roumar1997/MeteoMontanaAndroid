package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.gyms.GymPickerPage

/** La fila de Ajustes: cuál es mi rocódromo. */
@Composable
internal fun HomeGymRow(vm: HomeGymViewModel = hiltViewModel(), onClick: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.load(); onPauseOrDispose {} }
    MenuRow(CumbreIcons.House, stringResource(R.string.pf_home_gym), onClick, detail = state.current?.name ?: stringResource(R.string.pf_home_gym_none))
}

/** Tu rocódromo: donde has entrenado, a un toque, o cualquier otro buscándolo. Sale en tu perfil. */
@Composable
internal fun HomeGymScreen(onBack: () -> Unit, vm: HomeGymViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.load(); onPauseOrDispose {} }
    var picking by remember { mutableStateOf(false) }
    FloatingPage(stringResource(R.string.pf_home_gym), onBack) {
        if (state.options.isNotEmpty()) MenuCard {
            state.options.forEachIndexed { i, g ->
                if (i > 0) MenuLine()
                MenuRow(CumbreIcons.House, g.name, { vm.set(g.id) }, detail = g.city, trailing = { MenuMark(g.id == state.current?.id) })
            }
        }
        WideButton(stringResource(R.string.pf_home_gym_search), { picking = true }, Modifier.fillMaxWidth(), icon = CumbreIcons.Search)
        if (state.current != null) WideButton(stringResource(R.string.settings_home_gym_clear), { vm.set(null) }, Modifier.fillMaxWidth(), look = WideButtonLook.Soft)
        PageNote(stringResource(if (state.failed) R.string.pf_home_gym_pending else R.string.pf_home_gym_note))
    }
    if (picking) GymPickerPage({ picking = false; vm.set(it.id) }, { picking = false })
}
