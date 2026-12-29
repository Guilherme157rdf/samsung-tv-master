package com.guilherme.samsungtvmaster.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.core.CheckStatus
import com.guilherme.samsungtvmaster.core.DiagnosticReport
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.ScreenTitle
import com.guilherme.samsungtvmaster.ui.components.SectionCard
import com.guilherme.samsungtvmaster.ui.components.StatusPill
import com.guilherme.samsungtvmaster.ui.components.formatDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(state: UiState, vm: MainViewModel, goBack: () -> Unit) {
    val report = state.report
    val selected = state.selected

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Diagnóstico") },
            navigationIcon = {
                IconButton(onClick = goBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
                }
            },
            actions = {
                if (report != null && !state.runningDiagnostics) {
                    IconButton(onClick = { vm.clearReport() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpar relatório")
                    }
                }
            }
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selected == null) {
                item {
                    SectionCard("Sem TV selecionada") {
                        Text(
                            "Selecione ou cadastre uma TV em Dispositivos para rodar o diagnóstico.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                item {
                    ScreenTitle(selected.displayName, "Alvo: ${selected.ip} • testes reais na sua rede")
                }
                item {
                    SectionCard("Executar", trailing = {
                        if (state.runningDiagnostics) CircularProgressIndicator(modifier = Modifier.width(20.dp), strokeWidth = 2.dp)
                    }) {
                        Text(
                            "O diagnóstico primeiro mostra a rede do celular (Wi-Fi, permissões, IP/sub-rede) e depois testa TCP 55000/8001/8002/9197/8080, API Tizen, SSDP, XML UPnP e, opcionalmente, o handshake legado. " +
                                "O handshake completo faz a TV mostrar o pedido de autorização (até 25 s) e não envia nenhuma tecla.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { vm.runDiagnostics(includeLegacyHandshake = false) },
                            enabled = !state.runningDiagnostics,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Diagnóstico rápido (portas + SSDP + UPnP)")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { vm.runDiagnostics(includeLegacyHandshake = true) },
                            enabled = !state.runningDiagnostics,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Diagnóstico completo (inclui handshake legado)")
                        }
                        if (state.runningDiagnostics) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                state.diagProgress ?: "Executando…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (report != null) {
                item {
                    SectionCard(
                        title = "Relatório • ${report.ip}",
                        trailing = {
                            Text(
                                formatDateTime(report.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    ) {
                        if (report.tvName != null) Text("Nome informado: ${report.tvName}", style = MaterialTheme.typography.bodySmall)
                        if (report.model != null) Text("Modelo: ${report.model}", style = MaterialTheme.typography.bodySmall)
                        if (report.mac != null) Text("MAC: ${report.mac}", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Text("Leitura do relatório", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        for (line in diagnose(report)) {
                            Row(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text("• ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                items(report.checks, key = { it.name + it.target }) { check ->
                    val color = when (check.status) {
                        CheckStatus.OK -> Color(0xFF4CD7A5)
                        CheckStatus.FALHOU -> MaterialTheme.colorScheme.error
                        CheckStatus.INCONCLUSIVO -> Color(0xFFC3B1FF)
                        CheckStatus.NAO_EXECUTADO -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    SectionCard(
                        title = check.name,
                        trailing = { StatusPill(check.status.label, color) }
                    ) {
                        Text(check.target, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(check.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (selected != null) {
                item {
                    SectionCard("Sem relatório") {
                        Text(
                            "Rode o diagnóstico rápido ou completo. O último relatório fica salvo no aparelho e é exibido aqui.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun diagnose(report: DiagnosticReport): List<String> {
    val lines = mutableListOf<String>()
    val legacyOpen = report.legacyPortOpen
    val tizenOpen = report.tizenPortOpen
    val macOk = report.checks.any { it.name == "Endereço MAC (ARP)" && it.status == CheckStatus.OK }

    when {
        legacyOpen -> lines += "Porta 55000 aberta: o protocolo de controle legado existe nesta TV. Se o handshake foi recusado, o firmware pode exigir autorização ou usar outro formato."
        tizenOpen -> lines += "Porta 8001 aberta com API Tizen: este firmware parece ser Tizen (2016+), não o esperado para a J4300. O controle legado pode não existir."
        report.checks.any { it.name == "TCP 55000 (controle legado)" && it.status == CheckStatus.FALHOU } ->
            lines += "Porta 55000 fechada/sem resposta. Sem ela não há controle remoto legado: verifique se a TV está ligada, na mesma rede e com o controle remoto por IP habilitado no menu."
        else -> lines += "Nenhuma porta de controle aberta foi confirmada."
    }

    val handshake = report.checks.firstOrNull { it.name.startsWith("Handshake legado") }
    if (handshake != null) {
        lines += "Handshake: ${handshake.status.label} — ${handshake.detail}"
    }

    val dmr = report.checks.firstOrNull { it.name == "Descrição UPnP" }
    if (dmr != null) {
        lines += if (dmr.detail.contains("DMR=sim")) "DMR anunciado no XML UPnP: envio DLNA provável (teste com MP4 H.264/AAC)."
        else "DMR não apareceu no XML UPnP: o envio DLNA pode falhar; o app ainda tenta a porta 9197."
    }

    val network = report.checks.firstOrNull { it.name == "Rede do celular (Wi-Fi/permissões)" }
    if (network != null) {
        lines += "Rede do celular: ${network.status.label} — ${network.detail}"
    }

    if (macOk) lines += "MAC obtido; ele é salvo no dispositivo para Wake-on-LAN (experimental)."
    if (lines.isEmpty()) lines += "Relatório sem dados suficientes."
    return lines
}
