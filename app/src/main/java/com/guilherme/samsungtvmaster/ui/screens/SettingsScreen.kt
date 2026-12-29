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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.BuildConfig
import com.guilherme.samsungtvmaster.core.AppSettings
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(state: UiState, vm: MainViewModel, goBack: () -> Unit) {
    val settings = state.settings
    var remoteName by remember(settings) { mutableStateOf(settings.remoteName) }
    var remoteDescription by remember(settings) { mutableStateOf(settings.remoteDescription) }
    var haptics by remember(settings) { mutableStateOf(settings.haptics) }
    var autoReconnect by remember(settings) { mutableStateOf(settings.autoReconnect) }
    var dmrTemplate by remember(settings) { mutableStateOf(settings.dmrControlTemplate) }
    var mediaPortText by remember(settings) { mutableStateOf(settings.mediaPort.toString()) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Configurações") },
            navigationIcon = {
                IconButton(onClick = goBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
                }
            }
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard("Identificação do controle (handshake legado)") {
                    Text(
                        "É o nome que aparece na TV quando ela pede autorização para o controle remoto. A descrição precisa ser compatível com controles Android (\"Android Remote\" é o valor usado por projetos abertos).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = remoteName,
                        onValueChange = { remoteName = it },
                        label = { Text("Nome do controle") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = remoteDescription,
                        onValueChange = { remoteDescription = it },
                        label = { Text("Descrição do controle") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                SectionCard("Comportamento") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Vibração ao tocar nas teclas", style = MaterialTheme.typography.bodyMedium)
                            Text("Feedback tátil curto em cada comando enviado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = haptics, onCheckedChange = { haptics = it })
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Reconectar ao abrir o app", style = MaterialTheme.typography.bodyMedium)
                            Text("Tenta conectar automaticamente na última TV selecionada", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = autoReconnect, onCheckedChange = { autoReconnect = it })
                    }
                }
            }

            item {
                SectionCard("Mídia DLNA") {
                    Text(
                        "O app serve o arquivo em http://IP_DO_CELULAR:PORTA/ e envia essa URL ao renderer da TV. A TV precisa conseguir acessar o celular na mesma rede (sem isolamento de clientes).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = mediaPortText,
                        onValueChange = { mediaPortText = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Porta HTTP local (1024–65535)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dmrTemplate,
                        onValueChange = { dmrTemplate = it },
                        label = { Text("Endpoint SOAP do renderer (%s = IP da TV)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Padrão: http://%s:9197/dmr/control/ — se a descoberta UPnP trouxer um controlURL diferente, ele tem prioridade.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        val port = mediaPortText.toIntOrNull() ?: settings.mediaPort
                        vm.updateSettings(
                            AppSettings(
                                remoteName = remoteName,
                                remoteDescription = remoteDescription,
                                haptics = haptics,
                                autoReconnect = autoReconnect,
                                dmrControlTemplate = dmrTemplate,
                                mediaPort = port
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Salvar configurações") }
            }

            item {
                SectionCard("Dados salvos no aparelho") {
                    Text(
                        "Dispositivos: ${state.devices.size} • Histórico: ${state.history.size} comando(s) • Relatório de diagnóstico: ${if (state.report != null) "salvo" else "nenhum"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { vm.clearHistory() }, enabled = state.history.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Limpar histórico") }
                        OutlinedButton(onClick = { vm.clearReport() }, enabled = state.report != null, modifier = Modifier.weight(1f)) { Text("Limpar relatório") }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { vm.clearDevices() },
                        enabled = state.devices.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Remover todas as TVs salvas") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "O Android pode exigir nova autorização na TV depois de remover e reconectar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionCard("Sobre o app") {
                    Text("TV Master ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Alvo: Samsung UN32J4300AGXZD (J Series 2015). Build ${BuildConfig.VERSION_CODE}. " +
                            "Protocolo legado TCP 55000 compatível com o formato do samsungctl; sem SDK proprietário da Samsung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
