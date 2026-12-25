package com.meteomontana.android.ui.screens.detail

/** Lo que se dejó a medias y se pide seguir: una piedra nueva, por su borrador, o los cambios de una que ya existe, por la piedra. */
data class DraftRef(val id: String, val edit: Boolean) {
    val route: String get() = (if (edit) EDIT else NEW) + id

    companion object {
        private const val NEW = "new:"
        private const val EDIT = "edit:"

        fun of(route: String?): DraftRef? = when {
            route == null -> null
            route.startsWith(NEW) -> DraftRef(route.removePrefix(NEW), edit = false)
            route.startsWith(EDIT) -> DraftRef(route.removePrefix(EDIT), edit = true)
            else -> null
        }?.takeIf { it.id.isNotBlank() }
    }
}
