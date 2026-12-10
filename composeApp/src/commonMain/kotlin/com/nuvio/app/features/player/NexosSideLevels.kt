package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private fun ImageVector.Builder.stroke(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
    path(
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        pathBuilder = block,
    )

private fun ImageVector.Builder.speaker() {
    path(fill = SolidColor(Color.White)) {
        moveTo(4.5f, 9.5f)
        horizontalLineTo(7.5f)
        lineTo(12.5f, 5.5f)
        verticalLineTo(18.5f)
        lineTo(7.5f, 14.5f)
        horizontalLineTo(4.5f)
        close()
    }
}

val NexosVolumeIcon: ImageVector by lazy {
    ImageVector.Builder("NexosVolume", 24.dp, 24.dp, 24f, 24f).apply {
        speaker()
        stroke { moveTo(15.5f, 9.5f); arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 14.5f) }
        stroke { moveTo(17.8f, 7f); arcTo(7f, 7f, 0f, false, true, 17.8f, 17f) }
    }.build()
}

val NexosVolumeMutedIcon: ImageVector by lazy {
    ImageVector.Builder("NexosVolumeMuted", 24.dp, 24.dp, 24f, 24f).apply {
        speaker()
        stroke { moveTo(15.5f, 9.5f); arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 14.5f) }
        stroke { moveTo(4f, 4f); lineTo(20f, 20f) }
    }.build()
}

val NexosBrightnessIcon: ImageVector by lazy {
    ImageVector.Builder("NexosBrightness", 24.dp, 24.dp, 24f, 24f).apply {
        stroke {
            moveTo(16f, 12f)
            arcTo(4f, 4f, 0f, true, true, 8f, 12f)
            arcTo(4f, 4f, 0f, true, true, 16f, 12f)
        }
        stroke { moveTo(12f, 3f); lineTo(12f, 5f) }
        stroke { moveTo(12f, 19f); lineTo(12f, 21f) }
        stroke { moveTo(3f, 12f); lineTo(5f, 12f) }
        stroke { moveTo(19f, 12f); lineTo(21f, 12f) }
        stroke { moveTo(5.6f, 5.6f); lineTo(7f, 7f) }
        stroke { moveTo(17f, 17f); lineTo(18.4f, 18.4f) }
        stroke { moveTo(18.4f, 5.6f); lineTo(17f, 7f) }
        stroke { moveTo(7f, 17f); lineTo(5.6f, 18.4f) }
    }.build()
}

/** Último nível de brilho/volume (0..1), compartilhado entre os gestos e as barras laterais. */
object NexosLevels {
    /** true enquanto as barras fixas estão na tela (evita mostrar duas barras). */
    private val pv = androidx.compose.runtime.mutableStateOf(false)
    var persistentVisible: Boolean
        get() = pv.value
        set(value) { pv.value = value }
    private val b = androidx.compose.runtime.mutableFloatStateOf(-1f)
    private val v = androidx.compose.runtime.mutableFloatStateOf(-1f)
    var brightness: Float
        get() = b.floatValue
        set(value) { b.floatValue = value }
    var volume: Float
        get() = v.floatValue
        set(value) { v.floatValue = value }
}

/** Barras de brilho (esquerda) e volume (direita); só aparecem com os controles visíveis e a tela destravada. */
@Composable
internal fun BoxScope.NexosSideLevels(
    controller: PlayerGestureController,
    onInteraction: () -> Unit = {},
) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        NexosLevels.persistentVisible = true
        onDispose { NexosLevels.persistentVisible = false }
    }
    NexosLevelBar(
        modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp),
        iconFor = { NexosBrightnessIcon },
        read = { controller.currentBrightness() },
        write = { controller.setBrightness(it).also { v -> if (v != null) NexosLevels.brightness = v } },
        shared = { NexosLevels.brightness },
        onInteraction = onInteraction,
    )
    NexosLevelBar(
        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp),
        iconFor = { if (it <= 0.001f) NexosVolumeMutedIcon else NexosVolumeIcon },
        read = { controller.currentVolume()?.fraction },
        write = { controller.setVolume(it)?.fraction?.also { v -> NexosLevels.volume = v } },
        shared = { NexosLevels.volume },
        onInteraction = onInteraction,
    )
}

@Composable
private fun NexosLevelBar(
    modifier: Modifier,
    iconFor: (Float) -> ImageVector,
    read: () -> Float?,
    write: (Float) -> Float?,
    shared: () -> Float,
    onInteraction: () -> Unit,
) {
    var local by remember { mutableFloatStateOf((read() ?: 0.5f).coerceIn(0f, 1f)) }
    val sharedValue = shared()
    val level = if (sharedValue >= 0f) sharedValue else local
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(iconFor(level), contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(150.dp)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val v = (1f - pos.y / size.height).coerceIn(0f, 1f)
                        local = write(v) ?: v
                        onInteraction()
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        local = write(v) ?: v
                        onInteraction()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.3f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level.coerceIn(0f, 1f))
                        .background(Color.White),
                )
            }
        }
    }
}


/** Indicador (ícone + barra) mostrado enquanto o gesto de brilho/volume está ativo. */
@Composable
internal fun NexosGestureLevel(isBrightness: Boolean, level: Float, muted: Boolean, modifier: Modifier = Modifier) {
    if (NexosLevels.persistentVisible) return
    val lv = level.coerceIn(0f, 1f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (isBrightness) NexosBrightnessIcon else if (muted || lv <= 0.001f) NexosVolumeMutedIcon else NexosVolumeIcon,
            contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp),
        )
        Box(
            Modifier.width(6.dp).height(150.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.3f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(lv).background(Color.White))
        }
    }
}
