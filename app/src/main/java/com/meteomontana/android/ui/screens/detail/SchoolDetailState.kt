package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.data.stats.MonthlyStats
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.Note
import com.meteomontana.android.domain.model.School

// Estado de la ficha de escuela, la oferta de fotos sin conexión y qué vías de una piedra tienes hechas.

sealed interface SchoolDetailUiState {
    data object Loading : SchoolDetailUiState
    data class Error(val message: String) : SchoolDetailUiState
    data class Success(
        val school: School,
        val forecast: Forecast?,
        val forecastError: String?,
        val notes: List<Note>,
        /** No se han podido pedir: «sin notas» sería mentira. */
        val notesFailed: Boolean = false,
        val isFavorite: Boolean,
        val blocks: List<Block>,
        val monthlyStats: MonthlyStats? = null,
        val monthlyLoading: Boolean = false,
        val isSavedOffline: Boolean = false,
        /** Se están guardando sus datos y su mapa (las fotos llevan su propio progreso). */
        val isSavingOffline: Boolean = false,
        /** Si !=null, los datos provienen del snapshot offline guardado en esa fecha (epoch ms). */
        val offlineSnapshotAt: Long? = null,
        /** Si !=null, el forecast viene de la caché local y se bajó en esa fecha (epoch ms). */
        val forecastCachedAt: Long? = null,
        /** Boletín de montaña AEMET si la escuela cae en uno de los 9 macizos. */
        val mountainBulletin: com.meteomontana.android.domain.model.MountainBulletin? = null,
        /** Aproximaciones (parking → sector) — docs/APPROACH_DESIGN.md (solo lectura). */
        val approaches: List<com.meteomontana.android.domain.model.Approach> = emptyList(),
        /** Si !=null, hay que preguntar al usuario si baja las fotos (puede ir
         *  por datos). Guardar los datos no se pregunta: pesan poco. */
        val ofertaFotosOffline: OfertaFotosOffline? = null,
        /** Progreso 0..1 mientras bajan las fotos; null = no hay descarga. */
        val descargaFotos: Float? = null,
        /** Cuántas fotos NO se pudieron bajar. Se avisa: prometer fotos que
         *  luego faltan se descubre ya sin cobertura, cuando no hay remedio. */
        val fotosOfflineFallidas: Int? = null
    ) : SchoolDetailUiState
}

/** Lo que se le ofrece al usuario descargar para ver la escuela sin cobertura. */
data class OfertaFotosOffline(val cuantas: Int, val bytesEstimados: Long)
