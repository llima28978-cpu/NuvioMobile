package com.nuvio.app.features.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.painterResource
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.nexos_crown
import nuvio.composeapp.generated.resources.nexos_pix
import nuvio.composeapp.generated.resources.nexos_premium_banner
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.nuvio.app.core.prefs.NexosPrefs
import com.nuvio.app.features.nexosnotify.NexosNotificationCenter
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.window.DialogProperties
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.features.settings.AppBrandWordmark
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.features.profiles.MAX_PROFILES
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc

@Serializable
private data class UserNotif(val id: String, val title: String, val body: String)

@Serializable
private data class MyPayment(
    val code: String,
    val days: Int,
    val amount: Double? = null,
    val status: String,
    @SerialName("claimed_at") val claimedAt: String? = null,
    @SerialName("decided_at") val decidedAt: String? = null,
    val note: String? = null,
)

@Serializable
private data class PendingForAdmin(val id: String, val email: String? = null, val days: Int, val amount: Double? = null)

/** Plano Premium: o estado vem do servidor (my_premium). Admin/dono contam como Premium. */
object NexosPremium {
    private const val FREE_PROFILES = 2
    private val premiumState = mutableStateOf(false)
    private val untilState = mutableStateOf<String?>(null)
    private val upgradeState = mutableStateOf(false)

    val isPremium: Boolean get() = premiumState.value
    val until: String? get() = untilState.value
    var showUpgrade: Boolean
        get() = upgradeState.value
        set(value) { upgradeState.value = value }
    val maxProfiles: Int get() = if (premiumState.value) MAX_PROFILES else FREE_PROFILES

    /** Roda [block] se for Premium; senão abre a tela de assinatura. */
    private val castMiniState = mutableStateOf(false)
    var showCastMini: Boolean
        get() = castMiniState.value
        set(value) { castMiniState.value = value }

    /** Transmissão para TV: Premium segue; os outros veem um aviso pequeno. */
    fun gateCast(block: () -> Unit) {
        if (premiumState.value) block() else castMiniState.value = true
    }

    fun gate(block: () -> Unit) {
        if (premiumState.value) block() else upgradeState.value = true
    }

    private fun seen(key: String): Boolean =
        (NexosPrefs.get("nx_prem_seen") ?: "").split(',').contains(key)

    private fun markSeen(key: String) {
        val list = (NexosPrefs.get("nx_prem_seen") ?: "").split(',').filter { it.isNotBlank() }
        NexosPrefs.put("nx_prem_seen", (list + key).takeLast(80).joinToString(","))
    }

    /** Busca avisos do servidor: resultado do pagamento (usuário) e novos pedidos (admin). */
    suspend fun syncNotifications() {
        var changed = false
        runCatching {
            val rows = SupabaseProvider.client.postgrest.from("user_notifications").select {
                order("created_at", Order.DESCENDING); limit(20)
            }.decodeList<UserNotif>()
            for (n in rows) {
                if (seen(n.id)) continue
                markSeen(n.id)
                NexosNotificationCenter.add(type = "premium", key = n.id, title = n.title, body = n.body)
                changed = true
            }
        }
        if (changed) refresh(true)
        runCatching {
            val role = SupabaseProvider.client.postgrest.rpc("my_role").decodeAs<String>()
            if (role != "user") {
                val pending = SupabaseProvider.client.postgrest.rpc(
                    "admin_list_payments", buildJsonObject { put("p_status", "pending") },
                ).decodeList<PendingForAdmin>()
                for (p in pending) {
                    val key = "payreq:" + p.id
                    if (seen(key)) continue
                    markSeen(key)
                    val valor = p.amount?.let { " (R$ " + NexosPix.amount(it.toString())?.replace('.', ',') + ")" }.orEmpty()
                    NexosNotificationCenter.add(
                        type = "premium", key = key,
                        title = "Nova solicitação de pagamento",
                        body = (p.email ?: "Um usuário") + " informou o pagamento do plano de ${p.days} dias$valor. Abra o Painel ADM, Pagamentos Pix.",
                    )
                }
            }
        }
    }

    suspend fun refresh(signedIn: Boolean) {
        if (!signedIn) { premiumState.value = false; untilState.value = null; return }
        val result = runCatching {
            SupabaseProvider.client.postgrest.rpc("my_premium").decodeAs<String?>()
        }
        if (result.isFailure) return // sem internet: mantém o último estado
        val until = result.getOrNull()
        premiumState.value = until != null
        untilState.value = until
    }
}

private fun prettyDate(iso: String?): String {
    val d = iso?.take(10) ?: return ""
    val p = d.split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else d
}

/** Atualiza o estado Premium e mostra a tela "Seja Premium" quando pedida. Colocar uma vez na raiz. */
@Composable
fun NexosPremiumHost() {
    val auth by AuthRepository.state.collectAsState()
    val me = auth as? AuthState.Authenticated
    val signedIn = me != null && !me.isAnonymous
    LaunchedEffect(me?.userId, signedIn) {
        NexosPremium.refresh(signedIn)
        while (signedIn) {
            NexosPremium.syncNotifications()
            delay(60_000)
        }
    }
    if (NexosPremium.showCastMini) {
        NexosCastMiniDialog(
            onClose = { NexosPremium.showCastMini = false },
            onUpgrade = { NexosPremium.showCastMini = false; NexosPremium.showUpgrade = true },
        )
    }
    if (NexosPremium.showUpgrade) {
        NexosPremiumDialog(onDismiss = { NexosPremium.showUpgrade = false })
    }
}

private val Gold = Color(0xFFFFC64A)
private val GoldDeep = Color(0xFFE59A12)
private val Panel = Color(0xFF0F1428)
private val Muted = Color(0xFF9AA3C7)
private val NeonRed = Color(0xFFFF1F3D)
private val NeonBlue = Color(0xFF2D6BFF)
private val NeonBrush = Brush.horizontalGradient(listOf(NeonRed, NeonBlue))

private data class PlanInfo(val days: Int, val name: String, val months: Int, val amount: String, val badge: String?, val unit: String)

private fun money(amount: String): String = "R$ " + amount.replace('.', ',')

private fun Modifier.neonCard(selected: Boolean): Modifier = this
    .clip(RoundedCornerShape(18.dp))
    .background(Panel)
    .border(
        if (selected) 2.dp else 1.dp,
        if (selected) Brush.linearGradient(listOf(NeonRed, NeonBlue)) else Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x22FFFFFF))),
        RoundedCornerShape(18.dp),
    )

@Composable
private fun NeonButton(label: String, modifier: Modifier = Modifier, crown: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(NeonBrush)
            .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(30.dp)).clickable(onClick = onClick).padding(vertical = 15.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (crown) {
            Image(painterResource(Res.drawable.nexos_crown), null, Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** Botão de coroa para a tela inicial. */
@Composable
fun NexosPremiumButton(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.5.dp, Brush.linearGradient(listOf(Gold, GoldDeep)), CircleShape)
            .clickable { NexosPremium.showUpgrade = true },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.WorkspacePremium, contentDescription = "Premium", tint = Gold, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun NexosPremiumDialog(onDismiss: () -> Unit) {
    com.nuvio.app.features.player.LockScreenPortrait()
    var amount30 by remember { mutableStateOf("") }
    var amount90 by remember { mutableStateOf("") }
    var amount365 by remember { mutableStateOf("") }
    var pix by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var recvName by remember { mutableStateOf("") }
    var recvCity by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(90) }
    var step by remember { mutableStateOf(0) }
    var code by remember { mutableStateOf<String?>(null) }
    var codeFailed by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var copiedKey by remember { mutableStateOf(false) }
    var methods by remember { mutableStateOf<List<Triple<String, String, String>>>(emptyList()) }
    var method by remember { mutableStateOf(-1) }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var bank by remember { mutableStateOf("") }
    var payments by remember { mutableStateOf<List<MyPayment>>(emptyList()) }
    var claimBusy by remember { mutableStateOf(false) }
    var claimError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val auth by AuthRepository.state.collectAsState()
    val email = (auth as? AuthState.Authenticated)?.email.orEmpty()
    suspend fun loadPayments() {
        runCatching { SupabaseProvider.client.postgrest.rpc("my_payments").decodeList<MyPayment>() }.onSuccess { payments = it }
    }
    LaunchedEffect(Unit) { loadPayments() }
    LaunchedEffect(step) {
        if (step == 3) {
            while (true) {
                loadPayments()
                if (payments.firstOrNull()?.status == "approved") NexosPremium.refresh(true)
                delay(10_000)
            }
        }
    }
    LaunchedEffect(Unit) {
        suspend fun c(k: String) = runCatching { NexosRemote.config(k) }.getOrNull().orEmpty()
        amount30 = NexosPix.amount(c("premium_amount")).orEmpty()
        amount90 = NexosPix.amount(c("premium_amount_90")).orEmpty()
        amount365 = NexosPix.amount(c("premium_amount_365")).orEmpty()
        pix = c("premium_pix"); contact = c("premium_contact")
        recvName = c("premium_name"); recvCity = c("premium_city"); bank = c("premium_bank")
        methods = c("premium_methods").lines().map { it.split("|") }.filter { it[0].isNotBlank() }
            .map { Triple(it[0].trim(), it.getOrElse(1) { "" }.trim(), it.getOrElse(2) { "" }.trim()) }
        loaded = true
    }
    val plans = remember(amount30, amount90, amount365) {
        buildList {
            if (amount30.isNotBlank()) add(PlanInfo(30, "Plano Mensal", 1, amount30, null, "/ mês"))
            if (amount90.isNotBlank()) add(PlanInfo(90, "Plano Trimestral", 3, amount90, "Mais Popular", "/ 3 meses"))
            if (amount365.isNotBlank()) add(PlanInfo(365, "Plano Anual", 12, amount365, null, "/ ano"))
        }
    }
    LaunchedEffect(plans) { if (plans.none { it.days == selected } && plans.isNotEmpty()) selected = plans.first().days }
    val plan = plans.firstOrNull { it.days == selected }

    // Ao ir para o pagamento, cria (ou reaproveita) o pedido desse plano.
    LaunchedEffect(step, selected) {
        if (step == 2) {
            code = null; codeFailed = false; copied = false
            val r = runCatching {
                SupabaseProvider.client.postgrest.rpc("request_premium", buildJsonObject { put("p_days", selected) }).decodeAs<String>()
            }
            code = r.getOrNull(); codeFailed = r.isFailure
        }
    }
    val payload = remember(pix, plan, recvName, recvCity, code) {
        val c = code
        if (pix.isBlank() || plan == null || c == null) null
        else runCatching { NexosPix.payload(pix, recvName, recvCity, plan.amount, c) }.getOrNull()
    }
    val qr = remember(payload) { payload?.let { runCatching { NexosQr.encode(it) }.getOrNull() } }
    val title = when (step) { 0 -> "Premium"; 1 -> "Planos Premium"; 2 -> "Pagamento Pix"; else -> "Status do pagamento" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1A0A18), Color(0xFF0A0D1F), Color(0xFF060812)))),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                            .clickable { if (step == 3) onDismiss() else if (step > 0) step -= 1 else onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (step > 0) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Close,
                            contentDescription = "Voltar", tint = Color.White, modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.size(40.dp))
                }

                if (step == 0) {
                    Spacer(Modifier.height(10.dp))
                    Image(
                        painterResource(Res.drawable.nexos_premium_banner), null,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 34.dp).aspectRatio(720f / 331f).graphicsLayer(scaleX = 1.3f, scaleY = 1.3f),
                        contentScale = ContentScale.Fit,
                    )
                    Image(painterResource(Res.drawable.nexos_crown), null, Modifier.size(width = 96.dp, height = 78.dp), contentScale = ContentScale.Fit)
                    Text("Seja Premium!", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Desbloqueie o máximo do NEXOS STREM e tenha uma experiência ainda melhor!",
                        color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center,
                    )
                    if (NexosPremium.isPremium) {
                        Text(
                            "★ Premium ativo até ${prettyDate(NexosPremium.until)}",
                            color = Color(0xFF3A2500), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Gold).padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                    if (payments.firstOrNull()?.status == "pending") {
                        Text(
                            "⏳ Pagamento em análise — toque para ver",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().neonCard(true).clickable { step = 3 }.padding(14.dp),
                        )
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(
                            "Até 6 perfis (no grátis são 2)",
                            "Transmitir para a TV (Cast)",
                            "Filtros por gênero, ano e nota",
                            "Seção \"Para você\" com recomendações",
                            "Ícones alternativos do app",
                            "Estrela dourada no seu perfil",
                        ).forEach { line ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(NeonBlue), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                                Text(line, color = Color.White, fontSize = 15.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    NeonButton(if (NexosPremium.isPremium) "Renovar Premium" else "Ver Planos", crown = true) { step = 1 }
                    if (NexosPremium.isPremium) {
                        Text("Já sou Premium  ›", color = Muted, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp))
                    }
                } else if (step == 1) {
                    Row(
                        Modifier.fillMaxWidth().neonCard(true).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Image(painterResource(Res.drawable.nexos_crown), null, Modifier.size(width = 58.dp, height = 47.dp), contentScale = ContentScale.Fit)
                        Text("Assine agora e aproveite todos os benefícios!", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (plans.isEmpty()) {
                        Text(if (loaded) "Os planos chegam em breve." else "Carregando planos...", color = Muted, fontSize = 14.sp)
                    }
                    plans.forEach { p ->
                        val isSel = p.days == selected
                        Row(
                            Modifier.fillMaxWidth().neonCard(isSel).clickable { selected = p.days }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (p.days == 365) Image(painterResource(Res.drawable.nexos_crown), null, Modifier.size(width = 40.dp, height = 32.dp), contentScale = ContentScale.Fit)
                            else Icon(Icons.Filled.CalendarMonth, null, tint = NeonBlue, modifier = Modifier.size(34.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(p.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    if (p.badge != null) {
                                        Text(
                                            p.badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(NeonRed).padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text("Pagamento por Pix, sem renovação automática", color = Muted, fontSize = 11.sp)
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(money(p.amount), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                    Text(p.unit, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
                                }
                            }
                            Box(
                                Modifier.size(24.dp).clip(CircleShape).border(2.dp, if (isSel) NeonRed else Muted, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (isSel) Box(Modifier.size(12.dp).clip(CircleShape).background(NeonRed)) }
                        }
                    }
                    if (plan != null) NeonButton("Continuar para Pagamento") { step = 2 }
                } else if (step == 2) {
                    if (plan == null || (pix.isBlank() && methods.isEmpty())) {
                        Text("Pagamento em breve.", color = Muted, fontSize = 15.sp)
                    } else {
                        Row(
                            Modifier.fillMaxWidth().neonCard(true).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Image(painterResource(Res.drawable.nexos_crown), null, Modifier.size(width = 72.dp, height = 58.dp), contentScale = ContentScale.Fit)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(plan.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(money(plan.amount), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Pagamento único, sem renovação automática", color = Muted, fontSize = 12.sp)
                            }
                        }
                        Text("Escolha o método de pagamento:", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                        val sel = if (pix.isBlank() && method == -1) 0 else method
                        if (pix.isNotBlank()) {
                        Row(
                            Modifier.fillMaxWidth().neonCard(sel == -1).clickable { method = -1 }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Image(painterResource(Res.drawable.nexos_pix), null, Modifier.size(52.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Pix", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Pagamento instantâneo", color = Muted, fontSize = 13.sp)
                            }
                            Box(Modifier.size(26.dp).clip(CircleShape).border(2.dp, if (sel == -1) NeonRed else Muted, CircleShape), contentAlignment = Alignment.Center) {
                                if (sel == -1) Box(Modifier.size(13.dp).clip(CircleShape).background(NeonRed))
                            }
                        }
                        }
                        methods.forEachIndexed { i, m ->
                            Row(
                                Modifier.fillMaxWidth().neonCard(sel == i).clickable { method = i }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(Icons.Filled.CreditCard, null, tint = NeonBlue, modifier = Modifier.size(44.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(m.first, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    if (m.second.isNotBlank()) Text(m.second, color = Muted, fontSize = 13.sp)
                                }
                                Box(Modifier.size(26.dp).clip(CircleShape).border(2.dp, if (sel == i) NeonRed else Muted, CircleShape), contentAlignment = Alignment.Center) {
                                    if (sel == i) Box(Modifier.size(13.dp).clip(CircleShape).background(NeonRed))
                                }
                            }
                        }
                        if (sel == -1 && pix.isNotBlank()) {
                        Column(
                            Modifier.fillMaxWidth().neonCard(false).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (recvName.isNotBlank()) {
                                Text("Titular da conta", color = Muted, fontSize = 12.sp)
                                Text(recvName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("Banco", color = Muted, fontSize = 12.sp)
                            Text(bank.ifBlank { "Nubank" }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Chave Pix", color = Muted, fontSize = 12.sp)
                            Text(pix, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Valor exato: ${money(plan.amount)}", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        NeonButton(if (copiedKey) "✓ Chave copiada" else "Copiar chave Pix") {
                            clipboard.setText(AnnotatedString(pix)); copiedKey = true
                        }
                        if (qr != null) {
                            Text("Ou pague por QR Code", color = Muted, fontSize = 12.sp)
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) {
                                NexosQrView(qr, Modifier.fillMaxWidth())
                            }
                        } else if (codeFailed) {
                            Text("Não consegui gerar o pedido. Confira a internet e tente de novo.", color = Color(0xFFFF6B6B), fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                        if (payload != null) {
                            Text(
                                if (copied) "✓ Copiado" else "Copiar Pix copia e cola",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().neonCard(false)
                                    .clickable { clipboard.setText(AnnotatedString(payload)); copied = true }.padding(vertical = 14.dp),
                            )
                        }
                        }
                        if (sel >= 0 && sel < methods.size) {
                            val m = methods[sel]
                            Text("Valor: ${money(plan.amount)}", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (m.third.isNotBlank()) {
                                NeonButton("Pagar com ${m.first}") { runCatching { uriHandler.openUri(m.third) } }
                            } else if (contact.isNotBlank()) {
                                Text("Para pagar com ${m.first}, fale com o responsável: $contact", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                            }
                        }
                        val c = code
                        if (c != null) {
                            if (claimError != null) Text(claimError!!, color = Color(0xFFFF6B6B), fontSize = 13.sp, textAlign = TextAlign.Center)
                            NeonButton(if (claimBusy) "Enviando..." else "Já fiz o pagamento") {
                                if (claimBusy) return@NeonButton
                                claimBusy = true; claimError = null
                                scope.launch {
                                    val r = runCatching {
                                        SupabaseProvider.client.postgrest.rpc("claim_premium_payment", buildJsonObject { put("p_code", c) })
                                    }
                                    claimBusy = false
                                    if (r.isSuccess) { loadPayments(); step = 3 }
                                    else claimError = "Não consegui enviar. Confira a internet e tente de novo."
                                }
                            }
                        }
                    }
                } else {
                    val latest = payments.firstOrNull()
                    val (head, text, color) = when (latest?.status) {
                        "pending" -> Triple("Pagamento enviado!", "Estamos conferindo se o dinheiro caiu na conta. Assim que o responsável aprovar, seu Premium é liberado e você recebe uma notificação.", Gold)
                        "approved" -> Triple("Premium ativado!", "Pagamento confirmado. Obrigado por apoiar o NEXOS STREM!", Color(0xFF7CE39B))
                        "rejected" -> Triple("Pagamento não confirmado", "Não encontramos o seu pagamento." + (latest.note?.takeIf { it.isNotBlank() }?.let { " Motivo: $it" } ?: "") + " Se você pagou, fale com o responsável" + (if (contact.isNotBlank()) " ($contact)" else "") + ".", Color(0xFFFF6B6B))
                        else -> Triple("Nenhum pagamento em análise", "Quando você informar um pagamento, o status aparece aqui.", Muted)
                    }
                    Spacer(Modifier.height(30.dp))
                    Text(head, color = color, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Text(text, color = Color(0xFFB8C2E8), fontSize = 14.sp, textAlign = TextAlign.Center)
                    if (latest != null) {
                        Text("Pedido ${latest.code} • plano de ${latest.days} dias", color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    NeonButton("Voltar ao app", onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun NexosCastMiniDialog(onClose: () -> Unit, onUpgrade: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Color(0xFF070A18))
                .border(1.5.dp, Brush.linearGradient(listOf(Color(0xFF2D6BFF), Color(0xFFFF1F3D))), shape)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Cast, null, tint = Color(0xFF2D9CFF), modifier = Modifier.size(34.dp))
                Text("Transmissão para TV", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(28.dp).clickable { onClose() })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Filled.PhoneAndroid, null, tint = Color(0xFF2D6BFF), modifier = Modifier.size(64.dp))
                Icon(Icons.Filled.Wifi, null, tint = Color(0xFF2D6BFF), modifier = Modifier.size(30.dp))
                Icon(Icons.Filled.Tv, null, tint = Color(0xFFFF4D5E), modifier = Modifier.size(78.dp))
            }
            Text(
                "A transmissão para a TV é um recurso Premium.",
                color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF1B3FA8), Color(0xFFFF1F3D))))
                    .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(30.dp))
                    .clickable { onUpgrade() }.padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(Res.drawable.nexos_crown), null, Modifier.size(width = 32.dp, height = 26.dp), contentScale = ContentScale.Fit)
                Spacer(Modifier.width(10.dp))
                Text("Seja Premium", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
