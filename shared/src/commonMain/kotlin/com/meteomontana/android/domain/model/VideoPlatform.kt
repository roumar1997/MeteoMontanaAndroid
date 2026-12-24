package com.meteomontana.android.domain.model

/** De dónde es un vídeo, por su dirección. */
enum class VideoPlatform {
    INSTAGRAM, YOUTUBE, OTHER;

    companion object {
        private val LINK = Regex("^https?://[^\\s/]+\\.\\S+$", RegexOption.IGNORE_CASE)

        fun of(url: String): VideoPlatform {
            val host = url.trim().lowercase().substringAfter("://", "").takeWhile { it != '/' && it != '?' && it != '#' && it != ':' }
            return when {
                host.isOf("instagram.com") -> INSTAGRAM
                host == "youtu.be" || host.isOf("youtube.com") -> YOUTUBE
                else -> OTHER
            }
        }

        /** Mismo criterio que el servidor: solo http(s) y con dominio. */
        fun isLink(url: String): Boolean = LINK.matches(url.trim())

        private fun String.isOf(domain: String) = this == domain || endsWith(".$domain")
    }
}
