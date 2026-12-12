package com.nuvio.app.features.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
private val Panel = Color(0xFF141A33)
private val Muted = Color(0xFF9AA3C7)

private data class PlanInfo(val days: Int, val name: String, val months: Int, val amount: String, val badge: String?)

private fun money(amount: String): String = "R$ " + amount.replace('.', ',')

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
            if (amount30.isNotBlank()) add(PlanInfo(30, "Mensal", 1, amount30, null))
            if (amount90.isNotBlank()) add(PlanInfo(90, "Trimestral", 3, amount90, "MAIS POPULAR"))
            if (amount365.isNotBlank()) add(PlanInfo(365, "Anual", 12, amount365, "MELHOR PREÇO"))
        }
    }
    LaunchedEffect(plans) { if (plans.none { it.days == selected } && plans.isNotEmpty()) selected = plans.first().days }
    val plan = plans.firstOrNull { it.days == selected }

    // Ao ir para o pagamento, cria (ou reaproveita) o pedido desse plano.
    LaunchedEffect(step, selected) {
        if (step == 1) {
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1B1530), Color(0xFF0B0F24), Color(0xFF07080F)))),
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
                            .clickable { if (step == 1) step = 0 else onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (step == 1) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Close,
                            contentDescription = "Voltar", tint = Color.White, modifier = Modifier.size(20.dp),
                        )
                    }
                    if (step == 1) Text("Pagamento", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.size(40.dp))
                }

                if (step == 0) {
                    Box(
                        Modifier.size(78.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Gold, GoldDeep))),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.WorkspacePremium, null, tint = Color(0xFF3A2500), modifier = Modifier.size(44.dp)) }
                    Text("NEXOS Premium", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Mais do app, do seu jeito.", color = Muted, fontSize = 14.sp)
                    if (NexosPremium.isPremium) {
                        Text(
                            "★ Premium ativo até ${prettyDate(NexosPremium.until)}",
                            color = Color(0xFF3A2500), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Gold).padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        listOf(
                            "Até 6 perfis (no grátis são 2)",
                            "Transmitir para a TV (Cast)",
                            "Filtros por gênero, ano e nota",
                            "Seção \"Para você\" com recomendações",
                            "Ícones alternativos do app",
                            "Estrela dourada no seu perfil",
                        ).forEach { line ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(22.dp).clip(CircleShape).background(Gold.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Check, null, tint = Gold, modifier = Modifier.size(15.dp))
                                }
                                Text(line, color = Color.White, fontSize = 14.sp)
                            }
                        }
                    }
                    if (plans.isEmpty()) {
                        Text(if (loaded) "Os planos chegam em breve." else "Carregando planos...", color = Muted, fontSize = 14.sp)
                    }
                    val base = amount30.toDoubleOrNull()
                    plans.forEach { p ->
                        val isSel = p.days == selected
                        val value = p.amount.toDouble()
                        val perMonth = value / p.months
                        val savePct = if (base != null && base > 0 && p.months > 1) {
                            ((1.0 - value / (base * p.months)) * 100).toInt()
                        } else 0
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSel) Color(0xFF241D12) else Panel)
                                .border(if (isSel) 2.dp else 1.dp, if (isSel) Gold else Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                                .clickable { selected = p.days }
                                .padding(16.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(p.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    if (p.months > 1) Text("equivale a " + money(NexosPix.amount(perMonth.toString()) ?: "") + " por mês", color = Muted, fontSize = 12.sp)
                                    else Text("Renove quando quiser", color = Muted, fontSize = 12.sp)
                                    if (savePct > 0) Text("Economize $savePct%", color = Color(0xFF7CE39B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(money(p.amount), color = if (isSel) Gold else Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            if (p.badge != null) {
                                Text(
                                    p.badge, color = Color(0xFF3A2500), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.align(Alignment.TopEnd).offset(y = (-26).dp)
                                        .clip(RoundedCornerShape(50)).background(Gold).padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    if (plan != null) {
                        Text(
                            if (NexosPremium.isPremium) "RENOVAR PREMIUM" else "QUERO SER PREMIUM",
                            color = Color(0xFF3A2500), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(Brush.horizontalGradient(listOf(Gold, GoldDeep)))
                                .clickable { step = 1 }.padding(vertical = 16.dp),
                        )
                    }
                } else {
                    if (pix.isBlank() || plan == null) {
                        Text("Pagamento em breve.", color = Muted, fontSize = 15.sp)
                    } else {
                        Text("Plano ${plan.name}", color = Muted, fontSize = 14.sp)
                        Text(money(plan.amount), color = Gold, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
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
                            Text(
                                if (copied) "✓ COPIADO" else "COPIAR PIX COPIA E COLA",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF2A55D6))
                                    .clickable { clipboard.setText(AnnotatedString(payload)); copied = true }
                                    .padding(vertical = 14.dp),
                            )
                        }
                        val c = code
                        if (c != null) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(16.dp),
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
