package com.meteomontana.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/** Sube cada vez que se vuelve a tocar la pestaña que ya se está viendo. */
val LocalTabReselect = compositionLocalOf { 0 }

/** Volver a tocar la pestaña activa lleva arriba del todo, como en cualquier app: cada pantalla dice aquí cómo. */
@Composable
fun OnTabReselect(action: suspend () -> Unit) {
    val signal = LocalTabReselect.current
    val atStart = remember { signal }
    val now by rememberUpdatedState(action)
    LaunchedEffect(signal) { if (signal != atStart) now() }
}
