package com.meteomontana.android.help

/** `id`: solo en los puntos de funciones que aún no están en las dos apps (ver [HelpCatalog.byKey] con `hidden`). */
data class HelpItem(val title: String, val body: String, val icon: String = "info", val id: String? = null)

data class HelpTopic(val key: String, val title: String, val intro: String, val items: List<HelpItem>)

/** La ayuda escrita de cada pantalla, igual en iOS y Android. Los textos están en [HELP_ES] y [HELP_EN]. */
object HelpCatalog {
    val KEYS: List<String> get() = HELP_ES.map { it.key }

    fun byKey(key: String, lang: String = "es"): HelpTopic? =
        (if (lang.startsWith("en")) HELP_EN else HELP_ES).firstOrNull { it.key == key }

    /** Igual, sin los puntos cuyo `id` está en [hidden] (funciones que esa app todavía no tiene). */
    fun byKey(key: String, lang: String, hidden: Set<String>): HelpTopic? =
        byKey(key, lang)?.let { t -> t.copy(items = t.items.filterNot { it.id != null && it.id in hidden }) }
}
