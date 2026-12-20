package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Lo que tarda una hoja en subir. */
private const val SHEET_OPEN_MILLIS = 300L

/**
 * La hoja sube primero con el esqueleto y monta su contenido cuando ya está arriba: montarlo mientras subía la hacía
 * dar un trompicón (Álvaro, 2026-12-20).
 */
@Composable
internal fun ColumnScope.OpenThenLoad(key: String, content: @Composable ColumnScope.() -> Unit) {
    var ready by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { delay(SHEET_OPEN_MILLIS); ready = true }
    if (ready) {
        content()
    } else {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp).shimmer(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Bone(70.dp, 12.dp)
            Bone(190.dp, 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { BonePill(130.dp, 30.dp); BonePill(70.dp, 30.dp) }
            Bone(height = 300.dp, width = null, shape = RoundedCornerShape(6.dp))
            repeat(3) { Bone(null, 44.dp) }
        }
    }
}
