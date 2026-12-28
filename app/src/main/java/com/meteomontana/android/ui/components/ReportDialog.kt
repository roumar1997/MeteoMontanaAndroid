package com.meteomontana.android.ui.components


import com.meteomontana.android.domain.social.FollowStore
import kotlinx.coroutines.async
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.SheetToggle
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.ChoicePill
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.api.KtorModerationApi
import com.meteomontana.android.domain.chat.BlockedPeople
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R

/**
 * Moderación desde la UI: denunciar contenido (con snapshot en el backend) y
 * bloquear usuarios. `hiddenIds` oculta AL INSTANTE lo denunciado para quien
 * denuncia (Apple lo exige); el filtrado permanente lo hace el servidor.
 *
 * OJO: `hiddenIds` guarda claves tipadas "TIPO:id" (p.ej. "FEED_POST:51",
 * "NOTE:51"). Antes guardaba solo el id, pero los ids de post del feed son
 * enteros pequeños que CHOCABAN con ids de notas/comentarios → denunciar una
 * nota con id 51 ocultaba tu post 51. Cada filtro compone su clave con su tipo.
 */
@HiltViewModel
class ModerationViewModel @Inject constructor(
    private val api: KtorModerationApi,
    private val people: BlockedPeople,
    private val follows: FollowStore
) : ViewModel() {

    private val _hiddenIds = MutableStateFlow<Set<String>>(emptySet())
    val hiddenIds: StateFlow<Set<String>> = _hiddenIds

    val blocked: StateFlow<Set<String>> = people.observe().map { it.uids }.stateIn(viewModelScope, SharingStarted.Eagerly, people.current.uids)

    private val _failed = MutableStateFlow(false)
    /** Bloquear o desbloquear no ha llegado al servidor. */
    val failed: StateFlow<Boolean> = _failed

    fun dismissFailure() { _failed.value = false }

    fun loadBlocked() {
        viewModelScope.launch { people.refresh() }
    }

    /** Si ha llegado al servidor. Sigue aunque se cierre la hoja, y lo denunciado solo se esconde cuando ha llegado. */
    suspend fun report(targetType: String, targetId: String, reason: String, details: String? = null, alsoBlockUid: String? = null): Boolean =
        viewModelScope.async {
            runCatching {
                api.report(targetType, targetId, reason, details)
                alsoBlockUid?.let { people.block(it); follows.blocked(it) }
                _hiddenIds.value += "$targetType:$targetId"
            }.isSuccess
        }.await()

    fun block(uid: String) {
        viewModelScope.launch { runCatching { people.block(uid); follows.blocked(uid) }.onFailure { _failed.value = true } }
    }

    fun unblock(uid: String) {
        viewModelScope.launch { runCatching { people.unblock(uid) }.onFailure { _failed.value = true } }
    }
}


/** Motivos de denuncia (el código lo entiende el servidor; los tres nuevos desde 2026-11-06). */
private val REPORT_REASONS = listOf(
    "SPAM" to R.string.report_reason_spam,
    "OFFENSIVE" to R.string.report_reason_offensive,
    "HARASSMENT" to R.string.report_reason_harassment,
    "INAPPROPRIATE_PHOTO" to R.string.report_reason_photo,
    "OFFENSIVE_NAME" to R.string.report_reason_name,
    "FALSE_INFO" to R.string.report_reason_false_info,
    "OTHER" to R.string.report_reason_other
)

/**
 * Denunciar: qué pasa, algún detalle si se quiere y, de paso, bloquear a quien lo puso. Solo dice «Gracias por avisar»
 * cuando la denuncia ha llegado. Igual que ReportSheet de iOS.
 */
@Composable
fun ReportDialog(
    title: String,
    /** Nombre del autor (para bloquearle); null = sin esa opción. */
    authorLabel: String?,
    /** Devuelve si ha llegado al servidor. */
    onReport: suspend (reason: String, alsoBlock: Boolean, details: String?) -> Boolean,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf("") }
    var alsoBlock by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf(ReportStep.Writing) }
    val scope = rememberCoroutineScope()
    if (step == ReportStep.Sent) {
        FloatingSheet(stringResource(R.string.report_sent_title), onDismiss, footer = { WideButton(stringResource(R.string.report_ok), onDismiss, Modifier.fillMaxWidth()) }) {
            SheetNote(stringResource(R.string.report_sent_body))
        }
        return
    }
    val sending = step == ReportStep.Sending
    FloatingSheet(title, onDismiss, subtitle = stringResource(R.string.report_why), footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step == ReportStep.Failed) Text(stringResource(R.string.report_failed), color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 13.5.sp)
            WideButton(stringResource(if (sending) R.string.pr_sending else R.string.report_send), {
                val chosen = reason ?: return@WideButton
                step = ReportStep.Sending
                scope.launch { step = if (onReport(chosen, alsoBlock, details.trim().ifBlank { null })) ReportStep.Sent else ReportStep.Failed }
            }, Modifier.fillMaxWidth(), enabled = reason != null && !sending)
        }
    }) {
        FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            REPORT_REASONS.forEach { (code, label) -> ChoicePill(stringResource(label), reason == code, { reason = code }) }
        }
        SheetField(details, { details = it.take(MAX_DETAILS) }, stringResource(R.string.report_details_hint), maxLines = 5)
        if (authorLabel != null) SheetToggle(CumbreIcons.PersonRemove, stringResource(R.string.report_dialog_also_block, authorLabel), alsoBlock) { alsoBlock = !alsoBlock }
        SheetNote(stringResource(R.string.report_dialog_un_admin_lo_revisara), Modifier.padding(top = 8.dp))
    }
}

private enum class ReportStep { Writing, Sending, Sent, Failed }

private const val MAX_DETAILS = 500
