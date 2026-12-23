package com.meteomontana.android.ui.screens.share

import androidx.compose.ui.graphics.asAndroidBitmap
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.content.FileProvider
import com.meteomontana.android.R
import com.meteomontana.android.data.local.saveCelebrationToGallery
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A dónde va lo que se comparte. */
internal enum class ShareTarget { INSTAGRAM, WHATSAPP, COPY, SAVE, MORE }

/** Lo que acompaña a la imagen: el texto (con su enlace dentro) y el enlace solo. */
internal data class ShareText(val text: String, val link: String)

/** Manda la imagen pintada en [layer] a donde se haya elegido. Si esa app no está, sale el menú de compartir de siempre. */
internal suspend fun shareTo(context: Context, target: ShareTarget, layer: GraphicsLayer, content: ShareText) {
    if (target == ShareTarget.COPY) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Cumbre", content.link))
        // Android 13 y posteriores ya enseñan su propio aviso al copiar.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(context, R.string.fl_copied)
        return
    }
    // En Android 8 y 9 guardar pediría un permiso solo para esto: allí sale el menú, que también deja guardarla.
    val saves = target == ShareTarget.SAVE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val bitmap = layer.toImageBitmap().asAndroidBitmap()
    val uri = withContext(Dispatchers.IO) { writeImage(context, bitmap).also { if (saves) saveCelebrationToGallery(context, it) } }
    when {
        saves -> toast(context, R.string.fl_share_saved)
        target == ShareTarget.INSTAGRAM && open(context, uri, content, "com.instagram.android") -> Unit
        target == ShareTarget.WHATSAPP && open(context, uri, content, "com.whatsapp") -> Unit
        else -> context.startActivity(Intent.createChooser(intent(uri, content), context.getString(R.string.fl_share_title)))
    }
}

private fun toast(context: Context, text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

private fun open(context: Context, uri: Uri, content: ShareText, app: String): Boolean =
    runCatching { context.startActivity(intent(uri, content).setPackage(app)) }.isSuccess

private fun intent(uri: Uri, content: ShareText) = Intent(Intent.ACTION_SEND).apply {
    type = "image/jpeg"
    putExtra(Intent.EXTRA_STREAM, uri)
    putExtra(Intent.EXTRA_TEXT, content.text)
    clipData = ClipData.newRawUri(null, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** Nombre distinto cada vez: WhatsApp recuerda las imágenes por su dirección y repetiría la primera. */
private fun writeImage(context: Context, bitmap: Bitmap): Uri {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    dir.listFiles()?.filter { it.name.startsWith("cumbre-") }?.forEach { it.delete() }
    val file = File(dir, "cumbre-${System.currentTimeMillis()}.jpg")
    val software = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    file.outputStream().use { software.compress(Bitmap.CompressFormat.JPEG, 94, it) }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
