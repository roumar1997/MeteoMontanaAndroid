package com.meteomontana.android.data.local

import com.meteomontana.android.domain.port.KeyValueStore

/** Las vías marcadas como hechas (ver [JournalMarks]). */
class JournalDoneStore(store: KeyValueStore) : JournalMarks(store, KEY) {
    companion object { const val KEY = "done_via_keys" }
}

/** Las que se están probando. Misma clave de siempre, pero en su propio fichero. */
class JournalProjectStore(store: KeyValueStore) : JournalMarks(store, KEY) {
    companion object { const val KEY = "done_via_keys" }
}
