package com.meteomontana.android.ui.screens.schools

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

/** Una foto que no dice dónde se hizo (WhatsApp borra ese dato), o que cae lejos de todas las escuelas. */
private class PhotoWithoutSchool(val uri: Uri, val where: PhotoLocation?, val aspect: String?)

/**
 * «Piedra desde una foto»: la cámara guarda dónde se hizo, y con eso se sabe la escuela sin buscarla. Si la foto no lo dice,
 * se elige a mano. El punto exacto lo pone siempre la persona en el mapa: el GPS falla entre 10 y 30 metros.
 */
@Composable
fun SubmitBlockPhotoFlow(schools: List<School>, near: UserLocation?, seedStore: PhotoProposalSeed, onOpenSchool: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(true) }
    var lost by remember { mutableStateOf<PhotoWithoutSchool?>(null) }
    var unreadable by remember { mutableStateOf(false) }

    fun open(schoolId: String, uri: Uri, where: PhotoLocation?, aspect: String?) {
        seedStore.put(PhotoProposalSeed.Seed(schoolId, uri.toString(), where?.lat, where?.lon, aspect))
        onOpenSchool(schoolId)
    }

    fun use(uri: Uri, where: PhotoLocation?) {
        val aspect = PhotoPlacement.aspectFromCameraDirection(where?.cameraDegrees)
        val found = where?.let { PhotoPlacement.schoolFor(it.lat, it.lon, schools) } as? PhotoPlacement.Result.Found
        if (found != null) open(found.school.id, uri, where, aspect) else lost = PhotoWithoutSchool(uri, where, aspect)
    }

    val pick = rememberSelectorDeFoto(onError = { unreadable = true }) { uri -> if (uri == null) onDismiss() else use(uri, readPhotoLocation(context, uri)) }
    val shoot = rememberLocatedCamera(onPhoto = ::use, onCancel = onDismiss)

    if (asking) PhotoSourceSheet(onDismiss = onDismiss, onCamera = { asking = false; shoot() }, onGallery = { asking = false; pick() })
    if (unreadable) FloatingSheet(stringResource(R.string.pr_photo_bad), onDismiss) { SheetNote(stringResource(R.string.pr_photo_unreadable)) }
    lost?.let { photo ->
        var query by remember { mutableStateOf("") }
        // Las de cerca, primero: casi siempre es una de ellas. Sin ubicación, por orden alfabético.
        val sorted = remember(schools, near) {
            if (near != null) SchoolFilterEngine.sortByDistance(schools, near.lat, near.lon) else schools.sortedBy { SearchText.normalize(it.name) }
        }
        SchoolPickerSheet(
            results = remember(query, sorted) { SchoolFilterEngine.filterByQuery(sorted, query) }, onQuery = { query = it },
            onPick = { open(it.id, photo.uri, photo.where, photo.aspect) }, onDismiss = onDismiss,
            title = stringResource(R.string.pr_which_school), note = stringResource(R.string.pr_which_school_note)
        )
    }
}
