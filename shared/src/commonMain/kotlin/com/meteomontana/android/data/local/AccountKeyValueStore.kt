package com.meteomontana.android.data.local

import com.meteomontana.android.domain.port.KeyValueStore
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Lo que es de una persona y no del móvil: cada cuenta tiene su copia ([strings] y [lists] se guardan con el uid detrás), así lo
 * de una no lo ve ni lo sube la siguiente. Las demás claves pasan tal cual. Sin sesión no hay nada que leer ni dónde escribir.
 *
 * Las versiones anteriores guardaban una sola copia para todas: la adopta la cuenta que esté abierta, una vez, y la antigua se borra.
 * Por eso hay que crearlo al arrancar la app, antes de que pueda entrar otra persona.
 */
class AccountKeyValueStore(
    private val store: KeyValueStore,
    private val strings: Set<String>,
    /** Guardadas antes como lista del sistema; al adoptarlas pasan a texto (ver [encodeKeys]). */
    private val lists: Set<String> = emptySet(),
    private val currentUid: () -> String?
) : KeyValueStore {
    private var adopted = false

    init { owner() }

    override fun getString(key: String): String? = at(key)?.let(store::getString)

    override fun putString(key: String, value: String) { at(key)?.let { store.putString(it, value) } }

    override fun getStringSet(key: String): Set<String> = at(key)?.let(store::getStringSet).orEmpty()

    override fun remove(key: String) { at(key)?.let(store::remove) }

    private fun at(key: String): String? = if (key in strings || key in lists) owner()?.let { "$key:$it" } else key

    private fun owner(): String? {
        val uid = currentUid() ?: return null
        if (!adopted) {
            strings.forEach { key -> hand(key, uid, store.getString(key)?.takeIf { it.isNotBlank() }) }
            lists.forEach { key -> hand(key, uid, store.getStringSet(key).takeIf { it.isNotEmpty() }?.let(::encodeKeys)) }
            adopted = true
        }
        return uid
    }

    private fun hand(key: String, uid: String, old: String?) {
        if (old == null) return
        if (store.getString("$key:$uid") == null) store.putString("$key:$uid", old)
        store.remove(key)
    }
}

private val KEYS = SetSerializer(String.serializer())

internal fun encodeKeys(keys: Set<String>): String = Json.encodeToString(KEYS, keys)

internal fun decodeKeys(raw: String?): Set<String> =
    raw?.takeIf { it.isNotBlank() }?.let { runCatching { Json.decodeFromString(KEYS, it) }.getOrNull() }.orEmpty()
