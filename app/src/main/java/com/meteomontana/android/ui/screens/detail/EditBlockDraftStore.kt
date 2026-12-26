package com.meteomontana.android.ui.screens.detail

import android.content.Context
import com.meteomontana.android.domain.usecase.map.MapGeometry
import androidx.compose.ui.geometry.Offset
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Cambios a medias de piedras que ya existen, uno por piedra. Se quedan en este móvil, con su copia de las fotos nuevas. */
internal object EditBlockDraftStore {

    data class Draft(
        val blockId: String,
        val faces: List<EditFace>,
        val savedAt: Long,
        /** Forma, sentido y trazado del muro; null en borradores de antes de guardarlos. */
        val geometry: String? = null,
        val direction: String? = null,
        val path: List<Pair<Double, Double>>? = null,
        val discipline: String? = null,
        /** De quién es, para enseñarlo fuera de la escuela; null en los de versiones anteriores. */
        val schoolId: String? = null,
        val schoolName: String? = null,
        val blockName: String? = null,
        /** Las líneas que tenía la piedra al empezar; null en los de versiones anteriores. */
        val base: List<BoulderBloqueForm>? = null,
        /** Con qué se identifica al enviarlo: dos envíos de lo mismo son una sola propuesta. */
        val clientKey: String? = null
    )

    private const val CARPETA = "borradores-edicion-piedra"

    private fun carpeta(context: Context): File =
        File(context.filesDir, CARPETA).apply { mkdirs() }

    private fun fichero(context: Context, blockId: String): File =
        File(carpeta(context), "${safeName(blockId)}.json")

    /** false si no se ha podido guardar entero: falta una foto o no se ha podido escribir. */
    fun save(context: Context, draft: Draft): Boolean = runCatching {
        val photos = DraftPhotos(context, carpeta(context))
        val prefix = safeName(draft.blockId)
        val files = draft.faces.map { photos.keep(it.newPhotoUri, prefix) }
        writeSafely(fichero(context, draft.blockId), write(draft, files))
        photos.deleteOthers(prefix, files.filterNotNull())
        draft.faces.indices.all { draft.faces[it].newPhotoUri == null || files[it] != null }
    }.getOrDefault(false)

    /** Todos, del último al primero. */
    fun all(context: Context): List<Draft> =
        carpeta(context).listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { open(context, it) }.sortedByDescending { it.savedAt }

    private fun write(draft: Draft, files: List<String?>): JSONObject {
        val facesJson = JSONArray()
        draft.faces.forEachIndexed { i, face ->
            val obj = JSONObject()
            obj.put("existingPhotoPath", face.existingPhotoPath ?: JSONObject.NULL)
            obj.put("photoFile", files[i] ?: JSONObject.NULL)
            obj.put("bloques", writeLines(face.bloques))
            facesJson.put(obj)
        }
        val raiz = JSONObject()
        raiz.put("blockId", draft.blockId)
        raiz.put("schoolId", draft.schoolId ?: JSONObject.NULL)
        raiz.put("schoolName", draft.schoolName ?: JSONObject.NULL)
        raiz.put("blockName", draft.blockName ?: JSONObject.NULL)
        raiz.put("faces", facesJson)
        raiz.put("savedAt", draft.savedAt)
        raiz.put("geometry", draft.geometry ?: JSONObject.NULL)
        raiz.put("discipline", draft.discipline ?: JSONObject.NULL)
        raiz.put("direction", draft.direction ?: JSONObject.NULL)
        raiz.put("path", draft.path?.toPathJson() ?: JSONObject.NULL)
        raiz.put("base", draft.base?.let(::writeLines) ?: JSONObject.NULL)
        raiz.put("clientKey", draft.clientKey ?: JSONObject.NULL)
        return raiz
    }

    private fun writeLines(lines: List<BoulderBloqueForm>) = JSONArray().apply {
        lines.forEach { b ->
            val bo = JSONObject()
            bo.put("id", b.id)
            bo.put("name", b.name)
            bo.put("grade", b.grade ?: JSONObject.NULL)
            bo.put("startType", b.startType ?: JSONObject.NULL)
            bo.put("facePhoto", b.facePhoto ?: JSONObject.NULL)
            bo.put("existingLineId", b.existingLineId ?: JSONObject.NULL)
            bo.put("description", b.description ?: JSONObject.NULL)
            bo.put("variant", b.variant ?: JSONObject.NULL)
            val pathArr = JSONArray()
            b.linePath.forEach { p -> pathArr.put(JSONArray().put(p.x.toDouble()).put(p.y.toDouble())) }
            bo.put("linePath", pathArr)
            put(bo)
        }
    }

    private fun readLines(lines: JSONArray): List<BoulderBloqueForm> = (0 until lines.length()).map { j ->
        val bo = lines.getJSONObject(j)
        val pathArr = bo.getJSONArray("linePath")
        BoulderBloqueForm(
            id = bo.optString("id", UUID.randomUUID().toString()),
            name = bo.optString("name", ""),
            grade = bo.optString("grade", null).takeIf { bo.isNull("grade").not() },
            startType = bo.optString("startType", null).takeIf { bo.isNull("startType").not() },
            linePath = (0 until pathArr.length()).map { k -> pathArr.getJSONArray(k).let { Offset(it.getDouble(0).toFloat(), it.getDouble(1).toFloat()) } },
            facePhoto = bo.optString("facePhoto", null).takeIf { bo.isNull("facePhoto").not() },
            existingLineId = bo.optString("existingLineId", null).takeIf { bo.isNull("existingLineId").not() },
            description = bo.optString("description", null).takeIf { bo.isNull("description").not() },
            variant = bo.optString("variant", null).takeIf { bo.isNull("variant").not() }
        )
    }

    /** null ante cualquier problema: un borrador roto no puede bloquear editar. */
    fun load(context: Context, blockId: String): Draft? = open(context, fichero(context, blockId))

    private fun open(context: Context, file: File): Draft? = runCatching {
        val raiz = JSONObject(file.takeIf { it.exists() }?.readText() ?: return null)
        val facesArr = raiz.getJSONArray("faces")
        val faces = (0 until facesArr.length()).map { i ->
            val obj = facesArr.getJSONObject(i)
            // Con un JSON null, optString devuelve la CADENA "null"; y si el fichero no está, mejor la foto del servidor que una rota.
            val newUri = DraftPhotos(context, carpeta(context)).uri(obj.textoONull("photoFile"))
            EditFace(
                existingPhotoPath = obj.optString("existingPhotoPath", null).takeIf { obj.isNull("existingPhotoPath").not() },
                newPhotoUri = newUri,
                bloques = readLines(obj.getJSONArray("bloques"))
            )
        }
        Draft(
            raiz.getString("blockId"), faces, raiz.optLong("savedAt", 0), raiz.textoONull("geometry"), raiz.textoONull("direction"),
            raiz.textoONull("path")?.let { json -> MapGeometry.parseWallPath(json).map { it.lat to it.lon } },
            raiz.textoONull("discipline"), raiz.textoONull("schoolId"), raiz.textoONull("schoolName"), raiz.textoONull("blockName"),
            raiz.optJSONArray("base")?.let(::readLines), raiz.textoONull("clientKey")
        )
    }.getOrNull()

    fun clear(context: Context, blockId: String) {
        runCatching { fichero(context, blockId).delete() }
        DraftPhotos(context, carpeta(context)).deleteOthers(safeName(blockId), emptyList())
    }
}
