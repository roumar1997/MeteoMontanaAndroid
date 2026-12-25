package com.meteomontana.android.domain.util

/** Dónde se está al rellenar una piedra: con los datos de las líneas de una foto, dibujándolas o repasándolo todo. */
enum class StoneStage { PHOTO, DRAW, REVIEW }

/** Lo que toca al acabar con una foto. */
enum class TourNext { NEXT_PHOTO, SKIP_PHOTO, REVIEW }

/**
 * El recorrido de una piedra, foto a foto: las líneas de esa foto, dibujarlas y a la siguiente; la última lleva a repasar. Desde
 * el repaso se puede volver a una foto suelta, y entonces se vuelve a él. Lo usan las dos apps.
 *
 * @property photo la foto elegida. @property walking se va de una en una; si no, solo se ha entrado a esa desde el repaso.
 */
data class StoneTour(val stage: StoneStage = StoneStage.REVIEW, val photo: Int = 0, val walking: Boolean = false) {

    /** Elegir otra foto sin cambiar de pantalla. */
    fun select(photo: Int): StoneTour = copy(photo = photo)

    /** A las líneas de la foto elegida, desde el repaso o dejando de dibujar. */
    fun lines(): StoneTour = copy(stage = StoneStage.PHOTO)

    fun draw(): StoneTour = copy(stage = StoneStage.DRAW)

    /** @param empty en esta foto no se ha puesto nada. */
    fun next(photos: Int, empty: Boolean): TourNext = when {
        !walking || photo >= photos - 1 -> TourNext.REVIEW
        empty -> TourNext.SKIP_PHOTO
        else -> TourNext.NEXT_PHOTO
    }

    /** Se acabó con esta foto. */
    fun advance(photos: Int): StoneTour =
        if (walking && photo < photos - 1) StoneTour(StoneStage.PHOTO, photo + 1, walking = true) else StoneTour(StoneStage.REVIEW, photo)

    /** La flecha de volver; null = ya no queda nada detrás y se sale. */
    fun back(): StoneTour? = when {
        stage == StoneStage.DRAW -> lines()
        stage == StoneStage.REVIEW -> null
        !walking -> StoneTour(StoneStage.REVIEW, photo)
        photo > 0 -> copy(photo = photo - 1)
        else -> null
    }

    /** Lo que guarda el borrador: la foto por la que se iba, o null si ya se estaba repasando. */
    val resumeAt: Int? get() = photo.takeIf { walking && stage != StoneStage.REVIEW }

    companion object {
        /** Empieza por la primera foto (o por [from]); sin fotos no hay recorrido: se va al repaso. */
        fun start(photos: Int, from: Int = 0): StoneTour =
            if (from in 0 until photos) StoneTour(StoneStage.PHOTO, from, walking = true) else StoneTour()

        /** Al retomar un borrador. Los guardados antes de que hubiera recorrido no dicen por dónde se iba: al repaso. */
        fun resume(at: Int?, photos: Int): StoneTour = if (at == null) StoneTour() else start(photos, at.coerceIn(0, maxOf(photos - 1, 0)))
    }
}
