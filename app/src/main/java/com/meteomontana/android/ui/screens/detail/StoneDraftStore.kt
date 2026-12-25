package com.meteomontana.android.ui.screens.detail

import android.content.Context
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Texto de un campo que puede venir como JSON null, o null si no lo hay.
 *
 * `optString` de org.json devuelve la CADENA "null" cuando el valor guardado
 * es `JSONObject.NULL` — no una cadena vacía. Sin comprobar `isNull()` antes,
 * un grado sin rellenar se recuperaba literalmente como el texto "null", y una
 * foto ausente como la ruta ".../null" (Álvaro, 2026-08-25: la foto
 * desaparecía al continuar un borrador). Este helper cierra el agujero en un
 * solo sitio para todos los campos de los dos borradores.
 */
internal fun JSONObject.textoONull(clave: String): String? =
    if (isNull(clave)) null else optString(clave, "").takeIf { it.isNotBlank() && it != "null" }

/**
 * Piedras nuevas a medias, cada una con su id: puede haber varias a la vez, también en la misma escuela. Se quedan en este móvil,
 * con su copia de las fotos, y no las ve nadie hasta que se envían.
 *
 * Al leer, cualquier problema da el borrador por no guardado: uno roto no puede impedir proponer.
 */
class StoneDraftStore(private val context: Context) {

    /** Todo lo que hace falta para dejar el formulario como estaba. */
    data class Draft(
        val id: String,
        val schoolId: String,
        /** Para enseñarlo fuera de la escuela; null en los de versiones anteriores. */
        val schoolName: String?,
        val lat: Double,
        val lon: Double,
        val name: String,
        val discipline: String,
        val geometry: String,
        val direction: String,
        val sectorBlockId: String?,
        val orientation: String?,
        val path: List<Pair<Double, Double>>,
        val faces: List<BoulderFaceForm>,
        val savedAt: Long,
        /** La foto por la que se iba; null = ya se estaba repasando, o es de antes de guardarlo. */
        val photo: Int? = null
    )

    private val folder: File get() = File(context.filesDir, "borradores-piedra").apply { mkdirs() }
    private val photos get() = DraftPhotos(context, folder)

    private fun file(id: String) = File(folder, "${safeName(id)}.json")

    /** false si no se ha podido guardar entero: falta una foto o no se ha podido escribir. */
    fun save(draft: Draft): Boolean = runCatching {
        val prefix = safeName(draft.id)
        val files = draft.faces.map { photos.keep(it.photoUri, prefix) }
        writeSafely(file(draft.id), write(draft, files))
        photos.deleteOthers(prefix, files.filterNotNull())
        draft.faces.indices.all { draft.faces[it].photoUri == null || files[it] != null }
    }.getOrDefault(false)

    /** De la última a la primera. */
    fun all(): List<Draft> {
        migrate()
        return folder.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull(::open).sortedByDescending { it.savedAt }
    }

    fun load(id: String): Draft? { migrate(); return open(file(id)) }

    fun clear(id: String) {
        file(id).delete()
        photos.deleteOthers(safeName(id), emptyList())
    }

    private fun open(file: File): Draft? = runCatching { read(JSONObject(file.readText())) }.getOrNull()

    /** Hasta la 7.4 había una por escuela, en las preferencias y con las fotos sin copiar. */
    private fun migrate() {
        val old = context.getSharedPreferences("cumbre_borradores_piedra", Context.MODE_PRIVATE)
        old.all.forEach { (school, text) ->
            val draft = runCatching { read(JSONObject(text as String)) }.getOrNull()
            draft?.let(::save)
            if (draft == null || file(draft.id).exists()) old.edit().remove(school).apply()
        }
    }

    // ── Serialización: a mano, porque un campo nuevo no puede impedir leer un borrador viejo ──

    private fun write(d: Draft, files: List<String?>) = JSONObject().apply {
        put("id", d.id)
        put("schoolId", d.schoolId); put("schoolName", d.schoolName ?: JSONObject.NULL)
        put("lat", d.lat); put("lon", d.lon)
        put("name", d.name)
        put("discipline", d.discipline)
        put("geometry", d.geometry)
        put("direction", d.direction)
        put("sectorBlockId", d.sectorBlockId ?: JSONObject.NULL)
        put("orientation", d.orientation ?: JSONObject.NULL)
        put("savedAt", d.savedAt)
        put("photo", d.photo ?: JSONObject.NULL)
        put("path", JSONArray().apply { d.path.forEach { put(JSONArray().put(it.first).put(it.second)) } })
        put("faces", JSONArray().apply {
            d.faces.forEachIndexed { i, face ->
                put(JSONObject().apply {
                    put("photoFile", files[i] ?: JSONObject.NULL)
                    put("orientation", face.orientation ?: JSONObject.NULL)
                    put("bloques", JSONArray().apply {
                        face.bloques.forEach { b ->
                            put(JSONObject().apply {
                                put("name", b.name)
                                put("grade", b.grade ?: JSONObject.NULL)
                                put("startType", b.startType ?: JSONObject.NULL)
                                put("description", b.description ?: JSONObject.NULL)
                                put("variant", b.variant ?: JSONObject.NULL)
                                put("linePath", JSONArray().apply { b.linePath.forEach { p -> put(JSONArray().put(p.x).put(p.y)) } })
                            })
                        }
                    })
                })
            }
        })
    }

    private fun read(o: JSONObject): Draft {
        val path = o.optJSONArray("path")?.let { arr ->
            (0 until arr.length()).map {
                val p = arr.getJSONArray(it); p.getDouble(0) to p.getDouble(1)
            }
        } ?: emptyList()

        val caras = o.optJSONArray("faces")?.let { arr ->
            (0 until arr.length()).map { i ->
                val c = arr.getJSONObject(i)
                BoulderFaceForm(
                    photoUri = photos.uri(c.textoONull("photoFile")) ?: c.textoONull("photoUri")?.let(Uri::parse),
                    orientation = c.textoONull("orientation"),
                    bloques = c.optJSONArray("bloques")?.let { bs ->
                        (0 until bs.length()).map { j ->
                            val b = bs.getJSONObject(j)
                            BoulderBloqueForm(
                                name = b.optString("name", ""),
                                grade = b.textoONull("grade"),
                                startType = b.textoONull("startType"),
                                description = b.textoONull("description"),
                                variant = b.textoONull("variant"),
                                linePath = b.optJSONArray("linePath")?.let { ps ->
                                    (0 until ps.length()).map { k ->
                                        val p = ps.getJSONArray(k)
                                        Offset(p.getDouble(0).toFloat(), p.getDouble(1).toFloat())
                                    }
                                } ?: emptyList()
                            )
                        }
                    } ?: listOf(BoulderBloqueForm())
                )
            }
        } ?: listOf(BoulderFaceForm())

        return Draft(
            id = o.textoONull("id") ?: UUID.randomUUID().toString(),
            schoolId = o.getString("schoolId"), schoolName = o.textoONull("schoolName"),
            lat = o.getDouble("lat"), lon = o.getDouble("lon"),
            name = o.optString("name", ""),
            discipline = o.optString("discipline", "BOULDER"),
            geometry = o.optString("geometry", "POINT"),
            direction = o.optString("direction", "LTR"),
            sectorBlockId = o.textoONull("sectorBlockId"),
            orientation = o.textoONull("orientation"),
            path = path,
            faces = caras,
            savedAt = o.optLong("savedAt", 0L),
            photo = o.optInt("photo", -1).takeIf { it >= 0 }
        )
    }
}

/** ¿Tiene el borrador algo que merezca la pena guardar? */
fun StoneDraftStore.Draft.tieneContenido(): Boolean =
    name.isNotBlank() || path.isNotEmpty() ||
        faces.any { cara ->
            cara.photoUri != null ||
                cara.bloques.any { it.name.isNotBlank() || it.grade != null || it.linePath.isNotEmpty() }
        }
