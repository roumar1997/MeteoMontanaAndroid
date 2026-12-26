package com.meteomontana.android.di

import com.meteomontana.android.data.local.AccountKeyValueStore
import com.meteomontana.android.data.local.JournalMarks
import com.meteomontana.android.data.repository.LocalFirstGymSessionRepository
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.usecase.gym.MyGymPreferences
import com.meteomontana.android.domain.usecase.profile.MY_HEIGHT_CACHE_KEY

/**
 * Lo que cada cuenta guarda en este iPhone (ver [AccountKeyValueStore]); en Android es `AccountStores`. Se crea con el
 * contenedor, al abrir la app: así lo de versiones anteriores lo adopta quien tiene la sesión abierta.
 */
class AccountStoresModule(keyValueStore: KeyValueStore?, currentUid: () -> String?) {
    internal val store: KeyValueStore? = keyValueStore?.let {
        AccountKeyValueStore(
            it, LocalFirstGymSessionRepository.KEYS + MyGymPreferences.KEYS + MY_HEIGHT_CACHE_KEY, setOf(DONE, PROJECTS), currentUid
        )
    }

    /** Las vías hechas, para el ✓ sin conexión. */
    val done = JournalMarks(store ?: InMemoryKeyValueStore(), DONE)

    /** Las que se están probando. */
    val projects = JournalMarks(store ?: InMemoryKeyValueStore(), PROJECTS)

    private companion object {
        const val DONE = "journal_done_via_keys"
        const val PROJECTS = "journal_project_via_keys"
    }
}
