package com.meteomontana.android.ui.screens.schools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.PhotoLocation
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import kotlinx.coroutines.tasks.await

/**
 * Cámara en el momento: la foto se guarda en un fichero propio (vía FileProvider) y la ubicación NO sale del EXIF
 * —lo escribe el fabricante de la cámara si le da la gana— sino del GPS del móvil AHORA MISMO, que es justo lo que
 * hace falta al fotografiar en la roca. Devuelve la función que la abre.
 */
@Composable
internal fun rememberLocatedCamera(onPhoto: (Uri, PhotoLocation?) -> Unit, onCancel: () -> Unit = {}, onFailed: () -> Unit = onCancel): () -> Unit {
    val context = LocalContext.current
    val photo by rememberUpdatedState(onPhoto)
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var locating by rememberSaveable { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && pending != null) locating = true else onCancel()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // El resultado se comprueba leyendo el permiso al pedir la ubicación.
    }

    var failed by remember { mutableStateOf(false) }
    if (failed) FloatingSheet(stringResource(R.string.pr_photo_bad), { failed = false; onFailed() }) { SheetNote(stringResource(R.string.pp_camera_failed)) }

    if (locating) {
        LaunchedEffect(pending) {
            val uri = pending
            if (uri == null) { locating = false; onCancel(); return@LaunchedEffect }
            if (!hasLocationPermission(context)) {
                permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION))
                // Sin bloquear en seco: si se deniega, se sigue sin ubicación (como una foto sin EXIF).
                kotlinx.coroutines.delay(400)
            }
            val where = currentLocation(context)
            locating = false
            photo(uri, where)
        }
    }

    return {
        // No en la caché: el sistema la vacía, y una foto recién hecha no está en ningún otro sitio.
        val dir = java.io.File(context.filesDir, "propuesta-piedra").apply { mkdirs() }
        dir.listFiles { f -> System.currentTimeMillis() - f.lastModified() > KEEP_MS }?.forEach { it.delete() }
        val file = java.io.File(dir, "foto-${System.currentTimeMillis()}.jpg")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pending = uri
        // Sin aplicación de cámara, o con el permiso quitado, no se abre: se dice.
        if (runCatching { camera.launch(uri) }.isFailure) failed = true
    }
}

/** Lo guardado a medias o por enviar tiene su propia copia; estas sobran a los pocos días. */
private const val KEEP_MS = 7L * 24 * 60 * 60 * 1000

internal fun hasLocationPermission(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/** CON TOPE de 8 s: en interiores o con mala señal el GPS puede tardar tanto que parece que «no pasa nada». */
internal suspend fun currentLocation(context: Context): PhotoLocation? = runCatching {
    kotlinx.coroutines.withTimeoutOrNull(8000) {
        if (!hasLocationPermission(context)) return@withTimeoutOrNull null
        @Suppress("MissingPermission")
        val location = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, null)
            .await()
        location?.let { PhotoLocation(it.latitude, it.longitude, null) }
    }
}.getOrNull()
