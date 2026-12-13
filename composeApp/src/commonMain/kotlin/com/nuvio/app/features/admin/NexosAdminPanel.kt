package com.nuvio.app.features.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VpnKey
import com.nuvio.app.features.settings.AppBrandWordmark
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.features.comments.NexosCommentsRepository
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class AdminReport(
    @SerialName("comment_id") val commentId: String,
    @SerialName("user_id") val userId: String,
    val body: String,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("content_type") val contentType: String = "",
    @SerialName("content_id") val contentId: String = "",
    @SerialName("report_count") val reportCount: Int = 1,
    @SerialName("age_seconds") val ageSeconds: Long = 0,
    @SerialName("author_banned") val authorBanned: Boolean = false,
)

@Serializable
private data class AdminComment(
    @SerialName("comment_id") val commentId: String,
    @SerialName("user_id") val userId: String,
    val body: String,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("content_type") val contentType: String = "",
    @SerialName("content_id") val contentId: String = "",
    @SerialName("age_seconds") val ageSeconds: Long = 0,
    @SerialName("author_banned") val authorBanned: Boolean = false,
)

@Serializable
private data class AdminUser(
    @SerialName("user_id") val userId: String,
    val email: String = "",
    val name: String = "",
    @SerialName("age_seconds") val ageSeconds: Long = 0,
    val banned: Boolean = false,
    @SerialName("is_admin") val isAdmin: Boolean = false,
)

@Serializable
private data class AdminEntry(@SerialName("user_id") val userId: String, val email: String = "")

@Serializable
private data class Stats(
    val users: Int = 0, val comments: Int = 0, val likes: Int = 0,
    val favorites: Int = 0, val reports: Int = 0, val banned: Int = 0,
)

@Serializable
private data class RoleRow(val role: String = "user")

private val Red = Color(0xFFE5213B)
private val Blue = Color(0xFF4D8DFF)
private val Dim = Color(0xFF8E93A6)
private val CardBg = Color(0xFF12172A)

private fun Modifier.adminCard(): Modifier = this
    .clip(RoundedCornerShape(20.dp))
    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF0D1226), Color(0xFF080B18))))
    .border(1.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xAA2D6BFF), Color(0xAAFF1F3D))), RoundedCornerShape(20.dp))

private fun ago(s: Long): String {
    val m = s / 60; val h = m / 60; val d = h / 24
    return when { s < 60 -> "agora"; m < 60 -> "$m min"; h < 24 -> "$h h"; else -> "$d d" }
}

private suspend fun myRole(): String =
    runCatching { SupabaseProvider.client.postgrest.rpc("my_role").decodeAs<String>() }.getOrDefault("user")

/** Cargo do usuário atual: "owner", "admin" ou "user". */
@Composable
fun rememberNexosAdminRole(): String {
    val auth by AuthRepository.state.collectAsState()
    val me = auth as? AuthState.Authenticated
    var role by remember(me?.userId) { mutableStateOf("user") }
    LaunchedEffect(me?.userId) {
        role = if (me == null || me.isAnonymous) "user" else myRole()
    }
    return role
}

/** Tela cheia do Painel ADM (aberta pelo botão ADM da barra de baixo). */
@Composable
fun NexosAdminPanelDialog(isOwner: Boolean, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) { AdminPanel(isOwner = isOwner, onBack = onDismiss) }
}

private data class AdminTile(val key: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Color)

@Composable
private fun AdminPanel(isOwner: Boolean, onBack: () -> Unit) {
    val tiles = buildList {
        add(AdminTile("Usuários", "Usuários", Icons.Filled.People, Color(0xFF4D8DFF)))
        add(AdminTile("Pagamentos", "Pagamentos Pix", Icons.Filled.Payments, Color(0xFF7CE39B)))
        add(AdminTile("Premium", "Planos e Premium", Icons.Filled.WorkspacePremium, Color(0xFFFFC64A)))
        add(AdminTile("Denúncias", "Denúncias", Icons.Filled.Flag, Color(0xFFFF4D5E)))
        add(AdminTile("Comentários", "Comentários", Icons.Filled.ChatBubble, Color(0xFF7CE39B)))
        add(AdminTile("Avisos", "Avisos", Icons.Filled.Campaign, Color(0xFFFF9F43)))
        add(AdminTile("Addons", "Addons", Icons.Filled.Extension, Color(0xFFB07CFF)))
        add(AdminTile("Números", "Estatísticas", Icons.Filled.BarChart, Color(0xFF4D8DFF)))
        if (isOwner) add(AdminTile("Admins", "Admins", Icons.Filled.AdminPanelSettings, Color(0xFFFF4D5E)))
    }
    var current by remember { mutableStateOf<String?>(null) }
    val neon = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Red, Blue))
    Column(
        modifier = Modifier.fillMaxSize()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF14091A), Color(0xFF070B18), Color(0xFF060812))))
            .drawBehind {
                drawLine(Color(0x552D6BFF), Offset(0f, size.height * 0.55f), Offset(size.width * 0.35f, size.height * 0.30f), strokeWidth = 3f)
                drawLine(Color(0x33FF1F3D), Offset(size.width, size.height * 0.45f), Offset(size.width * 0.55f, size.height * 0.80f), strokeWidth = 3f)
                drawLine(Color(0x552D6BFF), Offset(0f, size.height * 0.80f), Offset(size.width * 0.25f, size.height * 0.62f), strokeWidth = 2f)
            }
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Color.White,
                modifier = Modifier.size(26.dp).clickable { if (current != null) current = null else onBack() })
            Icon(Icons.Filled.WorkspacePremium, null, tint = Color(0xFFFFC64A), modifier = Modifier.size(26.dp))
            Text(
                tiles.firstOrNull { it.key == current }?.label ?: "Painel ADM",
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            )
            Text(
                if (isOwner) "OWNER" else "ADMIN",
                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background((if (isOwner) Red else Blue).copy(alpha = 0.16f))
                    .border(1.dp, if (isOwner) Red else Blue, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        val open = current
        if (open == null) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBg)
                        .border(1.dp, neon, RoundedCornerShape(18.dp)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape).border(2.dp, neon, androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("N", color = Red, fontSize = 26.sp, fontWeight = FontWeight.Black) }
                    Column {
                        Text(if (isOwner) "Olá, Dono" else "Olá, Admin", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Painel de controle do NEXOS STREM", color = Dim, fontSize = 12.sp)
                    }
                }
                tiles.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { t ->
                            Column(
                                Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(18.dp)).background(CardBg)
                                    .border(1.dp, neon, RoundedCornerShape(18.dp)).clickable { current = t.key }.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(t.icon, null, tint = t.tint, modifier = Modifier.size(34.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(t.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Sair do Painel", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Red, Blue)))
                        .clickable { onBack() }.padding(vertical = 15.dp),
                )
                Spacer(Modifier.height(16.dp))
            }
        } else {
            Column(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp)) {
                when (open) {
                    "Denúncias" -> ReportsTab()
                    "Comentários" -> CommentsTab()
                    "Usuários" -> UsersTab()
                    "Avisos" -> AnnouncementsTab()
                    "Addons" -> AddonsTab()
                    "Pagamentos" -> PaymentsTab()
                    "Premium" -> PremiumTab()
                    "Números" -> StatsTab()
                    "Admins" -> AdminsTab()
                }
            }
        }
        AppBrandWordmark(modifier = Modifier.fillMaxWidth().height(44.dp).padding(vertical = 4.dp))
    }
}

@Composable
private fun IconField(icon: ImageVector, label: String, value: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0E1224))
            .border(1.dp, Color(0x332D6BFF), RoundedCornerShape(16.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF151B33))
                .border(1.dp, Color(0x552D6BFF), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Blue, modifier = Modifier.size(28.dp)) }
        Column(Modifier.weight(1f)) {
            Text(label, color = Dim, fontSize = 12.sp)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GradBtn(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF2D6BFF), Color(0xFFFF1F3D))))
            .border(1.dp, Color(0x88FFFFFF), shape)
            .clickable { onClick() }.padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun CardTitle(icon: ImageVector, title: String, tint: Color = Blue) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(30.dp))
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Chip(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun BigButton(label: String, red: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (red) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFFB3122B), Color(0xFFFF1F3D))) else androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF0B1330), Color(0xFF0B1330))))
            .border(1.dp, if (red) Color(0xFFFF4D5E) else Blue, shape)
            .clickable { onClick() }.padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (red) Color.White else Blue, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Msg(text: String?, error: Boolean = false) {
    if (text != null) Text(text, color = if (error) Color(0xFFFF6B77) else Color(0xFF6FE3A0), fontSize = 13.sp)
}

@Composable
private fun Action(label: String, color: Color = Red, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun ReportsTab() {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<AdminReport>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        runCatching { SupabaseProvider.client.postgrest.rpc("admin_reports").decodeList<AdminReport>() }
            .onSuccess { items = it; error = null }.onFailure { error = "Não foi possível carregar." }
    }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Msg(error, true) }
        if (items.isEmpty() && error == null) item { Text("Nenhuma denúncia.", color = Dim, fontSize = 14.sp) }
        items(items, key = { it.commentId }) { r ->
            Column(Modifier.fillMaxWidth().adminCard().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${r.authorName} • ${r.reportCount} denúncia(s) • ${ago(r.ageSeconds)}", color = Dim, fontSize = 12.sp)
                Text(r.body, color = Color(0xFFEDEFF7), fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Action("Excluir") { scope.launch { runCatching { NexosCommentsRepository.delete(r.commentId) }; reload++ } }
                    Action(if (r.authorBanned) "Desbanir autor" else "Banir autor") {
                        scope.launch { runCatching { setBan(r.userId, !r.authorBanned) }; reload++ }
                    }
                    Action("Ignorar", Dim) {
                        scope.launch {
                            runCatching { SupabaseProvider.client.postgrest.from("comment_reports").delete { filter { eq("comment_id", r.commentId) } } }
                            reload++
                        }
                    }
                }
            }
        }
    }
}

private suspend fun setBan(userId: String, banned: Boolean) {
    SupabaseProvider.client.postgrest.rpc("admin_set_ban", buildJsonObject {
        put("p_user", userId); put("p_banned", banned)
    })
}

@Composable
private fun CommentsTab() {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<AdminComment>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        runCatching { SupabaseProvider.client.postgrest.rpc("admin_comments", buildJsonObject { put("p_limit", 100) }).decodeList<AdminComment>() }
            .onSuccess { items = it; error = null }.onFailure { error = "Não foi possível carregar." }
    }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Msg(error, true) }
        if (items.isEmpty() && error == null) item { Text("Nenhum comentário.", color = Dim, fontSize = 14.sp) }
        items(items, key = { it.commentId }) { c ->
            Column(Modifier.fillMaxWidth().adminCard().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${c.authorName} • ${ago(c.ageSeconds)} • ${c.contentType} ${c.contentId}", color = Dim, fontSize = 12.sp)
                Text(c.body, color = Color(0xFFEDEFF7), fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Action("Excluir") { scope.launch { runCatching { NexosCommentsRepository.delete(c.commentId) }; reload++ } }
                    Action(if (c.authorBanned) "Desbanir autor" else "Banir autor") {
                        scope.launch { runCatching { setBan(c.userId, !c.authorBanned) }; reload++ }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsersTab() {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        runCatching { SupabaseProvider.client.postgrest.rpc("admin_users").decodeList<AdminUser>() }
            .onSuccess { items = it; error = null }.onFailure { error = "Não foi possível carregar." }
    }
    var q by remember { mutableStateOf("") }
    val shown = items.filter { q.isBlank() || it.email.contains(q.trim(), true) || it.name.contains(q.trim(), true) }
    val ring = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2D6BFF), Color(0xFFFF1F3D)))
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Msg(error, true) }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF080B18))
                    .border(1.5.dp, ring, RoundedCornerShape(30.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(26.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text("Pesquisar membros...", color = Dim, fontSize = 17.sp)
                    BasicTextField(
                        value = q, onValueChange = { q = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 17.sp), cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (q.isNotEmpty()) Icon(Icons.Filled.Close, null, tint = Dim, modifier = Modifier.size(24.dp).clickable { q = "" })
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.People, null, tint = Dim, modifier = Modifier.size(26.dp))
                Text("${shown.size} conta(s)", color = Dim, fontSize = 15.sp)
            }
        }
        items(shown, key = { it.userId }) { u ->
            Row(
                Modifier.fillMaxWidth().adminCard().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape).border(2.dp, ring, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Person, null, tint = Color(0xFFB8BCCB), modifier = Modifier.size(34.dp)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        (if (u.name.isNotBlank()) u.name + " • " else "") + u.email,
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AccessTime, null, tint = Dim, modifier = Modifier.size(15.dp))
                        Text(
                            "criada há ${ago(u.ageSeconds)}" + (if (u.isAdmin) " • Admin" else "") + (if (u.banned) " • BANIDO" else ""),
                            color = if (u.banned) Red else Dim, fontSize = 12.sp,
                        )
                    }
                }
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(Red.copy(alpha = 0.10f))
                        .border(1.dp, Red.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .clickable { scope.launch { runCatching { setBan(u.userId, !u.banned) }; reload++ } }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Block, null, tint = Red, modifier = Modifier.size(18.dp))
                    Text(if (u.banned) "Desbanir" else "Banir", color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Icon(Icons.Filled.ChevronRight, null, tint = Red, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Serializable
private data class AnnRow(val id: String, val message: String, val active: Boolean = true)

@Composable
private fun AnnouncementsTab() {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<AnnRow>>(emptyList()) }
    var info by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        runCatching {
            SupabaseProvider.client.postgrest.from("announcements").select { order("created_at", Order.DESCENDING); limit(20) }.decodeList<AnnRow>()
        }.onSuccess { items = it }
    }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth().adminCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardTitle(Icons.Filled.Campaign, "Novo Aviso", Red)
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0E1224))
                        .border(1.dp, Color(0x552D6BFF), RoundedCornerShape(16.dp)).padding(14.dp),
                ) {
                    if (text.isEmpty()) Text("Aviso para todos os usuários", color = Dim, fontSize = 16.sp)
                    BasicTextField(
                        value = text, onValueChange = { if (it.length <= 300) text = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                    )
                }
                Text("${text.length} / 300 caracteres", color = Dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.End))
                GradBtn("Publicar aviso") {
                    if (text.isBlank()) return@GradBtn
                    scope.launch {
                        runCatching {
                            SupabaseProvider.client.postgrest.from("announcements").insert(buildJsonObject { put("message", text.trim()) })
                        }.onSuccess { text = ""; info = "Aviso publicado." }.onFailure { info = "Falha ao publicar." }
                        reload++
                    }
                }
                Msg(info)
            }
        }
        item { CardTitle(Icons.Filled.AccessTime, "Avisos recentes", Red) }
        items(items, key = { it.id }) { a ->
            Column(Modifier.fillMaxWidth().adminCard().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(a.message, color = Color.White, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Action(if (a.active) "Desativar" else "Ativar", Blue) {
                        scope.launch {
                            runCatching {
                                SupabaseProvider.client.postgrest.from("announcements").update(buildJsonObject { put("active", !a.active) }) { filter { eq("id", a.id) } }
                            }
                            reload++
                        }
                    }
                    Action("Excluir") {
                        scope.launch {
                            runCatching { SupabaseProvider.client.postgrest.from("announcements").delete { filter { eq("id", a.id) } } }
                            reload++
                        }
                    }
                    Chip(if (a.active) "ATIVO" else "INATIVO", if (a.active) Blue else Dim)
                }
            }
        }
    }
}

@Composable
private fun AddonsTab() {
    val scope = rememberCoroutineScope()
    var links by remember { mutableStateOf<List<String>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        links = runCatching { NexosRemote.config("default_addons") }.getOrNull().orEmpty()
            .lines().map { it.trim() }.filter { it.startsWith("http") }
    }
    fun save(newList: List<String>, okMessage: String) {
        scope.launch {
            runCatching {
                SupabaseProvider.client.postgrest.from("app_config").upsert(buildJsonObject {
                    put("key", "default_addons"); put("value", newList.joinToString("\n"))
                })
            }.onSuccess { links = newList; failed = false; info = okMessage }
                .onFailure { failed = true; info = "Falha ao salvar." }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().adminCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CardTitle(Icons.Filled.Extension, "Adicionar addon para todos")
                Text(
                    "Cole o link do manifesto. Cada aparelho recebe o addon uma vez, ao abrir o app.",
                    color = Dim, fontSize = 12.sp,
                )
                IconField(Icons.Filled.Extension, "Link do manifesto (https://.../manifest.json)", input) { input = it }
                Text(
                    "ADICIONAR",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(30.dp))
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Blue, Red)))
                        .clickable {
                            val url = input.trim()
                            when {
                                !url.startsWith("http") -> { failed = true; info = "Cole um link que comece com http." }
                                url in links -> { failed = true; info = "Esse addon já está na lista." }
                                else -> { save(links + url, "Adicionado. Os aparelhos recebem ao abrir o app."); input = "" }
                            }
                        }
                        .padding(vertical = 15.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Msg(info, failed)
            }
        }
        item {
            Text("Addons enviados (${links.size})", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        items(links) { url ->
            val host = url.removePrefix("https://").removePrefix("http://").substringBefore('/')
            Row(
                Modifier.fillMaxWidth().adminCard().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(host, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(url, color = Dim, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Action("Remover", Red) { save(links - url, "Removido da lista.") }
            }
        }
        if (links.isEmpty()) {
            item { Text("Nenhum addon na lista ainda.", color = Dim, fontSize = 13.sp) }
        }
    }
}

@Serializable
private data class PremiumEntry(val email: String, @SerialName("expires_at") val expiresAt: String)

@Serializable
private data class PaymentRow(
    val id: String,
    val email: String? = null,
    val name: String? = null,
    val code: String = "",
    val days: Int = 30,
    val amount: Double? = null,
    val status: String = "pending",
    @SerialName("claimed_at") val claimedAt: String? = null,
    @SerialName("decided_at") val decidedAt: String? = null,
    val note: String? = null,
)

@Serializable
private data class AuditRow(val at: String = "", val action: String = "", val target: String? = null)

@Composable
private fun PaymentsTab() {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("pending") }
    var rows by remember { mutableStateOf<List<PaymentRow>>(emptyList()) }
    var confirm by remember { mutableStateOf<Pair<PaymentRow, Boolean>?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(status, reload) {
        runCatching {
            SupabaseProvider.client.postgrest.rpc("admin_list_payments", buildJsonObject { put("p_status", status) }).decodeList<PaymentRow>()
        }.onSuccess { rows = it }.onFailure { rows = emptyList(); failed = true; info = "Não consegui carregar os pagamentos." }
    }
    fun fmt(iso: String?): String {
        if (iso == null || iso.length < 16) return ""
        return iso.substring(8, 10) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4) + " " + iso.substring(11, 16) + " (UTC)"
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Action(if (status == "pending") "● Pendentes" else "Pendentes", Blue) { status = "pending" }
                Action(if (status == "approved") "● Aprovados" else "Aprovados", Blue) { status = "approved" }
                Action(if (status == "rejected") "● Recusados" else "Recusados", Blue) { status = "rejected" }
            }
        }
        item {
            Text(
                "Só aprove depois de ver o dinheiro na sua conta do banco. O app não consegue conferir o banco sozinho.",
                color = Dim, fontSize = 12.sp,
            )
            Msg(info, failed)
        }
        if (rows.isEmpty()) item { Text("Nenhum pedido aqui.", color = Dim, fontSize = 13.sp) }
        items(rows) { r ->
            Column(Modifier.fillMaxWidth().adminCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(r.name?.takeIf { it.isNotBlank() } ?: (r.email ?: "Usuário"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (r.email != null) Text(r.email, color = Dim, fontSize = 12.sp, maxLines = 1)
                Text("Pedido ${r.code} • plano de ${r.days} dias", color = Color.White, fontSize = 13.sp)
                Text("Valor: " + (r.amount?.let { "R$ " + it.toString().replace('.', ',') } ?: "não definido"), color = Color(0xFFFFC64A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Informado em " + fmt(r.claimedAt), color = Dim, fontSize = 12.sp)
                if (r.decidedAt != null) Text("Decidido em " + fmt(r.decidedAt) + (r.note?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""), color = Dim, fontSize = 12.sp)
                if (r.status == "pending") {
                    if (confirm?.first?.id == r.id) {
                        val approve = confirm!!.second
                        Text(
                            if (approve) "Confirme: o dinheiro de ${r.amount?.let { "R$ " + it.toString().replace('.', ',') } ?: "este plano"} já caiu na sua conta?" else "Recusar este pedido?",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Action(if (busy) "Aguarde..." else if (approve) "Sim, aprovar" else "Sim, recusar", if (approve) Blue else Red) {
                                if (busy) return@Action
                                busy = true
                                scope.launch {
                                    runCatching {
                                        SupabaseProvider.client.postgrest.rpc("admin_decide_payment", buildJsonObject {
                                            put("p_id", r.id); put("p_approve", approve)
                                            put("p_note", if (approve) "" else "Pagamento não localizado")
                                        })
                                    }.onSuccess { failed = false; info = if (approve) "Premium liberado." else "Pedido recusado." }
                                        .onFailure { failed = true; info = "Não foi possível (talvez já decidido ou sem permissão)." }
                                    busy = false; confirm = null; reload++
                                }
                            }
                            Action("Cancelar", Dim) { confirm = null }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Action("Aprovar", Blue) { confirm = r to true }
                            Action("Recusar", Red) { confirm = r to false }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumTab() {
    val scope = rememberCoroutineScope()
    var price by remember { mutableStateOf("") }
    var pix by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var amount90 by remember { mutableStateOf("") }
    var amount365 by remember { mutableStateOf("") }
    var recvName by remember { mutableStateOf("") }
    var recvCity by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(30) }
    var methodsList by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var mName by remember { mutableStateOf("") }
    var mDesc by remember { mutableStateOf("") }
    var mUrl by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    var email by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<PremiumEntry>>(emptyList()) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        price = runCatching { NexosRemote.config("premium_price") }.getOrNull().orEmpty()
        pix = runCatching { NexosRemote.config("premium_pix") }.getOrNull().orEmpty()
        contact = runCatching { NexosRemote.config("premium_contact") }.getOrNull().orEmpty()
        amount = runCatching { NexosRemote.config("premium_amount") }.getOrNull().orEmpty()
        amount90 = runCatching { NexosRemote.config("premium_amount_90") }.getOrNull().orEmpty()
        amount365 = runCatching { NexosRemote.config("premium_amount_365") }.getOrNull().orEmpty()
        recvName = runCatching { NexosRemote.config("premium_name") }.getOrNull().orEmpty()
        recvCity = runCatching { NexosRemote.config("premium_city") }.getOrNull().orEmpty()
        bank = runCatching { NexosRemote.config("premium_bank") }.getOrNull().orEmpty()
        methodsList = runCatching { NexosRemote.config("premium_methods") }.getOrNull().orEmpty().lines().map { it.split("|") }.filter { it[0].isNotBlank() }
    }
    LaunchedEffect(reload) {
        runCatching { SupabaseProvider.client.postgrest.rpc("admin_list_premium").decodeList<PremiumEntry>() }.onSuccess { list = it }
    }
    fun saveConfig() {
        scope.launch {
            runCatching {
                for ((k, v) in listOf("premium_price" to price, "premium_pix" to pix, "premium_contact" to contact, "premium_amount" to amount, "premium_amount_90" to amount90, "premium_amount_365" to amount365, "premium_name" to recvName, "premium_city" to recvCity, "premium_bank" to bank)) {
                    SupabaseProvider.client.postgrest.rpc("admin_set_config", buildJsonObject { put("p_key", k); put("p_value", v.trim()) })
                }
            }.onSuccess { failed = false; info = "Dados salvos." }.onFailure { failed = true; info = "Falha ao salvar." }
        }
    }
    fun saveMethods(newList: List<List<String>>) {
        scope.launch {
            runCatching {
                SupabaseProvider.client.postgrest.rpc("admin_set_config", buildJsonObject {
                    put("p_key", "premium_methods"); put("p_value", newList.joinToString("\n") { it.joinToString("|") })
                })
            }.onSuccess { methodsList = newList; failed = false; info = "Formas de pagamento salvas." }
                .onFailure { failed = true; info = "Falha ao salvar." }
        }
    }
    fun grant(days: Int) {
        val e = email.trim()
        if (e.isBlank()) { failed = true; info = "Digite o e-mail da conta."; return }
        scope.launch {
            runCatching {
                SupabaseProvider.client.postgrest.rpc("admin_set_premium", buildJsonObject { put("p_email", e); put("p_days", days) })
            }.onSuccess {
                failed = false; info = if (days > 0) "Premium ativado por $days dias." else "Premium removido."; reload++
            }.onFailure { failed = true; info = "Não achei essa conta (confira o e-mail)." }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().adminCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.WorkspacePremium, null, tint = Blue, modifier = Modifier.size(30.dp))
                    Text("Dados que aparecem no app", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconField(Icons.Filled.AccountBalanceWallet, "Plano mensal em reais (ex: 9,90)", amount) { amount = it }
                IconField(Icons.Filled.CalendarMonth, "Plano trimestral em reais (ex: 24,90)", amount90) { amount90 = it }
                IconField(Icons.Filled.TrendingUp, "Plano anual em reais (ex: 89,90)", amount365) { amount365 = it }
                IconField(Icons.Filled.VpnKey, "Sua chave Pix (aleatória, e-mail, CPF...)", pix) { pix = it }
                IconField(Icons.Filled.Person, "Nome do titular da conta", recvName) { recvName = it }
                IconField(Icons.Filled.AccountBalance, "Banco (ex: Nubank)", bank) { bank = it }
                IconField(Icons.Filled.LocationCity, "Sua cidade", recvCity) { recvCity = it }
                IconField(Icons.Filled.Phone, "Contato (WhatsApp ou Instagram)", contact) { contact = it }
                BigButton("SALVAR ALTERAÇÕES", true) { saveConfig() }
                BigButton("Copiar Todos os Dados", false) {
                    clipboard.setText(AnnotatedString(
                        "Mensal: R$ $amount\nTrimestral: R$ $amount90\nAnual: R$ $amount365\nChave Pix: $pix\nTitular: $recvName\nBanco: $bank\nCidade: $recvCity\nContato: $contact",
                    ))
                    failed = false; info = "Dados copiados."
                }
                Msg(info, failed)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().adminCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CardTitle(Icons.Filled.AccountBalanceWallet, "Outras formas de pagamento")
                Text(
                    "O Pix já aparece sempre. Aqui você adiciona Cartão, PayPal etc. Cole o link de pagamento que o próprio serviço te der (ex: link do PayPal ou do Mercado Pago). O Premium continua sendo liberado só quando você aprovar em Pagamentos Pix.",
                    color = Dim, fontSize = 12.sp,
                )
                methodsList.forEachIndexed { i, m ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0E1224)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(m[0], color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(m.getOrElse(1) { "" } + "  " + m.getOrElse(2) { "" }, color = Dim, fontSize = 11.sp, maxLines = 2)
                        }
                        Action("Remover", Red) { saveMethods(methodsList.filterIndexed { j, _ -> j != i }) }
                    }
                }
                IconField(Icons.Filled.Person, "Nome (ex: Cartão de Crédito, PayPal)", mName) { mName = it }
                IconField(Icons.Filled.Star, "Descrição (ex: Visa, Mastercard, Elo)", mDesc) { mDesc = it }
                IconField(Icons.Filled.VpnKey, "Link de pagamento (https://...)", mUrl) { mUrl = it }
                GradBtn("ADICIONAR FORMA DE PAGAMENTO") {
                    if (mName.isBlank()) { failed = true; info = "Digite o nome."; return@GradBtn }
                    val clean = { t: String -> t.replace("|", " ").replace("\n", " ").trim() }
                    saveMethods(methodsList + listOf(listOf(clean(mName), clean(mDesc), clean(mUrl))))
                    mName = ""; mDesc = ""; mUrl = ""
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0D0A14))
                    .border(1.dp, Color(0xAAFF1F3D), RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Star, null, tint = Red, modifier = Modifier.size(30.dp))
                    Text("Ativar Premium de alguém", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                IconField(Icons.Filled.Person, "E-mail da conta", email) { email = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action(if (days == 30) "● 30 dias" else "30 dias", Blue) { days = 30 }
                    Action(if (days == 90) "● 90 dias" else "90 dias", Blue) { days = 90 }
                    Action(if (days == 365) "● 1 ano" else "1 ano", Blue) { days = 365 }
                }
                BigButton("Ativar Premium", true) { grant(days) }
                Action("Remover Premium desta conta", Red) { grant(0) }
            }
        }
        item { Text("Premium ativos (${list.size})", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        items(list) { p ->
            Row(Modifier.fillMaxWidth().adminCard().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(p.email, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text("até " + p.expiresAt.take(10), color = Dim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StatsTab() {
    var s by remember { mutableStateOf<Stats?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { SupabaseProvider.client.postgrest.rpc("admin_stats").decodeAs<Stats>() }
            .onSuccess { s = it }.onFailure { error = "Não foi possível carregar." }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Msg(error, true)
        s?.let {
            Column(Modifier.fillMaxWidth().adminCard().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardTitle(Icons.Filled.BarChart, "Resumo")
                Text("${it.users} usuário(s) • ${it.favorites} favorito(s) • ${it.comments} comentário(s)", color = Color(0xFF7FD3FF), fontSize = 14.sp)
            }
            val pairs = listOf(
                Triple("Usuários", it.users, Icons.Filled.Person), Triple("Comentários", it.comments, Icons.Filled.ChatBubble),
                Triple("Curtidas", it.likes, Icons.Filled.Star), Triple("Favoritos", it.favorites, Icons.Filled.Star),
                Triple("Denunciados", it.reports, Icons.Filled.Flag), Triple("Banidos", it.banned, Icons.Filled.Block),
            )
            pairs.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { idx, (k, v, ic) ->
                        val c = if (idx == 0) Color(0xFF7FD3FF) else Color(0xFFFF6B77)
                        Column(
                            Modifier.weight(1f).height(150.dp).adminCard().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(Modifier.align(Alignment.Start).size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).border(1.dp, c.copy(alpha = 0.5f), androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                                Icon(ic, null, tint = c, modifier = Modifier.size(20.dp))
                            }
                            Text("$v", color = c, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                            Text(k, color = c, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminsTab() {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<AdminEntry>>(emptyList()) }
    var info by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        runCatching { SupabaseProvider.client.postgrest.rpc("admin_list_admins").decodeList<AdminEntry>() }.onSuccess { items = it }
    }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth().adminCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardTitle(Icons.Filled.Person, "Dar cargo de Admin")
                Text("Dar cargo de Admin. A pessoa precisa já ter conta no app. Ela ganha a tag \"Admin\" nos comentários e acesso a este painel (menos a aba Admins).", color = Dim, fontSize = 12.sp)
                IconField(Icons.Filled.Person, "E-mail da pessoa", email) { email = it }
                GradBtn("DAR CARGO DE ADMIN") {
                    if (email.isBlank()) return@GradBtn
                    scope.launch {
                        runCatching {
                            SupabaseProvider.client.postgrest.rpc("owner_set_admin", buildJsonObject {
                                put("p_email", email.trim()); put("p_admin", true)
                            })
                        }.onSuccess { info = "Cargo concedido."; isError = false; email = "" }
                            .onFailure {
                                isError = true
                                info = if (it.message?.contains("user_not_found") == true) "Esse e-mail não tem conta no app." else "Não foi possível dar o cargo."
                            }
                        reload++
                    }
                }
                Msg(info, isError)
            }
        }
        item { Text("Admins atuais", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        if (items.isEmpty()) item { Text("Nenhum admin além de você.", color = Dim, fontSize = 13.sp) }
        items(items, key = { it.userId }) { a ->
            Row(Modifier.fillMaxWidth().adminCard().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(a.email, color = Color.White, fontSize = 14.sp)
                Action("Remover cargo") {
                    scope.launch {
                        runCatching {
                            SupabaseProvider.client.postgrest.rpc("owner_set_admin", buildJsonObject {
                                put("p_email", a.email); put("p_admin", false)
                            })
                        }
                        reload++
                    }
                }
            }
        }
    }
}
