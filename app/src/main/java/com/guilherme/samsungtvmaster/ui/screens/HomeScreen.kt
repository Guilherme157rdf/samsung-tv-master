package com.guilherme.samsungtvmaster.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.core.ConnectionState
import com.guilherme.samsungtvmaster.core.RemoteKey
import com.guilherme.samsungtvmaster.core.SupportLevel
import com.guilherme.samsungtvmaster.domain.Capabilities
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.ConnectionPill
import com.guilherme.samsungtvmaster.ui.components.KeyButton
import com.guilherme.samsungtvmaster.ui.components.ScreenTitle
import com.guilherme.samsungtvmaster.ui.components.SectionCard
import com.guilherme.samsungtvmaster.ui.components.StatusPill
import com.guilherme.samsungtvmaster.ui.components.formatClockTime
import com.guilherme.samsungtvmaster.ui.components.levelColor

@Composable
fun HomeScreen(state: UiState, vm: MainViewModel, navigate: (String) -> Unit) {
    val selected = state.selected
    val connected = state.connection is ConnectionState.Connected

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenTitle("TV Master", "Controle local • alvo: Samsung UN32J4300 (J Series 2015)")
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.width(34.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                selected?.displayName ?: "Nenhuma TV selecionada",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                if (selected == null) "Cadastre o IP ou procure na rede"
                                else "${selected.displayModel} • ${selected.ip}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        ConnectionPill(state.connection)
                    }

                    Spacer(Modifier.height(10.dp))
                    val detail = when (val c = state.connection) {
                        is ConnectionState.Connected -> "Sessão aceita pela TV${c.tvName?.let { " \"$it\"" } ?: ""}. Comandos liberados."
                        is ConnectionState.Connecting -> "Abrindo TCP 55000 e enviando handshake…"
                        is ConnectionState.AwaitingAuthorization -> "Olhe para a TV e aceite o pedido de acesso para \"${state.settings.remoteName}\"."
                        is ConnectionState.Failed -> c.reason
                        ConnectionState.Disconnected -> "Conecte para enviar comandos. O primeiro acesso mostra um pedido de permissão na TV."
                    }
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (connected) {
                            Button(onClick = { vm.disconnect() }, modifier = Modifier.weight(1f)) { Text("Desconectar") }
                        } else {
                            Button(
                                onClick = { vm.connect() },
                                enabled = selected != null && state.connection !is ConnectionState.Connecting,
                                modifier = Modifier.weight(1f)
                            ) { Text(if (state.connection is ConnectionState.Connecting) "Conectando…" else "Conectar") }
                        }
                        OutlinedButton(
                            onClick = { navigate("control") },
                            enabled = connected,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.SettingsRemote, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Controle")
                        }
                    }
                }
            }
        }

        if (selected == null) {
            item {
                SectionCard("Primeiro passo") {
                    Text(
                        "Procure a TV na rede (SSDP/UPnP) ou cadastre o IP manualmente em Dispositivos. " +
                            "O app não usa IP fixo: cada aparelho é salvo pelo UDN e atualizado quando o IP muda.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { navigate("devices") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Tv, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Dispositivos")
                        }
                        OutlinedButton(onClick = { vm.discover() }, enabled = !state.discovering, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.discovering) "Buscando…" else "Procurar")
                        }
                    }
                }
            }
        } else {
            item {
                SectionCard("Ações rápidas") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KeyButton("Desligar", icon = Icons.Rounded.PowerSettingsNew, enabled = connected, modifier = Modifier.weight(1f)) {
                            vm.sendKey(RemoteKey.POWER_OFF)
                        }
                        KeyButton("Smart Hub", icon = Icons.Rounded.Tv, enabled = connected, modifier = Modifier.weight(1f)) {
                            vm.sendKey(RemoteKey.SMART_HUB)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KeyButton("VOL +", enabled = connected, modifier = Modifier.weight(1f)) { vm.sendKey(RemoteKey.VOL_UP) }
                        KeyButton("Mudo", enabled = connected, modifier = Modifier.weight(1f)) { vm.sendKey(RemoteKey.MUTE) }
                        KeyButton("VOL −", enabled = connected, modifier = Modifier.weight(1f)) { vm.sendKey(RemoteKey.VOL_DOWN) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KeyButton("Ligar (WOL)", enabled = selected.mac != null, modifier = Modifier.weight(1f)) { vm.wakeOnLan() }
                        KeyButton("Diagnóstico", icon = Icons.Rounded.BugReport, modifier = Modifier.weight(1f)) { navigate("diagnostics") }
                    }
                    if (selected.mac == null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Wake-on-LAN exige o MAC cadastrado em Dispositivos (recurso experimental neste modelo).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionCard("Compatibilidade com a UN32J4300", trailing = {
                OutlinedButton(onClick = { navigate("compat") }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text("Ver tudo")
                }
            }) {
                Text(
                    "Nenhum item foi testado em uma TV física neste ambiente. Os níveis abaixo são uma classificação por evidência.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                val counts = Capabilities.items.groupingBy { it.level }.eachCount()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (level in SupportLevel.entries) {
                        val count = counts[level] ?: 0
                        if (count > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(level.short, levelColor(level))
                                Spacer(Modifier.width(8.dp))
                                Text("$count item(ns)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard("Histórico recente", trailing = {
                if (state.history.isNotEmpty()) {
                    Text(
                        "${state.history.size} comando(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }) {
                if (state.history.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Nenhum comando enviado ainda. O resultado de cada tecla aparece aqui.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (entry in state.history.take(5)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(if (entry.ok) "OK" else "FALHA", if (entry.ok) androidx.compose.ui.graphics.Color(0xFF4CD7A5) else MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(entry.keyLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(entry.result, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Text(formatClockTime(entry.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
