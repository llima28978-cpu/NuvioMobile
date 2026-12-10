package com.nuvio.app.features.nexosnotify

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val NxBg = Color(0xFF070B18)
private val NxCard = Color(0xFF16204A)
private val NxRed = Color(0xFFE5213B)
private val NxBlue = Color(0xFF2F6BFF)

private fun timeAgo(timeMs: Long): String {
    val diff = kotlin.time.Clock.System.now().toEpochMilliseconds() - timeMs
    val min = diff / 60_000
    return when {
        min < 1 -> "agora"
        min < 60 -> "há $min min"
        min < 60 * 24 -> "há ${min / 60} h"
        else -> "há ${min / (60 * 24)} d"
    }
}

private fun typeLabel(type: String) = when (type) {
    NexosNotifyType.EPISODE -> "Episódio"
    NexosNotifyType.SEASON -> "Temporada"
    NexosNotifyType.FAVORITE -> "Favorito"
    NexosNotifyType.ADDON -> "Addon"
    else -> "App"
}

/** Cartão "Notificações" (com contador) que abre a central em tela cheia. */
@Composable
fun NexosNotificationsCard(modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { NexosNotificationCenter.reload() }
    val items by NexosNotificationCenter.items.collectAsState()
    val unread = items.count { !it.read }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) runCatching { com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform.requestAuthorization() }
    }
    if (open) NexosNotificationsDialog(onDismiss = { open = false })
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NxCard)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable { open = true }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Notifications, contentDescription = null, tint = Color.White)
        Text(
            "Notificações",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (unread > 0) {
            Box(
                modifier = Modifier.clip(CircleShape).background(NxRed).padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    if (unread > 99) "99+" else unread.toString(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Sininho no canto superior da tela, com contador de não lidas. */
@Composable
fun NexosNotificationsBell(modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { NexosNotificationCenter.reload() }
    val items by NexosNotificationCenter.items.collectAsState()
    val unread = items.count { !it.read }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) runCatching { com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform.requestAuthorization() }
    }
    if (open) NexosNotificationsDialog(onDismiss = { open = false })
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.5f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .clickable { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Notifications, contentDescription = "Notificações", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        if (unread > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(NxRed)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    if (unread > 99) "99+" else unread.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun NexosNotificationsDialog(onDismiss: () -> Unit) {
    val items by NexosNotificationCenter.items.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(NxBg).statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable { if (showSettings) showSettings = false else onDismiss() }.padding(10.dp),
                )
                Text(
                    if (showSettings) "Configurações" else "Notificações",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                if (!showSettings) {
                    Icon(
                        Icons.Filled.DoneAll,
                        contentDescription = "Marcar todas como lidas",
                        tint = Color.White,
                        modifier = Modifier.clip(CircleShape).clickable { NexosNotificationCenter.markAllRead() }.padding(10.dp),
                    )
                    Text(
                        "Ajustes",
                        color = NxBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showSettings = true }.padding(10.dp),
                    )
                }
            }
            if (showSettings) {
                SettingsList()
            } else if (items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nenhuma notificação por enquanto.", color = Color.White.copy(alpha = 0.6f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.id }) { n ->
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(if (n.read) NxCard.copy(alpha = 0.5f) else NxCard)
                                .border(1.dp, if (n.read) Color.White.copy(alpha = 0.08f) else NxBlue.copy(alpha = 0.6f), shape)
                                .clickable { NexosNotificationCenter.markRead(n.id) }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape)
                                    .background(if (n.read) Color.Transparent else NxRed),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    n.title,
                                    color = Color.White,
                                    fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(n.body, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${typeLabel(n.type)} • ${timeAgo(n.timeMs)}",
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 12.sp,
                                )
                            }
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Excluir",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.clip(CircleShape).clickable { NexosNotificationCenter.delete(n.id) }.padding(6.dp),
                            )
                        }
                    }
                    item {
                        Text(
                            "Excluir todas",
                            color = NxRed,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth().clickable { NexosNotificationCenter.clearAll() }.padding(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsList() {
    val rows = listOf(
        "all" to "Ativar notificações",
        NexosNotifyType.EPISODE to "Novos episódios",
        NexosNotifyType.SEASON to "Novas temporadas",
        NexosNotifyType.FAVORITE to "Atualizações dos favoritos",
        NexosNotifyType.ADDON to "Atualizações dos addons",
        NexosNotifyType.APP to "Novas versões do app",
    )
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { (type, label) ->
            var on by remember(type) { mutableStateOf(NexosNotificationCenter.isEnabled(type)) }
            val shape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier.fillMaxWidth().clip(shape).background(NxCard).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, color = Color.White, modifier = Modifier.weight(1f))
                Switch(
                    checked = on,
                    onCheckedChange = {
                        on = it
                        NexosNotificationCenter.setEnabled(type, it)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = NxBlue),
                )
            }
        }
        Text(
            "As verificações rodam com o app aberto e também em segundo plano, de tempos em tempos.",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
        )
    }
}
