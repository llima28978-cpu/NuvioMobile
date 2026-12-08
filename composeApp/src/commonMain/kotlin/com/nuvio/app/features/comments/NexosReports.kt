package com.nuvio.app.features.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class OwnerReport(
    @SerialName("comment_id") val commentId: String,
    val body: String,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("content_type") val contentType: String = "",
    @SerialName("content_id") val contentId: String = "",
    @SerialName("report_count") val reportCount: Int = 1,
    @SerialName("age_seconds") val ageSeconds: Long = 0,
)

private val Red = Color(0xFFE5213B)
private val DimText = Color(0xFF8E93A6)

private fun ago(s: Long): String {
    val m = s / 60; val h = m / 60; val d = h / 24
    return when {
        s < 60 -> "agora"
        m < 60 -> "$m min"
        h < 24 -> "$h h"
        else -> "$d d"
    }
}

/** Só aparece para o dono: abre a lista de comentários denunciados. */
@Composable
fun NexosReportsEntry(modifier: Modifier = Modifier) {
    val auth by AuthRepository.state.collectAsState()
    val me = auth as? AuthState.Authenticated ?: return
    if (!me.email.equals("llima28978@gmail.com", ignoreCase = true)) return
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x22FFFFFF))
            .clickable { open = true }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Denúncias de comentários", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { ReportsScreen(onBack = { open = false }) }
    }
}

@Composable
private fun ReportsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<OwnerReport>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(reload) {
        runCatching {
            SupabaseProvider.client.postgrest.rpc("owner_reports").decodeList<OwnerReport>()
        }.onSuccess { items = it; error = null }
            .onFailure { error = "Não foi possível carregar as denúncias." }
        loading = false
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF070B18)).statusBarsPadding().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Color.White,
                modifier = Modifier.size(22.dp).clickable { onBack() })
            Text("Denúncias", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error != null) item { Text(error.orEmpty(), color = Color(0xFFFF6B77), fontSize = 13.sp) }
            if (!loading && items.isEmpty() && error == null) item { Text("Nenhuma denúncia.", color = DimText, fontSize = 14.sp) }
            items(items, key = { it.commentId }) { r ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF12172A)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("${r.authorName} • ${r.reportCount} denúncia(s) • ${ago(r.ageSeconds)}", color = DimText, fontSize = 12.sp)
                    Text(r.body, color = Color(0xFFEDEFF7), fontSize = 14.sp)
                    Text("${r.contentType} ${r.contentId}", color = DimText, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Text("Excluir comentário", color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                scope.launch {
                                    runCatching { NexosCommentsRepository.delete(r.commentId) }
                                    reload++
                                }
                            })
                        Text("Ignorar", color = DimText, fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                scope.launch {
                                    runCatching {
                                        SupabaseProvider.client.postgrest.from("comment_reports").delete {
                                            filter { eq("comment_id", r.commentId) }
                                        }
                                    }
                                    reload++
                                }
                            })
                    }
                }
            }
        }
    }
}
