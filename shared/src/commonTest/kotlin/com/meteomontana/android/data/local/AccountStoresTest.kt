package com.meteomontana.android.data.local

import com.meteomontana.android.domain.port.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cada cuenta ve lo suyo, y lo guardado por una versión anterior se lo queda quien tiene la sesión abierta. */
class AccountStoresTest {
    private class MemStore : KeyValueStore {
        val map = HashMap<String, String>()
        val lists = HashMap<String, Set<String>>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
        override fun getStringSet(key: String) = lists[key].orEmpty()
        override fun remove(key: String) { map.remove(key); lists.remove(key) }
    }

    private val disk = MemStore()
    private var uid: String? = null

    private fun store() = AccountKeyValueStore(disk, setOf("home"), setOf("done")) { uid }

    @Test
    fun loAntiguoLoAdoptaUnaSolaCuenta() {
        disk.map["home"] = "5"
        uid = "ana"
        val store = store()
        assertFalse("home" in disk.map)
        assertEquals("5", store.getString("home"))
        uid = "luis"
        assertNull(store.getString("home"))
        store.putString("home", "9")
        uid = "ana"
        assertEquals("5", store.getString("home"))
    }

    @Test
    fun sinSesionNiSeLeeNiSeEscribeNiSeAdopta() {
        disk.map["home"] = "5"
        val store = store()
        assertNull(store.getString("home"))
        store.putString("home", "9")
        assertEquals("5", disk.map["home"])
        uid = "ana"
        assertEquals("5", store.getString("home"))
    }

    @Test
    fun loQueNoEsDeNadiePasaTalCual() {
        disk.map["scores"] = "x"
        assertEquals("x", store().getString("scores"))
    }

    @Test
    fun lasViasHechasPasanALaCuentaYNoSeMezclan() {
        disk.lists["done"] = setOf("z|#1", "z|#2")
        uid = "ana"
        val done = JournalMarks(store(), "done")
        assertEquals(setOf("z|#1", "z|#2"), done.current())
        done.remove("z|#1")
        assertTrue(disk.lists.isEmpty())
        uid = "luis"
        assertTrue(done.keys.value.isEmpty())
        done.sync(server = setOf("p|#9"), pending = setOf("p|#8"))
        uid = "ana"
        assertEquals(setOf("z|#2"), done.keys.value)
    }
}
