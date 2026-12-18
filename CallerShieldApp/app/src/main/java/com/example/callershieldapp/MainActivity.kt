package com.example.callershieldapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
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
                    onRequestCallScreening = { maybeRequestCallScreeningRole(force = true) }
                )
            }
        }
    }

    private fun requestNeededPermissions() {
        val permissions = mutableListOf<String>()
        if (!hasPermission(this, Manifest.permission.READ_PHONE_STATE)) {
            permissions.add(Manifest.permission.READ_PHONE_STATE)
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
    onRequestCallScreening: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var activeBot by remember { mutableStateOf("") }
    val sessionReady by TelegramUserClient.isReady.collectAsState()

    var phoneStateGranted by remember { mutableStateOf(false) }
    var notificationsGranted by remember { mutableStateOf(true) }
    var callScreeningGranted by remember { mutableStateOf(false) }

    var isManualLookupInProgress by remember { mutableStateOf(false) }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun refreshConfigAndHistory() {
        activeBot = TelegramConfig.getUserBotUsername(context)
    }

    fun refreshPermissions() {
        phoneStateGranted = hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        notificationsGranted = hasNotificationsPermission(context)
        callScreeningGranted = hasCallScreeningRole(context)
    }

    LaunchedEffect(Unit) {
        refreshConfigAndHistory()
        refreshPermissions()
        TelegramUserClient.start(context)
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            refreshConfigAndHistory()
            refreshPermissions()
            TelegramUserClient.start(context)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProtectionScreen(
                    callReady = phoneStateGranted && callScreeningGranted,
                    notificationsReady = notificationsGranted,
                    sessionReady = sessionReady,
                    activeBot = activeBot,
                    isManualLookupInProgress = isManualLookupInProgress,
                    onFixPermissions = {
                        if (!notificationsGranted || !phoneStateGranted) {
                            onRequestRuntimePermissions()
                        } else {
                            onRequestCallScreening()
                        }
                    },
                    onSimulateIncomingCall = { rawPhone ->
                        if (!notificationsGranted) {
                            showMessage("Разрешите уведомления, чтобы увидеть карточку звонка")
                            onRequestRuntimePermissions()
                        } else {
                            val targetPhone = PhoneNumbers.normalize(rawPhone)
                                .ifBlank { "+79991234567" }
                            IncomingCallCoordinator.simulateIncomingCall(context, targetPhone)
                        }
                    },
                    onManualLookup = { rawPhone ->
                        if (TelegramConfig.hasUserSessionConfigured(context)) {
                            isManualLookupInProgress = true
                            TelegramUserClient.lookupNumber(context, rawPhone) { success, text ->
                                isManualLookupInProgress = false
                                val msg = if (success) {
                                    context.getString(R.string.server_lookup_done_toast, PhoneNumbers.normalize(rawPhone))
                                } else {
                                    text
                                }
                                showMessage(msg)
                            }
                        } else {
                            showMessage(context.getString(R.string.user_session_missing_message))
                        }
                    }
                )

            SettingsScreen(
                    phoneStateGranted = phoneStateGranted,
                    notificationsGranted = notificationsGranted,
                    callScreeningGranted = callScreeningGranted,
                    onRequestRuntimePermissions = onRequestRuntimePermissions,
                    onRequestCallScreening = onRequestCallScreening
                )
        }
    }
}
