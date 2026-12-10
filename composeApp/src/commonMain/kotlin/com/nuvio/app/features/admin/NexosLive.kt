package com.nuvio.app.features.admin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Liga o botão "Ao vivo" da tela inicial à navegação (definido em MainTabsDestination). */
object NexosLive {
    var open: (() -> Unit)? = null
    /** true enquanto o player toca um canal ao vivo (sem avançar/voltar). */
    var playing by androidx.compose.runtime.mutableStateOf(false)
}
