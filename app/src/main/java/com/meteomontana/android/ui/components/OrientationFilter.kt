package com.meteomontana.android.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.usecase.community.GetSchoolOrientationsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Filtro por ORIENTACIÓN de las piedras de una escuela (buscador del mapa):
 * chips TODAS / N / NE / … con el nº de piedras con ese consenso comunitario.
 * En verano buscas caras norte; en invierno, caras sur — este filtro lo hace
 * de un toque, en la lista Y en los marcadores del mapa.
 *
 * El consenso viene de UNA llamada (GET /schools/{id}/orientations); las
 * piedras sin votos solo aparecen en TODAS.
 */
@HiltViewModel
class OrientationFilterViewModel @Inject constructor(
    private val getSchoolOrientations: GetSchoolOrientationsUseCase
) : ViewModel() {

    /** blockId → aspecto de consenso ("N", "SO"…). Vacío hasta que carga. */
    private val _orientations = MutableStateFlow<Map<String, String>>(emptyMap())
    val orientations: StateFlow<Map<String, String>> = _orientations

    /** Aspecto elegido; null = TODAS. */
    private val _selected = MutableStateFlow<String?>(null)
    val selected: StateFlow<String?> = _selected

    private var loadedSchoolId: String? = null

    fun load(schoolId: String) {
        if (schoolId == loadedSchoolId) return
        loadedSchoolId = schoolId
        viewModelScope.launch {
            // Sin red o sin votos → mapa vacío: el filtro simplemente no filtra.
            runCatching { getSchoolOrientations(schoolId) }
                .onSuccess { _orientations.value = it }
        }
    }

    fun select(aspect: String?) {
        _selected.value = if (_selected.value == aspect) null else aspect
    }

    companion object {
        val ASPECTS = com.meteomontana.android.domain.util.Aspect.ALL
    }
}
