package com.nuvio.app.features.admin

import androidx.compose.foundation.background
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

@Composable
private fun NexosPremiumDialog(onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var price by remember { mutableStateOf("") }
    var pix by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var amountRaw by remember { mutableStateOf("") }
    var recvName by remember { mutableStateOf("") }
    var recvCity by remember { mutableStateOf("") }
    var code by remember { mutableStateOf<String?>(null) }
    var codeFailed by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val auth by AuthRepository.state.collectAsState()
    val email = (auth as? AuthState.Authenticated)?.email.orEmpty()
    LaunchedEffect(Unit) {
        price = runCatching { NexosRemote.config("premium_price") }.getOrNull().orEmpty()
        pix = runCatching { NexosRemote.config("premium_pix") }.getOrNull().orEmpty()
        contact = runCatching { NexosRemote.config("premium_contact") }.getOrNull().orEmpty()
        amountRaw = runCatching { NexosRemote.config("premium_amount") }.getOrNull().orEmpty()
        recvName = runCatching { NexosRemote.config("premium_name") }.getOrNull().orEmpty()
        recvCity = runCatching { NexosRemote.config("premium_city") }.getOrNull().orEmpty()
    }
    // Ao abrir a aba "Pagar", cria (ou reaproveita) o código desse pedido.
    LaunchedEffect(tab) {
        if (tab == 1 && code == null) {
            val r = runCatching { SupabaseProvider.client.postgrest.rpc("request_premium").decodeAs<String>() }
            code = r.getOrNull()
            codeFailed = r.isFailure
        }
    }
    val payload = remember(pix, amountRaw, recvName, recvCity, code) {
        val c = code
        if (pix.isBlank() || c == null) null
        else runCatching { NexosPix.payload(pix, recvName, recvCity, NexosPix.amount(amountRaw), c) }.getOrNull()
    }
    val qr = remember(payload) { payload?.let { runCatching { NexosQr.encode(it) }.getOrNull() } }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF12172A))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("NEXOS Premium", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("VANTAGENS", "PAGAR").forEachIndexed { i, label ->
                    Text(
                        label,
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (tab == i) Color(0xFFE5213B) else Color(0xFF1E2542))
                            .clickable { tab = i }
                            .padding(vertical = 10.dp),
                    )
                }
            }
            if (NexosPremium.isPremium) {
                Text("Seu Premium está ativo até ${prettyDate(NexosPremium.until)}.", color = Color(0xFF7CE39B), fontSize = 14.sp)
            }
            if (tab == 0) {
                Text("Até 6 perfis (grátis: 2)", color = Color.White, fontSize = 14.sp)
                Text("Transmitir para a TV (Cast)", color = Color.White, fontSize = 14.sp)
                Text("Filtros por gênero, ano e nota", color = Color.White, fontSize = 14.sp)
                Text("Seção \"Para você\" com recomendações", color = Color.White, fontSize = 14.sp)
                Text("Ícones alternativos do app", color = Color.White, fontSize = 14.sp)
                Text("Estrela dourada no seu perfil", color = Color.White, fontSize = 14.sp)
                if (price.isNotBlank()) {
                    Text(price, color = Color(0xFF4D8DFF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "QUERO SER PREMIUM", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFE5213B))
                        .clickable { tab = 1 }
                        .padding(vertical = 12.dp),
                )
            } else {
                if (pix.isBlank()) {
                    Text("Pagamento em breve.", color = Color(0xFF8E93A6), fontSize = 14.sp)
                } else {
                    val amt = NexosPix.amount(amountRaw)
                    Text(
                        if (amt != null) "Valor: R$ " + amt.replace('.', ',') else price,
                        color = Color(0xFF4D8DFF), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    )
                    if (qr != null) {
                        NexosQrView(qr, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
                        Text("Abra o app do seu banco e pague por QR Code", color = Color(0xFF8E93A6), fontSize = 12.sp)
                    } else if (codeFailed) {
                        Text("Não consegui gerar o pedido. Confira a internet e tente de novo.", color = Color(0xFFFF6B6B), fontSize = 13.sp)
                    } else {
                        Text("Gerando QR Code...", color = Color(0xFF8E93A6), fontSize = 13.sp)
                    }
                    if (payload != null) {
                        Text(
                            if (copied) "Copiado!" else "COPIAR PIX COPIA E COLA",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF2A55D6))
                                .clickable { clipboard.setText(AnnotatedString(payload)); copied = true }
                                .padding(vertical = 12.dp),
                        )
                    }
                    val c = code
                    if (c != null) {
                        Text("Seu código do pedido: $c", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
            Text(
                "FECHAR", color = Color(0xFF8E93A6), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).padding(vertical = 8.dp),
            )
        }
    }
}
