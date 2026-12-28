package com.meteomontana.android.domain.chat

import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart

/** Algo de la app mandado a un chat: viaja como su enlace de siempre y se pinta como tarjeta. */
sealed interface ChatLink {
    data class Line(val schoolId: String, val lineId: String) : ChatLink
    data class School(val schoolId: String) : ChatLink
    data class Meetup(val id: String) : ChatLink
    data class Board(val board: String, val name: String, val grade: String?, val angle: Int? = null) : ChatLink

    fun url(base: String): String = base.trimEnd('/') + when (this) {
        is Line -> "/s/v/${schoolId.encodeURLPathPart()}/${lineId.encodeURLPathPart()}"
        is School -> "/s/e/${schoolId.encodeURLPathPart()}"
        is Meetup -> "/s/q/${id.encodeURLPathPart()}"
        is Board -> "/s/b?board=${board.encodeURLParameter()}&name=${name.encodeURLParameter()}" + 
            grade?.let { "&grade=${it.encodeURLParameter()}" }.orEmpty() + angle?.let { "&angle=$it" }.orEmpty()
    }
}

/** Un mensaje ya separado: lo que se lee y, si lleva algo de la app, qué es. */
data class ChatContent(val text: String, val link: ChatLink?)

/**
 * Mandar cosas en un chat sin cambiar los mensajes: van con un pie («First time · 7A+ · Zarzalejo») y su enlace debajo. Una
 * versión vieja enseña las dos cosas y se puede tocar; la nueva quita el pie, porque la tarjeta ya lo dice.
 */
object ChatLinks {
    /** Carácter invisible: marca que el texto lo puso la app y no una persona. */
    private const val AUTO = '\u2063'
    private val LINK = Regex("""https?://([^\s/]+)(/s/[vebq][/?][^\s]+)""")

    fun compose(caption: String, link: ChatLink, base: String): String = "$AUTO${caption.replace('\n', ' ')}\n${link.url(base)}"

    fun parse(raw: String): ChatContent {
        val at = find(raw) ?: return ChatContent(clean(raw), null)
        val link = linkOf(raw.substring(at)) ?: return ChatContent(clean(raw), null)
        val rest = if (raw.startsWith(AUTO)) "" else clean(raw.removeRange(at))
        return ChatContent(rest, link)
    }

    /** En una línea, para la lista de chats y para citar: el pie, sin el enlace. */
    fun preview(raw: String): String {
        val at = find(raw) ?: return clean(raw)
        return clean(raw.removeRange(at)).ifEmpty { raw.substring(at) }
    }

    /** El pie que puso la app con lo que se mandó («La Pedriza»); null si el enlace lo escribió una persona: su texto ya se lee. */
    fun caption(raw: String): String? = if (raw.startsWith(AUTO)) preview(raw) else null

    /** Lo que se copia al portapapeles: el mensaje tal cual, sin la marca invisible. */
    fun copyable(raw: String): String = clean(raw)

    /** Dónde está el primer enlace de Cumbre, sin la puntuación que lleve pegada detrás. */
    private fun find(raw: String): IntRange? {
        val match = LINK.findAll(raw).firstOrNull { isOurs(it.groupValues[1]) } ?: return null
        return match.range.first until match.range.first + match.value.trimEnd('.', ',', ';', ')', '»').length
    }

    private fun clean(text: String) = text.replace(AUTO.toString(), "").trim()

    /** Solo los servidores de Cumbre: un `/s/v/` de otra web es un enlace cualquiera. */
    private fun isOurs(host: String): Boolean {
        val h = host.lowercase()
        return h == "climbingteams.com" || h.endsWith(".climbingteams.com") || (h.startsWith("meteomontanaapi") && h.endsWith(".up.railway.app"))
    }

    private fun linkOf(raw: String): ChatLink? {
        val url = try { Url(raw) } catch (_: Exception) { return null }
        val parts = url.rawSegments.filter { it.isNotEmpty() }.map { it.decodeURLPart() }
        fun part(i: Int) = parts.getOrNull(i)?.takeIf { it.isNotBlank() }
        return when (parts.getOrNull(1)) {
            "v" -> part(2)?.let { school -> part(3)?.let { ChatLink.Line(school, it) } }
            "e" -> part(2)?.let { ChatLink.School(it) }
            "q" -> part(2)?.let { ChatLink.Meetup(it) }
            "b" -> url.parameters["board"]?.takeIf { it.isNotBlank() }?.let { board ->
                url.parameters["name"]?.takeIf { it.isNotBlank() }?.let { 
                    ChatLink.Board(board, it, url.parameters["grade"]?.takeIf(String::isNotBlank), url.parameters["angle"]?.toIntOrNull())
                }
            }
            else -> null
        }
    }
}
