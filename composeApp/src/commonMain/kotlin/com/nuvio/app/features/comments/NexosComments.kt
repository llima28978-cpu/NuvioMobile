package com.nuvio.app.features.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FavoriteBorder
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
internal data class NexosComment(
    val id: String,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("user_id") val userId: String,
    @SerialName("author_name") val authorName: String = "Usuário",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    val body: String,
    @SerialName("age_seconds") val ageSeconds: Long = 0,
    @SerialName("like_count") val likeCount: Int = 0,
    val liked: Boolean = false,
)

internal object NexosCommentsRepository {
    suspend fun load(type: String, id: String): List<NexosComment> =
        SupabaseProvider.client.postgrest.rpc(
            "comments_feed",
            buildJsonObject {
                put("p_type", type)
                put("p_id", id)
            },
        ).decodeList<NexosComment>()

    suspend fun add(type: String, id: String, body: String, parentId: String?, avatarUrl: String?, authorName: String?) {
        SupabaseProvider.client.postgrest.from("comments").insert(
            buildJsonObject {
                put("content_type", type)
                put("content_id", id)
                put("body", body)
                if (parentId != null) put("parent_id", parentId)
                if (avatarUrl != null) put("avatar_url", avatarUrl)
                if (!authorName.isNullOrBlank()) put("author_name", authorName)
            },
        )
    }

    suspend fun updateBody(commentId: String, body: String) {
        SupabaseProvider.client.postgrest.from("comments").update(
            buildJsonObject { put("body", body) },
        ) {
            filter { eq("id", commentId) }
        }
    }

    suspend fun report(commentId: String) {
        SupabaseProvider.client.postgrest.from("comment_reports").insert(
            buildJsonObject { put("comment_id", commentId) },
        )
    }

    suspend fun delete(commentId: String) {
        SupabaseProvider.client.postgrest.from("comments").delete {
            filter { eq("id", commentId) }
        }
    }

    suspend fun setLiked(commentId: String, liked: Boolean, userId: String) {
        if (liked) {
            SupabaseProvider.client.postgrest.from("comment_likes").insert(
                buildJsonObject { put("comment_id", commentId) },
            )
        } else {
            SupabaseProvider.client.postgrest.from("comment_likes").delete {
                filter {
                    eq("comment_id", commentId)
                    eq("user_id", userId)
                }
            }
        }
    }
}

private val NexosRed = Color(0xFFE5213B)
private val NexosBlue = Color(0xFF4D8DFF)
private val Dim = Color(0xFF8E93A6)
private const val OWNER_EMAIL = "llima28978@gmail.com"

private fun timeAgo(s: Long): String {
    val m = s / 60
    val h = m / 60
    val d = h / 24
    return when {
        s < 60 -> "agora mesmo"
        m < 60 -> "$m min atrás"
        h < 24 -> if (h == 1L) "1 hora atrás" else "$h horas atrás"
        d < 30 -> if (d == 1L) "1 dia atrás" else "$d dias atrás"
        d < 365 -> if (d / 30 == 1L) "1 mês atrás" else "${d / 30} meses atrás"
        else -> "${d / 365} ano(s) atrás"
    }
}

/** Botão "Comentários" (ícone com contador) que abre a tela de comentários. */
@Composable
fun NexosCommentsSection(
    contentType: String,
    contentId: String,
    modifier: Modifier = Modifier,
) {
    var open by remember(contentId) { mutableStateOf(false) }
    var count by remember(contentId) { mutableStateOf(0) }
    LaunchedEffect(contentId, open) {
        if (!open) {
            runCatching { NexosCommentsRepository.load(contentType, contentId) }
                .onSuccess { count = it.size }
        }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { open = true }
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            Icon(
                Icons.Outlined.ChatBubbleOutline,
                contentDescription = "Comentários",
                tint = Color.White,
                modifier = Modifier.padding(top = 5.dp, end = 5.dp).size(26.dp),
            )
            if (count > 0) {
                Text(
                    if (count > 99) "99+" else "$count",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(NexosRed, RoundedCornerShape(8.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Text("Comentários", color = Color.White, fontSize = 12.sp)
    }
    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            CommentsScreen(contentType, contentId, onBack = { open = false })
        }
    }
}

@Composable
private fun Avatar(url: String?, name: String, size: Int) {
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(NexosBlue.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                name.firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size / 2.2f).sp,
            )
        }
    }
}

@Composable
private fun NameLine(c: NexosComment, size: Int = 13) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (c.isOwner) {
            Text(
                "Owner",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.background(NexosRed, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        if (c.isAdmin && !c.isOwner) {
            Text(
                "Admin",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.background(NexosBlue, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Text(
            c.authorName,
            color = if (c.isOwner) NexosBlue else Color.White,
            fontSize = size.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CommentsScreen(contentType: String, contentId: String, onBack: () -> Unit) {
    val auth by AuthRepository.state.collectAsState()
    val me = auth as? AuthState.Authenticated
    val canComment = me != null && !me.isAnonymous
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<NexosComment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<NexosComment?>(null) }
    var sending by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(reload) {
        runCatching { NexosCommentsRepository.load(contentType, contentId) }
            .onSuccess { all = it; error = null }
            .onFailure { error = "Não foi possível carregar os comentários." }
        loading = false
    }

    val top = all.filter { it.parentId == null }
    val repliesByParent = all.filter { it.parentId != null }.groupBy { it.parentId }.mapValues { (_, v) -> v.reversed() }
    val profileState by com.nuvio.app.features.profiles.ProfileRepository.state.collectAsState()
    val picker = com.nuvio.app.features.profiles.LocalGalleryPicker.current
    var uploadedAvatar by remember { mutableStateOf<String?>(null) }
    val profileAvatar = profileState.activeProfile?.avatarUrl
    LaunchedEffect(profileAvatar) {
        if (profileAvatar != null && profileAvatar.startsWith("file://") && uploadedAvatar == null) {
            picker?.upload(profileAvatar) { url ->
                uploadedAvatar = url
                val p = profileState.activeProfile
                if (url != null && p != null) {
                    scope.launch {
                        runCatching {
                            com.nuvio.app.features.profiles.ProfileRepository.updateProfile(
                                profileIndex = p.profileIndex,
                                name = p.name,
                                avatarColorHex = p.avatarColorHex,
                                avatarId = p.avatarId,
                                avatarUrl = url,
                                profileBackgroundId = p.profileBackgroundId,
                                profileBackgroundUrl = p.profileBackgroundUrl,
                                usesPrimaryAddons = p.usesPrimaryAddons,
                            )
                        }
                    }
                }
            }
        }
    }
    var actionTarget by remember { mutableStateOf<NexosComment?>(null) }
    var editTarget by remember { mutableStateOf<NexosComment?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val myAvatar = profileAvatar?.takeIf { it.startsWith("https://") } ?: uploadedAvatar ?: me?.avatarUrl
    val iAmOwner = me?.email.equals(OWNER_EMAIL, ignoreCase = true)

    actionTarget?.let { target ->
        val mine = me?.userId == target.userId
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            containerColor = Color(0xFF1A1A1A),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Ações do comentário", color = Color(0xFFE6E6E6), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (mine) {
                    SheetAction(Icons.Outlined.Edit, "Editar", false) {
                        actionTarget = null
                        editTarget = target
                        replyTo = null
                        text = target.body
                    }
                } else if (canComment) {
                    SheetAction(Icons.Outlined.Flag, "Reportar", false) {
                        actionTarget = null
                        scope.launch {
                            runCatching { NexosCommentsRepository.report(target.id) }
                                .onSuccess { info = "Denúncia enviada. Obrigado!" }
                                .onFailure { info = "Você já denunciou este comentário." }
                        }
                    }
                }
                if (mine || iAmOwner) {
                    SheetAction(Icons.Outlined.Delete, "Excluir", true) {
                        actionTarget = null
                        scope.launch {
                            runCatching { NexosCommentsRepository.delete(target.id) }
                            reload++
                        }
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF070B18)).statusBarsPadding().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Voltar",
                tint = Color.White,
                modifier = Modifier.size(22.dp).clickable { onBack() },
            )
            Text("Comentários", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (info != null) item { Text(info.orEmpty(), color = Color(0xFF6FE3A0), fontSize = 14.sp) }
            if (error != null) item { Text(error.orEmpty(), color = Color(0xFFFF6B77), fontSize = 14.sp) }
            if (!loading && top.isEmpty() && error == null) item { Text("Seja o primeiro a comentar.", color = Dim, fontSize = 15.sp) }
            items(top, key = { it.id }) { c ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(c.avatarUrl, c.authorName, 34)
                    Column(
                        modifier = Modifier.weight(1f).combinedClickable(onClick = {}, onLongClick = { actionTarget = c }),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        NameLine(c)
                        Text(c.body, color = Color(0xFFEDEFF7), fontSize = 13.sp)
                        Text(timeAgo(c.ageSeconds), color = Dim, fontSize = 10.sp)
                        repliesByParent[c.id].orEmpty().forEach { r ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF1A1E2E)).padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Avatar(r.avatarUrl, r.authorName, 26)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    NameLine(r, 12)
                                    Text(r.body, color = Color(0xFFEDEFF7), fontSize = 12.sp)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.clickable(enabled = canComment) {
                                    val uid = me?.userId ?: return@clickable
                                    val newLiked = !c.liked
                                    all = all.map {
                                        if (it.id == c.id) it.copy(liked = newLiked, likeCount = (it.likeCount + if (newLiked) 1 else -1).coerceAtLeast(0)) else it
                                    }
                                    scope.launch {
                                        runCatching { NexosCommentsRepository.setLiked(c.id, newLiked, uid) }
                                            .onFailure { reload++ }
                                    }
                                },
                            ) {
                                Icon(
                                    if (c.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Curtir",
                                    tint = if (c.liked) NexosRed else Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("${c.likeCount}", color = Dim, fontSize = 11.sp)
                            }
                            if (canComment) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.clickable { replyTo = c },
                                ) {
                                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text("Responder", color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canComment) {
            editTarget?.let {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Editando comentário", color = Dim, fontSize = 13.sp)
                    Text("Cancelar", color = NexosRed, fontSize = 13.sp, modifier = Modifier.clickable { editTarget = null; text = "" })
                }
            }
            replyTo?.let {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Respondendo a ${it.authorName}", color = Dim, fontSize = 13.sp)
                    Text("Cancelar", color = NexosRed, fontSize = 13.sp, modifier = Modifier.clickable { replyTo = null })
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(myAvatar, me?.displayName ?: me?.email.orEmpty(), 32)
                Row(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF12172A)).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (text.isEmpty()) Text("Adicione um comentário…", color = Dim, fontSize = 13.sp)
                        BasicTextField(
                            value = text,
                            onValueChange = { if (it.length <= 1000) text = it },
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Enviar",
                        tint = if (text.isBlank() || sending) Dim else NexosRed,
                        modifier = Modifier.size(20.dp).clickable(enabled = text.isNotBlank() && !sending) {
                            sending = true
                            val parent = replyTo?.let { it.parentId ?: it.id }
                            val editing = editTarget
                            scope.launch {
                                if (editing != null) {
                                    runCatching { NexosCommentsRepository.updateBody(editing.id, text.trim()) }
                                        .onSuccess { text = ""; editTarget = null; reload++ }
                                        .onFailure { error = "Não foi possível editar o comentário." }
                                } else {
                                    runCatching { NexosCommentsRepository.add(contentType, contentId, text, parent, myAvatar, profileState.activeProfile?.name) }
                                        .onSuccess { text = ""; replyTo = null; reload++ }
                                        .onFailure { error = "Não foi possível enviar o comentário." }
                                }
                                sending = false
                            }
                        },
                    )
                }
            }
        } else {
            Text(
                "Entre com sua conta para comentar.",
                color = Dim,
                fontSize = 14.sp,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, destructive: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (destructive) Color(0xFF3A2220) else Color(0xFF1F1F1F))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (destructive) Color(0xFFFFB4AB) else Color(0xFFBDBDBD), modifier = Modifier.size(20.dp))
        Text(label, color = if (destructive) Color(0xFFFFB4AB) else Color(0xFFE6E6E6), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
