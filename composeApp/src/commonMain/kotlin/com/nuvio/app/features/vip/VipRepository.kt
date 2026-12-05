package com.nuvio.app.features.vip

import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import com.nuvio.app.features.membership.CosmeticEntitlement
import com.nuvio.app.features.membership.CosmeticEntitlements
import com.nuvio.app.features.membership.MemberAssetStorage
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class StoredVip(val deviceId: String, val code: String = "", val expiresAtMs: Long = 0L)

/** VIP proprio do NEXOS STREM, independente da assinatura de apoiador do Nuvio. */
object VipRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val json = Json { ignoreUnknownKeys = true }
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()
    private var started = false

    fun ensureStarted() {
        if (started) return
        started = true
        val stored = load()
        _active.value = stored.expiresAtMs > now()
        if (stored.code.isNotBlank() && VipConfig.isConfigured) {
            // Reconfere no servidor para respeitar cancelamentos. Sem internet, mantem o salvo.
            scope.launch { verify(stored.code) }
        }
    }

    /** true = ativado, false = codigo invalido, null = sem conexao ou sem configuracao. */
    suspend fun activate(code: String): Boolean? {
        ensureStarted()
        if (!VipConfig.isConfigured) return null
        return verify(code.trim().uppercase())
    }

    private suspend fun verify(code: String): Boolean? = try {
        val stored = load()
        val response = httpPostJsonWithHeaders(
            url = VipConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/rpc/activate_vip",
            body = buildJsonObject {
                put("p_code", code)
                put("p_device", stored.deviceId)
            }.toString(),
            headers = mapOf(
                "apikey" to VipConfig.SUPABASE_ANON_KEY,
                "Authorization" to "Bearer ${VipConfig.SUPABASE_ANON_KEY}",
            ),
        ).trim()
        val expiresAtMs = response.toLongOrNull()
        when {
            expiresAtMs != null -> {
                save(stored.copy(code = code, expiresAtMs = expiresAtMs))
                _active.value = expiresAtMs > now()
                true
            }
            response == "null" -> {
                // Um codigo errado digitado agora nao apaga um VIP ja ativo.
                if (code == stored.code) {
                    save(stored.copy(code = "", expiresAtMs = 0L))
                    _active.value = false
                }
                false
            }
            else -> null
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        null
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun load(): StoredVip =
        MemberAssetStorage.loadVipPayload()
            ?.let { runCatching { json.decodeFromString<StoredVip>(it) }.getOrNull() }
            ?: StoredVip(deviceId = Uuid.random().toString()).also(::save)

    private fun save(vip: StoredVip) = MemberAssetStorage.saveVipPayload(json.encodeToString(vip))

    private fun now() = EpisodeReleaseDatePlatform.nowEpochMs()
}

private val vipThemeEntitlements = setOf(
    CosmeticEntitlement.GOLD_THEME,
    CosmeticEntitlement.JADE_THEME,
    CosmeticEntitlement.ROSE_GOLD_THEME,
    CosmeticEntitlement.ARCTIC_BLUE_THEME,
    CosmeticEntitlement.GRAPHITE_THEME,
)

/** O VIP libera apenas temas; itens guardados no servidor do Nuvio nao entram. */
internal fun CosmeticEntitlements.withVip(vip: Boolean): CosmeticEntitlements =
    if (!vip) {
        this
    } else {
        CosmeticEntitlements(
            CosmeticEntitlement.entries.filter { includes(it) || it in vipThemeEntitlements }.toSet(),
        )
    }
