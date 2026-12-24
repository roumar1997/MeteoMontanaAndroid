package com.meteomontana.android.ui.screens.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.map.OfflineTileManager
import com.meteomontana.android.data.photos.CacheFotosOffline
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.util.FotosDeEscuela
import com.meteomontana.db.SavedSchool
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Las escuelas que tengo en el móvil para verlas sin cobertura. */
@HiltViewModel
class SavedSchoolsViewModel @Inject constructor(
    private val repo: SavedSchoolRepository,
    private val tiles: OfflineTileManager,
    private val photos: CacheFotosOffline
) : ViewModel() {
    /** null = todavía no se ha leído. */
    val saved: StateFlow<List<SavedSchool>?> = repo.observeSaved().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    /** Quita la escuela con todo lo que ocupa: sus piedras, sus fotos y su mapa. */
    fun remove(id: String) = viewModelScope.launch {
        try {
            val urls = repo.loadOffline(id)?.let { s -> FotosDeEscuela.urlsParaGuardar(s.blocks.map { repo.toBlock(it, s.lines, s.faces) }) }.orEmpty()
            repo.remove(id)
            tiles.removeFor(id)
            photos.borrar(urls)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _failed.value = true
        }
    }

    fun dismissFailure() { _failed.value = false }
}
