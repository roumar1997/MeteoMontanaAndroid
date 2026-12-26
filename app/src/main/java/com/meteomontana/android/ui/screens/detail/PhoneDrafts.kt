package com.meteomontana.android.ui.screens.detail

import android.content.Context
import com.meteomontana.android.data.outbox.QueuedDrafts

/** Las piedras a medias de este móvil, nuevas y cambiadas, vistas desde la cola: lo que ya va de camino deja de estar a medias. */
class PhoneDrafts(private val context: Context) : QueuedDrafts {
    override fun clear(clientKey: String) {
        StoneDraftStore(context).clear(clientKey)
        // Si después se empezó otro cambio en la misma piedra, ese lleva otra clave y se queda.
        EditBlockDraftStore.all(context).filter { it.clientKey == clientKey }.forEach { EditBlockDraftStore.clear(context, it.blockId) }
    }
}
