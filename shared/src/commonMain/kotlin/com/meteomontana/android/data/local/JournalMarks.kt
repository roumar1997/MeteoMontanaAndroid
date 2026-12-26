package com.meteomontana.android.data.local

import com.meteomontana.android.domain.port.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Las vías que se han marcado en este móvil («escuela|vía»): hechas o en proyecto, según [key]. El diario vive en el servidor y
 * sin conexión no se puede consultar; con esto el ✓ se ve igual y no se apunta dos veces. [store] guarda las de cada cuenta aparte.
 */
open class JournalMarks(private val store: KeyValueStore, private val key: String) {
    private val state = MutableStateFlow(read())

    /** Las de la cuenta abierta, cada vez que cambian. Se relee al pedirlas, por si ha entrado otra persona. */
    val keys: StateFlow<Set<String>> get() = state.also { it.value = read() }

    fun current(): Set<String> = keys.value

    fun add(mark: String) = save(read() + mark)

    fun remove(mark: String) = save(read() - mark)

    /** Lo que dice el servidor, más lo marcado sin conexión que aún no se ha subido. */
    fun sync(server: Set<String>, pending: Set<String>) = save(server + pending)

    private fun read(): Set<String> = decodeKeys(store.getString(key))

    private fun save(marks: Set<String>) {
        store.putString(key, encodeKeys(marks))
        state.value = read()
    }
}
