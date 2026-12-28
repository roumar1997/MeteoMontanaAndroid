package com.meteomontana.android.domain.social

import com.meteomontana.android.domain.model.FollowStatus
import com.meteomontana.android.domain.model.Notification
import com.meteomontana.android.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.datetime.Clock

/** Qué tengo yo con otra persona. */
enum class FollowMark {
    NOT_FOLLOWING, FOLLOWING, REQUESTED;

    companion object {
        fun of(status: FollowStatus): FollowMark = when {
            status.iFollowThem -> FOLLOWING
            status.requestPending -> REQUESTED
            else -> NOT_FOLLOWING
        }

        /** Cómo quedará al tocar el botón: se enseña ya, sin esperar al servidor. A un perfil privado se le pide. */
        fun afterTap(status: FollowStatus, isPublic: Boolean): FollowStatus = when (of(status)) {
            NOT_FOLLOWING -> if (isPublic) status.copy(iFollowThem = true, followers = status.followers + 1) else status.copy(requestPending = true)
            FOLLOWING -> status.copy(iFollowThem = false, followers = (status.followers - 1).coerceAtLeast(0))
            REQUESTED -> status.copy(requestPending = false)
        }
    }
}

/** Lo que se sabe de cada persona, y con quién se está cambiando ahora. De quien no está aún no se sabe nada: no se le pone botón. */
data class FollowMarks(val marks: Map<String, FollowMark> = emptyMap(), val busy: Set<String> = emptySet()) {
    /** Gente a la que se sabe que no sigo. */
    val notFollowed: Set<String> get() = marks.filterValues { it != FollowMark.FOLLOWING }.keys

    fun markOf(uid: String): FollowMark? = marks[uid]
    fun isBusy(uid: String): Boolean = uid in busy
}

/**
 * A quién sigo, uno solo para toda la app: las listas, el buscador, los avisos, el perfil y el Feed miran aquí, y lo que se
 * cambia en uno se nota en los demás. Es de una cuenta: lo de otra no se hereda.
 */
class FollowStore(
    private val repo: SocialRepository,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val currentUid: () -> String?
) {
    private data class Owned(
        val owner: String? = null,
        val follows: FollowMarks = FollowMarks(),
        /** Sube con cada cambio hecho aquí. */
        val moment: Long = 0,
        /** Cuándo se cambió a cada persona: una respuesta pedida antes ya no vale para ella. */
        val changed: Map<String, Long> = emptyMap(),
        /** Cuándo se preguntó por cada una, en milisegundos. */
        val asked: Map<String, Long> = emptyMap()
    )

    private val state = MutableStateFlow(Owned())

    val me: String? get() = currentUid()
    val current: FollowMarks get() = state.value.seen().follows

    /** Las marcas, cada vez que cambian. */
    fun observe(): Flow<FollowMarks> = state.map { it.seen().follows }.distinctUntilChanged()

    /** Se apunta antes de pedir algo al servidor; con ello, [know] descarta lo que haya cambiado mientras tanto. */
    fun moment(): Long = state.value.seen().moment

    /** Lo que otra respuesta del servidor, pedida en [since], dice de una persona. */
    fun know(uid: String, status: FollowStatus, since: Long) = learn(mapOf(uid to FollowMark.of(status)), since)

    /** Los avisos dicen si sigo a quien los provoca. */
    fun know(inbox: List<Notification>, since: Long) = learn(
        inbox.mapNotNull { n ->
            n.actorUid?.let { it to if (n.iFollowActor) FollowMark.FOLLOWING else if (n.followRequested) FollowMark.REQUESTED else FollowMark.NOT_FOLLOWING }
        }.toMap(), since
    )

    /** Mi lista de seguidos entera: quien no está en ella ya no lo sigo. */
    fun knowFollowing(uids: Set<String>, since: Long) = edit { s ->
        val gone = s.follows.marks.filter { (uid, mark) -> mark == FollowMark.FOLLOWING && uid !in uids }.mapValues { FollowMark.NOT_FOLLOWING }
        s.learned(uids.associateWith { FollowMark.FOLLOWING } + gone, since)
    }

    /** Salen en mi Feed de seguidos, pedido en [since]: a quien tenía mi solicitud pendiente, me la ha aceptado. */
    fun accepted(uids: Set<String>, since: Long) = edit { s ->
        s.learned(uids.filter { s.follows.marks[it] == FollowMark.REQUESTED }.associateWith { FollowMark.FOLLOWING }, since)
    }

    /** Al bloquear a alguien se deja de seguirle. */
    fun blocked(uid: String) = edit { it.changed(uid, FollowMark.NOT_FOLLOWING) }

    /** A quién sigo, de una vez; null si no se ha podido saber. */
    @Throws(Exception::class)
    suspend fun load(): Set<String>? {
        val since = moment()
        val uids = attempt { me?.let { repo.getFollowing(it) } }?.map { it.uid }?.toSet() ?: return null
        knowFollowing(uids, since)
        return uids
    }

    /** Al verse la fila de alguien a quien no sigo: puede que ya se lo haya pedido. No se vuelve a preguntar enseguida. */
    @Throws(Exception::class)
    suspend fun check(uid: String) {
        val s = state.value.seen()
        val fresh = s.asked[uid]?.let { now() - it < ASK_AGAIN_MS } == true
        if (uid == me || uid in s.follows.busy || s.follows.marks[uid] == FollowMark.FOLLOWING || (fresh && uid in s.follows.marks)) return
        val status = attempt { repo.getFollowStatus(uid) } ?: return
        know(uid, status, s.moment)
        edit { it.copy(asked = it.asked + (uid to now())) }
    }

    /** Seguir si no le sigo; si no, dejar de seguirle o retirar la solicitud. Solo cambia si el servidor lo hace; si no, lanza. */
    @Throws(Exception::class)
    suspend fun toggle(uid: String) {
        when (current.marks[uid]) {
            null -> return
            FollowMark.NOT_FOLLOWING -> follow(uid)
            else -> change(uid) { repo.unfollow(uid); FollowMark.NOT_FOLLOWING }
        }
    }

    @Throws(Exception::class)
    suspend fun follow(uid: String) = change(uid) {
        repo.follow(uid)
        // Si el perfil es privado, seguir se queda en solicitud: se pregunta cómo ha quedado.
        attempt { repo.getFollowStatus(uid) }?.let { FollowMark.of(it) } ?: FollowMark.FOLLOWING
    }

    private suspend fun change(uid: String, onServer: suspend () -> FollowMark) {
        if (uid == me || uid in current.busy) return
        edit { it.copy(follows = it.follows.copy(busy = it.follows.busy + uid)) }
        try {
            val after = onServer()
            edit { it.changed(uid, after) }
        } catch (e: CancellationException) {
            // Se ha cerrado la pantalla a medias: no se sabe cómo ha quedado, y se volverá a preguntar.
            edit { it.copy(follows = it.follows.copy(marks = it.follows.marks - uid), moment = it.moment + 1, changed = it.changed + (uid to it.moment + 1)) }
            throw e
        } finally {
            edit { it.copy(follows = it.follows.copy(busy = it.follows.busy - uid)) }
        }
    }

    private fun learn(marks: Map<String, FollowMark>, since: Long) = edit { it.learned(marks, since) }

    private fun Owned.learned(marks: Map<String, FollowMark>, since: Long): Owned {
        val valid = marks.filterKeys { it != me && it !in follows.busy && (changed[it] ?: 0) <= since }
        return copy(follows = follows.copy(marks = follows.marks + valid))
    }

    private fun Owned.changed(uid: String, mark: FollowMark): Owned =
        copy(follows = follows.copy(marks = follows.marks + (uid to mark)), moment = moment + 1, changed = changed + (uid to moment + 1))

    private fun edit(change: (Owned) -> Owned) = state.update { change(it.seen()) }

    private fun Owned.seen(): Owned = currentUid().let { uid -> if (uid == owner) this else Owned(owner = uid) }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object { const val ASK_AGAIN_MS = 60_000L }
}
