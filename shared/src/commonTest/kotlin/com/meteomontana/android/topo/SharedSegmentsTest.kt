package com.meteomontana.android.topo

import com.meteomontana.android.domain.model.DrawOp
import com.meteomontana.android.domain.util.TopoLineData
import com.meteomontana.android.domain.util.fanOffsets
import com.meteomontana.android.domain.util.renderTopo
import com.meteomontana.android.domain.util.sharedSegmentKeys
import com.meteomontana.android.domain.util.simplifyStroke
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

/** Tramos compartidos entre vías: detección + pintado. */
class SharedSegmentsTest {

    private val w = 400f
    private val h = 300f

    // Vía existente: diagonal con 4 vértices.
    private val existing = listOf(0.10f to 0.90f, 0.20f to 0.70f, 0.30f to 0.50f, 0.40f to 0.30f)

    @Test fun `segmentos identicos en dos vias se detectan como compartidos`() {
        val a = TopoLineData("A", "6a", null, existing)
        // B comparte el tramo central (vértices 1-2) y luego se separa.
        val b = TopoLineData("B", "7a", null,
            listOf(0.05f to 0.95f, existing[1], existing[2], 0.60f to 0.20f))
        val keys = sharedSegmentKeys(listOf(a, b))
        assertEquals(1, keys.size)
    }

    @Test fun `una sola via no comparte nada consigo misma`() {
        assertTrue(sharedSegmentKeys(listOf(TopoLineData("A", "6a", null, existing))).isEmpty())
    }

    @Test fun `renderTopo pinta el tramo compartido a FRANJAS con fase distinta`() {
        val a = TopoLineData("A", "6a", null, existing)
        val b = TopoLineData("B", "7a", null,
            listOf(0.05f to 0.95f, existing[1], existing[2], 0.60f to 0.20f))
        val ops = renderTopo(listOf(a, b), w, h, stripePx = 22f)
        // Franja = guion cuyo hueco es múltiplo del largo (22 → hueco 22*(n-1)).
        val stripeRuns = ops.filterIsInstance<DrawOp.LinePath>()
            .filter { it.dashPattern?.first == 22f }
        // Las DOS vías pintan su franja del tramo (cada una con SU color de
        // grado y fase distinta → se intercalan).
        assertEquals(2, stripeRuns.size)
        assertTrue(stripeRuns[0].argb != stripeRuns[1].argb)          // color propio
        assertTrue(stripeRuns[0].dashPhase != stripeRuns[1].dashPhase) // fases alternas
        stripeRuns.forEach { assertEquals(2, it.pts.size) }            // 2 vértices
    }

    @Test fun `todas las lineas van discontinuas estilo guia`() {
        val a = TopoLineData("A", "6a", null, existing)
        val ops = renderTopo(listOf(a), w, h, dashPx = 12f to 9f)
        val runs = ops.filterIsInstance<DrawOp.LinePath>()
        assertTrue(runs.isNotEmpty())
        runs.forEach {
            assertTrue(it.dashed, "Ninguna línea debe ser maciza")
            assertEquals(12f to 9f, it.dashPattern)
        }
    }

    @Test fun `simplify quita el temblor pero respeta las esquinas`() {
        // Trazo con ruido a lo largo de una recta + una esquina real.
        val noisy = listOf(
            0.10f to 0.10f, 0.15f to 0.101f, 0.20f to 0.099f, 0.25f to 0.102f,
            0.30f to 0.10f,                       // recta con temblor
            0.30f to 0.30f                        // esquina real (giro brusco)
        )
        val out = simplifyStroke(noisy)
        assertTrue(out.size < noisy.size, "Debe quitar los puntos de temblor")
        assertEquals(noisy.first(), out.first())
        assertEquals(noisy.last(), out.last())
        assertTrue(out.contains(0.30f to 0.10f), "Debe conservar la esquina")
    }

    @Test fun `fanOffsets separa badges que coinciden y no toca el resto`() {
        val p = 0.5f to 0.5f
        val offsets = fanOffsets(listOf(p, p, 0.9f to 0.9f, p), 30f)
        // Los tres coincidentes se reparten alrededor del punto; el suelto queda a 0.
        assertEquals(0f, offsets[2])
        assertEquals(3, listOf(offsets[0], offsets[1], offsets[3]).distinct().size)
        assertEquals(0f, offsets[0] + offsets[1] + offsets[3], 0.001f) // centrados
    }

    @Test fun `sin tramos compartidos renderTopo pinta como siempre`() {
        val a = TopoLineData("A", "6a", null, existing)
        val ops = renderTopo(listOf(a), w, h)
        val runs = ops.filterIsInstance<DrawOp.LinePath>()
        assertEquals(1, runs.size)
        assertEquals(existing.size, runs[0].pts.size)
    }
}
