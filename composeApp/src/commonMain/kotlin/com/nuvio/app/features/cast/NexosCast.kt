package com.nuvio.app.features.cast

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastDevice(val id: String, val name: String)

data class CastUiState(
    val connectedName: String? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val loading: Boolean = false,
    val error: String? = null,
)

/** Implementada pela plataforma (Android: Google Cast). */
interface NexosCastBackend {
    val state: StateFlow<CastUiState>
    val devices: StateFlow<List<CastDevice>>
    val available: Boolean
    fun startDiscovery()
    fun stopDiscovery()
    fun connect(deviceId: String)
    fun load(url: String, title: String, poster: String?, positionMs: Long)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun disconnect()
}

object NexosCast {
    var backend: NexosCastBackend? = null
    private val idleState = MutableStateFlow(CastUiState()).asStateFlow()
    private val idleDevices = MutableStateFlow<List<CastDevice>>(emptyList()).asStateFlow()
    val state: StateFlow<CastUiState> get() = backend?.state ?: idleState
    val devices: StateFlow<List<CastDevice>> get() = backend?.devices ?: idleDevices
}
