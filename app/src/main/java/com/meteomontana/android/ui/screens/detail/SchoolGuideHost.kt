package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.domain.usecase.journal.StoneDiary
import com.meteomontana.android.ui.screens.detail.ascent.AscentHost
import com.meteomontana.android.ui.screens.detail.ascent.PendingAscent
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.ui.screens.detail.guide.GuideActions
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Lo que la guía necesita de FUERA de ella (la ficha de piedra, el mapa, el diario y su hoja de ascenso), ya montado. Vale para
 * la pestaña y para la página de un sector.
 */
@Composable
internal fun rememberGuideActions(
    school: School,
    blocks: List<Block>,
    viewModel: SchoolDetailViewModel,
    blocksVm: SchoolBlocksViewModel,
    goToMap: () -> Unit
): GuideActions {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // El diario (hechas / proyecto) lo vigila la ficha: la guía solo lo traduce a "qué vías de esta escuela".
    val done by viewModel.doneViaKeys.collectAsStateWithLifecycle()
    val projects by viewModel.projectViaKeys.collectAsStateWithLifecycle()
    LaunchedEffect(done, projects) { blocksVm.setJournal(done, projects) }

    /** La vía de la guía tal como la necesita el diario: su piedra y su línea (con su posición). */
    fun resolve(h: LineSearchHit): Triple<Block, BlockLine, Int>? {
        val b = blocks.firstOrNull { it.id == h.blockId } ?: return null
        val i = b.lines.indexOfFirst { it.id == h.lineId }.takeIf { it >= 0 } ?: return null
        // La posición dentro de su foto: es la de «Vía N» en el diario y en la ficha.
        val inPhoto = b.facesOrDerived().firstNotNullOfOrNull { f -> f.lines.indexOfFirst { it.id == h.lineId }.takeIf { it >= 0 } }
        return Triple(b, b.lines[i], inPhoto ?: i)
    }

    var ticking by remember { mutableStateOf<LineSearchHit?>(null) }

    val actions = remember(blocks) {
        GuideActions(
            onOpen = { lineId, blockId ->
                if (lineId != null) viewModel.openVia(lineId, null) else viewModel.openBlock(blockId)
            },
            onShowOnMap = { blockId ->
                viewModel.focusBlock(blockId)
                goToMap()
            },
            onDirections = { blockId -> blocks.firstOrNull { it.id == blockId }?.let { openDirections(context, it.lat, it.lon) } },
            onTick = { h -> if (resolve(h) != null) ticking = h },
            onToggleProject = { h, mark ->
                resolve(h)?.let { (b, l, i) ->
                    scope.launch { viewModel.toggleProject(b, l, i, school.name, h.sectorName, markProject = mark) }
                }
            }
        )
    }

    SharePdfWhenReady(blocksVm)

    // La misma página «Hecho» que la ficha de la piedra.
    ticking?.let { h ->
        val (block, line, index) = resolve(h) ?: run { ticking = null; return actions }
        // Una vez, al abrir: marcarla cambia lo hecho mientras la hoja se cierra.
        val pending = remember(h) {
            val isDone = h.lineId in blocksVm.state.value.doneIds
            val entry = if (isDone) StoneDiary.lastAscents(block, viewModel.myJournal.value)[h.lineId] else null
            PendingAscent(block, line, index, school.name, h.sectorName, wasProject = h.lineId in blocksVm.state.value.projectIds, entry = entry, done = isDone)
        }
        AscentHost(pending, viewModel) { ticking = null }
    }
    return actions
}

/** El PDF listo → hoja de compartir del sistema (guardar, WhatsApp, imprimir…). */
@Composable
private fun SharePdfWhenReady(viewModel: SchoolBlocksViewModel) {
    val ctx = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.state.map { it.betaFailed }.distinctUntilChanged().filter { it }.collect {
            android.widget.Toast.makeText(ctx, R.string.fl_beta_failed, android.widget.Toast.LENGTH_LONG).show()
            viewModel.betaFailureShown()
        }
    }
    LaunchedEffect(Unit) {
        viewModel.pdfReady.collect { file ->
            if (file == null) {
                android.widget.Toast.makeText(ctx, R.string.sguide_pdf_failed, android.widget.Toast.LENGTH_LONG).show()
                return@collect
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { ctx.startActivity(Intent.createChooser(send, file.nameWithoutExtension)) }
        }
    }
}
