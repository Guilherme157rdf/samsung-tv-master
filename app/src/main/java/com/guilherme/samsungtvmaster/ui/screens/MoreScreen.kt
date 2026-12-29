package com.guilherme.samsungtvmaster.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.domain.Capabilities
import com.guilherme.samsungtvmaster.ui.components.ScreenTitle
import com.guilherme.samsungtvmaster.ui.components.SectionCard

@Composable
fun MoreScreen(navigate: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTitle("Mais", "Compatibilidade, apps, diagnóstico e configurações")

        NavRow(
            icon = Icons.Rounded.FactCheck,
            title = "Compatibilidade com a J4300",
            subtitle = "O que funciona, o que é provável e o que não existe neste modelo"
        ) { navigate("compat") }

        NavRow(
            icon = Icons.Rounded.Apps,
            title = "Apps e Smart Hub",
            subtitle = "Atalho para o Smart Hub e caminho para o Screen Mirroring do Android"
        ) { navigate("apps") }

        NavRow(
            icon = Icons.Rounded.BugReport,
            title = "Diagnóstico da TV",
            subtitle = "Testa portas, SSDP, XML UPnP e (opcional) o handshake legado, com relatório"
        ) { navigate("diagnostics") }

        NavRow(
            icon = Icons.Rounded.Settings,
            title = "Configurações",
            subtitle = "Nome exibido na TV, MAC, porta HTTP de mídia, endereço DMR e limpeza de dados"
        ) { navigate("settings") }

        SectionCard("Sobre") {
            Text(
                "TV Master • controle local para Samsung UN32J4300AGXZD (J Series 2015, 1366x768). " +
                    "Sem nuvem, sem conta, sem anúncios: tudo acontece entre o celular e a TV na rede local.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.padding(top = 8.dp))
            Text(
                "Modelo alvo: ${Capabilities.TARGET_MODEL}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.padding(top = 6.dp))
            Text(
                "Nenhum recurso foi confirmado em uma TV física durante o desenvolvimento. " +
                    "Use o Diagnóstico na sua rede para obter evidência real antes de concluir o que o aparelho aceita.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
