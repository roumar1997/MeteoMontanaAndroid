package com.meteomontana.android

import android.content.Intent

/** Cuándo hay que hacer caso al intent con el que se crea la actividad. */
object LaunchTarget {
    /**
     * Un aviso o un enlace se abre una vez. Si Android recrea la app ([restored]) o se vuelve a ella desde «recientes»,
     * entrega el intent original otra vez: hacerle caso reabría el aviso viejo y tiraba lo que hubiera abierto.
     */
    fun isNew(restored: Boolean, flags: Int): Boolean = !restored && flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
}
