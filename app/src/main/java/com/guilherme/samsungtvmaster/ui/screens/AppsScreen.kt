package com.guilherme.samsungtvmaster.ui.screens

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.core.ConnectionState
import com.guilherme.samsungtvmaster.core.RemoteKey
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.ConnectionPill
import com.guilherme.samsungtvmaster.ui.components.LevelPill
import com.guilherme.samsungtvmaster.ui.components.SectionCard
import com.guilherme.samsungtvmaster.domain.Capabilities

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(state: UiState, vm: MainViewModel, goBack: () -> Unit) {
    val context = LocalContext.current
    val connected = state.connection is ConnectionState.Connected

    fun openCastSettings() {
        val candidates = listOf(
            Intent("android.settings.CAST_SETTINGS"),
            Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
            Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // tenta o próximo
            }
        }
        Toast.makeText(context, "Não foi possível abrir as configurações de transmissão neste Android", Toast.LENGTH_LONG).show()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Apps e Smart Hub") },
            navigationIcon = {
                IconButton(onClick = goBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
                }
            },
            actions = { ConnectionPill(state.connection, Modifier.padding(end = 8.dp)) }
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard("Smart Hub / Samsung Apps (na TV)", trailing = {
                    LevelPill(Capabilities.byId.getValue("smart_hub").level)
                }) {
                    Text(
                        "A J4300 abre o Smart Hub pelo botão correspondente do controle. O app envia a tecla KEY_CONTENTS pela conexão legada; " +
                            "navegar entre os apps é feito pelo controle direcional.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { vm.sendKey(RemoteKey.SMART_HUB) },
                        enabled = connected,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (connected) "Abrir Smart Hub na TV" else "Conecte-se para abrir o Smart Hub")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { vm.sendKey(RemoteKey.MENU) }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Menu") }
                        OutlinedButton(onClick = { vm.sendKey(RemoteKey.TOOLS) }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Ferramentas") }
                        OutlinedButton(onClick = { vm.sendKey(RemoteKey.RETURN) }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Voltar") }
                    }
                }
            }

            item {
                SectionCard("Listar, instalar ou abrir apps individualmente", trailing = {
                    LevelPill(Capabilities.byId.getValue("app_management").level)
                }) {
                    Text(
                        "Não existe API conhecida no protocolo legado (pré-Tizen) para listar, instalar, desinstalar ou iniciar um app específico. " +
                            "A API de aplicativos pertence ao ecossistema Tizen 2016+ (porta 8001), que a J4300 não usa. " +
                            "Por isso não há botões de YouTube/Netflix aqui: eles não teriam como funcionar de forma confiável neste modelo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionCard("Enviar tela do celular (Screen Mirroring)", trailing = {
                    LevelPill(Capabilities.byId.getValue("screen_mirroring").level)
                }) {
                    Text(
                        "A TV tem Screen Mirroring (Miracast), mas o Android não oferece API pública para um app iniciar a transmissão. " +
                            "O caminho correto é o menu de transmissão/espelhamento do próprio Android, com a TV no modo Screen Mirroring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { openCastSettings() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Cast, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir configurações de transmissão do Android")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Alternativa sem espelhar a tela: use a aba Mídia para enviar um vídeo/áudio por DLNA, ou o botão Fonte (KEY_SOURCE) para escolher HDMI/TV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionCard("Envio de texto (teclado na TV)", trailing = {
                    LevelPill(Capabilities.byId.getValue("text_input").level)
                }) {
                    Text(
                        "O protocolo legado só expõe teclas KEY_*. Para digitar, use as teclas numéricas e o direcional no Controle. " +
                            "Não há teclado virtual na TV nesta geração.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
