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
import com.meteomontana.android.ui.components.PhotoLocation
import kotlinx.coroutines.tasks.await

/**
 * Cámara en el momento: la foto se guarda en un fichero propio (vía FileProvider) y la ubicación NO sale del EXIF
 * —lo escribe el fabricante de la cámara si le da la gana— sino del GPS del móvil AHORA MISMO, que es justo lo que
 * hace falta al fotografiar en la roca. Devuelve la función que la abre.
 */
@Composable
internal fun rememberLocatedCamera(onPhoto: (Uri, PhotoLocation?) -> Unit, onCancel: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val photo by rememberUpdatedState(onPhoto)
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var locating by remember { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && pending != null) locating = true else onCancel()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // El resultado se comprueba leyendo el permiso al pedir la ubicación.
    }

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
        val dir = java.io.File(context.cacheDir, "propuesta-piedra").apply { mkdirs() }
        val file = java.io.File(dir, "foto-${System.currentTimeMillis()}.jpg")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pending = uri
        runCatching { camera.launch(uri) }
    }
}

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
