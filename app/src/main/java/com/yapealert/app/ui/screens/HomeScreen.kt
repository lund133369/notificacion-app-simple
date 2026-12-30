package com.yapealert.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.model.AlertSettings
import com.yapealert.app.model.CapturedPayment
import com.yapealert.app.ui.theme.StatusAmber
import com.yapealert.app.ui.theme.StatusGreen
import com.yapealert.app.ui.theme.StatusRed
import com.yapealert.app.ui.theme.YapePurple
import com.yapealert.app.ui.theme.YapePurpleDark
import com.yapealert.app.ui.theme.YapeTeal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    payments: List<CapturedPayment>,
    settings: AlertSettings,
    hasNotificationAccess: Boolean,
    isListenerConnected: Boolean,
    isIgnoringBattery: Boolean,
    hasPostNotifPermission: Boolean,
    onToggleMaster: (Boolean) -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onRequestPostNotif: () -> Unit,
    onSimulateNotification: (title: String, body: String, pkg: String) -> Unit,
    onReplayPayment: (CapturedPayment) -> Unit,
    onDeletePayment: (Long) -> Unit,
    onClearPayments: () -> Unit,
    onExportCsv: () -> Unit,
    onSendToRegexTester: (title: String, body: String) -> Unit
) {
    var filterTodayOnly by remember { mutableStateOf(true) }
    var showSimulatorDialog by remember { mutableStateOf(false) }
    var selectedPayment by remember { mutableStateOf<CapturedPayment?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val startOfToday = remember(payments.size) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val todayPayments = remember(payments, startOfToday) {
        payments.filter { it.timestamp >= startOfToday }
    }
    val todayTotal = remember(todayPayments) { todayPayments.sumOf { it.amount } }
    val displayedPayments = if (filterTodayOnly) todayPayments else payments

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ServiceStatusCard(
                masterEnabled = settings.masterEnabled,
                hasNotificationAccess = hasNotificationAccess,
                isListenerConnected = isListenerConnected,
                isIgnoringBattery = isIgnoringBattery,
                hasPostNotifPermission = hasPostNotifPermission,
                onToggleMaster = onToggleMaster,
                onOpenListenerSettings = onOpenListenerSettings,
                onOpenAppInfo = onOpenAppInfo,
                onRequestBatteryWhitelist = onRequestBatteryWhitelist,
                onRequestPostNotif = onRequestPostNotif
            )
        }

        item {
            TodaySummaryCard(
                todayTotal = todayTotal,
                todayCount = todayPayments.size,
                alertModeLabel = settings.alertMode.label,
                channelLabel = settings.audioChannelMode.label,
                onOpenSimulator = { showSimulatorDialog = true }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterTodayOnly,
                        onClick = { filterTodayOnly = true },
                        label = { Text("Hoy (${todayPayments.size})") }
                    )
                    FilterChip(
                        selected = !filterTodayOnly,
                        onClick = { filterTodayOnly = false },
                        label = { Text("Todos (${payments.size})") }
                    )
                }
                Row {
                    if (payments.isNotEmpty()) {
                        IconButton(onClick = onExportCsv) {
                            Icon(Icons.Default.Share, contentDescription = "Exportar CSV")
                        }
                        IconButton(onClick = { showClearConfirm = true }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Limpiar historial")
                        }
                    }
                }
            }
        }

        if (displayedPayments.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (filterTodayOnly) "Aún no hay yapeos capturados hoy" else "Historial vacío",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Usa 'Simular notificación' arriba para probar la captura en tiempo real, Regex y voz/alarma.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(displayedPayments, key = { it.id }) { payment ->
                PaymentItemCard(
                    payment = payment,
                    onClick = { selectedPayment = payment },
                    onReplay = { onReplayPayment(payment) }
                )
            }
        }
    }

    if (showSimulatorDialog) {
        SimulateNotificationDialog(
            hasNotificationAccess = hasNotificationAccess,
            hasPostNotifPermission = hasPostNotifPermission,
            onDismiss = { showSimulatorDialog = false },
            onSend = { title, body, pkg ->
                onSimulateNotification(title, body, pkg)
                showSimulatorDialog = false
            }
        )
    }

    selectedPayment?.let { payment ->
        PaymentDetailDialog(
            payment = payment,
            onDismiss = { selectedPayment = null },
            onReplay = {
                onReplayPayment(payment)
                selectedPayment = null
            },
            onSendToTester = {
                onSendToRegexTester(payment.rawTitle, payment.rawText)
                selectedPayment = null
            },
            onDelete = {
                onDeletePayment(payment.id)
                selectedPayment = null
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Limpiar historial") },
            text = { Text("¿Eliminar todos los yapeos registrados en el historial local?") },
            confirmButton = {
                TextButton(onClick = {
                    onClearPayments()
                    showClearConfirm = false
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun ServiceStatusCard(
    masterEnabled: Boolean,
    hasNotificationAccess: Boolean,
    isListenerConnected: Boolean,
    isIgnoringBattery: Boolean,
    hasPostNotifPermission: Boolean,
    onToggleMaster: (Boolean) -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onRequestPostNotif: () -> Unit
) {
    val (statusColor, statusTitle, statusSub) = when {
        !hasNotificationAccess -> Triple(
            StatusRed,
            "Falta acceso a notificaciones",
            "Activa YapeAlert en Acceso a notificaciones para capturar yapeos."
        )
        !masterEnabled -> Triple(
            StatusAmber,
            "Escucha en pausa",
            "Activa el interruptor para anunciar nuevos pagos."
        )
        isListenerConnected -> Triple(
            StatusGreen,
            "Activo en segundo plano",
            "Bajo consumo por eventos del sistema (sin sondeo)."
        )
        else -> Triple(
            StatusAmber,
            "Permiso concedido (conectando...)",
            "El sistema vinculará el servicio automáticamente."
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = masterEnabled, onCheckedChange = onToggleMaster)
            }

            if (!hasNotificationAccess) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenListenerSettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Dar acceso")
                    }
                    OutlinedButton(onClick = onOpenAppInfo) {
                        Text("Info app")
                    }
                }
                Text(
                    text = "Tip Android 13+: Si aparece bloqueado al instalar por APK, abre 'Info app' -> menú ⋮ arriba -> 'Permitir ajustes restringidos'.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { if (!isIgnoringBattery) onRequestBatteryWhitelist() },
                    label = {
                        Text(
                            if (isIgnoringBattery) "Batería OK" else "Quitar límite batería",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (isIgnoringBattery) Icons.Default.CheckCircle else Icons.Default.BatteryChargingFull,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (isIgnoringBattery) StatusGreen else StatusAmber
                        )
                    }
                )
                if (!hasPostNotifPermission) {
                    AssistChip(
                        onClick = onRequestPostNotif,
                        label = { Text("Permiso notif. prueba", maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = StatusAmber
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TodaySummaryCard(
    todayTotal: Double,
    todayCount: Int,
    alertModeLabel: String,
    channelLabel: String,
    onOpenSimulator: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(YapePurple, YapePurpleDark)))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = "TOTAL CAPTURADO HOY",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        text = RegexEngine.formatAmountDisplay(todayTotal),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "$todayCount ${if (todayCount == 1) "pago recibido" else "pagos recibidos"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = YapeTeal
                    )
                }
                Button(
                    onClick = onOpenSimulator,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YapeTeal,
                        contentColor = Color(0xFF00251F)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simular", fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
            Text(
                text = "Alerta: $alertModeLabel  •  $channelLabel",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun PaymentItemCard(
    payment: CapturedPayment,
    onClick: () -> Unit,
    onReplay: () -> Unit
) {
    val timeStr = remember(payment.timestamp) {
        SimpleDateFormat("HH:mm:ss  dd/MM", Locale.getDefault()).format(Date(payment.timestamp))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = payment.senderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (payment.isSimulated) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "PRUEBA",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${payment.appLabel}  •  $timeStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = payment.matchedRuleName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = RegexEngine.formatAmountDisplay(payment.amount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.secondary
                )
                IconButton(onClick = onReplay, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Repetir alerta",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimulateNotificationDialog(
    hasNotificationAccess: Boolean,
    hasPostNotifPermission: Boolean,
    onDismiss: () -> Unit,
    onSend: (title: String, body: String, pkg: String) -> Unit
) {
    val samples = remember { DefaultConfig.sampleNotifications() }
    var expanded by remember { mutableStateOf(false) }
    var selectedSample by remember { mutableStateOf(samples.first()) }
    var title by remember { mutableStateOf(samples.first().title) }
    var body by remember { mutableStateOf(samples.first().text) }
    var pkg by remember { mutableStateOf(samples.first().packageName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simular notificación real") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Publica una notificación real en Android para que el servicio en segundo plano la capture, aplique Regex y dispare voz/audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!hasNotificationAccess) {
                    Text(
                        text = "Aviso: Primero otorga 'Acceso a notificaciones' para que el servicio la capture.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusRed
                    )
                }
                if (!hasPostNotifPermission) {
                    Text(
                        text = "Aviso: Falta permiso de notificaciones (Android 13+) para mostrar la notificación de prueba.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedSample.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Plantilla rápida") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        samples.forEach { sample ->
                            DropdownMenuItem(
                                text = { Text(sample.label) },
                                onClick = {
                                    selectedSample = sample
                                    title = sample.title
                                    body = sample.text
                                    pkg = sample.packageName
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título de notificación") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Mensaje / Cuerpo") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(title, body, pkg) },
                enabled = title.isNotBlank() || body.isNotBlank()
            ) {
                Text("Enviar ahora")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun PaymentDetailDialog(
    payment: CapturedPayment,
    onDismiss: () -> Unit,
    onReplay: () -> Unit,
    onSendToTester: () -> Unit,
    onDelete: () -> Unit
) {
    val fullDate = remember(payment.timestamp) {
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(payment.timestamp))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${payment.senderName} • ${RegexEngine.formatAmountDisplay(payment.amount)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Fecha: $fullDate", style = MaterialTheme.typography.bodySmall)
                Text("App: ${payment.appLabel} (${payment.packageName})", style = MaterialTheme.typography.bodySmall)
                Text("Regla Regex: ${payment.matchedRuleName}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Título original:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(payment.rawTitle.ifBlank { "(vacío)" }, style = MaterialTheme.typography.bodySmall)
                Text("Mensaje original:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(payment.rawText.ifBlank { "(vacío)" }, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = onReplay) { Text("Repetir alerta") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSendToTester) { Text("Probar Regex") }
                TextButton(onClick = onDelete) { Text("Eliminar", color = StatusRed) }
            }
        }
    )
}
