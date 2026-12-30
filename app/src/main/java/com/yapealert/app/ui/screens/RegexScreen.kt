package com.yapealert.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.engine.RemoteConfigJson
import com.yapealert.app.model.AlertSettings
import com.yapealert.app.model.MatchTarget
import com.yapealert.app.model.RawNotificationEntry
import com.yapealert.app.model.RegexRule
import com.yapealert.app.ui.theme.StatusAmber
import com.yapealert.app.ui.theme.StatusGreen
import com.yapealert.app.ui.theme.StatusRed
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun RegexScreen(
    rules: List<RegexRule>,
    rawNotifications: List<RawNotificationEntry>,
    settings: AlertSettings,
    isSyncing: Boolean,
    isMidnightScheduled: Boolean,
    prefillTitle: String?,
    prefillBody: String?,
    onClearPrefill: () -> Unit,
    onSaveRemoteConfigSettings: (url: String, autoMidnight: Boolean, alwaysLatestGist: Boolean, replaceExisting: Boolean) -> Unit,
    onSyncNow: (url: String) -> Unit,
    onCopyJsonTemplate: () -> Unit,
    onImportPastedJson: (jsonText: String) -> Unit,
    onSaveRule: (RegexRule) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
    onMoveRule: (String, Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onClearRawLogs: () -> Unit
) {
    var testTitle by remember { mutableStateOf("Confirmación de Pago") }
    var testBody by remember {
        mutableStateOf("Yape! Juan Carlos Perez te envió un pago por S/ 25.50. El cód. de seguridad es: 482")
    }
    var testPackage by remember { mutableStateOf(DefaultConfig.YAPE_PACKAGE) }
    var editingRule by remember { mutableStateOf<RegexRule?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }

    LaunchedEffect(prefillTitle, prefillBody) {
        if (prefillTitle != null || prefillBody != null) {
            testTitle = prefillTitle.orEmpty()
            testBody = prefillBody.orEmpty()
            onClearPrefill()
        }
    }

    val liveMatch = remember(testPackage, testTitle, testBody, rules) {
        RegexEngine.evaluate(
            packageName = testPackage,
            title = testTitle,
            text = testBody,
            rules = rules
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Remote JSON / Gist Sync Card
        item {
            RemoteConfigSyncCard(
                settings = settings,
                isSyncing = isSyncing,
                isMidnightScheduled = isMidnightScheduled,
                onSaveSettings = onSaveRemoteConfigSettings,
                onSyncNow = onSyncNow,
                onCopyJsonTemplate = onCopyJsonTemplate,
                onOpenPasteJson = { showPasteJsonDialog = true }
            )
        }

        // 2. Live Regex Tester
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Probador de Regex en vivo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DefaultConfig.sampleNotifications().forEach { sample ->
                            AssistChip(
                                onClick = {
                                    testTitle = sample.title
                                    testBody = sample.text
                                    testPackage = sample.packageName
                                },
                                label = { Text(sample.label, maxLines = 1) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = testTitle,
                        onValueChange = { testTitle = it },
                        label = { Text("Título de prueba") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = testBody,
                        onValueChange = { testBody = it },
                        label = { Text("Texto / mensaje de prueba") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (liveMatch != null) {
                        val ttsPreview = RegexEngine.renderTtsMessage(
                            template = settings.ttsTemplate,
                            senderName = liveMatch.senderName,
                            amount = liveMatch.amount,
                            appLabel = "Yape"
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StatusGreen.copy(alpha = 0.12f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Coincide: ${liveMatch.rule.name}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen
                                )
                            }
                            Text(
                                text = "Nombre: ${liveMatch.senderName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Monto: ${RegexEngine.formatAmountDisplay(liveMatch.amount)} (raw: ${liveMatch.amountRaw})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "TTS: \"$ttsPreview\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StatusRed.copy(alpha = 0.10f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = StatusRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Ninguna regla activa coincide con este texto (paquete: $testPackage).",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed
                            )
                        }
                    }
                }
            }
        }

        // 3. Rules list header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reglas Regex (${rules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restaurar")
                    }
                    Button(
                        onClick = { showCreateDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nueva")
                    }
                }
            }
        }

        itemsIndexed(rules, key = { _, r -> r.id }) { index, rule ->
            RegexRuleCard(
                rule = rule,
                orderIndex = index + 1,
                canMoveUp = index > 0,
                canMoveDown = index < rules.lastIndex,
                onToggle = { onToggleRule(rule.id, it) },
                onMoveUp = { onMoveRule(rule.id, true) },
                onMoveDown = { onMoveRule(rule.id, false) },
                onEdit = { editingRule = rule },
                onDelete = { onDeleteRule(rule.id) }
            )
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notificaciones recientes (Diagnóstico)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Últimas notificaciones recibidas de apps monitoreadas para ajustar tus Regex.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (rawNotifications.isNotEmpty()) {
                    TextButton(onClick = onClearRawLogs) { Text("Limpiar") }
                }
            }
        }

        if (rawNotifications.isEmpty()) {
            item {
                Text(
                    text = "Aún no se han recibido notificaciones de apps monitoreadas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(rawNotifications, key = { _, item -> item.id }) { _, entry ->
                RawNotificationCard(
                    entry = entry,
                    onLoadInTester = {
                        testTitle = entry.title
                        testBody = entry.text
                        testPackage = entry.packageName
                    }
                )
            }
        }
    }

    if (showCreateDialog) {
        RegexRuleEditorDialog(
            initialRule = null,
            onDismiss = { showCreateDialog = false },
            onSave = { rule ->
                onSaveRule(rule)
                showCreateDialog = false
            }
        )
    }

    editingRule?.let { rule ->
        RegexRuleEditorDialog(
            initialRule = rule,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                onSaveRule(updated)
                editingRule = null
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Restaurar Regex por defecto") },
            text = { Text("Esto reemplazará las reglas actuales por los patrones predeterminados de Yape Perú y Plin.") },
            confirmButton = {
                TextButton(onClick = {
                    onResetDefaults()
                    showResetConfirm = false
                }) { Text("Restaurar") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    if (showPasteJsonDialog) {
        PasteJsonDialog(
            onDismiss = { showPasteJsonDialog = false },
            onImport = { json ->
                onImportPastedJson(json)
                showPasteJsonDialog = false
            }
        )
    }
}

@Composable
private fun RemoteConfigSyncCard(
    settings: AlertSettings,
    isSyncing: Boolean,
    isMidnightScheduled: Boolean,
    onSaveSettings: (url: String, autoMidnight: Boolean, alwaysLatestGist: Boolean, replaceExisting: Boolean) -> Unit,
    onSyncNow: (url: String) -> Unit,
    onCopyJsonTemplate: () -> Unit,
    onOpenPasteJson: () -> Unit
) {
    var urlInput by remember { mutableStateOf(settings.remoteConfigUrl) }
    var showAdvanced by remember { mutableStateOf(false) }

    LaunchedEffect(settings.remoteConfigUrl) {
        if (settings.remoteConfigUrl != urlInput.trim()) {
            urlInput = settings.remoteConfigUrl
        }
    }

    LaunchedEffect(urlInput) {
        val trimmed = urlInput.trim()
        if (trimmed != settings.remoteConfigUrl) {
            delay(400L)
            onSaveSettings(
                trimmed,
                settings.autoSyncMidnightEnabled,
                settings.alwaysLatestGist,
                settings.syncReplaceExisting
            )
        }
    }

    val normalizedPreview = remember(urlInput, settings.alwaysLatestGist) {
        RemoteConfigJson.normalizeUrl(urlInput, settings.alwaysLatestGist)
    }
    val wasNormalized = normalizedPreview.isNotBlank() && normalizedPreview != urlInput.trim()

    val lastSyncTime = remember(settings.lastSyncTimestamp) {
        if (settings.lastSyncTimestamp > 0L) {
            SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(settings.lastSyncTimestamp))
        } else {
            null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Actualizar Regex por URL / Gist",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isMidnightScheduled) {
                            "Auto-actualización diaria a medianoche (00:00) activa"
                        } else {
                            "Pega tu enlace de GitHub Gist JSON para actualizar apps y regex"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMidnightScheduled) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showAdvanced = !showAdvanced }) {
                    Icon(
                        if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Opciones de sincronización"
                    )
                }
            }

            OutlinedTextField(
                value = urlInput,
                onValueChange = { newUrl -> urlInput = newUrl },
                label = { Text("URL JSON (GitHub Gist raw o cualquier HTTPS)") },
                placeholder = { Text("https://gist.githubusercontent.com/usuario/id/raw/rules.json") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (wasNormalized) {
                Text(
                    text = "Usando última revisión del Gist: $normalizedPreview",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusGreen
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSaveSettings(
                            urlInput,
                            settings.autoSyncMidnightEnabled,
                            settings.alwaysLatestGist,
                            settings.syncReplaceExisting
                        )
                        onSyncNow(urlInput)
                    },
                    enabled = !isSyncing && urlInput.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Descargando...")
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Actualizar ahora")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyJsonTemplate,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copiar JSON", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenPasteJson,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pegar JSON", maxLines = 1)
                }
            }

            if (showAdvanced) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Auto-actualizar a medianoche (00:00)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Tarea de bajo consumo (solo con internet; sobrevive reinicios).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.autoSyncMidnightEnabled,
                        onCheckedChange = { enabled ->
                            onSaveSettings(urlInput, enabled, settings.alwaysLatestGist, settings.syncReplaceExisting)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Siempre última versión del Gist", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Quita el hash del commit del enlace raw para leer tus cambios futuros.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.alwaysLatestGist,
                        onCheckedChange = { enabled ->
                            onSaveSettings(urlInput, settings.autoSyncMidnightEnabled, enabled, settings.syncReplaceExisting)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reemplazar apps y reglas", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Si se desactiva, combina sin borrar reglas locales.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.syncReplaceExisting,
                        onCheckedChange = { enabled ->
                            onSaveSettings(urlInput, settings.autoSyncMidnightEnabled, settings.alwaysLatestGist, enabled)
                        }
                    )
                }
            }

            if (lastSyncTime != null && settings.lastSyncMessage.isNotBlank()) {
                val bg = if (settings.lastSyncSuccess) StatusGreen.copy(alpha = 0.12f) else StatusRed.copy(alpha = 0.10f)
                val fg = if (settings.lastSyncSuccess) StatusGreen else StatusRed
                Text(
                    text = "$lastSyncTime • ${settings.lastSyncMessage}",
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun PasteJsonDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var jsonText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importar configuración JSON") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pega aquí el JSON con tus apps y reglas Regex. Se validará cada patrón antes de aplicarse.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    label = { Text("Contenido JSON") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(jsonText) },
                enabled = jsonText.isNotBlank()
            ) { Text("Aplicar JSON") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun RegexRuleCard(
    rule: RegexRule,
    orderIndex: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#$orderIndex",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Switch(checked = rule.enabled, onCheckedChange = onToggle)
            }

            Text(
                text = rule.pattern,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(rule.targetField.label)
                        if (rule.packageFilter.isNotBlank()) {
                            append(" • ")
                            append(rule.packageFilter)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Subir prioridad", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Bajar prioridad", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar", modifier = Modifier.size(18.dp), tint = StatusRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun RawNotificationCard(
    entry: RawNotificationEntry,
    onLoadInTester: () -> Unit
) {
    val time = remember(entry.timestamp) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestamp))
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.appLabel} • $time",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (entry.matched) "MATCH" else "NO MATCH",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.matched) StatusGreen else StatusAmber,
                    fontWeight = FontWeight.Bold
                )
            }
            if (entry.title.isNotBlank()) {
                Text("Título: ${entry.title}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Texto: ${entry.text}", style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.matchedSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onLoadInTester, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Cargar en probador")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegexRuleEditorDialog(
    initialRule: RegexRule?,
    onDismiss: () -> Unit,
    onSave: (RegexRule) -> Unit
) {
    var name by remember { mutableStateOf(initialRule?.name ?: "") }
    var pattern by remember {
        mutableStateOf(
            initialRule?.pattern
                ?: """(?i)(?<nombre>[^\n]+?)\s+te\s+envi[oó]\s+s/\.?\s*(?<monto>\d+(?:[.,]\d{1,2})?)"""
        )
    }
    var target by remember { mutableStateOf(initialRule?.targetField ?: MatchTarget.BODY_THEN_COMBINED) }
    var packageFilter by remember { mutableStateOf(initialRule?.packageFilter ?: "") }
    var targetDropdownOpen by remember { mutableStateOf(false) }

    val validation = remember(pattern) { RegexEngine.validatePattern(pattern) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialRule == null) "Nueva regla Regex" else "Editar regla Regex") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre descriptivo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Expresión regular (grupos (?<nombre>...) y (?<monto>...))") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    minLines = 3,
                    maxLines = 6,
                    isError = !validation.isValid,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!validation.isValid && validation.errorMessage != null) {
                    Text(
                        text = validation.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusRed
                    )
                } else if (validation.warningMessage != null) {
                    Text(
                        text = validation.warningMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = targetDropdownOpen,
                    onExpandedChange = { targetDropdownOpen = !targetDropdownOpen }
                ) {
                    OutlinedTextField(
                        value = target.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Campo a evaluar") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetDropdownOpen) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = targetDropdownOpen,
                        onDismissRequest = { targetDropdownOpen = false }
                    ) {
                        MatchTarget.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    target = option
                                    targetDropdownOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = packageFilter,
                    onValueChange = { packageFilter = it },
                    label = { Text("Paquete específico (opcional, vacío = todas)") },
                    placeholder = { Text(DefaultConfig.YAPE_PACKAGE) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalRule = RegexRule(
                        id = initialRule?.id ?: "custom_${UUID.randomUUID().toString().take(8)}",
                        name = name.trim().ifBlank { "Regla personalizada" },
                        pattern = pattern.trim(),
                        targetField = target,
                        packageFilter = packageFilter.trim(),
                        enabled = initialRule?.enabled ?: true,
                        priority = initialRule?.priority ?: 0,
                        isDefault = initialRule?.isDefault ?: false
                    )
                    onSave(finalRule)
                },
                enabled = validation.isValid && pattern.isNotBlank()
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
