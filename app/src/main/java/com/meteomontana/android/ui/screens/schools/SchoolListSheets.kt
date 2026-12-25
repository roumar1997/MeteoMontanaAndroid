package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R

// Hojas y avisos de Escuelas: «Aportar», banner y diálogo del café, y su botón con borde.

/** Las formas de aportar al catalogo, cada una con su porque. */
@Composable
internal fun AportarSheet(
    onDismiss: () -> Unit,
    onPiedra: () -> Unit,
    onEscuela: () -> Unit,
    /** Un muro o rocódromo que falta; null con los rocódromos apagados. */
    onMuro: (() -> Unit)?
) {
    FloatingSheet(stringResource(R.string.contribute_title), onDismiss) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionCard(CumbreIcons.Camera, stringResource(R.string.contribute_block), stringResource(R.string.contribute_block_hint), onPiedra)
            OptionCard(Icons.Outlined.AddLocationAlt, stringResource(R.string.contribute_school), stringResource(R.string.contribute_school_hint), onEscuela)
            onMuro?.let { OptionCard(CumbreIcons.Plus, stringResource(R.string.gym_new_title), stringResource(R.string.contribute_wall_hint), it) }
        }
    }
}
