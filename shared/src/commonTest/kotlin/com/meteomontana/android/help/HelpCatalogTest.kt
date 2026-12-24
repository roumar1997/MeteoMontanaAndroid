package com.meteomontana.android.help

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HelpCatalogTest {
    @Test fun `español e ingles cuentan lo mismo`() {
        assertEquals(HELP_ES.map { it.key }, HELP_EN.map { it.key })
        HELP_ES.zip(HELP_EN).forEach { (es, en) -> assertEquals(es.items.map { it.icon to it.id }, en.items.map { it.icon to it.id }, es.key) }
    }

    @Test fun `no quedan textos vacios ni palabras a gritos`() {
        (HELP_ES + HELP_EN).forEach { t ->
            (listOf(t.title, t.intro) + t.items.flatMap { listOf(it.title, it.body) }).forEach { text ->
                assertTrue(text.isNotBlank(), t.key)
                assertTrue(text.split(Regex("[^\\p{L}]+")).none { it.length > 3 && it == it.uppercase() }, text)
            }
        }
    }

    @Test fun `lo que una app no tiene no se ensena`() =
        assertTrue(HelpCatalog.byKey("detail", "es", setOf("detail.photo"))!!.items.none { it.id == "detail.photo" })
}
