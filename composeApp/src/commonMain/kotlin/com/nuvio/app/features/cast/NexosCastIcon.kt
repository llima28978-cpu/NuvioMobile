package com.nuvio.app.features.cast

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Ícone de transmissão para a TV (tela com ondas), desenhado em traço. */
val NexosCastIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "NexosCast",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(4f, 8f)
            verticalLineTo(6.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 5f)
            horizontalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 20f, 6.5f)
            verticalLineTo(17.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 19f)
            horizontalLineTo(14f)
            moveTo(4f, 16.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 19f)
            moveTo(4f, 13.5f)
            arcTo(5.5f, 5.5f, 0f, false, true, 9.5f, 19f)
            moveTo(4f, 10.5f)
            arcTo(8.5f, 8.5f, 0f, false, true, 12.5f, 19f)
        }
    }.build()
}
