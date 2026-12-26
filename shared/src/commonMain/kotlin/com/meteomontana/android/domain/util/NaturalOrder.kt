package com.meteomontana.android.domain.util

/**
 * Orden de los nombres como lo haría una persona: los números, como números («Vía 2» antes que «Vía 10»), sin mirar mayúsculas ni
 * acentos, y lo que no tiene nombre al final. Puro Kotlin, igual en iOS y Android.
 */
object NaturalOrder : Comparator<String?> {
    private val CHUNKS = Regex("[0-9]+|[^0-9]+")

    override fun compare(a: String?, b: String?): Int {
        val x = chunks(a)
        val y = chunks(b)
        if (x.isEmpty() || y.isEmpty()) return y.isNotEmpty().compareTo(x.isNotEmpty())
        for (i in 0 until minOf(x.size, y.size)) {
            val order = compareChunks(x[i], y[i])
            if (order != 0) return order
        }
        return x.size.compareTo(y.size)
    }

    private fun chunks(name: String?): List<String> =
        CHUNKS.findAll(SearchText.normalize(name.orEmpty().trim())).map { it.value }.toList()

    /** Sin convertirlos a número: uno muy largo no cabría. */
    private fun compareChunks(a: String, b: String): Int {
        if (!a.first().isAsciiDigit() || !b.first().isAsciiDigit()) return a.compareTo(b)
        val x = a.trimStart('0')
        val y = b.trimStart('0')
        return if (x.length != y.length) x.length.compareTo(y.length) else x.compareTo(y)
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}
