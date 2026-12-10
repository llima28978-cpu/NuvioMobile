package com.nuvio.app.features.cast

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

private val CBg = Color(0xFF070B18)
private val CCard = Color(0xFF16204A)
private val CBlue = Color(0xFF2F6BFF)
private val CRed = Color(0xFFE5213B)
private val CGradient = Brush.horizontalGradient(listOf(CRed, Color(0xFF7A3FD0), CBlue))

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    fun two(v: Long) = v.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(sec)}" else "${two(m)}:${two(sec)}"
}

/**
 * Camada de transmissão para o player: escolhe o dispositivo, envia o vídeo atual para a TV,
 * mostra o controle remoto e devolve a reprodução ao celular ao desconectar.
 */
@Composable
fun NexosCastHost(
    showPicker: Boolean,
    onDismissPicker: () -> Unit,
    sourceUrl: String,
    title: String,
    poster: String?,
    sourceNeedsHeaders: Boolean,
    currentPositionMs: () -> Long,
    onPauseLocal: () -> Unit,
    onResumeLocal: (positionMs: Long) -> Unit,
    onBack: () -> Unit,
) {
    val backend = NexosCast.backend ?: return
    val state by backend.state.collectAsState()
    val devices by backend.devices.collectAsState()
    val connected = state.connectedName != null

    DisposableEffect(showPicker) {
        if (showPicker) backend.startDiscovery()
        onDispose { if (showPicker) backend.stopDiscovery() }
    }

    var loadedUrl by remember { mutableStateOf<String?>(null) }
    var lastCastPos by remember { mutableStateOf(0L) }
    var wasConnected by remember { mutableStateOf(false) }
    if (connected) lastCastPos = state.positionMs

    LaunchedEffect(connected, sourceUrl) {
        if (connected) {
            val start = if (loadedUrl == null) currentPositionMs() else 0L
            onPauseLocal()
            backend.load(sourceUrl, title, poster, start)
            loadedUrl = sourceUrl
            wasConnected = true
        } else if (wasConnected) {
            wasConnected = false
            loadedUrl = null
            onResumeLocal(lastCastPos)
        }
    }

    if (showPicker && !connected) {
        Dialog(onDismissRequest = onDismissPicker) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CCard).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Transmitir para a TV", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (!backend.available) {
                    Text(
                        "O Google Cast não está disponível neste aparelho (precisa dos Serviços do Google Play).",
                        color = Color.White.copy(alpha = 0.7f),
                    )
                } else if (devices.isEmpty()) {
                    Text(
                        "Procurando dispositivos na sua rede Wi-Fi… Deixe o celular e a TV na mesma rede.",
                        color = Color.White.copy(alpha = 0.7f),
                    )
                } else {
                    devices.forEach { d ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(CBg)
                                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
                                .clickable {
                                    backend.connect(d.id)
                                    onDismissPicker()
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.Cast, null, tint = Color.White)
                            Text(d.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Text(
                    "Fechar", color = CBlue, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onDismissPicker() }.padding(8.dp),
                )
            }
        }
    }

    if (connected) {
        Box(
            modifier = Modifier.fillMaxSize().background(CBg).clickable(enabled = false) {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)
                    .clip(CircleShape).clickable { onBack() }.padding(10.dp),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(CGradient), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Cast, null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Text("Transmitindo para", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                Text(state.connectedName.orEmpty(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(title, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 2)
                if (state.loading) Text("Carregando na TV…", color = Color.White.copy(alpha = 0.6f))
                state.error?.let { Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp) }
                if (sourceNeedsHeaders) {
                    Text(
                        "Esta fonte exige cabeçalhos especiais; pode não tocar na TV. Se falhar, tente outra fonte.",
                        color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp,
                    )
                }
                var dragging by remember { mutableStateOf(false) }
                var dragValue by remember { mutableStateOf(0f) }
                val duration = state.durationMs.coerceAtLeast(1L)
                val shown = if (dragging) dragValue else state.positionMs.toFloat().coerceIn(0f, duration.toFloat())
                Slider(
                    value = shown,
                    onValueChange = { dragging = true; dragValue = it },
                    onValueChangeFinished = { backend.seekTo(dragValue.toLong()); dragging = false },
                    valueRange = 0f..duration.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = CBlue),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmt(shown.toLong()), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Text(fmt(state.durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Replay10, "Voltar 10s", tint = Color.White,
                        modifier = Modifier.size(42.dp).clip(CircleShape).clickable { backend.seekTo((state.positionMs - 10_000).coerceAtLeast(0)) },
                    )
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(CGradient)
                            .clickable { if (state.playing) backend.pause() else backend.play() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(38.dp))
                    }
                    Icon(
                        Icons.Rounded.Forward10, "Avançar 10s", tint = Color.White,
                        modifier = Modifier.size(42.dp).clip(CircleShape).clickable { backend.seekTo(state.positionMs + 10_000) },
                    )
                }
                Text(
                    "Desconectar", color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(CRed)
                        .clickable { backend.disconnect() }
                        .padding(horizontal = 26.dp, vertical = 11.dp),
                )
            }
        }
    }
}
