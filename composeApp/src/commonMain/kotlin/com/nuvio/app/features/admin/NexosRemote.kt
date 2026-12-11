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

    /** Instala os addons recomendados pelo admin que este aparelho ainda não recebeu (uma vez cada). */
    suspend fun applyDefaultAddons() {
        val raw = runCatching { config("default_addons") }.getOrNull() ?: return
        val urls = raw.lines().map { it.trim() }.filter { it.startsWith("http") }
        if (urls.isEmpty()) return
        val offered = NexosPrefs.get("offered_default_addons").orEmpty().split("\n").toMutableSet()
        for (url in urls) {
            if (url in offered) continue
            val result = runCatching { AddonRepository.addAddon(url) }.getOrNull()
            val alreadyThere = AddonRepository.uiState.value.addons.any { it.manifestUrl.contains(url.removeSuffix("/manifest.json")) }
            // Só marca como entregue se instalou (ou já estava instalado); se falhou, tenta de novo na próxima abertura.
            if (result is com.nuvio.app.features.addons.AddAddonResult.Success || alreadyThere) {
                offered += url
                NexosPrefs.put("offered_default_addons", offered.joinToString("\n"))
            }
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
    LaunchedEffect(Unit) {
        delay(9000)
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
