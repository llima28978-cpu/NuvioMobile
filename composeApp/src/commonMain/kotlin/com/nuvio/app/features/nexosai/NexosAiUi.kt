package com.nuvio.app.features.nexosai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

private val AiBg = Color(0xFF070B18)
private val AiCard = Color(0xFF16204A)
private val AiBlue = Color(0xFF2F6BFF)
private val AiRed = Color(0xFFE5213B)
private val AiGradient = Brush.horizontalGradient(listOf(AiRed, Color(0xFF7A3FD0), AiBlue))

/** Botão redondo "NEXOS AI" (canto superior) que abre o chat em tela cheia. */
@Composable
fun NexosAiButton(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    if (open) NexosAiDialog(onDismiss = { open = false })
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(AiGradient)
            .clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = "NEXOS AI", tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun NexosAiDialog(onDismiss: () -> Unit) {
    val messages by NexosAi.messages.collectAsState()
    val busy by NexosAi.busy.collectAsState()
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(NexosAi.apiKey.isBlank()) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, busy) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
    }

    fun send(text: String) {
        if (text.isBlank() || busy) return
        input = ""
        scope.launch { NexosAi.ask(text) }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.fillMaxSize().background(AiBg).statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable { onDismiss() }.padding(10.dp),
                )
                Box(Modifier.size(32.dp).clip(CircleShape).background(AiGradient), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Text(
                    "NEXOS AI", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
                Icon(
                    Icons.Filled.DeleteOutline, "Limpar conversa", tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.clip(CircleShape).clickable { NexosAi.clearChat() }.padding(10.dp),
                )
                Icon(
                    Icons.Filled.Settings, "Configurações da IA", tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.clip(CircleShape).clickable { showSettings = !showSettings }.padding(10.dp),
                )
            }

            if (showSettings) AiSettings(onSaved = { showSettings = false })

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Oi! Me conta o que você quer assistir.",
                                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Descreva a história, cite um ator ou diretor, ou peça algo parecido com o que você gosta.",
                                color = Color.White.copy(alpha = 0.7f),
                            )
                            listOf(
                                "Filmes parecidos com Interestelar",
                                "Anime de ação com protagonista forte",
                                "Séries de suspense curtas para maratonar",
                                "Melhores filmes do Christopher Nolan",
                                "Um filme sobre viagem no tempo com final surpreendente",
                            ).forEach { s ->
                                Text(
                                    s, color = Color.White, fontSize = 14.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(AiCard)
                                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                        .clickable { send(s) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
                items(messages.size) { index ->
                    val m = messages[index]
                    if (m.fromUser) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Text(
                                m.text, color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(AiBlue)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                m.text,
                                color = if (m.isError) Color(0xFFFF8A8A) else Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(AiCard)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                            if (m.results.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    m.results.forEach { r ->
                                        Column(
                                            modifier = Modifier.width(110.dp).clickable {
                                                NexosAi.openDetails?.invoke(r.type, r.id, r.name)
                                                onDismiss()
                                            },
                                        ) {
                                            AsyncImage(
                                                model = r.poster,
                                                contentDescription = r.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.width(110.dp).height(160.dp)
                                                    .clip(RoundedCornerShape(12.dp)).background(AiCard),
                                            )
                                            Text(r.name, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                            r.year?.let { Text(it, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (busy) {
                    item { Text("Pensando…", color = Color.White.copy(alpha = 0.6f)) }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Pergunte ao NEXOS AI…", color = Color.White.copy(alpha = 0.5f)) },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AiBlue,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        cursorColor = Color.White,
                    ),
                )
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(AiGradient).clickable { send(input) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Enviar", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun AiSettings(onSaved: () -> Unit) {
    var key by remember { mutableStateOf(NexosAi.apiKey) }
    var model by remember { mutableStateOf(NexosAi.model) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp)).background(AiCard).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Chave da API do Gemini", color = Color.White, fontWeight = FontWeight.Bold)
        Text(
            "Crie uma chave grátis no Google AI Studio (aistudio.google.com) e cole aqui. Ela fica só no seu celular.",
            color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp,
        )
        val colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = AiBlue, unfocusedBorderColor = Color.White.copy(alpha = 0.25f), cursorColor = Color.White,
        )
        OutlinedTextField(
            value = key, onValueChange = { key = it }, singleLine = true,
            label = { Text("Chave (AIza…)", color = Color.White.copy(alpha = 0.6f)) },
            modifier = Modifier.fillMaxWidth(), colors = colors,
        )
        OutlinedTextField(
            value = model, onValueChange = { model = it }, singleLine = true,
            label = { Text("Modelo", color = Color.White.copy(alpha = 0.6f)) },
            modifier = Modifier.fillMaxWidth(), colors = colors,
        )
        Text(
            "Salvar", color = Color.White, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(AiGradient)
                .clickable {
                    NexosAi.apiKey = key
                    NexosAi.model = model.ifBlank { NexosAi.DEFAULT_MODEL }
                    onSaved()
                }
                .padding(horizontal = 22.dp, vertical = 10.dp),
        )
    }
}
