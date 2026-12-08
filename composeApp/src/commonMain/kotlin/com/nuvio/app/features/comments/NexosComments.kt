package com.nuvio.app.features.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class NexosComment(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("author_name") val authorName: String = "Usuário",
    @SerialName("is_owner") val isOwner: Boolean = false,
    val body: String,
)

internal object NexosCommentsRepository {
    suspend fun load(type: String, id: String): List<NexosComment> =
        SupabaseProvider.client.postgrest.from("comments")
            .select {
                filter {
                    eq("content_type", type)
                    eq("content_id", id)
                }
                order("created_at", Order.DESCENDING)
                limit(100)
            }
            .decodeList<NexosComment>()

    suspend fun add(type: String, id: String, body: String) {
        SupabaseProvider.client.postgrest.from("comments").insert(
            buildJsonObject {
                put("content_type", type)
                put("content_id", id)
                put("body", body)
            },
        )
    }

    suspend fun delete(commentId: String) {
        SupabaseProvider.client.postgrest.from("comments").delete {
            filter { eq("id", commentId) }
        }
    }
}

private val NexosRed = Color(0xFFE5213B)
private val NexosBlue = Color(0xFF4D8DFF)

@Composable
fun NexosCommentsSection(
    contentType: String,
    contentId: String,
    modifier: Modifier = Modifier,
) {
    val auth by AuthRepository.state.collectAsState()
    val me = auth as? AuthState.Authenticated
    val canComment = me != null && !me.isAnonymous
    val scope = rememberCoroutineScope()
    var comments by remember(contentId) { mutableStateOf<List<NexosComment>>(emptyList()) }
    var loading by remember(contentId) { mutableStateOf(true) }
    var error by remember(contentId) { mutableStateOf<String?>(null) }
    var text by remember(contentId) { mutableStateOf("") }
    var sending by remember(contentId) { mutableStateOf(false) }
    var reload by remember(contentId) { mutableStateOf(0) }

    LaunchedEffect(contentId, reload, canComment) {
        loading = true
        runCatching { NexosCommentsRepository.load(contentType, contentId) }
            .onSuccess { comments = it; error = null }
            .onFailure { error = "Não foi possível carregar os comentários." }
        loading = false
    }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Comentários", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (canComment) {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 1000) text = it },
                placeholder = { Text("Escreva um comentário…") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            Button(
                enabled = !sending && text.isNotBlank(),
                onClick = {
                    sending = true
                    scope.launch {
                        runCatching { NexosCommentsRepository.add(contentType, contentId, text) }
                            .onSuccess { text = ""; reload++ }
                            .onFailure { error = "Não foi possível enviar o comentário." }
                        sending = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NexosRed),
            ) { Text(if (sending) "Enviando…" else "Comentar", color = Color.White) }
        } else {
            Text("Entre com sua conta para comentar.", color = Color(0xFF9AA0B5), fontSize = 14.sp)
        }
        error?.let { Text(it, color = Color(0xFFFF6B77), fontSize = 13.sp) }
        if (!loading && comments.isEmpty() && error == null) {
            Text("Seja o primeiro a comentar.", color = Color(0xFF9AA0B5), fontSize = 14.sp)
        }
        comments.forEach { c ->
            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        c.authorName,
                        color = if (c.isOwner) NexosBlue else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    if (c.isOwner) {
                        Text(
                            "Owner",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(NexosRed, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(c.body, color = Color(0xFFE6E8F0), fontSize = 14.sp)
                val mine = me?.userId == c.userId
                val iAmOwner = me?.email.equals("llima28978@gmail.com", ignoreCase = true)
                if (mine || iAmOwner) {
                    TextButton(onClick = {
                        scope.launch {
                            runCatching { NexosCommentsRepository.delete(c.id) }
                            reload++
                        }
                    }) { Text("Apagar", color = NexosRed, fontSize = 12.sp) }
                }
            }
        }
    }
}
