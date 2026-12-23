package com.meteomontana.android.ui.screens.schools.explore

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

// FINE + COARSE: Android 12+ enseña el selector «precisa/aproximada». Pidiendo solo COARSE el punto azul caía a 1 km.
private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun Context.has(permission: String) = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** El permiso de ubicación y las dos formas de pedirlo. */
@Stable
class LocationAccess internal constructor(granted: Boolean) {
    /** ¿Hay PERMISO? Se sabe al instante; la posición tarda y no sirve para decidir el aviso. */
    var granted by mutableStateOf(granted)
        internal set
    internal var launch: () -> Unit = {}
    internal var asked = false

    /** La pantalla lo pide sola al abrirse o tras la bienvenida. */
    fun ask() = launch()

    /** Lo pide la persona: si Android ya no va a preguntar más, se abren los Ajustes, el único sitio donde se arregla. */
    fun request() { asked = true; launch() }
}

@Composable
fun rememberLocationAccess(onGranted: () -> Unit): LocationAccess {
    val context = LocalContext.current
    fun anyGranted() = LOCATION_PERMISSIONS.any(context::has)
    val access = remember { LocationAccess(anyGranted()) }
    val grantedNow by rememberUpdatedState(onGranted)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        access.granted = anyGranted()
        if (grants.values.any { it }) grantedNow()
        else if (access.asked && !context.canAskAgain()) context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
        access.asked = false
    }
    access.launch = { launcher.launch(LOCATION_PERMISSIONS) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access.granted = anyGranted() }
    return access
}

private fun Context.canAskAgain(): Boolean {
    val activity = this as? Activity ?: return false
    return LOCATION_PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
}

fun Context.hasPreciseLocation() = has(Manifest.permission.ACCESS_FINE_LOCATION)
