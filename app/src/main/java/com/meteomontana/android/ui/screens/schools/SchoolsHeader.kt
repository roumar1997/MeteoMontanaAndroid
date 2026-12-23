package com.meteomontana.android.ui.screens.schools

// Cabecera de Escuelas (círculos con nombre: ayuda, gente, chats, noche, avisos; y «Aportar»).

@dagger.hilt.android.lifecycle.HiltViewModel
class ThemeToggleViewModel @javax.inject.Inject constructor(
    private val themeManager: com.meteomontana.android.ui.theme.ThemeManager
) : androidx.lifecycle.ViewModel() {
    val mode = themeManager.mode
    fun toggle() = themeManager.toggle()
}
