package com.meteomontana.android.domain.repository

/** Mis chats silenciados en el servidor: es él quien deja de mandar el aviso (en iPhone, con la app cerrada, nadie más puede). */
interface ChatMuteRepository {
    suspend fun mine(): Set<String>

    /** Manda solo los cambios y devuelve cómo queda la lista completa. */
    suspend fun change(mute: Set<String>, unmute: Set<String>): Set<String>
}
