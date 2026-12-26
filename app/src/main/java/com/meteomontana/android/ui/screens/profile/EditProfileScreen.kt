package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.ui.navigation.rememberLeaving
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.profile.Gender
import com.meteomontana.android.domain.usecase.profile.ProfileForm
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.propose.FieldLabel
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.profile.PageNote
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.screens.users.FailureSheet

/** Editar perfil: foto, nombre, usuario, sobre ti, si es privado y el género (que no ve nadie). */
@Composable
internal fun EditProfileScreen(onBack: () -> Unit, onGear: () -> Unit, vm: EditProfileViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    FloatingPage(stringResource(R.string.profile_edit), rememberLeaving(state.changed, onBack = onBack), footer = {
        if (state.profile != null) WideButton(stringResource(if (state.saving) R.string.ac_saving else R.string.ac_save), vm::save, Modifier.fillMaxWidth(), enabled = !state.saving)
    }) {
        val profile = state.profile
        if (profile == null) {
            DiaryNotice(state.loading, state.error, vm::load)
            return@FloatingPage
        }
        PhotoCard(profile, vm::photoChanged)
        Texts(state.form, vm::edit)
        PageCard {
            SwitchRow(stringResource(R.string.ac_private), stringResource(R.string.ac_private_note), state.form.isPrivate) { on -> vm.edit { copy(isPrivate = on) } }
        }
        GenderCard(state.form.gender) { g -> vm.edit { copy(gender = g) } }
        MenuCard { MenuRow(CumbreIcons.Backpack, stringResource(R.string.pf_gear), onGear) }
        PageNote(stringResource(R.string.ac_grade_note))
    }
    FailureSheet(state.failure, vm::dismissFailure)
}

@Composable
private fun PhotoCard(p: PrivateProfile, onChanged: () -> Unit) = PageCard {
    val photo: ProfilePhotoViewModel = hiltViewModel()
    val uploading by photo.uploading.collectAsStateWithLifecycle()
    val pick = rememberProfilePhotoPicker { photo.change(it, onChanged) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        ProfilePhoto(ProfilePerson(p.uid, own = true, name = p.displayName.orEmpty(), handle = p.username.orEmpty(), photoUrl = p.photoUrl), onChanged, 112.dp)
        WideButton(
            stringResource(if (uploading) R.string.edit_profile_screen_v3_subiendo_foto else R.string.profile_photo_change), pick,
            look = WideButtonLook.Soft, enabled = !uploading, icon = CumbreIcons.Camera
        )
    }
}

@Composable
private fun Texts(form: ProfileForm, edit: (ProfileForm.() -> ProfileForm) -> Unit) = PageCard {
    Column {
        FieldLabel(stringResource(R.string.ac_name))
        SheetField(form.name, { edit { copy(name = it) } }, stringResource(R.string.ac_name_hint))
        FieldLabel(stringResource(R.string.ac_username))
        SheetField(form.username, { edit { copy(username = ProfileForm.cleanUsername(it)) } }, stringResource(R.string.edit_profile_screen_v2_ej_ana_escaladora))
        FieldLabel("${stringResource(R.string.ac_about)} · ${form.bio.length}/${ProfileForm.MAX_BIO}")
        SheetField(form.bio, { edit { copy(bio = it.take(ProfileForm.MAX_BIO)) } }, stringResource(R.string.edit_profile_screen_cuentate_en_una_linea), maxLines = 4)
    }
}

@Composable
private fun GenderCard(selected: Gender, onSelect: (Gender) -> Unit) = PageCard(stringResource(R.string.ac_gender)) {
    Pills {
        listOf(
            Gender.WOMAN to R.string.ac_woman, Gender.MAN to R.string.ac_man, Gender.OTHER to R.string.ac_other, Gender.UNSPECIFIED to R.string.pf_rather_not
        ).forEach { (g, label) -> ChoicePill(stringResource(label), selected == g, { onSelect(g) }) }
    }
    PageNote(stringResource(R.string.ac_gender_note))
}
