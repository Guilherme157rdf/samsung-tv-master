package com.guilherme.samsungtvmaster.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.core.ConnectionState
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.KeyButton
import com.guilherme.samsungtvmaster.ui.components.ScreenTitle
import com.guilherme.samsungtvmaster.ui.components.SectionCard
import com.guilherme.samsungtvmaster.ui.components.formatBytes
import kotlin.math.roundToInt

@Composable
fun MediaScreen(state: UiState, vm: MainViewModel) {
    val media = state.media
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickMedia(uri)
    }
    var sliderValue by remember(media.volume) { mutableStateOf((media.volume ?: 0).toFloat()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { ScreenTitle("Mídia na TV", "Vídeo/áudio do celular via DLNA (renderer DMR da TV)") }

        item {
            SectionCard("1. Escolher arquivo no celular") {
                Text(
                    "O arquivo é copiado para o cache do app e servido por um HTTP local com suporte a Range (necessário para vídeo).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { picker.launch(arrayOf("video/*", "audio/*")) },
                    enabled = !media.busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text("  Escolher vídeo ou áudio")
                }
                if (media.fileName != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(media.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(formatBytes(media.fileSize), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (media.serverRunning) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Servidor HTTP ativo: ${media.serverUrl}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                media.serverError?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text("Erro no servidor: $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item {
            SectionCard("2. Enviar para a TV") {
                val device = state.selected
                val canSend = device != null && media.serverRunning && !media.busy
                Text(
                    if (device == null) "Nenhuma TV selecionada."
                    else "Destino: ${device.displayName} (${device.ip}) • controle DLNA: ${state.settings.dmrControlTemplate.replace("%s", device.ip)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { vm.sendMediaToTv() }, enabled = canSend, modifier = Modifier.fillMaxWidth()) {
                    if (media.busy) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.height(0.dp))
                    } else {
                        Icon(Icons.Rounded.Send, contentDescription = null)
                    }
                    Text(if (media.busy) "  Enviando…" else "  Enviar para a TV (DLNA)")
                }
                if (media.dlnaTarget != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Endpoint AVTransport: ${media.dlnaTarget}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (media.transportState != null) {
                    Text("Estado informado: ${media.transportState}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                media.message?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            SectionCard("3. Controles de reprodução e volume") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeyButton("Continuar", icon = Icons.Rounded.PlayArrow, enabled = !media.busy, modifier = Modifier.weight(1f)) { vm.mediaPlay() }
                    KeyButton("Pausar", icon = Icons.Rounded.Pause, enabled = !media.busy, modifier = Modifier.weight(1f)) { vm.mediaPause() }
                    KeyButton("Parar", icon = Icons.Rounded.Stop, enabled = !media.busy, modifier = Modifier.weight(1f)) { vm.mediaStop() }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeyButton("Atualizar estado", icon = Icons.Rounded.Refresh, enabled = !media.busy, modifier = Modifier.weight(1f)) { vm.refreshTransport() }
                    KeyButton(
                        if (media.muted == true) "Mudo: ligado" else "Mudo: desligado",
                        icon = if (media.muted == true) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        enabled = !media.busy,
                        modifier = Modifier.weight(1f)
                    ) { vm.toggleMute() }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Volume do renderer: ${if (media.volume == null) "não consultado" else media.volume.toString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = { vm.setVolume(sliderValue.roundToInt()) },
                    valueRange = 0f..100f,
                    enabled = !media.busy && state.selected != null
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { vm.stopMediaServer() },
                    enabled = media.serverRunning,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) { Text("Encerrar servidor HTTP") }
            }
        }

        item {
            SectionCard("Limites reais deste recurso") {
                Text(
                    "• A TV precisa expor o renderer DLNA (DMR), normalmente na porta 9197; o app tenta primeiro o controlURL do XML UPnP e depois o caminho padrão /dmr/control/.\n" +
                        "• O codec/container precisa ser suportado pela TV (MP4 H.264/AAC e MP3 são os mais seguros; MKV/HEVC podem ser recusados).\n" +
                        "• O celular e a TV precisam estar no mesmo Wi-Fi, sem isolamento de clientes no roteador.\n" +
                        "• O servidor HTTP roda dentro do processo do app: se o Android matar o app, a reprodução para.\n" +
                        "• Não há seek nem playlist nesta versão; os botões acima refletem o que o renderer aceita.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.connection !is ConnectionState.Connected) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Obs.: o envio DLNA não depende da sessão de controle legado (porta 55000) estar conectada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
