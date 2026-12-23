package com.meteomontana.android.ui.components

import androidx.annotation.DrawableRes
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.GymKind

/** El icono de cada tipo de rocódromo, el mismo en la lista y en el mapa. */
@DrawableRes
internal fun gymGlyph(kind: GymKind): Int = when (kind) {
    GymKind.COMMERCIAL -> R.drawable.ic_gym
    GymKind.MUNICIPAL -> R.drawable.ic_municipal
    GymKind.FREE -> R.drawable.ic_free_wall
}
