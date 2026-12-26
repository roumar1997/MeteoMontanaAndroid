package com.meteomontana.android.domain.usecase.contributions

/** Cuánto cabe en cada texto de una propuesta. Son los topes del servidor: lo que pase de ahí lo rechaza o lo corta sin decirlo. */
object ProposalTextLimits {
    const val NAME = 120
    const val NOTES = 1000
    const val LINE_DESCRIPTION = 500

    fun name(text: String): String = text.cut(NAME)
    fun notes(text: String): String = text.cut(NOTES)
    fun lineDescription(text: String): String = text.cut(LINE_DESCRIPTION)

    /** Sin partir por la mitad un emoji, que ocupa dos. */
    private fun String.cut(max: Int): String = if (length <= max) this else take(max).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }
}
