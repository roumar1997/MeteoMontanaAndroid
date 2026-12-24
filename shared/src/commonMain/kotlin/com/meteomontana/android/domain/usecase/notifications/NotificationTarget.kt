package com.meteomontana.android.domain.usecase.notifications

import com.meteomontana.android.domain.model.Notification

/** A dónde lleva tocar un aviso de la bandeja. */
enum class NotificationPlace { USER, SCHOOL, CHAT, MEETUP, FEED_POST, SUBMISSIONS, FOLLOW_REQUESTS }

/** El sitio y, si hace falta para abrirlo, su id. */
data class NotificationTarget(val place: NotificationPlace, val id: String?) {
    companion object {
        /** null si el aviso no lleva a ningún sitio (un mensaje del equipo, una denuncia revisada…). */
        fun of(n: Notification): NotificationTarget? {
            val place = when (n.targetType) {
                "follow_request" -> return NotificationTarget(NotificationPlace.FOLLOW_REQUESTS, null)
                "submission", "contribution" -> return NotificationTarget(NotificationPlace.SUBMISSIONS, null)
                "user" -> NotificationPlace.USER
                "school", "school_detail" -> NotificationPlace.SCHOOL
                "chat", "message" -> NotificationPlace.CHAT
                "meetup" -> NotificationPlace.MEETUP
                "feed_post" -> NotificationPlace.FEED_POST
                else -> return null
            }
            return n.targetId?.takeIf { it.isNotBlank() }?.let { NotificationTarget(place, it) }
        }
    }
}
