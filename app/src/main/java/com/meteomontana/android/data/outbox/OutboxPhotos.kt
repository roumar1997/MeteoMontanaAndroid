package com.meteomontana.android.data.outbox

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.meteomontana.android.domain.model.FileRef
import com.meteomontana.android.domain.port.FileReader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

/** Las fotos de lo que espera conexión. Son copias aparte de las del borrador: cada uno borra las suyas cuando acaba. */
class OutboxPhotos @Inject constructor(@ApplicationContext private val context: Context, private val reader: FileReader) : QueuedPhotos {

    /** La ruta de la copia, o null si la foto no se puede leer: entonces no se manda nada, que se perdería sin saberlo. */
    suspend fun keep(photo: Uri): String? = withContext(Dispatchers.IO) {
        val file = File(File(context.filesDir, FOLDER).apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        runCatching {
            context.contentResolver.openInputStream(photo)!!.use { from -> file.outputStream().use { from.copyTo(it) } }
            check(file.length() > 0L)
            file.path
        }.onFailure { file.delete() }.getOrNull()
    }

    override fun read(path: String): ByteArray? = runCatching {
        runBlocking(Dispatchers.IO) { reader.readImageCompressed(FileRef(File(path).toUri().toString())) }
    }.getOrNull()

    override fun delete(path: String) { runCatching { File(path).delete() } }

    private companion object { const val FOLDER = "outbox-photos" }
}
