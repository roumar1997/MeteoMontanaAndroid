package com.meteomontana.android.ui.screens.propose

import android.net.Uri
import kotlinx.serialization.Serializable

/**
 * Por dónde iba una piedra nueva cuando Android cerró la app, casi siempre con la cámara abierta. Es pequeño a propósito: las
 * líneas y sus fotos están en el borrador [draftId].
 */
@Serializable
internal data class ProposalSnapshot(
    val draftId: String,
    val place: Pair<Double, Double>?,
    val photos: List<SavedPhoto>,
    /** Ya se había mirado si hay otra piedra ahí. */
    val asked: Boolean,
    /** Se estaba eligiendo una foto. */
    val choosing: Boolean,
    /** Ya se estaba rellenando la piedra. */
    val started: Boolean = false,
    /** Desde ella se había vuelto a las fotos. */
    val adding: Boolean = false,
    /** La foto que se miraba en el repaso. */
    val face: Int = 0
)

@Serializable
internal data class SavedPhoto(val uri: String, val lat: Double?, val lon: Double?, val aspect: String?, val farKm: Int?) {
    fun seed() = PhotoSeed(Uri.parse(uri), lat, lon, aspect, farKm)

    companion object {
        fun of(p: PhotoSeed) = SavedPhoto(p.photoUri.toString(), p.lat, p.lon, p.aspect, p.farKm)
    }
}
