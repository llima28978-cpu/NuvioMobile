package com.nuvio.app.features.vip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
internal fun VipCard() {
    val active by remember {
        VipRepository.ensureStarted()
        VipRepository.active
    }.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (active) "VIP ativo" else "Seja VIP: ${VipConfig.PRICE}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (active) return@Column
        if (VipConfig.PIX_KEY.isNotBlank()) {
            SelectionContainer {
                Text(
                    text = "Pague por Pix, envie o comprovante e receba seu código. Chave: ${VipConfig.PIX_KEY}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Código VIP") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = !loading && code.isNotBlank(),
            onClick = {
                loading = true
                scope.launch {
                    message = when (VipRepository.activate(code)) {
                        true -> ""
                        false -> "Código inválido, vencido ou usado em outro aparelho."
                        null -> "Não foi possível verificar o código agora."
                    }
                    loading = false
                }
            },
        ) {
            Text("Ativar")
        }
        if (message.isNotBlank()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
