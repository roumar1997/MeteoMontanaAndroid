package com.meteomontana.android.ui.screens.detail

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import org.json.JSONArray
import java.util.UUID

/** Representa un bloque/vía dentro de una propuesta de piedra (estado UI, no DTO). */
data class BoulderBloqueForm(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val grade: String? = null,       // "6a", "7b+", "PROY", etc.
    val startType: String? = null,   // "PIE" | "SIT" | "LANCE" | "TRAV"
    val linePath: List<Offset> = emptyList(),
    // Foto (cara) a la que pertenece esta vía. Al corregir/añadir en una piedra
    // multi-foto, mantiene la vía en SU cara (no la mueve a la portada).
    val facePhoto: String? = null,
    // id de la vía existente que representa esta fila (null = vía nueva). Permite
    // corregir VARIAS vías existentes en una sola propuesta (el backend las
    // distingue por este targetLineId por nodo).
    val existingLineId: String? = null,
    // Beta/detalle opcional de la vía (se muestra en su ficha).
    val description: String? = null,
    // Variante opcional ("directa", "extensión"...) — distingue vías homónimas.
    val variant: String? = null
)

/**
 * Una CARA de la piedra al proponer: una foto y las vías dibujadas sobre ella.
 * Una piedra grande no cabe en una foto → se proponen varias caras (foto→vías,
 * foto→vías). La foto es local (Uri); se sube al enviar.
 */
data class BoulderFaceForm(
    val id: String = UUID.randomUUID().toString(),
    val photoUri: Uri? = null,
    val bloques: List<BoulderBloqueForm> = listOf(BoulderBloqueForm()),
    /** F: orientación de ESTA cara según el autor (opcional; su primer voto). */
    val orientation: String? = null
)

/**
 * F: {"block":"NE","faces":{"0":"N"}} — la orientación que marca el autor al
 * proponer se convierte en su PRIMER voto al aprobarse (la comunidad puede
 * seguir votando después). null si no marcó nada.
 *
 * Con una sola foto, la suya no se ve en pantalla y contradiría a la que se eligió para la piedra: no va.
 */
fun buildOrientationsJson(blockOrientation: String?, faces: List<BoulderFaceForm>): String? {
    val root = org.json.JSONObject()
    blockOrientation?.let { root.put("block", it) }
    val facesObj = org.json.JSONObject()
    if (faces.size > 1) faces.forEachIndexed { idx, f -> f.orientation?.let { facesObj.put(idx.toString(), it) } }
    if (facesObj.length() > 0) root.put("faces", facesObj)
    return if (root.length() == 0) null else root.toString()
}

/** Serializa la polilínea del muro a JSON "[[lat,lon],...]" (formato de `Block.path`). */
fun List<Pair<Double, Double>>.toPathJson(): String {
    val arr = JSONArray()
    forEach { (lat, lon) ->
        arr.put(JSONArray().put(lat).put(lon))
    }
    return arr.toString()
}

val BOULDER_GRADES = listOf(
    "3", "4", "5", "5+",
    "6a", "6a+", "6b", "6b+", "6c", "6c+",
    "7a", "7a+", "7b", "7b+", "7c", "7c+",
    "8a", "8a+", "8b", "8b+", "8c", "8c+",
    "9a", "PROY"
)
