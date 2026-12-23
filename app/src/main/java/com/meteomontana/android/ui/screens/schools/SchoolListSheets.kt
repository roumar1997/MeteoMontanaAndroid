package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.meteomontana.android.ui.theme.Spacing
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R

// Hojas y avisos de Escuelas: «Aportar», banner y diálogo del café, y su botón con borde.

/** Las dos formas de aportar al catalogo, cada una con su porque. */
@Composable
internal fun AportarSheet(
    onDismiss: () -> Unit,
    onPiedra: () -> Unit,
    onEscuela: () -> Unit
) {
    FloatingSheet(stringResource(R.string.contribute_title), onDismiss) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionCard(CumbreIcons.Camera, stringResource(R.string.contribute_block), stringResource(R.string.contribute_block_hint), onPiedra)
            OptionCard(Icons.Outlined.AddLocationAlt, stringResource(R.string.contribute_school), stringResource(R.string.contribute_school_hint), onEscuela)
        }
    }
}

/**
 * Botón outlined estilo PWA: borde `ink`, texto `ink`, fondo transparente,
 * radius muy bajo. Material3 OutlinedButton tiene esquinas redondeadas y
 * padding excesivos, así que lo construimos como Box clickable.
 */
@Composable
internal fun OutlinedCumbreButton(
    text: String,
    onClick: () -> Unit,
    textColor: Color? = null,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(com.meteomontana.android.ui.theme.CumbrePillShape)
            .border(1.dp, MaterialTheme.colorScheme.onBackground, com.meteomontana.android.ui.theme.CumbrePillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = textColor ?: MaterialTheme.colorScheme.onBackground
        )
    }
}
