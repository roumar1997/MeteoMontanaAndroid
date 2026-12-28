package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.ui.text.style.TextAlign
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingPill

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.domain.model.FileRef
import com.meteomontana.android.domain.model.Note
import com.meteomontana.android.domain.usecase.notes.NoteOrdering
import com.meteomontana.android.domain.util.JustAdded

@Composable
fun NotesSection(
    notes: List<Note>,
    onPublish: (String, FileRef?, (Boolean) -> Unit) -> Unit,
    onVote: (Note, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    schoolName: String? = null,
    /** No se han podido pedir. */
    failed: Boolean = false,
    onRetry: () -> Unit = {}
) {
    // Nota cuya foto se está viendo a pantalla completa (null = ninguna).
    var photoNote by remember { mutableStateOf<Note?>(null) }
    // Con más «me gusta» primero por defecto; el orden vive en shared (NoteOrdering).
    var mostLikedFirst by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    // La que acabo de escribir sale la primera, para ver que se ha guardado, hasta que se cambie el orden.
    val myUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    var justWritten by remember { mutableStateOf<String?>(null) }
    var known by remember { mutableStateOf(notes.map { it.id }) }
    LaunchedEffect(notes) {
        val ids = notes.map { it.id }
        JustAdded.of(known, ids)?.takeIf { id -> notes.any { it.id == id && it.uid == myUid } }?.let { justWritten = it }
        known = ids
    }
    val ordered = remember(notes, mostLikedFirst, justWritten) { NoteOrdering.byLikes(notes, mostLikedFirst, justWritten) }
    // Moderación: denunciar notas ajenas (bandera) + ocultar al instante.
    val moderation: ModerationViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val hiddenIds by moderation.hiddenIds.collectAsStateWithLifecycle()
    var reportTarget by remember { mutableStateOf<Note?>(null) }

    Column(modifier.fillMaxWidth().padding(horizontal = Floating.Side), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.guideTarget("detail_notes.write")) { NoteComposer(schoolName, onPublish) }
        if (notes.size > 1) FloatingPill(
            stringResource(if (mostLikedFirst) R.string.notes_order_most_liked else R.string.notes_order_least_liked), { mostLikedFirst = !mostLikedFirst; justWritten = null },
            Modifier.guideTarget("detail_notes.order"), trailing = CumbreIcons.Sort, minHeight = 36.dp
        )
        if (notes.isEmpty() && failed) Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Text(stringResource(R.string.notes_failed), Modifier.fillMaxWidth().padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            FloatingPill(stringResource(R.string.common_retry), onRetry)
        } else if (notes.isEmpty()) Text(
            stringResource(R.string.notes_section_v2_sin_notas_aun_se_el), Modifier.fillMaxWidth().padding(vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )
        // Las denunciadas por ti se ocultan al instante.
        ordered.filter { "NOTE:${it.id}" !in hiddenIds }.forEach { n ->
            NoteCard(n, onPhotoClick = { photoNote = n }, onVote = { v -> onVote(n, v) }, canReport = myUid != null && myUid != n.uid, onReport = { reportTarget = n })
        }
    }

    photoNote?.let { n ->
        NotePhotoDialog(note = n, onDismiss = { photoNote = null })
    }

    reportTarget?.let { n ->
        ReportDialog(
            title = stringResource(R.string.notes_section_v2_denunciar_nota),
            authorLabel = n.author ?: stringResource(R.string.notes_section_v3_este_usuario),
            onReport = { reason, alsoBlock, details ->
                moderation.report("NOTE", n.id, reason, details = details,
                    alsoBlockUid = if (alsoBlock) n.uid else null)
            },
            onDismiss = { reportTarget = null }
        )
    }
}

/** Foto a pantalla completa con el texto de la nota debajo. */
@Composable
private fun NotePhotoDialog(note: Note, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            AsyncImage(
                model = rememberListImageRequest(note.photoUrl),
                contentDescription = stringResource(R.string.notes_section_v2_foto_de_la_nota),
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )
            Column(Modifier.padding(16.dp)) {
                Text(note.text, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text(note.author ?: stringResource(R.string.notes_section_anonimo),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}
