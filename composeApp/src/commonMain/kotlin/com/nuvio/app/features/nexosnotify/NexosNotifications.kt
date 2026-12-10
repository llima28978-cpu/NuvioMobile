package com.nuvio.app.features.nexosnotify

import com.nuvio.app.core.prefs.NexosPrefs
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.updater.AppUpdaterRepository
import com.nuvio.app.features.updater.UpdateChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

object NexosNotifyType {
    const val EPISODE = "episode"
    const val SEASON = "season"
    const val FAVORITE = "favorite"
    const val ADDON = "addon"
    const val APP = "app"
}

@Serializable
data class NexosNotification(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val timeMs: Long,
    val read: Boolean = false,
    val contentType: String? = null,
    val contentId: String? = null,
)

private fun nowMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

/** Central de notificações do NEXOS: histórico, lida/excluir e ativar/desativar por tipo. */
object NexosNotificationCenter {
    private const val HISTORY_KEY = "nx_notif_history"
    private const val MAX_ITEMS = 200
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val serializer = ListSerializer(NexosNotification.serializer())

    private val _items = MutableStateFlow<List<NexosNotification>>(emptyList())
    val items: StateFlow<List<NexosNotification>> = _items.asStateFlow()

    /** Definido pela plataforma: mostra a notificação no sistema (barra de notificações). */
    var systemNotifier: ((NexosNotification) -> Unit)? = null

    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val raw = NexosPrefs.get(HISTORY_KEY) ?: return
        _items.value = runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    /** Recarrega do disco (o serviço em segundo plano pode ter adicionado itens). */
    fun reload() {
        loaded = false
        ensureLoaded()
    }

    private fun persist() {
        NexosPrefs.put(HISTORY_KEY, json.encodeToString(serializer, _items.value))
    }

    fun isEnabled(type: String): Boolean = NexosPrefs.get("nx_notif_on_$type") != "0"

    fun setEnabled(type: String, enabled: Boolean) {
        NexosPrefs.put("nx_notif_on_$type", if (enabled) "1" else "0")
    }

    fun add(
        type: String,
        key: String,
        title: String,
        body: String,
        contentType: String? = null,
        contentId: String? = null,
    ) {
        ensureLoaded()
        if (!isEnabled("all") || !isEnabled(type)) return
        val id = "$type:$key"
        if (_items.value.any { it.id == id }) return
        val item = NexosNotification(
            id = id,
            type = type,
            title = title,
            body = body,
            timeMs = nowMs(),
            contentType = contentType,
            contentId = contentId,
        )
        _items.value = (listOf(item) + _items.value).take(MAX_ITEMS)
        persist()
        runCatching { systemNotifier?.invoke(item) }
    }

    fun markRead(id: String) {
        ensureLoaded()
        _items.value = _items.value.map { if (it.id == id) it.copy(read = true) else it }
        persist()
    }

    fun markAllRead() {
        ensureLoaded()
        _items.value = _items.value.map { it.copy(read = true) }
        persist()
    }

    fun delete(id: String) {
        ensureLoaded()
        _items.value = _items.value.filterNot { it.id == id }
        persist()
    }

    fun clearAll() {
        ensureLoaded()
        _items.value = emptyList()
        persist()
    }
}

/** Verificações que geram notificações (app aberto e também em segundo plano). */
object NexosNotificationChecks {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mapSer = MapSerializer(String.serializer(), String.serializer())
    private var lastRunMs = 0L

    private fun loadMap(key: String): MutableMap<String, String> =
        NexosPrefs.get(key)?.let { runCatching { json.decodeFromString(mapSer, it) }.getOrNull() }
            ?.toMutableMap() ?: mutableMapOf()

    private fun saveMap(key: String, map: Map<String, String>) =
        NexosPrefs.put(key, json.encodeToString(mapSer, map))

    suspend fun runAll(minIntervalMs: Long = 20 * 60_000L) {
        if (!NexosNotificationCenter.isEnabled("all")) return
        val now = nowMs()
        if (now - lastRunMs < minIntervalMs) return
        lastRunMs = now
        NexosNotificationCenter.ensureLoaded()
//         runCatching { checkApp() }.onFailure { if (it is CancellationException) throw it }
        runCatching { checkAddons() }.onFailure { if (it is CancellationException) throw it }
        runCatching { checkFavorites() }.onFailure { if (it is CancellationException) throw it }
    }

    private suspend fun checkApp() {
        if (!NexosNotificationCenter.isEnabled(NexosNotifyType.APP)) return
        val update = AppUpdaterRepository.getLatestChannelUpdate(UpdateChannel.STABLE).getOrNull() ?: return
        val last = NexosPrefs.get("nx_app_tag")
        NexosPrefs.put("nx_app_tag", update.tag)
        if (last != null && last != update.tag) {
            NexosNotificationCenter.add(
                type = NexosNotifyType.APP,
                key = update.tag,
                title = "Nova versão do NEXOS STREM",
                body = "A versão ${update.tag} já está disponível para baixar.",
            )
        }
    }

    private fun checkAddons() {
        if (!NexosNotificationCenter.isEnabled(NexosNotifyType.ADDON)) return
        val addons = AddonRepository.uiState.value.addons.filter { it.manifest != null }
        if (addons.isEmpty()) return
        val known = loadMap("nx_addon_versions")
        val first = known.isEmpty()
        for (addon in addons) {
            val manifest = addon.manifest ?: continue
            val old = known[addon.manifestUrl]
            if (!first && old != null && old != manifest.version) {
                NexosNotificationCenter.add(
                    type = NexosNotifyType.ADDON,
                    key = "${addon.manifestUrl}:${manifest.version}",
                    title = "Addon atualizado",
                    body = "${addon.displayTitle} agora está na versão ${manifest.version}.",
                )
            }
            known[addon.manifestUrl] = manifest.version
        }
        saveMap("nx_addon_versions", known)
    }

    private suspend fun checkFavorites() {
        val items = LibraryRepository.uiState.value.items.take(40)
        if (items.isEmpty()) return
        val snaps = loadMap("nx_fav_snap")
        for (item in items) {
            val meta = MetaDetailsRepository.fetch(item.type, item.id, cacheResult = false) ?: continue
            val eps = meta.videos.filter { (it.season ?: 0) > 0 && it.episode != null }
            val maxSeason = eps.maxOfOrNull { it.season ?: 0 } ?: 0
            val count = eps.size
            val status = meta.status.orEmpty()
            val snap = "$maxSeason|$count|$status"
            val old = snaps[item.id]
            snaps[item.id] = snap
            if (old != null && old != snap) {
                val parts = old.split("|")
                val oldSeason = parts.getOrNull(0)?.toIntOrNull() ?: 0
                val oldCount = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val oldStatus = parts.getOrNull(2).orEmpty()
                val last = eps.maxWithOrNull(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }))
                when {
                    maxSeason > oldSeason ->
                        NexosNotificationCenter.add(
                            type = NexosNotifyType.SEASON,
                            key = "${item.id}:s$maxSeason",
                            title = "Nova temporada",
                            body = "${meta.name} ganhou a temporada $maxSeason.",
                            contentType = item.type,
                            contentId = item.id,
                        )
                    count > oldCount && last != null ->
                        NexosNotificationCenter.add(
                            type = NexosNotifyType.EPISODE,
                            key = "${item.id}:s${last.season}e${last.episode}",
                            title = "Novo episódio",
                            body = "${meta.name}: T${last.season} E${last.episode} já saiu.",
                            contentType = item.type,
                            contentId = item.id,
                        )
                    status != oldStatus && status.isNotBlank() ->
                        NexosNotificationCenter.add(
                            type = NexosNotifyType.FAVORITE,
                            key = "${item.id}:$status",
                            title = "Atualização nos favoritos",
                            body = "${meta.name}: situação agora é \"$status\".",
                            contentType = item.type,
                            contentId = item.id,
                        )
                }
            }
            delay(150)
        }
        saveMap("nx_fav_snap", snaps)
    }
}
