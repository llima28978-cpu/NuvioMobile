package com.nuvio.app.features.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.core.prefs.NexosPrefs
import com.nuvio.app.features.addons.AddonRepository
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
internal data class AnnouncementRow(val id: String, val message: String, val active: Boolean = true)

@Serializable
private data class ConfigRow(val key: String, val value: String)

internal object NexosRemote {
    suspend fun latestAnnouncement(): AnnouncementRow? =
        SupabaseProvider.client.postgrest.from("announcements").select {
            filter { eq("active", true) }
            order("created_at", Order.DESCENDING)
            limit(1)
        }.decodeList<AnnouncementRow>().firstOrNull()

    suspend fun config(key: String): String? =
        SupabaseProvider.client.postgrest.from("app_config").select {
            filter { eq("key", key) }
        }.decodeList<ConfigRow>().firstOrNull()?.value

    /** Garante que a conta/perfil atual tem os addons padrão do admin (instala os que faltam). */
    suspend fun applyDefaultAddons() {
        val raw = runCatching { config("default_addons") }.getOrNull() ?: return
        val urls = raw.lines().map { it.trim() }.filter { it.startsWith("http") }
        if (urls.isEmpty()) return
        fun norm(u: String) = u.trim().lowercase().removeSuffix("/").removeSuffix("/manifest.json")
        for (url in urls) {
            val installed = AddonRepository.uiState.value.addons.any { norm(it.manifestUrl) == norm(url) }
            if (installed) continue
            runCatching { AddonRepository.addAddon(url) }
        }
    }
}

/** Faixa de aviso do admin no topo do app. Toque para dispensar. */
@Composable
fun NexosAnnouncementBanner(modifier: Modifier = Modifier) {
    var ann by remember { mutableStateOf<AnnouncementRow?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(2500)
        val a = runCatching { NexosRemote.latestAnnouncement() }.getOrNull() ?: return@LaunchedEffect
        if (NexosPrefs.get("dismissed_announcement") != a.id) ann = a
    }
    val activeProfileKey = com.nuvio.app.features.profiles.ProfileRepository.state
        .collectAsState().value.activeProfile?.profileIndex
    LaunchedEffect(activeProfileKey) {
        delay(9000)
        runCatching { NexosRemote.applyDefaultAddons() }
        // Segunda passada: caso a lista de addons da conta tenha chegado do servidor depois.
        delay(20000)
        runCatching { NexosRemote.applyDefaultAddons() }
    }
    val a = ann
    if (a != null && !dismissed) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xE61A2A5E))
                .clickable {
                    dismissed = true
                    NexosPrefs.put("dismissed_announcement", a.id)
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(a.message, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("  ✕", color = Color(0xFFB8C2E8), fontSize = 13.sp)
        }
    }
}
