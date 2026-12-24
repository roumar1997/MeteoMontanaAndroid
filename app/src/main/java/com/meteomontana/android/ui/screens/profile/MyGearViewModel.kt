package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.api.dto.UpdateProfileRequest
import com.meteomontana.android.domain.model.HeightGroup
import com.meteomontana.android.domain.usecase.profile.GetMyHeightUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.domain.usecase.profile.SetMyHeightUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateMyProfileUseCase
import com.meteomontana.android.ui.meetups.buildGearJson
import com.meteomontana.android.ui.meetups.parseGear
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MyGearState(
    /** null = aún no ha llegado: no se enseñan ceros que se pudieran guardar encima de lo de verdad. */
    val gear: Map<String, Int>? = null,
    val height: HeightGroup? = null,
    val failed: Boolean = false
)

/** Mi material y mi altura. Cada cambio se ve ya y se guarda al dejar de tocar. */
@HiltViewModel
class MyGearViewModel @Inject constructor(
    private val getMyProfile: GetMyProfileUseCase,
    private val updateMyProfile: UpdateMyProfileUseCase,
    private val getMyHeight: GetMyHeightUseCase,
    private val setMyHeight: SetMyHeightUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(MyGearState())
    val state: StateFlow<MyGearState> = _state.asStateFlow()

    private var stored: Map<String, Int> = emptyMap()
    private var pending: Map<String, Int>? = null
    private var saving: Job? = null

    init { load() }

    fun load() {
        _state.update { it.copy(failed = false) }
        viewModelScope.launch {
            attempt {
                stored = parseGear(getMyProfile().gearJson)
                _state.update { it.copy(gear = stored) }
            }
        }
        viewModelScope.launch { attempt { getMyHeight().let { h -> _state.update { it.copy(height = h) } } } }
    }

    fun change(key: String, count: Int) {
        val next = (_state.value.gear ?: return) + (key to count.coerceAtLeast(0))
        pending = next
        _state.update { it.copy(gear = next, failed = false) }
        saving?.cancel()
        saving = viewModelScope.launch {
            delay(SETTLE_MS)
            if (attempt { save(next) }) { stored = next; pending = null } else _state.update { it.copy(gear = stored) }
        }
    }

    fun setHeight(group: HeightGroup) {
        val before = _state.value.height
        _state.update { it.copy(height = group, failed = false) }
        viewModelScope.launch { if (!attempt { setMyHeight(group) }) _state.update { it.copy(height = before) } }
    }

    /** Solo el material: lo demás va a null y el servidor conserva lo suyo. */
    private suspend fun save(gear: Map<String, Int>) { updateMyProfile(UpdateProfileRequest(gearJson = buildGearJson(gear))) }

    /** Salir justo después de tocar no pierde el cambio. */
    override fun onCleared() {
        val gear = pending ?: return
        CoroutineScope(Dispatchers.IO).launch { runCatching { save(gear) } }
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        _state.update { it.copy(failed = true) }
        false
    }

    private companion object { const val SETTLE_MS = 600L }
}
