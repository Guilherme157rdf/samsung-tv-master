package com.guilherme.samsungtvmaster.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitPointerEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.guilherme.samsungtvmaster.core.ConnectionState
import com.guilherme.samsungtvmaster.core.RemoteKey
import com.guilherme.samsungtvmaster.ui.MainViewModel
import com.guilherme.samsungtvmaster.ui.UiState
import com.guilherme.samsungtvmaster.ui.components.BigIconKey
import com.guilherme.samsungtvmaster.ui.components.ConnectionPill
import com.guilherme.samsungtvmaster.ui.components.KeyButton
import com.guilherme.samsungtvmaster.ui.components.ScreenTitle
import com.guilherme.samsungtvmaster.ui.components.SectionCard
import kotlin.math.abs

@Composable
fun ControlScreen(state: UiState, vm: MainViewModel) {
    val connected = state.connection is ConnectionState.Connected
    val haptics = LocalHapticFeedback.current
    val send: (RemoteKey) -> Unit = { key ->
        if (state.settings.haptics) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        vm.sendKey(key)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ScreenTitle("Controle remoto", state.selected?.let { "${it.displayName} • ${it.ip}" } ?: "Nenhuma TV selecionada")
            }
            ConnectionPill(state.connection)
        }

        when (val c = state.connection) {
            is ConnectionState.AwaitingAuthorization ->
                Banner("Aceite o pedido de acesso na TV (\"${state.settings.remoteName}\"). O app está aguardando.", MaterialTheme.colorScheme.secondaryContainer)
            is ConnectionState.Failed ->
                Banner(c.reason, MaterialTheme.colorScheme.errorContainer)
            is ConnectionState.Connecting ->
                Banner("Conectando…", MaterialTheme.colorScheme.surfaceVariant)
            else -> Unit
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (connected) {
                OutlinedButton(onClick = { vm.disconnect() }, modifier = Modifier.weight(1f)) { Text("Desconectar") }
            } else {
                Button(
                    onClick = { vm.connect() },
                    enabled = state.selected != null && state.connection !is ConnectionState.Connecting,
                    modifier = Modifier.weight(1f)
                ) { Text(if (state.connection is ConnectionState.Connecting) "Conectando…" else "Conectar") }
            }
        }

        SectionCard("Direcional") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BigIconKey(Icons.Rounded.KeyboardArrowUp, "Cima", enabled = connected) { send(RemoteKey.UP) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BigIconKey(Icons.Rounded.KeyboardArrowLeft, "Esquerda", enabled = connected) { send(RemoteKey.LEFT) }
                    Button(
                        onClick = { send(RemoteKey.ENTER) },
                        enabled = connected,
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(78.dp)
                    ) { Text("OK", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    BigIconKey(Icons.Rounded.KeyboardArrowRight, "Direita", enabled = connected) { send(RemoteKey.RIGHT) }
                }
                BigIconKey(Icons.Rounded.KeyboardArrowDown, "Baixo", enabled = connected) { send(RemoteKey.DOWN) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeyButton("Voltar", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.RETURN) }
                    KeyButton("Menu", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.MENU) }
                    KeyButton("Fonte", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.SOURCE) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeyButton("Guia", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.GUIDE) }
                    KeyButton("Ferramentas", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.TOOLS) }
                    KeyButton("Info", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.INFO) }
                }
            }
        }

        SectionCard("Volume e canais") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeyButton("VOL −", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.VOL_DOWN) }
                KeyButton("Mudo", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.MUTE) }
                KeyButton("VOL +", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.VOL_UP) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeyButton("Canal −", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.CH_DOWN) }
                KeyButton("Lista", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.CH_LIST) }
                KeyButton("Canal +", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.CH_UP) }
            }
        }

        SectionCard("Touchpad virtual") {
            TouchpadArea(connected = connected, onKey = send)
            Spacer(Modifier.height(8.dp))
            Text(
                "Toque = OK • arraste = setas • segure = Voltar",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard("Mídia") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BigIconKey(Icons.Rounded.FastRewind, "Retroceder", enabled = connected, size = 52) { send(RemoteKey.REWIND) }
                BigIconKey(Icons.Rounded.PlayArrow, "Play", enabled = connected, size = 52) { send(RemoteKey.PLAY) }
                BigIconKey(Icons.Rounded.Pause, "Pause", enabled = connected, size = 52) { send(RemoteKey.PAUSE) }
                BigIconKey(Icons.Rounded.Stop, "Stop", enabled = connected, size = 52) { send(RemoteKey.STOP) }
                BigIconKey(Icons.Rounded.FastForward, "Avançar", enabled = connected, size = 52) { send(RemoteKey.FAST_FORWARD) }
                BigIconKey(Icons.Rounded.FiberManualRecord, "Gravar", enabled = connected, size = 52) { send(RemoteKey.RECORD) }
            }
        }

        SectionCard("Teclas numéricas") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val digits = listOf(
                    RemoteKey.NUM_1, RemoteKey.NUM_2, RemoteKey.NUM_3, RemoteKey.NUM_4, RemoteKey.NUM_5,
                    RemoteKey.NUM_6, RemoteKey.NUM_7, RemoteKey.NUM_8, RemoteKey.NUM_9, RemoteKey.NUM_0
                )
                for (row in digits.chunked(5)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        for (key in row) {
                            KeyButton(key.label, enabled = connected, modifier = Modifier.weight(1f)) { send(key) }
                        }
                    }
                }
            }
        }

        SectionCard("Teclas coloridas") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeyButton("Vermelho", enabled = connected, accent = Color(0xFFFF6B6B), modifier = Modifier.weight(1f)) { send(RemoteKey.RED) }
                KeyButton("Verde", enabled = connected, accent = Color(0xFF6BDB8A), modifier = Modifier.weight(1f)) { send(RemoteKey.GREEN) }
                KeyButton("Amarelo", enabled = connected, accent = Color(0xFFFFD166), modifier = Modifier.weight(1f)) { send(RemoteKey.YELLOW) }
                KeyButton("Azul", enabled = connected, accent = Color(0xFF6BB8FF), modifier = Modifier.weight(1f)) { send(RemoteKey.BLUE) }
            }
        }

        SectionCard("Sistema e extras") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeyButton("Desligar", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.POWER_OFF) }
                    KeyButton("Smart Hub", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.SMART_HUB) }
                    KeyButton("HDMI", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.HDMI) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeyButton("TV", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.TV) }
                    KeyButton("Sair", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.EXIT) }
                    KeyButton("Favoritos", enabled = connected, modifier = Modifier.weight(1f)) { send(RemoteKey.FAVORITES) }
                }
                for (row in RemoteKey.entries.filter { it.category == com.guilherme.samsungtvmaster.core.KeyCategory.EXTRA }.filter { it != RemoteKey.FAVORITES }.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (key in row) {
                            KeyButton(key.label, enabled = connected, modifier = Modifier.weight(1f)) { send(key) }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        SectionCard("Histórico de comandos", trailing = {
            if (state.history.isNotEmpty()) {
                OutlinedButton(onClick = { vm.clearHistory() }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Limpar") }
            }
        }) {
            if (state.history.isEmpty()) {
                Text(
                    "As teclas enviadas aparecem aqui com o resultado devolvido pela TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (entry in state.history.take(12)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (entry.ok) "✓" else "✕",
                                color = if (entry.ok) Color(0xFF4CD7A5) else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(entry.legacyKey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                if (entry.ok) "aceito" else entry.result.take(40),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Banner(text: String, background: Color) {
    Surface(
        color = background,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TouchpadArea(connected: Boolean, onKey: (RemoteKey) -> Unit) {
    val currentOnKey = rememberUpdatedState(onKey)
    val thresholdPx = with(LocalDensity.current) { 44.dp.toPx() }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startTime = System.currentTimeMillis()
                    var origin = down.position
                    var moved = false
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        val dx = change.position.x - origin.x
                        val dy = change.position.y - origin.y
                        if (abs(dx) > thresholdPx || abs(dy) > thresholdPx) {
                            moved = true
                            val key = if (abs(dx) > abs(dy)) {
                                if (dx > 0) RemoteKey.RIGHT else RemoteKey.LEFT
                            } else {
                                if (dy > 0) RemoteKey.DOWN else RemoteKey.UP
                            }
                            currentOnKey.value(key)
                            origin = change.position
                        }
                        change.consume()
                    }
                    if (released && !moved) {
                        val duration = System.currentTimeMillis() - startTime
                        currentOnKey.value(if (duration >= 450) RemoteKey.RETURN else RemoteKey.ENTER)
                    }
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (connected) "Toque, arraste ou segure aqui" else "Conecte-se para usar o touchpad",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
