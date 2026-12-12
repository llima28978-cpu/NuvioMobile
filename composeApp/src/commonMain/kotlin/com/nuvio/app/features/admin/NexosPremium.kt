package com.nuvio.app.features.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.features.profiles.MAX_PROFILES
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc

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
    fun gate(block: () -> Unit) {
        if (premiumState.value) block() else upgradeState.value = true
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
    LaunchedEffect(me?.userId, signedIn) { NexosPremium.refresh(signedIn) }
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
private fun NeonButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NeonBrush).clickable(onClick = onClick).padding(vertical = 16.dp),
    )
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
    val clipboard = LocalClipboardManager.current
    val auth by AuthRepository.state.collectAsState()
    val email = (auth as? AuthState.Authenticated)?.email.orEmpty()
    LaunchedEffect(Unit) {
        suspend fun c(k: String) = runCatching { NexosRemote.config(k) }.getOrNull().orEmpty()
        amount30 = NexosPix.amount(c("premium_amount")).orEmpty()
        amount90 = NexosPix.amount(c("premium_amount_90")).orEmpty()
        amount365 = NexosPix.amount(c("premium_amount_365")).orEmpty()
        pix = c("premium_pix"); contact = c("premium_contact")
        recvName = c("premium_name"); recvCity = c("premium_city")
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
    val title = when (step) { 0 -> "Premium"; 1 -> "Planos Premium"; else -> "Pagamento" }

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
                            .clickable { if (step > 0) step -= 1 else onDismiss() },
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
                    Text("NEXOS", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                    Text("STREM", color = NeonRed, fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = 8.sp)
                    Icon(Icons.Filled.WorkspacePremium, null, tint = Gold, modifier = Modifier.size(84.dp))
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
                    NeonButton(if (NexosPremium.isPremium) "Renovar Premium" else "Ver Planos") { step = 1 }
                    if (NexosPremium.isPremium) {
                        Text("Já sou Premium", color = Muted, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp))
                    }
                } else if (step == 1) {
                    Row(
                        Modifier.fillMaxWidth().neonCard(true).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.Filled.WorkspacePremium, null, tint = Gold, modifier = Modifier.size(44.dp))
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
                            Icon(Icons.Filled.WorkspacePremium, null, tint = if (isSel) Gold else Muted, modifier = Modifier.size(30.dp))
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
                } else {
                    if (plan == null) {
                        Text("Pagamento em breve.", color = Muted, fontSize = 15.sp)
                    } else {
                        Row(
                            Modifier.fillMaxWidth().neonCard(true).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Filled.WorkspacePremium, null, tint = Gold, modifier = Modifier.size(44.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(plan.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(money(plan.amount), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Pagamento único, sem renovação automática", color = Muted, fontSize = 12.sp)
                            }
                        }
                        Text("Método de pagamento", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
                        Row(
                            Modifier.fillMaxWidth().neonCard(true).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Pix", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Pagamento instantâneo", color = Muted, fontSize = 12.sp)
                            }
                            Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, NeonRed, CircleShape), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(NeonRed))
                            }
                        }
                        if (pix.isBlank()) {
                            Text("Pagamento em breve.", color = Muted, fontSize = 14.sp)
                        } else {
                            if (qr != null) {
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) {
                                    NexosQrView(qr, Modifier.fillMaxWidth())
                                }
                                Text("Abra o app do seu banco e pague por QR Code (Pix)", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
                            } else if (codeFailed) {
                                Text("Não consegui gerar o pedido. Confira a internet e tente de novo.", color = Color(0xFFFF6B6B), fontSize = 13.sp, textAlign = TextAlign.Center)
                            } else {
                                Text("Gerando QR Code...", color = Muted, fontSize = 13.sp)
                            }
                            if (payload != null) {
                                NeonButton(if (copied) "✓ Copiado" else "Copiar Pix copia e cola") {
                                    clipboard.setText(AnnotatedString(payload)); copied = true
                                }
                            }
                            val c = code
                            if (c != null) {
                                Column(
                                    Modifier.fillMaxWidth().neonCard(false).padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("Código do seu pedido", color = Muted, fontSize = 12.sp)
                                    Text(c, color = Gold, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                                    Text(
                                        "Depois de pagar, mande o comprovante com esse código" +
                                            (if (email.isNotBlank()) " e o e-mail $email" else "") +
                                            (if (contact.isNotBlank()) " para $contact" else "") +
                                            ". O Premium é ativado assim que o pagamento for conferido.",
                                        color = Color(0xFFB8C2E8), fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
