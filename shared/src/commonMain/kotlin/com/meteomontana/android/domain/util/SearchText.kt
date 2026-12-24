package com.meteomontana.android.domain.util

/** Texto listo para comparar en los buscadores: en minúsculas y sin tildes. «albarracin» tiene que encontrar «Albarracín». */
object SearchText {
    private const val FROM = "áàäâãåéèëêíìïîóòöôõúùüûñç"
    private const val TO = "aaaaaaeeeeiiiiooooouuuunc"

    fun normalize(text: String): String = buildString(text.length) {
        text.lowercase().forEach { c -> append(FROM.indexOf(c).let { if (it >= 0) TO[it] else c }) }
    }

    /** ¿Alguno de los [texts] contiene lo escrito? Con la búsqueda en blanco, sí. */
    fun matches(query: String, vararg texts: String?): Boolean {
        val needle = normalize(query.trim())
        return needle.isEmpty() || texts.any { it != null && needle in normalize(it) }
    }
}
