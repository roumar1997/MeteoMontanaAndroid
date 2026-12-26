package com.meteomontana.android.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.ConfirmSheet

/** Lo que hay a medio rellenar en lo que está abierto encima: antes de cerrarlo (atrás, una pestaña o un aviso) se pregunta. */
@Stable
class LeaveGuard {
    private var unsaved: Any? = null

    /** Lo que se hará si se dice que sí a descartar; null = no se está preguntando. */
    var asking: (() -> Unit)? by mutableStateOf(null)
        private set

    fun mark(form: Any, changed: Boolean) {
        if (changed) unsaved = form else if (unsaved === form) unsaved = null
    }

    fun leave(go: () -> Unit) { if (unsaved == null) go() else asking = go }

    fun discard(go: () -> Unit) {
        unsaved = null
        asking = null
        go()
    }

    fun stay() { asking = null }
}

val LocalLeaveGuard = staticCompositionLocalOf { LeaveGuard() }

/**
 * Volver desde un formulario: con [changed] se pregunta antes de perder lo escrito. Sigue contando con otra página abierta
 * encima (Mi material desde Editar perfil) y se olvida al cerrarse la pantalla. Con [ownsBack] a false, el atrás lo lleva ella.
 */
@Composable
internal fun rememberLeaving(changed: Boolean, ownsBack: Boolean = true, onBack: () -> Unit): () -> Unit {
    val guard = LocalLeaveGuard.current
    val screen = LocalLifecycleOwner.current.lifecycle
    SideEffect { guard.mark(screen, changed) }
    DisposableEffect(screen) {
        // Sin quitarlo al salir de la composición: la pantalla sigue viva debajo de la que se abre encima.
        screen.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) guard.mark(screen, false) })
        onDispose { }
    }
    val leave = { guard.leave(onBack) }
    BackHandler(enabled = changed && ownsBack, onBack = leave)
    return leave
}

/** La pregunta, una sola para toda la app. */
@Composable
internal fun LeaveQuestion(guard: LeaveGuard) {
    // La hoja se cierra antes de contestar: lo que se iba a hacer se guarda aquí.
    val go = guard.asking ?: return
    ConfirmSheet(
        stringResource(R.string.pp_discard_title), stringResource(R.string.fl_unsaved_note), stringResource(R.string.pr_discard), { guard.discard(go) }, guard::stay
    )
}
