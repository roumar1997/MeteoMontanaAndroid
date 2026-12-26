package com.meteomontana.android.data.local

import android.content.Context
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.data.repository.LocalFirstGymSessionRepository
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.usecase.gym.MyGymPreferences
import com.meteomontana.android.domain.usecase.profile.MY_HEIGHT_CACHE_KEY
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo que cada cuenta guarda en este móvil, en los ficheros de siempre (ver [AccountKeyValueStore]). Se crea al arrancar la app:
 * así lo de versiones anteriores lo adopta quien tiene la sesión abierta, y no la siguiente persona que entre.
 */
@Singleton
class AccountStores @Inject constructor(@ApplicationContext private val context: Context, private val auth: AuthManager) {
    val gyms = store("cumbre_gyms", LocalFirstGymSessionRepository.KEYS)
    val gymPreferences = store("cumbre_profile_prefs", MyGymPreferences.KEYS)
    val height = store("cumbre_kv", setOf(MY_HEIGHT_CACHE_KEY))
    val done = JournalDoneStore(store("journal_done", lists = setOf(JournalDoneStore.KEY)))
    val projects = JournalProjectStore(store("journal_project", lists = setOf(JournalProjectStore.KEY)))

    private fun store(file: String, strings: Set<String> = emptySet(), lists: Set<String> = emptySet()): KeyValueStore =
        AccountKeyValueStore(SharedPrefsKeyValueStore(context, file), strings, lists) { auth.currentUid() }
}
