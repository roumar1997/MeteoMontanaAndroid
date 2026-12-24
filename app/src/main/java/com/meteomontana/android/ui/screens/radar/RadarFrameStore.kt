package com.meteomontana.android.ui.screens.radar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.meteomontana.android.domain.usecase.radar.GetRadarFramePngUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Las imágenes del radar, guardadas en el móvil: no cambian nunca, así que al reabrir solo se bajan las nuevas. */
class RadarFrameStore @Inject constructor(
    private val getPng: GetRadarFramePngUseCase,
    @ApplicationContext private val context: Context
) {
    private val dir get() = File(context.cacheDir, "radar").apply { mkdirs() }

    /** Null si no se ha podido: la película se la salta. */
    suspend fun load(radar: String, ts: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(dir, "${radar}_${ts.replace(UNSAFE, "_")}.png")
            val png = if (file.length() > 0) file.readBytes() else getPng(radar, ts).also { bytes -> runCatching { file.writeBytes(bytes) } }
            // Un archivo a medias no se queda para siempre: la próxima vez se baja entero.
            BitmapFactory.decodeByteArray(png, 0, png.size, BitmapFactory.Options().apply { inSampleSize = 2 }) ?: null.also { file.delete() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** El servidor guarda dos días; lo anterior sobra. */
    suspend fun prune() = withContext(Dispatchers.IO) {
        val limit = System.currentTimeMillis() - KEEP_MS
        runCatching { dir.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.delete() } }
        Unit
    }

    private companion object {
        val UNSAFE = Regex("[^A-Za-z0-9-]")
        const val KEEP_MS = 2L * 24 * 60 * 60 * 1000
    }
}
