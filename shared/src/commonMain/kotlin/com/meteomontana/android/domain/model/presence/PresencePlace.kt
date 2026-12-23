package com.meteomontana.android.domain.model.presence

/** Un sitio donde se puede estar «Aquí» y que tiene su chat: una escuela o un rocódromo. */
sealed interface PresencePlace {
    /** Su chat dentro de `school_chats`. */
    val chatId: String

    /** Desde cuántos km se puede marcar «Aquí». El servidor lo comprueba; aquí es para decirlo. */
    val radiusKm: Int

    data class School(val id: String) : PresencePlace {
        override val chatId: String get() = id
        override val radiusKm: Int get() = 5
    }

    data class Gym(val id: Long) : PresencePlace {
        override val chatId: String get() = GYM_PREFIX + id
        override val radiusKm: Int get() = 2
    }

    companion object {
        private const val GYM_PREFIX = "gym-"

        fun ofChatId(chatId: String): PresencePlace =
            chatId.removePrefix(GYM_PREFIX).toLongOrNull()?.takeIf { chatId.startsWith(GYM_PREFIX) }?.let(::Gym) ?: School(chatId)
    }
}

/** Un sitio con gente ahora mismo, o favorito. [km] es null si no se sabe dónde está quien mira. */
data class PlaceNow(
    val place: PresencePlace, val name: String, val lat: Double, val lon: Double, val people: Int, val km: Double?, val favorite: Boolean
)

/** «Aquí» desde demasiado lejos: el servidor no lo deja marcar. */
class TooFarFromPlaceException(val place: PresencePlace) : Exception("Too far from ${place.chatId}")
