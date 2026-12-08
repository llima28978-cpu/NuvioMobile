package com.nuvio.app.features.comments

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ThumbUpOffAlt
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class ContentLikeRow(val content_id: String)

private suspend fun loadContentLiked(type: String, id: String, userId: String): Boolean =
    SupabaseProvider.client.postgrest.from("content_likes").select {
        filter {
            eq("content_type", type)
            eq("content_id", id)
            eq("user_id", userId)
        }
    }.decodeList<ContentLikeRow>().isNotEmpty()

private suspend fun setContentLiked(type: String, id: String, userId: String, liked: Boolean) {
    if (liked) {
        SupabaseProvider.client.postgrest.from("content_likes").insert(
            buildJsonObject {
                put("content_type", type)
                put("content_id", id)
            },
        )
    } else {
        SupabaseProvider.client.postgrest.from("content_likes").delete {
            filter {
                eq("content_type", type)
                eq("content_id", id)
                eq("user_id", userId)
            }
        }
    }
}

/** Comentários · Curtir · Favoritar, abaixo do botão Assistir. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NexosActionRow(
    contentType: String,
    contentId: String,
    isSaved: Boolean,
    onSaveClick: () -> Unit,
    onSaveLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val auth by AuthRepository.state.collectAsState()
    val me = auth as? AuthState.Authenticated
    val userId = me?.userId?.takeIf { !me.isAnonymous }
    val scope = rememberCoroutineScope()
    var liked by remember(contentId) { mutableStateOf(false) }

    LaunchedEffect(contentId, userId) {
        liked = userId?.let { uid ->
            runCatching { loadContentLiked(contentType, contentId, uid) }.getOrDefault(false)
        } ?: false
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
    ) {
        NexosCommentsSection(contentType = contentType, contentId = contentId)
        ActionItem(
            icon = if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUpOffAlt,
            tint = if (liked) Color(0xFF4D8DFF) else Color.White,
            label = if (liked) "Curtido" else "Curtir",
            onClick = {
                val uid = userId ?: return@ActionItem
                val next = !liked
                liked = next
                scope.launch {
                    runCatching { setContentLiked(contentType, contentId, uid, next) }
                        .onFailure { liked = !next }
                }
            },
        )
        ActionItem(
            icon = if (isSaved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            tint = if (isSaved) Color(0xFFE5213B) else Color.White,
            label = if (isSaved) "Favoritado" else "Favoritar",
            onClick = onSaveClick,
            onLongClick = onSaveLongClick,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionItem(
    icon: ImageVector,
    tint: Color,
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.padding(top = 5.dp).size(26.dp))
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}
