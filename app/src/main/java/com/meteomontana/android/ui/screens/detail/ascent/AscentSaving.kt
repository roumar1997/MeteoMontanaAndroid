package com.meteomontana.android.ui.screens.detail.ascent

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// Con la cámara abierta Android cierra la app a menudo: lo que se está apuntando se guarda entero para seguir al volver.

/** Un ascenso abierto, sin la piedra: con esto y las piedras de la escuela se reconstruye. */
@Serializable
internal data class AscentRef(
    val blockId: String, val lineId: String, val index: Int, val schoolName: String, val sectorName: String?,
    val wasProject: Boolean, val entry: JournalSession?, val done: Boolean
) {
    fun resolve(blocks: List<Block>): PendingAscent? {
        val block = blocks.firstOrNull { it.id == blockId } ?: return null
        val line = block.lines.firstOrNull { it.id == lineId } ?: return null
        return PendingAscent(block, line, index, schoolName, sectorName, wasProject, entry, done)
    }

    companion object {
        fun of(a: PendingAscent) = AscentRef(a.block.id, a.line.id, a.index, a.schoolName, a.sectorName, a.wasProject, a.entry, a.done)
    }
}

/** El ascenso que hay abierto. Se queda con la piedra de cuando se abrió: una recarga a medias no puede cerrar la página. */
@Stable
internal class AscentSlot(saved: AscentRef? = null) {
    private var ref by mutableStateOf(saved)
    private var opened: PendingAscent? = null

    fun open(ascent: PendingAscent) { opened = ascent; ref = AscentRef.of(ascent) }
    fun close() { opened = null; ref = null }

    /** null = no hay ninguno, o su piedra aún no ha llegado. */
    fun current(blocks: List<Block>): PendingAscent? = ref?.let { r -> opened ?: r.resolve(blocks)?.also { opened = it } }

    companion object {
        val Saver = Saver<AscentSlot, String>(
            save = { slot -> slot.ref?.let { Json.encodeToString(it) } },
            restore = { raw -> AscentSlot(runCatching { Json.decodeFromString<AscentRef>(raw) }.getOrNull()) }
        )
    }
}

@Composable
internal fun rememberAscentSlot(): AscentSlot = rememberSaveable(saver = AscentSlot.Saver) { AscentSlot() }

@Serializable
private data class SavedForm(
    val date: String, val flash: Boolean, val attempts: Int?, val onsight: Boolean, val voted: Boolean, val vote: String?,
    val share: Boolean, val caption: String, val photo: String?
)

internal val AscentFormSaver = Saver<AscentForm, String>(
    save = { f ->
        Json.encodeToString(SavedForm(
            f.date.toString(), f.style.flash, f.style.attempts, f.style.onsight, f.vote != null, f.vote?.grade, f.share, f.caption, f.photo?.toString()
        ))
    },
    restore = { raw ->
        runCatching { Json.decodeFromString<SavedForm>(raw) }.getOrNull()?.let { s ->
            AscentForm(
                LocalDate.parse(s.date), StyleAttempts(flash = s.flash, attempts = s.attempts, onsight = s.onsight),
                vote = if (s.voted) AscentForm.Vote(s.vote) else null, share = s.share, caption = s.caption, photo = s.photo?.let(Uri::parse)
            )
        }
    }
)
