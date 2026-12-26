package com.meteomontana.android.ui.screens.schools

import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo que arrastra una foto desde que la eliges hasta que se abre el flujo de
 * proponer piedra dentro de su escuela.
 *
 * Va por aquí y no por la ruta de navegación porque un `Uri` de foto no cabe
 * decentemente en una URL —hay que escaparlo, y los permisos de lectura van
 * pegados al Uri original—, y porque la ruta es un contrato que ya usan los
 * enlaces compartidos: meterle campos de un flujo interno lo ensuciaría.
 *
 * Se consume UNA vez ([take]): si se quedara puesto, volver a entrar en la
 * escuela reabriría el flujo de proponer sin que nadie lo haya pedido.
 */
@Singleton
class PhotoProposalSeed @Inject constructor(@ApplicationContext context: Context) {
    // En disco: Android puede cerrar la app mientras se abre la escuela, y la foto recién hecha no está en ningún otro sitio.
    private val store = context.getSharedPreferences("photo_proposal_seed", Context.MODE_PRIVATE)

    @Serializable
    data class Seed(
        val schoolId: String,
        /** Uri de la foto, como texto (se reconstruye al usarla). */
        val photoUri: String,
        /** Dónde se hizo la foto; null si la foto no lo dice y hay que señalarlo a mano. */
        val lat: Double?,
        val lon: Double?,
        /** Orientación sugerida por el rumbo de la cámara, si la foto lo traía. */
        val aspect: String?,
        val at: Long = System.currentTimeMillis()
    )

    fun put(seed: Seed) {
        store.edit().putString(KEY, Json.encodeToString(seed)).apply()
    }

    /** Devuelve y BORRA la semilla si es de esta escuela. */
    fun take(schoolId: String): Seed? {
        val s = store.getString(KEY, null)?.let { runCatching { Json.decodeFromString<Seed>(it) }.getOrNull() } ?: return null
        if (s.schoolId != schoolId) return null
        clear()
        // La de otro día ya no la espera nadie.
        return s.takeIf { System.currentTimeMillis() - it.at < VALID_MS }
    }

    fun clear() {
        store.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "seed"
        const val VALID_MS = 30L * 60 * 1000
    }
}
