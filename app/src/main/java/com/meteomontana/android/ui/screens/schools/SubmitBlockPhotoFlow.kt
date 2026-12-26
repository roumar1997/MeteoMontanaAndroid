package com.meteomontana.android.ui.screens.schools

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.usecase.schools.SchoolFilterEngine
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.PhotoPlacement
import com.meteomontana.android.domain.util.SearchText
import com.meteomontana.android.ui.components.PhotoLocation
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.readPhotoLocation
import com.meteomontana.android.ui.components.rememberSelectorDeFoto
import com.meteomontana.android.ui.screens.meetups.SchoolPickerSheet

/** La foto ya hecha. Se guarda: con la cámara abierta Android cierra la app a menudo, y la foto no puede perderse. */
private class TakenPhoto(val uri: Uri, val where: PhotoLocation?) {
    val aspect: String? get() = PhotoPlacement.aspectFromCameraDirection(where?.cameraDegrees)

    /** null si no dice dónde se hizo (WhatsApp borra ese dato), si cae lejos de todas o si aún no han llegado las escuelas. */
    fun schoolIn(schools: List<School>): School? = where?.let { (PhotoPlacement.schoolFor(it.lat, it.lon, schools) as? PhotoPlacement.Result.Found)?.school }

    companion object {
        val Saver = listSaver<TakenPhoto?, Any?>(
            save = { p -> if (p == null) emptyList() else listOf(p.uri, p.where?.lat, p.where?.lon, p.where?.cameraDegrees) },
            restore = { v ->
                (v.getOrNull(0) as? Uri)?.let { uri ->
                    val lat = v[1] as? Double
                    val lon = v[2] as? Double
                    TakenPhoto(uri, if (lat != null && lon != null) PhotoLocation(lat, lon, v[3] as? Float) else null)
                }
            }
        )
    }
}

/**
 * «Piedra desde una foto»: la cámara guarda dónde se hizo, y con eso se sabe la escuela sin buscarla. Si la foto no lo dice,
 * se elige a mano. El punto exacto lo pone siempre la persona en el mapa: el GPS falla entre 10 y 30 metros.
 */
@Composable
fun SubmitBlockPhotoFlow(schools: List<School>, near: UserLocation?, seedStore: PhotoProposalSeed, onOpenSchool: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf(true) }
    var taken by rememberSaveable(stateSaver = TakenPhoto.Saver) { mutableStateOf<TakenPhoto?>(null) }
    var unreadable by remember { mutableStateOf(false) }

    fun open(schoolId: String, photo: TakenPhoto) {
        seedStore.put(PhotoProposalSeed.Seed(schoolId, photo.uri.toString(), photo.where?.lat, photo.where?.lon, photo.aspect))
        onOpenSchool(schoolId)
    }

    fun use(uri: Uri, where: PhotoLocation?) {
        taken = TakenPhoto(uri, where)
    }

    // Recién recreada la app las escuelas llegan después que la foto: se vuelve a mirar entonces.
    LaunchedEffect(taken, schools) { taken?.let { photo -> photo.schoolIn(schools)?.let { open(it.id, photo) } } }

    val pick = rememberSelectorDeFoto(onError = { unreadable = true }) { uri -> if (uri == null) onDismiss() else use(uri, readPhotoLocation(context, uri)) }
    val shoot = rememberLocatedCamera(onPhoto = ::use, onCancel = onDismiss)

    if (asking) PhotoSourceSheet(onDismiss = onDismiss, onCamera = { asking = false; shoot() }, onGallery = { asking = false; pick() })
    if (unreadable) FloatingSheet(stringResource(R.string.pr_photo_bad), onDismiss) { SheetNote(stringResource(R.string.pr_photo_unreadable)) }
    taken?.takeIf { it.schoolIn(schools) == null }?.let { photo ->
        var query by remember { mutableStateOf("") }
        // Las de cerca, primero: casi siempre es una de ellas. Sin ubicación, por orden alfabético.
        val sorted = remember(schools, near) {
            if (near != null) SchoolFilterEngine.sortByDistance(schools, near.lat, near.lon) else schools.sortedBy { SearchText.normalize(it.name) }
        }
        SchoolPickerSheet(
            results = remember(query, sorted) { SchoolFilterEngine.filterByQuery(sorted, query) }, onQuery = { query = it },
            onPick = { open(it.id, photo) }, onDismiss = onDismiss,
            title = stringResource(R.string.pr_which_school), note = stringResource(R.string.pr_which_school_note)
        )
    }
}
