package com.meteomontana.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.icons.CumbreIcons

/** A qué sector pertenece la piedra. El que ya tiene no se ofrece: solo tiene sentido cambiar a otro. */
@Composable
internal fun BlockSectorPickerDialog(block: Block, availableSectors: List<Block>, onPick: (sectorBlockId: String) -> Unit, onDismiss: () -> Unit) {
    val others = availableSectors.filter { it.id != block.sectorBlockId }
    FloatingSheet(stringResource(R.string.block_detail_pickers_v2_elegir_sector), onDismiss) {
        SheetNote(stringResource(if (others.isEmpty()) R.string.block_detail_pickers_v2_esta_escuela_solo_tiene_este else R.string.block_detail_pickers_v2_el_admin_revisara_la_propuesta))
        others.forEach { sector -> SheetAction(CumbreIcons.Pin, sector.name, { onPick(sector.id) }) }
    }
}
