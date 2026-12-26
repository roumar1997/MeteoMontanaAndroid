package com.meteomontana.android.ui.screens.detail.ascent

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.CommunityVoteViewModel
import com.meteomontana.android.ui.components.showFeatureOffToast
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.util.AppText
import kotlinx.coroutines.launch

private enum class AscentStep { ASK, EDIT, REPEAT }

/** Lo que pasa al tocar un ✓: si ya está hecha, qué se quiere hacer con ella; si no, la página «Hecho». Es lo mismo desde la ficha de una piedra y desde la guía. */
@Composable
internal fun AscentHost(ascent: PendingAscent, viewModel: SchoolDetailViewModel, onClose: () -> Unit) {
    var step by rememberSaveable(ascent.block.id, ascent.line.id) { mutableStateOf(if (ascent.done) AscentStep.ASK else AscentStep.EDIT) }
    val times = remember(ascent) { viewModel.timesDone(ascent.block, ascent.line, ascent.index) }
    val remove: () -> Unit = {
        onClose()
        viewModel.viewModelScope.launch { viewModel.removeAscent(ascent.block, ascent.line, ascent.index, ascent.schoolName, ascent.sectorName) }
    }
    if (step == AscentStep.ASK) DoneSheet(ascent, times, onEdit = { step = AscentStep.EDIT }, onRepeat = { step = AscentStep.REPEAT }, onRemove = remove, onDismiss = onClose)
    else AscentEditor(if (step == AscentStep.REPEAT) ascent.copy(entry = null, wasProject = false) else ascent, times, viewModel, remove, onClose)
}

/** La página «Hecho» con lo que hace falta para guardar. */
@Composable
private fun AscentEditor(ascent: PendingAscent, times: Int, viewModel: SchoolDetailViewModel, onRemove: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val votes: CommunityVoteViewModel = hiltViewModel()
    val myHeight by votes.myHeight.collectAsStateWithLifecycle()
    val askHeight by votes.heightMissing.collectAsStateWithLifecycle()
    val summary by votes.grade.collectAsStateWithLifecycle()
    LaunchedEffect(ascent.line.id) {
        votes.loadMyHeight()
        if (ascent.line.id.isNotEmpty()) votes.loadGrade(ascent.line.id)
    }
    AscentPage(
        ascent, myVote = summary?.takeIf { it.lineId == ascent.line.id }?.myVote,
        height = AscentHeight(myHeight, askHeight, votes::setMyHeight), times = times,
        onSave = { form ->
            onClose()
            viewModel.viewModelScope.launch { save(ascent, form, viewModel, votes, context.applicationContext) }
        },
        onRemove = onRemove,
        onDismiss = onClose
    )
}

/** Primero el diario (votar el grado exige tener la línea en él), luego el feed y el voto. */
private suspend fun save(ascent: PendingAscent, form: AscentForm, viewModel: SchoolDetailViewModel, votes: CommunityVoteViewModel, context: Context) {
    val date = form.date.toString()
    val entry = ascent.entry
    val saved = if (entry != null) viewModel.editAscent(entry, date, form.style).isSuccess
    else viewModel.toggleLine(
        ascent.block, ascent.line, ascent.index, ascent.schoolName, ascent.sectorName, markDone = true,
        sessionDate = date, aVista = form.style.onsight, alFlash = form.style.flash, attempts = form.style.attempts, again = ascent.done
    ).getOrNull() == true
    if (!saved) {
        toast(context, R.string.fl_ascent_save_failed)
        return
    }
    if (form.share) viewModel.publishTickToFeed(
        ascent.block, ascent.line, ascent.wasProject, form.caption.trim().ifBlank { null }, photoUri = form.photo?.toString(),
        onFeatureOff = { showFeatureOffToast(context, it) },
        onPublishFailed = { toast(context, R.string.school_map_v3_no_se_pudo_publicar_el) },
        onPhotoUploadFailed = { toast(context, R.string.feed_photo_upload_failed) }
    )
    form.vote?.let { vote ->
        val grade = vote.grade
        if (ascent.line.id.isNotEmpty()) if (grade != null) votes.voteGrade(ascent.line.id, grade) else votes.removeGrade(ascent.line.id)
    }
    toast(context, if (entry != null) R.string.fl_ascent_changed else if (form.share) R.string.fl_ascent_saved_feed else R.string.fl_ascent_saved)
}

private fun toast(context: Context, text: Int) = Toast.makeText(context, AppText.get(text), Toast.LENGTH_SHORT).show()
