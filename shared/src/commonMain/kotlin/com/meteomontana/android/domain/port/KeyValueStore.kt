package com.meteomontana.android.domain.port

/**
 * Almacén clave-valor mínimo para guardar cosas pequeñas entre arranques (no usa la base de
 * datos local: añadir una tabla allí borraría los datos sin conexión de los usuarios).
 * Android: SharedPreferences. iOS: NSUserDefaults.
 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)

    /** Una lista guardada por el sistema (no por [putString]); vacía si no hay. Solo para leer datos de versiones anteriores. */
    fun getStringSet(key: String): Set<String> = emptySet()

    /** Olvida [key], la haya guardado [putString] o el sistema. */
    fun remove(key: String) = putString(key, "")
}
