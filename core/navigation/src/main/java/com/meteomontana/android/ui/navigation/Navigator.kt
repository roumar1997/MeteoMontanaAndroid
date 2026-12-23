package com.meteomontana.android.ui.navigation

import androidx.navigation.NavHostController

/** Puerto de navegación: las pantallas dicen ADÓNDE quieren ir, no CÓMO. */
interface Navigator {
    fun navigate(destination: Destination)

    /** Atrás: cierra la pantalla actual (o el overlay entero si era la última). */
    fun back()

    /** Sustituye la pantalla actual por [destination] (p. ej. al crear un grupo o una quedada). */
    fun replace(destination: Destination)
}

/**
 * Implementación del overlay: todo se apila en su NavHost (`sheetNav`).
 */
class SheetNavigator(
    private val sheetNav: NavHostController,
    private val onBack: () -> Unit,
) : Navigator {
    override fun navigate(destination: Destination) {
        sheetNav.navigate(destination.route)
    }

    override fun back() = onBack()

    override fun replace(destination: Destination) {
        sheetNav.popBackStack()
        navigate(destination)
    }
}
