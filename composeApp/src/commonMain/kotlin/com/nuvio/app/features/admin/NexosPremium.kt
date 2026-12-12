package com.nuvio.app.features.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
    var price by remember { mutableStateOf("") }
    var pix by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        price = runCatching { NexosRemote.config("premium_price") }.getOrNull().orEmpty()
        pix = runCatching { NexosRemote.config("premium_pix") }.getOrNull().orEmpty()
        contact = runCatching { NexosRemote.config("premium_contact") }.getOrNull().orEmpty()
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF12172A))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("NEXOS Premium", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            if (NexosPremium.isPremium) {
                Text("Seu Premium está ativo até ${prettyDate(NexosPremium.until)}.", color = Color(0xFF7CE39B), fontSize = 14.sp)
            }
            Text("Até 6 perfis (grátis: 2)", color = Color.White, fontSize = 14.sp)
            Text("Transmitir para a TV (Cast)", color = Color.White, fontSize = 14.sp)
            Text("Filtros por gênero, ano e nota", color = Color.White, fontSize = 14.sp)
            Text("Seção \"Para você\" com recomendações", color = Color.White, fontSize = 14.sp)
            if (price.isNotBlank()) {
                Text(price, color = Color(0xFF4D8DFF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (pix.isNotBlank()) {
                Text("Pague por Pix e mande o comprovante:", color = Color(0xFF8E93A6), fontSize = 12.sp)
                Text(pix, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (copied) "Chave copiada!" else "COPIAR CHAVE PIX",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFE5213B))
                        .clickable { clipboard.setText(AnnotatedString(pix)); copied = true }
                        .padding(vertical = 12.dp),
                )
            }
            if (contact.isNotBlank()) {
                Text("Contato: $contact", color = Color(0xFFB8C2E8), fontSize = 13.sp)
            }
            if (price.isBlank() && pix.isBlank()) {
                Text("Em breve.", color = Color(0xFF8E93A6), fontSize = 13.sp)
            }
            Text(
                "FECHAR", color = Color(0xFF8E93A6), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).padding(vertical = 8.dp),
            )
        }
    }
}
