package com.nuvio.app

import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

object NexosIntroState {
    @Volatile var ready: Boolean = false
}

/**
 * Tela de abertura estilo Netflix: toca o vídeo uma vez ao abrir o app (o app carrega por baixo).
 * Toque na tela para pular.
 */
@Composable
fun NexosIntroOverlay(content: @Composable (onAppReady: (Boolean) -> Unit) -> Unit) {
    var finished by rememberSaveable { mutableStateOf(false) }
    var appReady by remember { mutableStateOf(false) }
    var gaveUp by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(finished) {
        if (finished) {
            kotlinx.coroutines.delay(5000)
            gaveUp = true
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        content { appReady = it }
        com.nuvio.app.features.admin.NexosAnnouncementBanner(
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).statusBarsPadding(),
        )
        // Depois do vídeo, mantém tela preta até o app estar pronto (esconde qualquer flash azul/vermelho).
        AnimatedVisibility(
            visible = finished && !appReady && !gaveUp,
            enter = androidx.compose.animation.EnterTransition.None,
            exit = fadeOut(androidx.compose.animation.core.tween(400)),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        }
        AnimatedVisibility(visible = !finished, exit = fadeOut(androidx.compose.animation.core.tween(500))) {
            val context = LocalContext.current
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { finished = true },
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse("android.resource://${ctx.packageName}/${R.raw.nexos_abertura}"))
                            setOnPreparedListener { mp ->
                                mp.isLooping = false
                                mp.setVolume(0f, 0f)
                                start()
                                NexosIntroState.ready = true
                            }
                            setOnCompletionListener { finished = true; NexosIntroState.ready = true }
                            setOnErrorListener { _, _, _ -> finished = true; NexosIntroState.ready = true; true }
                        }
                    },
                    onRelease = { it.stopPlayback() },
                )
            }
        }
    }
}
