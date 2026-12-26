package com.meteomontana.android.ui.screens.detail

import android.app.Application
import android.content.Context
import androidx.core.net.toUri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Lo que se deja a medias tiene que volver entero, con sus fotos, y también lo que guardaron versiones anteriores. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class StoneDraftStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val store = StoneDraftStore(context)
    private val folder get() = File(context.filesDir, "borradores-piedra")

    @After fun tearDown() { context.filesDir.deleteRecursively() }

    private fun photo(name: String, text: String = name) = File(context.cacheDir, name).apply { writeText(text) }.toUri()

    private fun draft(id: String, vararg photos: android.net.Uri?) = StoneDraftStore.Draft(
        id = id, schoolId = "s1", schoolName = "Pedriza", lat = 40.0, lon = -3.0, name = "", discipline = "ROUTE", geometry = "POINT", direction = "LTR",
        sectorBlockId = "z", orientation = "N", path = emptyList(), faces = photos.map { BoulderFaceForm(photoUri = it, bloques = listOf(BoulderBloqueForm(name = "Techo"))) },
        savedAt = 5, photo = 0
    )

    @Test fun `caben varias de la misma escuela y borrar una no toca la otra`() {
        assertTrue(store.save(draft("d1", photo("a.jpg")))); assertTrue(store.save(draft("d2", photo("b.jpg"))))
        store.clear("d1")
        val left = store.all().single()
        assertEquals("d2", left.id)
        assertEquals("b.jpg", File(left.faces.single().photoUri!!.path!!).readText())
        assertEquals("solo quedan su texto y su foto", 2, folder.listFiles()!!.size)
    }

    @Test fun `la foto sigue aunque desaparezca la original y volver a guardar no la duplica`() {
        val original = photo("a.jpg")
        store.save(draft("d1", original))
        File(original.path!!).delete()
        val back = store.load("d1")!!
        assertEquals("Techo", back.faces.single().bloques.single().name)
        assertTrue(store.save(back))
        assertEquals("a.jpg", File(store.load("d1")!!.faces.single().photoUri!!.path!!).readText())
        assertEquals(2, folder.listFiles()!!.size)
    }

    @Test fun `si una foto no se puede copiar se dice y lo escrito se guarda igual`() {
        assertFalse(store.save(draft("d1", File(context.cacheDir, "no-existe.jpg").toUri())))
        assertEquals("Techo", store.load("d1")!!.faces.single().bloques.single().name)
    }

    @Test fun `el borrador de una version anterior pasa a los nuevos una sola vez`() {
        val prefs = context.getSharedPreferences("cumbre_borradores_piedra", Context.MODE_PRIVATE)
        prefs.edit().putString(
            "s1", """{"schoolId":"s1","lat":40.0,"lon":-3.0,"name":"Vieja","sectorBlockId":null,"savedAt":3,
                "faces":[{"photoUri":"${photo("a.jpg")}","orientation":null,"bloques":[{"name":"Uno","grade":null,"linePath":[[0.1,0.2],[0.3,0.4]]}]}]}"""
        ).commit()
        val first = store.all().single()
        assertEquals("Vieja", first.name)
        assertNull(first.faces.single().bloques.single().grade)
        assertEquals(2, first.faces.single().bloques.single().linePath.size)
        assertEquals("a.jpg", File(first.faces.single().photoUri!!.path!!).readText())
        assertEquals("con el mismo id la siguiente vez", first.id, StoneDraftStore(context).all().single().id)
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun `un borrador roto no impide ver los demas`() {
        store.save(draft("d1"))
        File(folder, "roto.json").writeText("{")
        assertEquals("d1", store.all().single().id)
    }

    @Test fun `los cambios de una piedra guardan de quien son y los de antes se siguen abriendo`() {
        val lines = listOf(BoulderBloqueForm(name = "Uno", existingLineId = "l1"))
        assertTrue(EditBlockDraftStore.save(context, EditBlockDraftStore.Draft("b1", listOf(EditFace(null, photo("a.jpg"), lines)), 7, schoolId = "s1", schoolName = "Pedriza", blockName = "12")))
        assertEquals("12", EditBlockDraftStore.all(context).single().blockName)
        File(context.filesDir, "borradores-edicion-piedra/b2.json").writeText("""{"blockId":"b2","faces":[],"savedAt":1}""")
        assertNull(EditBlockDraftStore.load(context, "b2")!!.schoolId)
        EditBlockDraftStore.clear(context, "b1")
        assertEquals("b2", EditBlockDraftStore.all(context).single().blockId)
    }

    @Test fun `un cambio recuerda como estaba la piedra y al enviarlo solo se borra el suyo`() {
        val base = listOf(BoulderBloqueForm(name = "Techo", grade = "6a", existingLineId = "l1"))
        EditBlockDraftStore.save(context, EditBlockDraftStore.Draft("b1", listOf(EditFace("A", null, base)), 7, base = base, clientKey = "k1"))
        assertEquals(base, EditBlockDraftStore.load(context, "b1")!!.base)
        PhoneDrafts(context).clear("k0")
        assertEquals("k1", EditBlockDraftStore.load(context, "b1")!!.clientKey)
        PhoneDrafts(context).clear("k1")
        assertNull(EditBlockDraftStore.load(context, "b1"))
        store.save(draft("d1"))
        PhoneDrafts(context).clear("d1")
        assertTrue(store.all().isEmpty())
    }

    @Test fun `lo que se pide seguir viaja en la ruta`() {
        for (ref in listOf(DraftRef("a-1", edit = false), DraftRef("b:2", edit = true))) assertEquals(ref, DraftRef.of(ref.route))
        assertNull(DraftRef.of("otra"))
        assertNull(DraftRef.of("new:"))
    }
}
