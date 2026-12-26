package com.meteomontana.android.ui.screens.meetups

import com.meteomontana.android.ui.navigation.rememberLeaving
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeatureKey
import com.meteomontana.android.domain.model.MeetupDraft
import com.meteomontana.android.ui.components.FeatureOffNotice
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.AppText
import kotlinx.serialization.json.Json

/**
 * Datos que trae el asistente («crea una quedada en Albarracín el sábado a las 9») o la ficha de un rocódromo: el
 * asistente se abre ya con el lugar (y el día) puestos y el usuario lo revisa y la crea con su botón. Espejo de
 * `AssistantViewModel.MeetupRequest` (iOS).
 */
data class MeetupPrefill(val schoolId: String, val schoolName: String, val day: String?, val name: String, val description: String?,
    /** Rocódromo de la quedada (entonces [schoolId] va en blanco). */ val gymId: Long? = null)

private val DraftSaver = Saver<androidx.compose.runtime.MutableState<MeetupDraft>, String>(
    save = { Json.encodeToString(MeetupDraft.serializer(), it.value) },
    restore = { raw -> mutableStateOf(runCatching { Json.decodeFromString(MeetupDraft.serializer(), raw) }.getOrDefault(MeetupDraft())) }
)

private const val LAST_STEP = 3

/**
 * Nueva quedada en 3 pasos (maqueta A): 1 dónde y cuándo, 2 qué y con quién (bloque o vía, cuántos buscáis, grado,
 * material mínimo), 3 privacidad, límite, nombre y foto. Atrás conserva lo elegido: el borrador entero sobrevive
 * incluso a que el sistema mate el proceso. La lógica (qué falta, la petición) vive en `MeetupDraft` de shared.
 */
@Composable
fun CreateMeetupScreen(
    onBack: () -> Unit = {},
    onCreated: (meetupId: String) -> Unit = {},
    onEditProfile: () -> Unit = {},
    prefill: MeetupPrefill? = null,
    viewModel: MeetupsViewModel = hiltViewModel()
) {
    val createError by viewModel.createError.collectAsStateWithLifecycle()
    val genderGate by viewModel.genderGate.collectAsStateWithLifecycle()
    if (genderGate) GenderGateDialog(onEditProfile = onEditProfile, onDismiss = { viewModel.clearGenderGate() })
    val uploadingPhoto by viewModel.uploadingPhoto.collectAsStateWithLifecycle()
    // Crear quedada en pausa (interruptor del servidor, o un 503 acabado de recibir): aviso en vez del asistente.
    val flags = LocalFeatureFlags.current
    val createPaused by viewModel.createPaused.collectAsStateWithLifecycle()
    val paused = if (!flags.isEnabled(FeatureKey.MEETUP_CREATE)) FeatureNotice(flags.messageFor(FeatureKey.MEETUP_CREATE)) else createPaused
    val dayScores by viewModel.dayScores.collectAsStateWithLifecycle()
    val schoolResults by viewModel.schoolResults.collectAsStateWithLifecycle()

    val draftState = rememberSaveable(saver = DraftSaver) { mutableStateOf(MeetupDraft()) }
    var draft by draftState
    // Como venía al abrir: lo que trae el asistente o la ficha no es algo que se pierda.
    var start by rememberSaveable(saver = DraftSaver) { mutableStateOf(MeetupDraft()) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var submitting by remember { mutableStateOf(false) }

    // Lo que trae el asistente o la ficha se aplica UNA vez: si el usuario lo cambia, no se le vuelve a poner encima.
    var prefillApplied by rememberSaveable { mutableStateOf(false) }
    // Si se llega desde una ficha (rocódromo o escuela) el lugar ya viene fijado y no se pregunta.
    var placeLocked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(prefill) {
        val p = prefill ?: return@LaunchedEffect
        if (prefillApplied) return@LaunchedEffect
        prefillApplied = true
        placeLocked = p.gymId != null || p.schoolId.isNotBlank()
        var d = draft
        d = if (p.gymId != null) d.withGym(p.gymId, p.schoolName) else if (p.schoolId.isNotBlank()) d.withSchool(p.schoolId, p.schoolName) else d
        p.day?.let { d = d.toggleDay(it) }
        draft = d.copy(name = p.name, description = p.description)
        start = draft
    }

    // Notas del día con escuela elegida.
    LaunchedEffect(draft.schoolId, draft.days) {
        if (!draft.placeIsGym && draft.schoolId.isNotBlank() && draft.days.isNotEmpty()) viewModel.loadMeetupDayScores(draft.schoolId, draft.days)
        else viewModel.clearDayScores()
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        // Pasamos el URI: el VM lee con readImageCompressed (hornea la rotación EXIF).
        viewModel.uploadMeetupPhoto(uri.toString()) { url -> draft = draft.copy(photoUrl = url) }
    }
    val defaultName = AppText.get(R.string.gym_meetup_default_name, draft.placeName.ifBlank { AppText.get(R.string.create_meetup_title) })
    val leave = rememberLeaving(draft != start, ownsBack = step == 1, onBack)
    val goBack = { if (step > 1) step -= 1 else leave() }
    BackHandler(enabled = step > 1) { step -= 1 }

    val submit = {
        submitting = true
        viewModel.create(
            draft.toRequest(defaultName), onSuccess = { meetup -> submitting = false; onCreated(meetup.id) }, onError = { submitting = false }
        )
    }
    FloatingPage(stringResource(R.string.create_meetup_title), goBack, footer = if (paused != null) null else ({
        if (step < LAST_STEP) WideButton(stringResource(R.string.fl_next), { step += 1 }, Modifier.fillMaxWidth(), enabled = draft.canAdvance(step))
        else WideButton(
            stringResource(if (submitting) R.string.fl_meetup_creating else R.string.meetups_create), submit, Modifier.fillMaxWidth(),
            enabled = !submitting && !uploadingPhoto && draft.canAdvance(1)
        )
    })) {
        if (paused != null) return@FloatingPage FeatureOffNotice(paused.message)
        WizardProgress(step)
        // Cada paso empieza arriba.
        key(step) {
            when (step) {
                1 -> MeetupPlaceStep(draft, { draft = it }, schoolResults, { viewModel.searchSchools(it) }, dayScores, placeLocked)
                2 -> MeetupDetailsStep(draft) { draft = it }
                else -> MeetupFinalStep(draft, { draft = it }, uploadingPhoto, { photoPicker.launch("image/*") }, defaultName)
            }
        }
        createError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 13.5.sp) }
    }
}
