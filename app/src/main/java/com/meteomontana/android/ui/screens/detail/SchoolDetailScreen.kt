package com.meteomontana.android.ui.screens.detail

import androidx.compose.ui.text.style.TextAlign
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.LocalSheetChrome
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.SchoolRestrictionsUi
import com.meteomontana.android.ui.components.SkeletonSchoolDetail
import com.meteomontana.android.ui.components.bleedInto
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.guide.GuideHost

/** A dónde se sale desde la ficha de una escuela. */
class SchoolDetailExits(
    val onBack: () -> Unit,
    val onMyProposals: () -> Unit = {},
    val onDayClick: (Int) -> Unit = {},
    val onOpenChat: (uid: String, name: String) -> Unit = { _, _ -> },
    val onOpenSchoolChat: (schoolName: String) -> Unit = {}
)

/**
 * La ficha de una escuela: el mapa de borde a borde con todo flotando encima, y la guía, el tiempo y las notas en
 * hojas de papel que lo tapan. El mapa sigue vivo debajo: volver a él no lo recarga ni lo mueve.
 */
@Composable
fun SchoolDetailScreen(exits: SchoolDetailExits, viewModel: SchoolDetailViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val chrome = LocalSheetChrome.current
    val insets = LocalSheetInsets.current
    DisposableEffect(Unit) { onDispose { chrome.reset() } }
    GuideHost("detail") {
        Box(Modifier.fillMaxSize().bleedInto(insets).background(MaterialTheme.colorScheme.background)) {
            when (val s = state) {
                is SchoolDetailUiState.Success -> WithRestrictions(s) { SchoolDetailContent(s, viewModel, exits) }
                else -> Column(Modifier.fillMaxSize().padding(top = insets.top + 6.dp, bottom = insets.bottom)) {
                    FloatingHeader(Modifier.padding(horizontal = Floating.Side)) { BackIcon(exits.onBack) }
                    if (s is SchoolDetailUiState.Error) LoadError(s.message, viewModel::load) else SkeletonSchoolDetail()
                }
            }
        }
    }
}

/** Restricciones en vigor («!» en sectores y piedras): se dan aquí una vez y las leen las piezas de dentro. */
@Composable
private fun WithRestrictions(s: SchoolDetailUiState.Success, content: @Composable () -> Unit) {
    val vm: SchoolRestrictionsViewModel = hiltViewModel()
    LaunchedEffect(s.school.id) { vm.load(s.school.id) }
    val restrictions by vm.state.collectAsStateWithLifecycle()
    val ui = remember(restrictions, s.blocks) { restrictions?.takeUnless { it.isEmpty }?.let { SchoolRestrictionsUi(it, s.blocks) } }
    CompositionLocalProvider(LocalSchoolRestrictions provides ui, content = content)
}

@Composable
private fun LoadError(message: String, onRetry: () -> Unit) = Center {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, Modifier.padding(horizontal = 32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        FloatingTextButton(stringResource(R.string.common_retry), Modifier.padding(top = 8.dp), onClick = onRetry)
    }
}
