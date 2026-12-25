package com.meteomontana.android.ui.screens.detail

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Lo que vale para el nombre de un fichero: una barra en un id escribiría donde no toca. */
internal fun safeName(id: String): String = id.map { if (it.isLetterOrDigit() || it == '-') it else '_' }.joinToString("")

/** Entero o nada: si se corta a mitad, sigue lo que hubiera. */
internal fun writeSafely(file: File, json: JSONObject) {
    val fresh = File(file.path + ".nuevo")
    fresh.writeText(json.toString())
    check(fresh.renameTo(file) || (file.delete() && fresh.renameTo(file)))
}

/**
 * Las fotos de los borradores: cada uno tiene su copia, porque la del selector caduca al cerrar la app. Cada copia estrena nombre y
 * las que sobran se borran después de guardar: así nunca se escribe una foto encima de sí misma.
 */
internal class DraftPhotos(private val context: Context, private val folder: File) {

    /** El nombre de la copia; null si no hay foto o ya no se puede leer: lo escrito se guarda igual, y quien guarda lo dice. */
    fun keep(photo: Uri?, prefix: String): String? {
        photo ?: return null
        photo.path?.let(::File)?.takeIf { photo.scheme == "file" && it.parentFile == folder && it.exists() }?.let { return it.name }
        val file = File(folder, "$prefix$MARK${UUID.randomUUID()}.jpg")
        val copied = runCatching { context.contentResolver.openInputStream(photo)!!.use { from -> file.outputStream().use { from.copyTo(it) } } }
        if (copied.isSuccess && file.length() > 0L) return file.name
        file.delete()
        Log.w("Cumbre", "Borrador: no se puede leer la foto $photo", copied.exceptionOrNull())
        return null
    }

    fun uri(name: String?): Uri? = name?.let { File(folder, it) }?.takeIf { it.length() > 0L }?.toUri()

    fun deleteOthers(prefix: String, keep: List<String>) {
        folder.listFiles().orEmpty().filter { it.name.startsWith("$prefix$MARK") && it.name !in keep }.forEach { it.delete() }
    }

    private companion object { const val MARK = "-cara" }
}
