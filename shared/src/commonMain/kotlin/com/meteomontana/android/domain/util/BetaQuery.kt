package com.meteomontana.android.domain.util

/** Qué se le pide al servidor (`beta=`) según la altura elegida y si se quieren solo las que tienen vídeo: son dos filtros aparte. */
object BetaQuery {
    /**
     * [height] = "TALL", "SHORT" o null (da igual). Con vídeo y sin altura salen las de cualquiera; con las dos cosas, las que
     * tienen vídeo de alguien de esa altura. [sendsOnly] solo cuenta con altura y sin vídeo.
     */
    fun code(height: String?, withVideo: Boolean, sendsOnly: Boolean): String? = when {
        height == null -> if (withVideo) "ANY" else null
        withVideo -> "${height}_VIDEO"
        sendsOnly -> "${height}_SENDS"
        else -> height
    }
}
