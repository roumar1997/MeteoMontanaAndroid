package com.meteomontana.android.ui.components

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.meteomontana.android.domain.util.JustAdded

/** El id de lo recién añadido a [ids], para bajar hasta ello con [revealIf]. */
@Composable
fun rememberJustAdded(ids: List<String>): String? {
    var before by remember { mutableStateOf(emptyList<String>()) }
    var added by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ids) {
        JustAdded.of(before, ids)?.let { added = it }
        before = ids
    }
    return added
}

/** Se desplaza hasta esto en cuanto [active]: lo que se acaba de escribir se ve aunque la lista sea larga o esté el teclado. */
@Composable
fun Modifier.revealIf(active: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(active) { if (active) requester.bringIntoView() }
    return bringIntoViewRequester(requester)
}
