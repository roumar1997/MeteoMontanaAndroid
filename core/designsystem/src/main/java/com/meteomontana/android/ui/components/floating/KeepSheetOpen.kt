package com.meteomontana.android.ui.components.floating

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Una hoja solo se cierra cuando la cierra la persona. Si el contenido cambia de tamaño mientras se abre (llegan los
 * comentarios), Material la da por escondida: se queda sin fondo oscuro y, al salir el teclado, desaparece dejando
 * delante una ventana invisible que no deja tocar nada. Aquí se vuelve a subir. Devuelve lo que hay que poner al contenido.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun keepSheetOpen(state: SheetState): Modifier {
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(state, size) {
        if (size != IntSize.Zero && state.currentValue == SheetValue.Hidden) state.show()
    }
    LaunchedEffect(state) {
        // Al cerrarla de verdad la hoja deja de existir antes de que pase este tiempo.
        snapshotFlow { state.currentValue }.collectLatest { if (it == SheetValue.Hidden) { delay(OPENING_MS); state.show() } }
    }
    return Modifier.onSizeChanged { size = it }
}

private const val OPENING_MS = 450L
