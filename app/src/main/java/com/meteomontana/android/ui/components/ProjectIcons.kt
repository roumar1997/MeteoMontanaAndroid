package com.meteomontana.android.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * «Proyecto»: una P en un círculo, hueca o rellena. La bandera se queda solo para denunciar. En iOS es `p.circle` y
 * `p.circle.fill`, que tienen esta misma forma.
 */
object ProjectIcons {
    private const val LETTER = "M8.7 7h4.1a3.2 3.2 0 0 1 0 6.4h-2.1V17h-2ZM10.7 8.8v2.8h1.9a1.4 1.4 0 0 0 0-2.8Z"
    private const val DISC = "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20Z"
    private const val RING = "M12 3.8a8.2 8.2 0 1 1 0 16.4a8.2 8.2 0 1 1 0-16.4Z"

    val Outlined: ImageVector = icon("ProjectOutlined", DISC + RING, LETTER)
    val Filled: ImageVector = icon("ProjectFilled", DISC + LETTER)

    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { addPath(addPathNodes(it), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)) }
        }.build()
}
