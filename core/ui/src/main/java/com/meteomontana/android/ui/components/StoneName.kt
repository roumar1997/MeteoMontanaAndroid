package com.meteomontana.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.core.ui.R

/** Muchas piedras se llaman solo «6»: suelto no se entiende. */
@Composable
fun stoneName(name: String): String = if (name.trim().toIntOrNull() != null) stringResource(R.string.fl_stone_n, name.trim()) else name
