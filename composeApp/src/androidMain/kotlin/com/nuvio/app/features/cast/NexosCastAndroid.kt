package com.nuvio.app.features.cast

import android.content.Context
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Backend do Google Cast / Chromecast (receptor padrão de mídia). */
class NexosCastAndroid(context: Context) : NexosCastBackend {
    private val app = context.applicationContext
    private val _state = MutableStateFlow(CastUiState())
    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val state: StateFlow<CastUiState> = _state.asStateFlow()
    override val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()

    private val castContext: CastContext? = runCatching { CastContext.getSharedInstance(app) }.getOrNull()
    override val available: Boolean get() = castContext != null

    private val router: MediaRouter? = runCatching { MediaRouter.getInstance(app) }.getOrNull()
    private val selector: MediaRouteSelector? = castContext?.mergedSelector
    private var scanning = false

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(r: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        override fun onRouteRemoved(r: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        override fun onRouteChanged(r: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
    }

    private fun refresh() {
        val sel = selector ?: return
        val rt = router ?: return
        _devices.value = rt.routes
            .filter { !it.isDefault && it.matchesSelector(sel) }
            .map { CastDevice(it.id, it.name) }
    }

    override fun startDiscovery() {
        val sel = selector ?: return
        val rt = router ?: return
        if (scanning) return
        scanning = true
        rt.addCallback(sel, routeCallback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        refresh()
    }

    override fun stopDiscovery() {
        val rt = router ?: return
        if (!scanning) return
        scanning = false
        runCatching { rt.removeCallback(routeCallback) }
    }

    override fun connect(deviceId: String) {
        val route = router?.routes?.firstOrNull { it.id == deviceId } ?: return
        _state.value = _state.value.copy(loading = true, error = null)
        route.select()
    }

    private val client: RemoteMediaClient?
        get() = castContext?.sessionManager?.currentCastSession?.remoteMediaClient

    private val clientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = pushStatus()
        override fun onMetadataUpdated() = pushStatus()
    }

    private val progressListener = RemoteMediaClient.ProgressListener { progress, duration ->
        _state.value = _state.value.copy(positionMs = progress, durationMs = duration.coerceAtLeast(0))
    }

    private fun pushStatus() {
        val c = client ?: return
        _state.value = _state.value.copy(
            playing = c.isPlaying,
            positionMs = c.approximateStreamPosition,
            durationMs = c.streamDuration.coerceAtLeast(0),
            loading = c.isBuffering || c.isLoadingNextItem,
        )
    }

    private fun attach(session: CastSession) {
        _state.value = CastUiState(connectedName = session.castDevice?.friendlyName ?: "TV")
        session.remoteMediaClient?.let {
            it.registerCallback(clientCallback)
            it.addProgressListener(progressListener, 1000)
        }
    }

    private fun detach(session: CastSession?) {
        session?.remoteMediaClient?.let {
            runCatching {
                it.unregisterCallback(clientCallback)
                it.removeProgressListener(progressListener)
            }
        }
        // Mantém a última posição para o celular continuar de onde a TV parou.
        _state.value = CastUiState(positionMs = _state.value.positionMs)
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = attach(session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = attach(session)
        override fun onSessionEnded(session: CastSession, error: Int) = detach(session)
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _state.value = CastUiState(error = "Não foi possível conectar à TV.")
        }
        override fun onSessionResumeFailed(session: CastSession, error: Int) = detach(session)
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionEnding(session: CastSession) = Unit
    }

    init {
        castContext?.sessionManager?.addSessionManagerListener(sessionListener, CastSession::class.java)
        // Se o app reabrir com uma sessão ainda ativa.
        castContext?.sessionManager?.currentCastSession?.let { attach(it) }
    }

    private fun mimeFor(url: String): String {
        val u = url.substringBefore('?').lowercase()
        return when {
            u.endsWith(".m3u8") || url.contains("m3u8", true) -> "application/x-mpegURL"
            u.endsWith(".mpd") -> "application/dash+xml"
            u.endsWith(".mkv") -> "video/x-matroska"
            u.endsWith(".webm") -> "video/webm"
            else -> "video/mp4"
        }
    }

    override fun load(url: String, title: String, poster: String?, positionMs: Long) {
        val c = client ?: return
        val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, title)
            if (!poster.isNullOrBlank()) addImage(WebImage(Uri.parse(poster)))
        }
        val info = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mimeFor(url))
            .setMetadata(meta)
            .build()
        _state.value = _state.value.copy(loading = true, error = null)
        c.load(
            MediaLoadRequestData.Builder()
                .setMediaInfo(info)
                .setAutoplay(true)
                .setCurrentTime(positionMs)
                .build(),
        ).setResultCallback { result ->
            if (!result.status.isSuccess) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = "A TV não conseguiu tocar esta fonte. Tente outra fonte ou formato.",
                )
            }
        }
    }

    override fun play() { client?.play() }
    override fun pause() { client?.pause() }
    override fun seekTo(positionMs: Long) {
        client?.seek(MediaSeekOptions.Builder().setPosition(positionMs.coerceAtLeast(0)).build())
    }
    override fun disconnect() {
        castContext?.sessionManager?.endCurrentSession(true)
    }
}
