package com.yapealert.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.model.AlertMode
import com.yapealert.app.model.AlertSettings
import com.yapealert.app.model.AudioChannelMode
import kotlin.math.roundToInt

@Composable
fun AlertsScreen(
    settings: AlertSettings,
    isPlayingAlert: Boolean,
    isIgnoringBattery: Boolean,
    onUpdateSettings: ((AlertSettings) -> AlertSettings) -> Unit,
    onPickCustomAudio: () -> Unit,
    onClearCustomAudio: () -> Unit,
    onTestSound: () -> Unit,
    onTestTts: () -> Unit,
    onTestFullAlert: () -> Unit,
    onStopAlert: () -> Unit,
    onTogglePersistentMode: (Boolean) -> Unit,
    onRequestBatteryWhitelist: () -> Unit
) {
    val ttsPreview = remember(settings.ttsTemplate) {
        RegexEngine.renderTtsMessage(
            template = settings.ttsTemplate,
            senderName = "Juan Perez",
            amount = 25.50,
            appLabel = "Yape"
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Alert Mode
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Modo de alerta",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    AlertMode.entries.forEach { mode ->
                        val selected = settings.alertMode == mode
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateSettings { it.copy(alertMode = mode) } },
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onUpdateSettings { it.copy(alertMode = mode) } }
                                )
                                Spacer(Modifier.width(4.dp))
                                Column {
                                    Text(mode.label, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onTestFullAlert,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Probar alerta")
                        }
                        if (isPlayingAlert) {
                            OutlinedButton(onClick = onStopAlert) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Detener")
                            }
                        }
                    }
                }
            }
        }

        // 2. Custom MP3 / WAV Sound
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Sonido / Alarma (MP3 o WAV)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Audio activo: ${settings.customAudioDisplayName ?: "Timbre integrado (yape_chime.wav)"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickCustomAudio,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Elegir MP3/WAV")
                        }
                        OutlinedButton(onClick = onTestSound) {
                            Text("Probar")
                        }
                    }
                    if (settings.customAudioUri != null) {
                        OutlinedButton(
                            onClick = onClearCustomAudio,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Volver al timbre integrado (WAV)")
                        }
                    }

                    Text(
                        text = "Duración máxima del audio:",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Completo", 3 to "3 s", 5 to "5 s", 6 to "6 s", 10 to "10 s", 15 to "15 s")
                            .forEach { (sec, label) ->
                                FilterChip(
                                    selected = settings.maxSoundDurationSec == sec,
                                    onClick = { onUpdateSettings { it.copy(maxSoundDurationSec = sec) } },
                                    label = { Text(label) }
                                )
                            }
                    }
                }
            }
        }

        // 3. TTS Settings
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Voz en tiempo real (TTS)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = onTestTts,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Probar voz")
                        }
                    }

                    OutlinedTextField(
                        value = settings.ttsTemplate,
                        onValueChange = { v -> onUpdateSettings { it.copy(ttsTemplate = v) } },
                        label = { Text("Frase de lectura") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("{nombre}", "{monto}", "{monto_numero}", "{app}").forEach { token ->
                            AssistChip(
                                onClick = {
                                    onUpdateSettings { s ->
                                        val sep = if (s.ttsTemplate.isBlank() || s.ttsTemplate.endsWith(" ")) "" else " "
                                        s.copy(ttsTemplate = s.ttsTemplate + sep + token)
                                    }
                                },
                                label = { Text(token) }
                            )
                        }
                    }

                    Text(
                        text = "Vista previa: \"$ttsPreview\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Velocidad de voz: ${"%.2f".format(settings.ttsSpeechRate)}x",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = settings.ttsSpeechRate,
                        onValueChange = { v -> onUpdateSettings { it.copy(ttsSpeechRate = v) } },
                        valueRange = 0.7f..1.5f
                    )

                    Text(
                        text = "Tono de voz: ${"%.2f".format(settings.ttsPitch)}x",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = settings.ttsPitch,
                        onValueChange = { v -> onUpdateSettings { it.copy(ttsPitch = v) } },
                        valueRange = 0.7f..1.3f
                    )
                }
            }
        }

        // 4. Audio Channel & Volume
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Volumen y modo silencio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    AudioChannelMode.entries.forEach { channel ->
                        val selected = settings.audioChannelMode == channel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateSettings { it.copy(audioChannelMode = channel) } }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onUpdateSettings { it.copy(audioChannelMode = channel) } }
                            )
                            Column {
                                Text(channel.label, fontWeight = FontWeight.SemiBold)
                                Text(
                                    channel.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Forzar volumen temporal", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Sube el volumen durante la alerta y luego restaura el nivel original.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.overrideVolumeEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(overrideVolumeEnabled = enabled) }
                            }
                        )
                    }

                    if (settings.overrideVolumeEnabled) {
                        Text(
                            text = "Nivel temporal: ${settings.overrideVolumePercent}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = settings.overrideVolumePercent.toFloat(),
                            onValueChange = { v ->
                                onUpdateSettings { it.copy(overrideVolumePercent = v.roundToInt()) }
                            },
                            valueRange = 20f..100f
                        )
                    }
                }
            }
        }

        // 5. Background & Low Battery
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Segundo plano y bajo consumo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "YapeAlert usa NotificationListenerService activado únicamente por eventos del sistema (sin ciclos de espera ni consumo constante de CPU). Además libera el motor TTS tras 2 minutos de inactividad.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = onRequestBatteryWhitelist,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isIgnoringBattery) "Optimización de batería desactivada ✓"
                            else "Excluir de optimización de batería (recomendado)"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Modo persistente (notificación silenciosa)", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Actívalo solo si tu celular (Xiaomi/Huawei/Samsung) cierra apps en segundo plano.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.persistentModeEnabled,
                            onCheckedChange = onTogglePersistentMode
                        )
                    }

                    Text(
                        text = "Ventana anti-duplicados:",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 2, 4, 8).forEach { sec ->
                            FilterChip(
                                selected = settings.dedupeWindowSeconds == sec,
                                onClick = { onUpdateSettings { it.copy(dedupeWindowSeconds = sec) } },
                                label = { Text(if (sec == 0) "Off" else "${sec}s") }
                            )
                        }
                    }
                }
            }
        }
    }
}
