package com.meteomontana.android.ui.screens.schools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.meteomontana.android.ui.theme.Spacing
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R

// Estados vacíos y de error de la lista de Escuelas.

/** «No hay nada con estos filtros» + botón para quitarlos (escuelas y vías/bloques usan el mismo). */
@Composable
internal fun EmptyResults(onClear: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.schools_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Spacing.md))
        OutlinedCumbreButton(text = stringResource(R.string.schools_clear_filters), onClick = onClear)
    }
}

@Composable
internal fun ErrorRow(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.school_list_screen_v2_error_1_s, message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(Spacing.md))
        OutlinedCumbreButton(text = stringResource(R.string.common_retry), onClick = onRetry)
    }
}
