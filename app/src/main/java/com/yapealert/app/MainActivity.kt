package com.yapealert.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yapealert.app.engine.RemoteConfigJson
import com.yapealert.app.model.AlertMode
import com.yapealert.app.service.KeepAliveForegroundService
import com.yapealert.app.service.NotificationSimulator
import com.yapealert.app.service.YapeNotificationListenerService
import com.yapealert.app.sync.MidnightSyncJobService
import com.yapealert.app.sync.RemoteConfigSyncManager
import com.yapealert.app.ui.SystemHelpers
import com.yapealert.app.ui.screens.AlertsScreen
import com.yapealert.app.ui.screens.AppsScreen
import com.yapealert.app.ui.screens.HomeScreen
import com.yapealert.app.ui.screens.RegexScreen
import com.yapealert.app.ui.theme.YapeAlertTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as YapeAlertApp
        setContent {
            YapeAlertTheme {
                YapeAlertRoot(app = app)
            }
        }
    }
}

private data class NavTab(val title: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YapeAlertRoot(app: YapeAlertApp) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repo = app.repository
    val player = app.alertPlayer

    val payments by repo.payments.collectAsState()
    val rules by repo.regexRules.collectAsState()
    val monitoredApps by repo.monitoredApps.collectAsState()
    val rawNotifications by repo.rawNotifications.collectAsState()
    val settings by repo.settings.collectAsState()
    val isListenerConnected by repo.listenerConnected.collectAsState()
    val isPlayingAlert by repo.isPlayingAlert.collectAsState()

    var hasNotifAccess by remember {
        mutableStateOf(YapeNotificationListenerService.isNotificationAccessEnabled(context))
    }
    var isIgnoringBattery by remember {
        mutableStateOf(SystemHelpers.isIgnoringBatteryOptimizations(context))
    }
    var hasPostNotif by remember {
        mutableStateOf(SystemHelpers.hasPostNotificationsPermission(context))
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var testerPrefillTitle by remember { mutableStateOf<String?>(null) }
    var testerPrefillBody by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }
    var isMidnightScheduled by remember {
        mutableStateOf(MidnightSyncJobService.isScheduled(context))
    }
    val uiScope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifAccess = YapeNotificationListenerService.isNotificationAccessEnabled(context)
                isIgnoringBattery = SystemHelpers.isIgnoringBatteryOptimizations(context)
                hasPostNotif = SystemHelpers.hasPostNotificationsPermission(context)
                if (hasNotifAccess && !repo.listenerConnected.value) {
                    YapeNotificationListenerService.requestRebindSafe(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val postNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPostNotif = granted
        if (!granted) {
            Toast.makeText(
                context,
                "Permiso de notificaciones denegado (necesario solo para pruebas o modo persistente).",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = SystemHelpers.queryDisplayNameForUri(context, uri)
            repo.updateSettings {
                it.copy(
                    customAudioUri = uri.toString(),
                    customAudioDisplayName = displayName
                )
            }
            Toast.makeText(context, "Audio seleccionado: $displayName", Toast.LENGTH_SHORT).show()
        }
    }

    val tabs = remember {
        listOf(
            NavTab("Inicio", Icons.Default.Home),
            NavTab("Regex", Icons.Default.Code),
            NavTab("Apps", Icons.Default.Apps),
            NavTab("Alertas", Icons.Default.NotificationsActive)
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "YapeAlert"
                            1 -> "Reglas Regex"
                            2 -> "Apps Monitoreadas"
                            else -> "Alertas y Audio"
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            if (isPlayingAlert) {
                ExtendedFloatingActionButton(
                    onClick = { player.stopAll() },
                    icon = { Icon(Icons.Default.Stop, contentDescription = null) },
                    text = { Text("Detener audio") },
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            }
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> HomeScreen(
                    payments = payments,
                    settings = settings,
                    hasNotificationAccess = hasNotifAccess,
                    isListenerConnected = isListenerConnected,
                    isIgnoringBattery = isIgnoringBattery,
                    hasPostNotifPermission = hasPostNotif,
                    onToggleMaster = { enabled ->
                        repo.updateSettings { it.copy(masterEnabled = enabled) }
                    },
                    onOpenListenerSettings = { SystemHelpers.openNotificationListenerSettings(context) },
                    onOpenAppInfo = { SystemHelpers.openAppDetailsSettings(context) },
                    onRequestBatteryWhitelist = { SystemHelpers.requestIgnoreBatteryOptimizations(context) },
                    onRequestPostNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onSimulateNotification = { title, body, pkg ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPostNotif) {
                            postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            Toast.makeText(
                                context,
                                "Concede el permiso de notificaciones y vuelve a presionar 'Enviar ahora'.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            val ok = NotificationSimulator.postSimulatedNotification(context, title, body, pkg)
                            if (ok) {
                                Toast.makeText(context, "Notificación simulada enviada", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "No se pudo publicar la notificación", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onReplayPayment = { payment ->
                        player.enqueuePaymentAlert(
                            senderName = payment.senderName,
                            amount = payment.amount,
                            appLabel = payment.appLabel
                        )
                    },
                    onDeletePayment = { repo.deletePayment(it) },
                    onClearPayments = { repo.clearPayments() },
                    onExportCsv = {
                        val csv = repo.exportPaymentsCsv()
                        SystemHelpers.shareCsvText(context, csv)
                    },
                    onSendToRegexTester = { title, body ->
                        testerPrefillTitle = title
                        testerPrefillBody = body
                        selectedTab = 1
                    }
                )

                1 -> RegexScreen(
                    rules = rules,
                    rawNotifications = rawNotifications,
                    settings = settings,
                    isSyncing = isSyncing,
                    isMidnightScheduled = isMidnightScheduled,
                    prefillTitle = testerPrefillTitle,
                    prefillBody = testerPrefillBody,
                    onClearPrefill = {
                        testerPrefillTitle = null
                        testerPrefillBody = null
                    },
                    onSaveRemoteConfigSettings = { url, autoMidnight, alwaysLatestGist, replaceExisting ->
                        val trimmed = url.trim()
                        repo.updateSettings {
                            it.copy(
                                remoteConfigUrl = trimmed,
                                autoSyncMidnightEnabled = autoMidnight,
                                alwaysLatestGist = alwaysLatestGist,
                                syncReplaceExisting = replaceExisting
                            )
                        }
                        MidnightSyncJobService.syncSchedule(context, autoMidnight, trimmed)
                        isMidnightScheduled = MidnightSyncJobService.isScheduled(context)
                    },
                    onSyncNow = { url ->
                        if (!isSyncing) {
                            isSyncing = true
                            uiScope.launch {
                                val outcome = RemoteConfigSyncManager.syncFromConfiguredUrl(repo, url)
                                isSyncing = false
                                Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onCopyJsonTemplate = {
                        val json = RemoteConfigJson.serialize(monitoredApps, rules)
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("YapeAlert JSON", json))
                        Toast.makeText(
                            context,
                            "Plantilla JSON copiada al portapapeles (lista para pegar en GitHub Gist).",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    onImportPastedJson = { jsonText ->
                        val outcome = RemoteConfigSyncManager.applyJsonText(
                            repository = repo,
                            jsonText = jsonText,
                            replaceExisting = settings.syncReplaceExisting
                        )
                        repo.updateSettings {
                            it.copy(
                                lastSyncTimestamp = System.currentTimeMillis(),
                                lastSyncSuccess = outcome.success,
                                lastSyncMessage = outcome.message
                            )
                        }
                        Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                    },
                    onSaveRule = { repo.saveRegexRule(it) },
                    onToggleRule = { id, en -> repo.toggleRegexRule(id, en) },
                    onDeleteRule = { repo.deleteRegexRule(it) },
                    onMoveRule = { id, up -> repo.moveRegexRule(id, up) },
                    onResetDefaults = { repo.resetDefaultRegexRules() },
                    onClearRawLogs = { repo.clearRawNotifications() }
                )

                2 -> AppsScreen(
                    monitoredApps = monitoredApps,
                    onToggleApp = { pkg, en -> repo.toggleMonitoredApp(pkg, en) },
                    onAddOrUpdateApp = { repo.saveMonitoredApp(it) },
                    onDeleteApp = { repo.deleteMonitoredApp(it) }
                )

                else -> AlertsScreen(
                    settings = settings,
                    isPlayingAlert = isPlayingAlert,
                    isIgnoringBattery = isIgnoringBattery,
                    onUpdateSettings = { repo.updateSettings(it) },
                    onPickCustomAudio = {
                        audioPickerLauncher.launch(arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/*"))
                    },
                    onClearCustomAudio = {
                        repo.updateSettings {
                            it.copy(customAudioUri = null, customAudioDisplayName = null)
                        }
                    },
                    onTestSound = {
                        player.enqueueDirectTest(
                            spokenText = "",
                            modeOverride = AlertMode.SOUND_ONLY
                        )
                    },
                    onTestTts = {
                        player.enqueuePaymentAlert(
                            senderName = "Juan Perez",
                            amount = 25.50,
                            appLabel = "Yape",
                            modeOverride = AlertMode.TTS_ONLY
                        )
                    },
                    onTestFullAlert = {
                        player.enqueuePaymentAlert(
                            senderName = "Juan Perez",
                            amount = 25.50,
                            appLabel = "Yape"
                        )
                    },
                    onStopAlert = { player.stopAll() },
                    onTogglePersistentMode = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPostNotif) {
                            postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        repo.updateSettings { it.copy(persistentModeEnabled = enabled) }
                        KeepAliveForegroundService.sync(context, enabled)
                    },
                    onRequestBatteryWhitelist = { SystemHelpers.requestIgnoreBatteryOptimizations(context) }
                )
            }
        }
    }
}
