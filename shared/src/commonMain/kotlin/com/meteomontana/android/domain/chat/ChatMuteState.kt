package com.meteomontana.android.domain.chat

/**
 * Lo que el móvil sabe de los chats silenciados.
 *
 * @param owner   de qué cuenta es [muted]; null si se guardó antes de apuntarlo (versiones que solo silenciaban en el móvil)
 * @param pending por cuenta, lo cambiado que el servidor aún no ha confirmado (true = silenciar)
 */
internal data class ChatMuteState(
    val owner: String? = null,
    val muted: Set<String> = emptySet(),
    val pending: Map<String, Map<String, Boolean>> = emptyMap()
) {
    fun pendingOf(uid: String): Map<String, Boolean> = pending[uid].orEmpty()

    /**
     * Visto por [uid]. Lo guardado sin dueño pasa a ser suyo y queda pendiente de subir. Si era de otra cuenta no se hereda:
     * solo queda lo que esa persona tuviera sin subir, hasta que el servidor diga el resto.
     */
    fun ownedBy(uid: String?): ChatMuteState = when {
        uid == null || uid == owner -> this
        owner == null -> copy(owner = uid, pending = pending + (uid to muted.associateWith { true } + pendingOf(uid)))
        else -> copy(owner = uid, muted = pendingOf(uid).filterValues { it }.keys)
    }

    /** El cambio, en el móvil y apuntado para subirlo. */
    fun with(convId: String, mute: Boolean): ChatMuteState {
        val ids = if (mute) muted + convId else muted - convId
        val uid = owner ?: return copy(muted = ids)
        return copy(muted = ids, pending = pending + (uid to pendingOf(uid) + (convId to mute)))
    }

    /** El servidor ha contestado a [uid] con [server] tras recibir [sent]. Lo tocado mientras tanto manda y sigue pendiente. */
    fun confirmed(uid: String, sent: Map<String, Boolean>, server: Set<String>): ChatMuteState {
        val left = pendingOf(uid).filterNot { (id, mute) -> sent[id] == mute }
        val rest = if (left.isEmpty()) pending - uid else pending + (uid to left)
        if (owner != uid) return copy(pending = rest)
        return copy(muted = server + left.filterValues { it }.keys - left.filterValues { !it }.keys, pending = rest)
    }

    /** Una línea por dato, con tabuladores (los ids de chat no los llevan). */
    fun encode(): String = buildList {
        owner?.let { add("$OWNER\t$it") }
        muted.forEach { add("$MUTED\t$it") }
        pending.forEach { (uid, changes) -> changes.forEach { (id, mute) -> add("${if (mute) TO_MUTE else TO_UNMUTE}\t$uid\t$id") } }
    }.joinToString("\n")

    companion object {
        private const val OWNER = "owner"
        private const val MUTED = "muted"
        private const val TO_MUTE = "mute"
        private const val TO_UNMUTE = "unmute"

        fun decode(text: String): ChatMuteState = text.split('\n').fold(ChatMuteState()) { state, line ->
            val parts = line.split('\t')
            when {
                parts.size == 2 && parts[0] == OWNER -> state.copy(owner = parts[1])
                parts.size == 2 && parts[0] == MUTED -> state.copy(muted = state.muted + parts[1])
                parts.size == 3 && (parts[0] == TO_MUTE || parts[0] == TO_UNMUTE) ->
                    state.copy(pending = state.pending + (parts[1] to state.pendingOf(parts[1]) + (parts[2] to (parts[0] == TO_MUTE))))
                else -> state
            }
        }
    }
}
