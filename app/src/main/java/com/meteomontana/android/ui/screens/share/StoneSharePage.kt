package com.meteomontana.android.ui.screens.share

import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.ui.screens.detail.stone.stoneFaces
import com.meteomontana.android.ui.screens.schools.explore.stoneName
import com.meteomontana.android.ui.share.shareBaseUrl
import com.meteomontana.android.util.AppText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Los tres aspectos de la imagen. */
internal enum class ShareLook { MAP, PHOTO, CLASSIC }

/** Mi nombre y mi foto, para «la ha encadenado». Si no llegan (sin conexión), la opción no sale. */
@HiltViewModel
class ShareAuthorViewModel @Inject constructor(private val getMyProfile: GetMyProfileUseCase) : ViewModel() {
    private val _me = MutableStateFlow<PrivateProfile?>(null)
    val me: StateFlow<PrivateProfile?> = _me.asStateFlow()

    fun load() {
        if (_me.value == null) viewModelScope.launch { runCatching { getMyProfile() }.onSuccess { _me.value = it } }
    }
}

/** Compartir una línea ([line]) o la piedra entera (null). [sentByMe] = las que tengo hechas: solo en esas se ofrece mi nombre. */
@Composable
internal fun StoneSharePage(block: Block, line: BlockLine?, school: String, sector: String?, score: Int?, sentByMe: Set<String>, onDismiss: () -> Unit) {
    val faces = remember(block) { stoneFaces(block) }
    val chosen = remember(faces, line) { line?.let { l -> faces.flatMap { it.lines }.firstOrNull { it.line.id == l.id } } }
    val photos = remember(faces) { faces.count { it.photo != null } }
    var look by rememberSaveable { mutableStateOf(ShareLook.MAP) }
    var format by rememberSaveable { mutableStateOf(ShareFormat.STORY) }
    var whole by rememberSaveable { mutableStateOf(chosen == null) }
    var face by rememberSaveable { mutableStateOf<Int?>(null) }
    var named by rememberSaveable { mutableStateOf(true) }
    val person = if (chosen != null && !whole && chosen.line.id in sentByMe) rememberMe() else null
    val shot = StoneShot(block, faces, school, sector, score, chosen.takeIf { !whole }, face.takeIf { whole }, person.takeIf { named && look != ShareLook.CLASSIC })

    SharePage(format, shareText(shot), onDismiss, options = {
        ShareChoices(
            listOf(ShareLook.MAP to stringResource(R.string.fl_share_map), ShareLook.PHOTO to stringResource(R.string.fl_share_photo), ShareLook.CLASSIC to stringResource(R.string.fl_share_classic))
                .filter { photos > 0 || it.first != ShareLook.PHOTO }, look,
            icon = { when (it) { ShareLook.MAP -> Icons.Outlined.Map; ShareLook.PHOTO -> Icons.Outlined.Image; ShareLook.CLASSIC -> Icons.Outlined.CropPortrait } }
        ) { look = it }
        ShareChoices(listOf(ShareFormat.STORY to stringResource(R.string.fl_share_story), ShareFormat.POST to stringResource(R.string.fl_share_post)), format) { format = it }
        if (chosen != null) ShareChoices(
            listOf(false to stringResource(if (block.discipline.equals("ROUTE", true)) R.string.fl_share_this_route else R.string.fl_share_this_boulder), true to stringResource(R.string.fl_whole_stone)), whole
        ) { whole = it }
        if (whole && photos > 1) ShareChoices(listOf<Pair<Int?, String>>(null to stringResource(R.string.fl_share_all_photos)) + (0 until photos).map { it to stringResource(R.string.fl_photo_number, it + 1) }, face) { face = it }
        if (person != null && look != ShareLook.CLASSIC) ShareChip(stringResource(R.string.fl_share_my_name), named, if (named) Icons.Outlined.Check else Icons.Outlined.Person) { named = !named }
    }) {
        when (look) {
            ShareLook.MAP -> MapStoneCard(shot, format)
            ShareLook.PHOTO -> PhotoStoneCard(shot, format)
            ShareLook.CLASSIC -> ClassicStoneCard(shot, format)
        }
    }
}

@Composable
private fun rememberMe(): SharePerson? {
    val vm: ShareAuthorViewModel = hiltViewModel()
    LaunchedEffect(Unit) { vm.load() }
    val me by vm.me.collectAsStateWithLifecycle()
    return me?.let { p -> (p.username?.let { "@$it" } ?: p.displayName)?.let { SharePerson(it, p.photoUrl, p.uid) } }
}

/** El texto con el enlace que abre esa línea en la app (o la primera, si va la piedra entera). */
@Composable
private fun shareText(shot: StoneShot): ShareText {
    val line = shot.line?.line
    val opens = (line ?: shot.faces.flatMap { it.lines }.firstOrNull()?.line)?.id
    val link = "${shareBaseUrl()}/s/v/${shot.block.schoolId}/$opens"
    val stone = stoneName(shot.block.name)
    val where = listOfNotNull(stone.takeIf { line != null }, shot.school, shot.sector).joinToString(" · ")
    val what = if (line == null) "$stone (${AppText.lineCount(shot.faces.sumOf { it.lines.size }, shot.block.discipline)})"
    else listOfNotNull(line.name.ifBlank { stringResource(R.string.fl_unnamed) }, line.grade?.uppercase()).joinToString(" ")
    return ShareText(stringResource(R.string.fl_share_text, what, where, link), link)
}
