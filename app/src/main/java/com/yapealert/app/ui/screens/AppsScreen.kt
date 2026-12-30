package com.yapealert.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.model.MonitoredApp
import com.yapealert.app.ui.InstalledAppInfo
import com.yapealert.app.ui.SystemHelpers
import com.yapealert.app.ui.theme.StatusRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen(
    monitoredApps: List<MonitoredApp>,
    onToggleApp: (String, Boolean) -> Unit,
    onAddOrUpdateApp: (MonitoredApp) -> Unit,
    onDeleteApp: (String) -> Unit
) {
    var showInstalledPicker by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Apps monitoreadas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Solo se analizan las notificaciones de las apps activas aquí. El resto se ignora al instante para mínimo consumo de batería.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showInstalledPicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("App instalada")
                        }
                        OutlinedButton(
                            onClick = { showManualDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paquete manual")
                        }
                    }
                }
            }
        }

        items(monitoredApps, key = { it.packageName }) { app ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = app.enabled,
                        onCheckedChange = { onToggleApp(app.packageName, it) }
                    )
                    if (app.packageName != DefaultConfig.YAPE_PACKAGE) {
                        IconButton(onClick = { onDeleteApp(app.packageName) }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Quitar app",
                                tint = StatusRed
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInstalledPicker) {
        InstalledAppPickerDialog(
            alreadyAdded = monitoredApps.map { it.packageName }.toSet(),
            onDismiss = { showInstalledPicker = false },
            onSelect = { info ->
                onAddOrUpdateApp(MonitoredApp(info.packageName, info.label, enabled = true))
                showInstalledPicker = false
            }
        )
    }

    if (showManualDialog) {
        AddManualPackageDialog(
            onDismiss = { showManualDialog = false },
            onAdd = { pkg, label ->
                onAddOrUpdateApp(MonitoredApp(pkg, label, enabled = true))
                showManualDialog = false
            }
        )
    }
}

@Composable
private fun InstalledAppPickerDialog(
    alreadyAdded: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (InstalledAppInfo) -> Unit
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var search by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { SystemHelpers.loadInstalledApps(context) }
    }

    val filtered = remember(apps, search, showSystemApps) {
        apps.orEmpty().filter { info ->
            (showSystemApps || !info.isSystem) &&
                (search.isBlank() ||
                    info.label.contains(search, ignoreCase = true) ||
                    info.packageName.contains(search, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elegir app instalada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Buscar app o paquete...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { showSystemApps = !showSystemApps }
                ) {
                    Checkbox(checked = showSystemApps, onCheckedChange = { showSystemApps = it })
                    Text("Mostrar apps del sistema", style = MaterialTheme.typography.bodySmall)
                }

                if (apps == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(filtered, key = { it.packageName }) { info ->
                            val exists = info.packageName in alreadyAdded
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(info) }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (exists) "${info.label} (ya agregada)" else info.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = info.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun AddManualPackageDialog(
    onDismiss: () -> Unit,
    onAdd: (packageName: String, label: String) -> Unit
) {
    var packageName by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar paquete manual") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nombre visible (ej. Plin)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it },
                    label = { Text("Nombre del paquete Android") },
                    placeholder = { Text("com.bcp.innovacxion.yapeapp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanPkg = packageName.trim()
                    val cleanLabel = label.trim().ifBlank { cleanPkg }
                    onAdd(cleanPkg, cleanLabel)
                },
                enabled = packageName.trim().contains('.')
            ) {
                Text("Agregar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
