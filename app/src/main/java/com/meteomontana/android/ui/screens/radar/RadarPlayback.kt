package com.meteomontana.android.ui.screens.radar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

private const val FRAME_MS = 420L

/** Por dónde va la película del radar. Sin tocar nada se queda en la última imagen, aunque lleguen nuevas. */
@Stable
class RadarPlayback {
    /** Null = la última. Una posición fija solo cuando la persona la elige o mientras se reproduce. */
    private var chosen by mutableStateOf<Int?>(null)
    var playing by mutableStateOf(false)
        private set
    internal var size by mutableIntStateOf(0)

    val last: Int get() = (size - 1).coerceAtLeast(0)
    val position: Int get() = (chosen ?: last).coerceIn(0, last)

    fun toggle() {
        if (!playing && position == last) chosen = 0
        playing = !playing
    }

    fun seek(to: Int) {
        playing = false
        chosen = to.takeIf { it < last }
    }

    fun stop() {
        playing = false
    }

    /** Otro día: vuelta a la última imagen. */
    fun reset() {
        playing = false
        chosen = null
    }

    internal fun step() {
        val next = position + 1
        if (next >= last) reset() else chosen = next
    }
}

/** Avanza mientras se reproduce, con todas las imágenes ya bajadas y el radar a la vista. */
@Composable
internal fun rememberRadarPlayback(state: RadarUiState, visible: Boolean): RadarPlayback {
    val playback = remember { RadarPlayback() }
    LaunchedEffect(state.day) { playback.reset() }
    LaunchedEffect(state.frames.size) { playback.size = state.frames.size }
    LaunchedEffect(visible) { if (!visible) playback.stop() }
    LaunchedEffect(playback.playing, state.ready) {
        while (playback.playing && state.ready) {
            delay(FRAME_MS)
            playback.step()
        }
    }
    return playback
}
