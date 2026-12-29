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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.core.TvDevice
import com.guilherme.samsungtvmaster.discovery.LocalNetworkInfo
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.ScreenTitle
import com.guilherme.samsungtvmaster.ui.components.SectionCard
import com.guilherme.samsungtvmaster.ui.components.StatusPill
import com.guilherme.samsungtvmaster.ui.components.formatDateTime

@Composable
fun DevicesScreen(state: UiState, vm: MainViewModel) {
    var ip by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    val context = LocalContext.current
    var pendingDiscover by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (pendingDiscover) {
            pendingDiscover = false
            vm.discover()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { ScreenTitle("Dispositivos", "SSDP/UPnP na rede local ou cadastro manual por IP") }

        item {
            SectionCard("Procurar na rede", trailing = {
                if (state.discovering) CircularProgressIndicator(modifier = Modifier.width(20.dp), strokeWidth = 2.dp)
            }) {
                Text(
                    "Envia M-SEARCH em 239.255.255.250:1900, lê o XML de descrição de cada resposta e filtra TVs Samsung e renderers de mídia. Se o SSDP não responder, varre a sub-rede em TCP 55000/9197. Requer celular e TV no mesmo Wi-Fi; Bluetooth não é usado nem necessário.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val missing = LocalNetworkInfo.missingRuntimePermissions(context)
                        if (missing.isEmpty()) {
                            vm.discover()
                        } else {
                            pendingDiscover = true
                            permissionLauncher.launch(missing.toTypedArray())
                        }
                    },
                    enabled = !state.discovering,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.discovering) "Procurando…" else "Procurar TVs")
                }
                if (state.discoveryMessages.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    for (msg in state.discoveryMessages) {
                        Text("• $msg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item {
            SectionCard("Adicionar manualmente") {
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("IP da TV (ex.: 192.168.18.239)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mac,
                    onValueChange = { mac = it },
                    label = { Text("MAC para Wake-on-LAN (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        vm.addManualDevice(ip, name, mac)
                        if (ip.isNotBlank()) {
                            ip = ""
                            name = ""
                            mac = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Salvar dispositivo")
                }
            }
        }

        item {
            Text(
                "Salvos (${state.devices.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.devices.isEmpty()) {
            item {
                SectionCard("Nenhuma TV salva") {
                    Text(
                        "Use 'Procurar TVs' ou cadastre o IP manualmente. O IP pode mudar por DHCP: a descoberta atualiza o mesmo UDN salvo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(state.devices, key = { it.udn }) { device ->
            DeviceCard(
                device = device,
                selected = state.selected?.udn == device.udn,
                onSelect = { vm.selectDevice(device) },
                onRemove = { vm.removeDevice(device) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DeviceCard(device: TvDevice, selected: Boolean, onSelect: () -> Unit, onRemove: () -> Unit) {
    SectionCard(
        title = device.displayName,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) StatusPill("Selecionada", MaterialTheme.colorScheme.primary)
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Remover", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("IP: ${device.ip}", style = MaterialTheme.typography.bodyMedium)
                if (device.model.isNotBlank()) Text("Modelo: ${device.model}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (device.manufacturer.isNotBlank()) Text("Fabricante: ${device.manufacturer}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (device.mac != null) Text("MAC: ${device.mac}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Fonte: ${device.source.label} ${if (device.isRenderer) "• DMR detectado" else "• DMR não anunciado"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "UDN: ${device.udn}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    "Último contato: ${formatDateTime(device.lastSeen)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onSelect, enabled = !selected, modifier = Modifier.fillMaxWidth()) {
            Text(if (selected) "TV atual" else "Selecionar e conectar")
        }
    }
}
