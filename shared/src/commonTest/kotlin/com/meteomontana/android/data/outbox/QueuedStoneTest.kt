package com.meteomontana.android.data.outbox

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** El formato que espera el servidor, y que lo guardado por versiones anteriores se siga leyendo. */
class QueuedStoneTest {
    private val json = Json { ignoreUnknownKeys = true }
    private fun lines(stone: QueuedStone, photos: List<String?>) = Json.parseToJsonElement(stone.bloquesJson(photos)).jsonArray.map { it.jsonObject }

    @Test fun eachLineKeepsItsPhotoAndTheOrderGoesOn() {
        val stone = QueuedStone(
            lat = 1.0, lon = 2.0,
            faces = listOf(QueuedFace(vias = listOf(QueuedLine("A"), QueuedLine("B"))), QueuedFace(vias = listOf(QueuedLine("C", targetLineId = "l3"))))
        )
        val out = lines(stone, listOf("u1", null))
        assertEquals(listOf("0", "1", "2"), out.map { it["idx"]!!.jsonPrimitive.content })
        assertEquals(listOf("u1", "u1"), out.take(2).map { it["photoUrl"]!!.jsonPrimitive.content })
        assertEquals(JsonNull, out[2]["photoUrl"])
        assertEquals("l3", out[2]["targetLineId"]!!.jsonPrimitive.content)
    }

    @Test fun whatIsMissingGoesAsNullAndThePathAsText() {
        val out = lines(QueuedStone(lat = 1.0, lon = 2.0, faces = listOf(QueuedFace(vias = listOf(QueuedLine("A", points = listOf(listOf(0.1, 0.2))), QueuedLine("B"))))), listOf(null))
        assertEquals(JsonNull, out[0]["grade"])
        assertEquals(JsonNull, out[0]["startType"])
        assertEquals("""[{"x":0.1,"y":0.2}]""", out[0]["linePath"]!!.jsonPrimitive.content)
        assertEquals("[]", out[1]["linePath"]!!.jsonPrimitive.content)
    }

    /** Vaciar un texto publicado no hacía nada: el servidor lee null como «no tocar». */
    @Test fun anEmptiedTextOfAPublishedLineGoesAsEmptyAndAnUntouchedOneAsNull() {
        val before = listOf(QueuedLine("A", targetLineId = "l1", description = "beta", variant = "directa"), QueuedLine("", targetLineId = "l2"))
        val now = listOf(QueuedLine("", targetLineId = "l1", description = null, variant = " "), QueuedLine("", targetLineId = "l2"), QueuedLine("Nueva"))
        val out = lines(QueuedStone(lat = 1.0, lon = 2.0, targetBlockId = "b", baseLines = before, faces = listOf(QueuedFace(vias = now))), listOf(null))
        assertEquals(listOf("", "", ""), listOf("name", "description", "variant").map { out[0][it]!!.jsonPrimitive.content })
        assertEquals(List(3) { JsonNull }, listOf("name", "description", "variant").map { out[1][it] })
        assertEquals(JsonNull, out[2]["description"])
    }

    @Test fun olderIosPayloadsAreStillRead() {
        val old = """{"lat":1.0,"lon":2.0,"faces":[{"localPhotoPath":"/a.jpg","vias":[{"name":"A","line":[[0.1,0.2]],"descriptionText":"beta"}]}]}"""
        val out = lines(json.decodeFromString(QueuedStone.serializer(), old), listOf("u"))
        assertEquals("""[{"x":0.1,"y":0.2}]""", out[0]["linePath"]!!.jsonPrimitive.content)
        assertEquals("beta", out[0]["description"]!!.jsonPrimitive.content)
    }
}
