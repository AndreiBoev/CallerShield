package com.example.callershieldapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.callershieldapp.ui.screens.HistoryScreen
import com.example.callershieldapp.ui.screens.ProtectionScreen
import com.example.callershieldapp.ui.screens.SettingsScreen
import com.example.callershieldapp.ui.theme.CallerShieldAppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val requestCallScreeningRole = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNeededPermissions()
        maybeRequestCallScreeningRole()
        setContent {
            CallerShieldAppTheme {
                CallerShieldAppRoot(
                    onRequestRuntimePermissions = { requestNeededPermissions() },
                    onRequestCallScreening = { maybeRequestCallScreeningRole(force = true) },
                    onRequestOverlayPermission = { openOverlayPermissionSettings() }
                )
            }
        }
    }

    private fun requestNeededPermissions() {
        val permissions = mutableListOf<String>()
        if (!hasPermission(this, Manifest.permission.READ_PHONE_STATE)) {
            permissions.add(Manifest.permission.READ_PHONE_STATE)
        }
        if (!hasPermission(this, Manifest.permission.READ_CALL_LOG)) {
            permissions.add(Manifest.permission.READ_CALL_LOG)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(this, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (permissions.isNotEmpty()) {
            requestPermissions.launch(permissions.toTypedArray())
        }
    }

    private fun maybeRequestCallScreeningRole(force: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val roleManager = getSystemService(RoleManager::class.java) ?: return
        if (!roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) return
        if (!force && roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) return
        requestCallScreeningRole.launch(
            roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        )
    }

    private fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }
}

private enum class AppTab(val label: String, val icon: ImageVector) {
    PROTECTION("Защита", Icons.Rounded.Home),
    HISTORY("История", Icons.AutoMirrored.Rounded.List),
    SETTINGS("Настройки", Icons.Rounded.Settings)
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun hasNotificationsPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        true
    }

private fun hasCallScreeningRole(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
}

@Composable
fun CallerShieldAppRoot(
    onRequestRuntimePermissions: () -> Unit,
    onRequestCallScreening: () -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(AppTab.PROTECTION) }
    var serverUrl by remember { mutableStateOf("") }
    var serverBotUsername by remember { mutableStateOf("") }
    var serverApiKey by remember { mutableStateOf("") }
    var autoLookupOnCall by remember { mutableStateOf(true) }
    var overlayEnabled by remember { mutableStateOf(true) }
    var botToken by remember { mutableStateOf("") }
    var chatId by remember { mutableStateOf("") }

    var lastBotResult by remember { mutableStateOf("") }
    var requestHistory by remember { mutableStateOf<List<TelegramConfig.RequestEntry>>(emptyList()) }

    var phoneStateGranted by remember { mutableStateOf(false) }
    var callLogGranted by remember { mutableStateOf(false) }
    var notificationsGranted by remember { mutableStateOf(true) }
    var callScreeningGranted by remember { mutableStateOf(false) }
    var overlayPermissionGranted by remember { mutableStateOf(false) }

    var serverHealthy by remember { mutableStateOf<Boolean?>(null) }
    var telegramLoggedIn by remember { mutableStateOf(false) }
    var serverDefaultBot by remember { mutableStateOf("") }
    var serverHealthStatusText by remember { mutableStateOf("") }
    var isCheckingHealth by remember { mutableStateOf(false) }
    var isManualLookupInProgress by remember { mutableStateOf(false) }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun refreshConfigAndHistory() {
        serverUrl = TelegramConfig.getServerUrl(context)
        serverBotUsername = TelegramConfig.getServerBotUsername(context)
        serverApiKey = TelegramConfig.getServerApiKey(context)
        autoLookupOnCall = TelegramConfig.isAutoLookupOnCallEnabled(context)
        overlayEnabled = TelegramConfig.isOverlayEnabled(context)
        botToken = TelegramConfig.getBotToken(context)
        chatId = TelegramConfig.getChatId(context)
        requestHistory = TelegramConfig.getHistory(context)
        lastBotResult = TelegramConfig.getLastResult(context)
    }

    fun refreshPermissions() {
        phoneStateGranted = hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        callLogGranted = hasPermission(context, Manifest.permission.READ_CALL_LOG)
        notificationsGranted = hasNotificationsPermission(context)
        callScreeningGranted = hasCallScreeningRole(context)
        overlayPermissionGranted = CallerOverlayController.canDrawOverlays(context)
    }

    fun runHealthCheck(showToastOnFail: Boolean = false) {
        if (!TelegramConfig.hasServerConfigured(context)) {
            serverHealthy = false
            telegramLoggedIn = false
            serverHealthStatusText = context.getString(R.string.server_url_missing_message)
            return
        }
        isCheckingHealth = true
        serverHealthy = null
        serverHealthStatusText = context.getString(R.string.server_health_checking)
        ServerClient.checkHealth(context) { result ->
            isCheckingHealth = false
            when (result) {
                is ServerProtocol.HealthResult.Healthy -> {
                    serverHealthy = true
                    telegramLoggedIn = result.loggedIn
                    serverDefaultBot = result.defaultBot
                    val authLabel = if (result.loggedIn) {
                        context.getString(R.string.server_health_logged_in_yes)
                    } else {
                        context.getString(R.string.server_health_logged_in_no)
                    }
                    serverHealthStatusText = context.getString(
                        R.string.server_health_ok,
                        result.mode,
                        authLabel,
                        result.defaultBot.ifBlank { "—" }
                    )
                }
                is ServerProtocol.HealthResult.Unhealthy -> {
                    serverHealthy = false
                    telegramLoggedIn = false
                    serverHealthStatusText = result.message
                    if (showToastOnFail) showMessage(result.message)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshConfigAndHistory()
        refreshPermissions()
        runHealthCheck()
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            refreshConfigAndHistory()
            refreshPermissions()
            runHealthCheck()
        }
    }

    DisposableEffect(Unit) {
        val listener = {
            requestHistory = TelegramConfig.getHistory(context)
            lastBotResult = TelegramConfig.getLastResult(context)
        }
        TelegramConfig.addChangeListener(listener)
        onDispose { TelegramConfig.removeChangeListener(listener) }
    }

    BackHandler(enabled = currentTab != AppTab.PROTECTION) {
        currentTab = AppTab.PROTECTION
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(imageVector = tab.icon, contentDescription = null) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.PROTECTION -> ProtectionScreen(
                    callReady = phoneStateGranted && callScreeningGranted,
                    overlayReady = overlayPermissionGranted,
                    serverHealthy = serverHealthy,
                    telegramLoggedIn = telegramLoggedIn,
                    activeBot = serverBotUsername.ifBlank { serverDefaultBot },
                    isCheckingHealth = isCheckingHealth,
                    isManualLookupInProgress = isManualLookupInProgress,
                    latestEntry = requestHistory.firstOrNull(),
                    lastBotResult = lastBotResult,
                    onRefreshHealth = { runHealthCheck(showToastOnFail = true) },
                    onFixPermissions = {
                        if (!overlayPermissionGranted) {
                            onRequestOverlayPermission()
                        } else {
                            currentTab = AppTab.SETTINGS
                        }
                    },
                    onSimulateIncomingCall = { rawPhone ->
                        if (!overlayPermissionGranted) {
                            showMessage("Разрешите показ поверх других окон для поп-апа")
                            onRequestOverlayPermission()
                        } else {
                            val targetPhone = ServerProtocol.normalizePhone(rawPhone)
                                .ifBlank { "+79991234567" }
                            IncomingCallCoordinator.simulateIncomingCall(context, targetPhone)
                        }
                    },
                    onManualLookup = { rawPhone ->
                        if (TelegramConfig.hasServerConfigured(context)) {
                            isManualLookupInProgress = true
                            ServerClient.lookupNumber(context, rawPhone) { result ->
                                isManualLookupInProgress = false
                                val msg = when (result) {
                                    is ServerProtocol.LookupResult.Success ->
                                        context.getString(R.string.server_lookup_done_toast, result.phone)
                                    is ServerProtocol.LookupResult.Failure -> result.message
                                }
                                showMessage(msg)
                            }
                        } else if (TelegramConfig.getBotToken(context).isNotBlank() &&
                            TelegramConfig.getChatId(context).isNotBlank()
                        ) {
                            isManualLookupInProgress = true
                            TelegramSender.sendIncomingNumber(context, rawPhone) { msg ->
                                isManualLookupInProgress = false
                                showMessage(msg)
                            }
                        } else {
                            showMessage(context.getString(R.string.server_url_missing_message))
                            currentTab = AppTab.SETTINGS
                        }
                    },
                    onCopiedReport = { showMessage("Отчёт скопирован") }
                )

                AppTab.HISTORY -> HistoryScreen(
                    entries = requestHistory,
                    onClearHistory = {
                        TelegramConfig.clearHistory(context)
                        showMessage("История очищена")
                    },
                    onGoToProtection = { currentTab = AppTab.PROTECTION },
                    onCopiedReport = { showMessage("Отчёт скопирован") }
                )

                AppTab.SETTINGS -> SettingsScreen(
                    serverUrl = serverUrl,
                    serverBotUsername = serverBotUsername,
                    serverApiKey = serverApiKey,
                    serverHealthText = serverHealthStatusText,
                    autoLookupOnCall = autoLookupOnCall,
                    overlayEnabled = overlayEnabled,
                    botToken = botToken,
                    chatId = chatId,
                    phoneStateGranted = phoneStateGranted,
                    callLogGranted = callLogGranted,
                    notificationsGranted = notificationsGranted,
                    callScreeningGranted = callScreeningGranted,
                    overlayPermissionGranted = overlayPermissionGranted,
                    onAutoLookupChange = { enabled ->
                        TelegramConfig.setAutoLookupOnCallEnabled(context, enabled)
                        autoLookupOnCall = enabled
                    },
                    onOverlayEnabledChange = { enabled ->
                        TelegramConfig.setOverlayEnabled(context, enabled)
                        overlayEnabled = enabled
                    },
                    onSaveServer = { url, bot, key ->
                        TelegramConfig.saveServerConfig(context, url, bot, key)
                        refreshConfigAndHistory()
                        showMessage(context.getString(R.string.server_saved_toast))
                        runHealthCheck()
                    },
                    onCheckServerHealth = { url, bot, key ->
                        TelegramConfig.saveServerConfig(context, url, bot, key)
                        refreshConfigAndHistory()
                        runHealthCheck(showToastOnFail = true)
                    },
                    onSaveLegacyBotApi = { token, cId ->
                        TelegramConfig.save(context, token, cId)
                        refreshConfigAndHistory()
                        showMessage(context.getString(R.string.server_saved_toast))
                    },
                    onRequestRuntimePermissions = onRequestRuntimePermissions,
                    onRequestCallScreening = onRequestCallScreening,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onShowTestNotification = {
                        CallReceiver.showTestNotification(context)
                        showMessage("Тестовое уведомление показано")
                    }
                )
            }
        }
    }
}
