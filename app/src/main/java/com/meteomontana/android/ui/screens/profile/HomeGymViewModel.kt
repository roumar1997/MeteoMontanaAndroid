package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.usecase.gym.GetCachedGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymSummaryUseCase
import com.meteomontana.android.domain.usecase.gym.HomeGymUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeGymState(
    val current: Gym? = null,
    /** El mío y donde he entrenado, para no tener que buscarlo. */
    val options: List<Gym> = emptyList(),
    /** Elegido en el móvil pero sin llegar todavía al servidor: se sube la próxima vez. */
    val failed: Boolean = false
)

/** Mi rocódromo. Manda el servidor; el móvil guarda una copia para tenerlo sin conexión. */
@HiltViewModel
class HomeGymViewModel @Inject constructor(
    private val pref: HomeGymPreference,
    private val cached: GetCachedGymsUseCase,
    private val server: HomeGymUseCase,
    private val getSummary: GetGymSummaryUseCase,
    private val auth: AuthManager
) : ViewModel() {
    private val _state = MutableStateFlow(HomeGymState())
    val state: StateFlow<HomeGymState> = _state.asStateFlow()

    init {
        show(pref.get())
        viewModelScope.launch {
            // Si el servidor no tiene ninguno y aquí sí hay uno (elegido sin conexión), se sube.
            val mine = attempt { server.mine() to true } ?: return@launch
            val home = mine.first
            if (home != null) { pref.set(home.id); show(home.id) } else pref.get()?.let { attempt { server.set(it) } }
        }
    }

    /** Vuelve a leer lo del móvil: otra pantalla puede haberlo cambiado. */
    fun load() = show(pref.get())

    fun set(id: Long?) {
        pref.set(id)
        show(id)
        viewModelScope.launch {
            val sent = attempt { server.set(id) } != null
            _state.update { it.copy(failed = !sent) }
        }
    }

    private fun show(id: Long?) {
        val gyms = cached().associateBy { it.id }
        val been = auth.currentUid()?.let { uid -> getSummary.offline(uid) { gyms[it]?.name }.byGym.mapNotNull { gyms[it.gymId] } }.orEmpty()
        val current = gyms[id]
        _state.update { it.copy(current = current, options = (listOfNotNull(current) + been).distinctBy { g -> g.id }) }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
