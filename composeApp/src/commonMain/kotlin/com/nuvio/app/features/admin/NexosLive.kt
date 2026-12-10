package com.nuvio.app.features.admin

import androidx.compose.runtime.mutableStateOf

/** Liga o botão "Ao vivo" da tela inicial à navegação (definido em MainTabsDestination). */
object NexosLive {
    var open: (() -> Unit)? = null
    private val playingState = mutableStateOf(false)
    /** true enquanto o player toca um canal ao vivo (sem avançar/voltar). */
    var playing: Boolean
        get() = playingState.value
        set(value) { playingState.value = value }
}
