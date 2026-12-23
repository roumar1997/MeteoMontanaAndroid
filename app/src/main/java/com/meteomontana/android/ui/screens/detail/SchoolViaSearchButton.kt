package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.screens.schools.map.SchoolViaSearchBar

/**
 * Buscador de vías y bloques de la escuela como diálogo anclado arriba (el teclado no lo tapa). Tocar fuera lo cierra;
 * elegir un resultado lo cierra y abre su piedra ([onPicked] lleva además a la pestaña del mapa).
 */
@Composable
fun SchoolViaSearchDialog(
    blocks: List<Block>,
    viewModel: SchoolDetailViewModel,
    onPicked: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Fondo a pantalla completa: tocar fuera cierra; la tarjeta de dentro se queda sus propios toques.
        Box(Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .clickable(enabled = false, onClick = {})
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                SchoolViaSearchBar(blocks = blocks, viewModel = viewModel, onPicked = onPicked)
            }
        }
    }
}
