package com.meteomontana.android.domain.usecase.gym

import com.meteomontana.android.domain.model.gym.GymSummary
import com.meteomontana.android.domain.port.KeyValueStore
import kotlinx.coroutines.CancellationException

/**
 * Mi rocódromo y mis dos órdenes (categorías de Ascensiones y rocódromos). Manda el servidor; el móvil guarda una copia para
 * tenerlos sin conexión y recuerda si queda un cambio por subir. [store] guarda lo de cada cuenta aparte. Igual en iOS y Android.
 */
class MyGymPreferences(
    private val store: KeyValueStore,
    private val homeGym: HomeGymUseCase,
    private val ascents: AscentOrderUseCase,
    private val gyms: GymOrderUseCase
) {
    fun homeGymId(): Long? = store.getString(HOME)?.toLongOrNull()

    /** «BOARDS,BLOCKS,ROUTES»; null si no lo he cambiado. */
    fun ascentOrder(): String? = read(ASCENTS)

    /** Ids «5,3,9»; null si no lo he cambiado. */
    fun gymOrder(): String? = read(GYMS)

    /** Con el resumen propio recién bajado: se queda lo del servidor, y sube lo elegido aquí que no tenga. No lanza por la red. */
    @Throws(Exception::class)
    suspend fun sync(remote: GymSummary) {
        adoptHomeGym(remote.homeGym?.id)
        sync(ASCENTS, remote.ascentOrder) { ascents.set(it) }
        sync(GYMS, remote.gymOrder) { gyms.set(it) }
    }

    /** Pregunta al servidor por mi rocódromo y devuelve el que queda. Sin conexión, el del móvil. */
    @Throws(Exception::class)
    suspend fun syncHomeGym(): Long? {
        attempt { adoptHomeGym(homeGym.mine()?.id) }
        return homeGymId()
    }

    /** Se ve ya. False si aún no ha llegado al servidor: se sube la próxima vez. */
    @Throws(Exception::class)
    suspend fun setHomeGym(id: Long?): Boolean {
        storeHomeGym(id)
        return attempt { homeGym.set(id) }
    }

    /** Lo deja puesto en el móvil al momento, antes de avisar al servidor con [setHomeGym]. */
    fun storeHomeGym(id: Long?) = store.putString(HOME, id?.toString().orEmpty())

    @Throws(Exception::class)
    suspend fun saveAscentOrder(order: String) = save(ASCENTS, order) { ascents.set(it) }

    @Throws(Exception::class)
    suspend fun saveGymOrder(order: String) = save(GYMS, order) { gyms.set(it) }

    private suspend fun adoptHomeGym(server: Long?) {
        if (server != null) storeHomeGym(server) else homeGymId()?.let { mine -> attempt { homeGym.set(mine) } }
    }

    private suspend fun sync(key: String, server: String?, upload: suspend (String) -> Unit) {
        val mine = read(key)
        if (mine != null && (server == null || store.getString(key + PENDING) == "1")) send(key, mine, upload)
        else if (server != null) write(key, server, pending = false)
    }

    private suspend fun save(key: String, order: String, upload: suspend (String) -> Unit) {
        write(key, order, pending = true)
        send(key, order, upload)
    }

    /** Solo deja de estar pendiente si sigue siendo lo mismo: puede haberse cambiado otra vez, o haber entrado otra persona. */
    private suspend fun send(key: String, order: String, upload: suspend (String) -> Unit) {
        if (attempt { upload(order) } && read(key) == order) write(key, order, pending = false)
    }

    private fun read(key: String): String? = store.getString(key)?.takeIf { it.isNotBlank() }

    private fun write(key: String, order: String, pending: Boolean) {
        store.putString(key, order)
        store.putString(key + PENDING, if (pending) "1" else "")
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    companion object {
        private const val HOME = "home_gym_id"
        private const val ASCENTS = "ascent_tab_order"
        private const val GYMS = "gym_order"
        private const val PENDING = "_pending"

        /** Las claves que son de cada cuenta. */
        val KEYS = setOf(HOME, ASCENTS, ASCENTS + PENDING, GYMS, GYMS + PENDING)
    }
}
