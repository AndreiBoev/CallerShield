package com.example.callershieldapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.callershieldapp.ui.theme.CallerShieldAppTheme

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
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MainScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        onRequestCallScreening = { maybeRequestCallScreeningRole(force = true) },
                        onOpenNotificationAccess = { openNotificationListenerSettings() }
                    )
                }
            }
        }
    }

    private fun requestNeededPermissions() {
        val permissions = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.READ_PHONE_STATE)
        }
        // Нужен для номера в EXTRA_INCOMING_NUMBER на Android 10+
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.READ_CALL_LOG)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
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

    private fun openNotificationListenerSettings() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun hasCallScreeningRole(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
}

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    onRequestCallScreening: () -> Unit = {},
    onOpenNotificationAccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var osintBotUsername by remember { mutableStateOf("") }
    var osintBotTitle by remember { mutableStateOf("") }
    var botToken by remember { mutableStateOf("") }
    var chatId by remember { mutableStateOf("") }
    var lastBotResult by remember { mutableStateOf("") }
    var requestHistory by remember { mutableStateOf<List<TelegramConfig.RequestEntry>>(emptyList()) }
    var callLogGranted by remember { mutableStateOf(false) }
    var phoneStateGranted by remember { mutableStateOf(false) }
    var callScreeningEnabled by remember { mutableStateOf(false) }
    var notificationAccessGranted by remember { mutableStateOf(false) }

    fun refreshHistory() {
        requestHistory = TelegramConfig.getHistory(context)
        lastBotResult = TelegramConfig.getLastResult(context)
    }

    fun refreshPermissions() {
        callLogGranted = hasPermission(context, Manifest.permission.READ_CALL_LOG)
        phoneStateGranted = hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        callScreeningEnabled = hasCallScreeningRole(context)
        notificationAccessGranted = TelegramNotificationListener.isNotificationAccessEnabled(context)
    }

    LaunchedEffect(Unit) {
        osintBotUsername = TelegramConfig.getOsintBotUsername(context)
        osintBotTitle = TelegramConfig.getOsintBotTitle(context)
        botToken = TelegramConfig.getBotToken(context)
        chatId = TelegramConfig.getChatId(context)
        refreshHistory()
        refreshPermissions()
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            refreshHistory()
            refreshPermissions()
        }
    }
    DisposableEffect(Unit) {
        val listener = { refreshHistory() }
        TelegramConfig.addChangeListener(listener)
        onDispose { TelegramConfig.removeChangeListener(listener) }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = context.getString(R.string.permissions_status_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = context.getString(
                R.string.permissions_status_body,
                if (phoneStateGranted) "✓" else "✗",
                if (callLogGranted) "✓" else "✗",
                if (callScreeningEnabled) "✓" else "✗",
                if (notificationAccessGranted) "✓" else "✗"
            ),
            style = MaterialTheme.typography.bodyMedium
        )
        if (!callScreeningEnabled) {
            Text(
                text = context.getString(R.string.call_screening_explanation),
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = onRequestCallScreening,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(context.getString(R.string.enable_call_screening_button))
            }
        }
        if (!notificationAccessGranted) {
            Text(
                text = context.getString(R.string.notification_access_explanation),
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = onOpenNotificationAccess,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(context.getString(R.string.enable_notification_access_button))
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text(
            text = context.getString(R.string.osint_bot_section_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = context.getString(R.string.osint_bot_helper_text),
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = osintBotUsername,
            onValueChange = { osintBotUsername = it },
            label = { Text(context.getString(R.string.osint_bot_username_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = osintBotTitle,
            onValueChange = { osintBotTitle = it },
            label = { Text(context.getString(R.string.osint_bot_title_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(
            onClick = {
                TelegramConfig.saveOsintBot(context, osintBotUsername, osintBotTitle)
                osintBotUsername = TelegramConfig.getOsintBotUsername(context)
                osintBotTitle = TelegramConfig.getOsintBotTitle(context)
                Toast.makeText(
                    context,
                    context.getString(R.string.osint_bot_saved_toast),
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(context.getString(R.string.settings_save))
        }

        Button(
            onClick = {
                CallReceiver.showTestNotification(context)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(context.getString(R.string.test_notification_button))
        }
        Button(
            onClick = {
                if (TelegramConfig.hasOsintBotConfigured(context)) {
                    val toastText = when (val result = TelegramBotBridge.checkNumber(context, "+79991234567")) {
                        is TelegramBotBridge.CheckDispatchResult.SentViaRemoteInput ->
                            context.getString(R.string.osint_bot_sent_via_notification_toast, result.phone)
                        is TelegramBotBridge.CheckDispatchResult.OpenedTelegramChat ->
                            context.getString(R.string.osint_bot_copied_toast, result.phone, result.botUsername)
                        is TelegramBotBridge.CheckDispatchResult.MissingConfig -> result.message
                        is TelegramBotBridge.CheckDispatchResult.UnknownNumber -> result.message
                        is TelegramBotBridge.CheckDispatchResult.Error -> result.message
                    }
                    Toast.makeText(context, toastText, Toast.LENGTH_LONG).show()
                    refreshHistory()
                } else {
                    TelegramSender.sendIncomingNumber(context, "+79991234567") { msg ->
                        lastBotResult = msg
                        refreshHistory()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(context.getString(R.string.test_check_button))
        }

        Spacer(modifier = Modifier.padding(4.dp))
        Text(
            text = context.getString(R.string.last_bot_result_title),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = lastBotResult.ifBlank { context.getString(R.string.last_bot_result_empty) },
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.padding(4.dp))
        Text(
            text = context.getString(R.string.request_history_title),
            style = MaterialTheme.typography.titleMedium
        )
        if (requestHistory.isEmpty()) {
            Text(
                text = context.getString(R.string.last_bot_result_empty),
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            LazyColumn(
                modifier = Modifier.sizeIn(maxHeight = 400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(requestHistory) { entry ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = entry.link,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.padding(4.dp))
                            Text(
                                text = context.getString(R.string.request_history_response, entry.response),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text(
            text = context.getString(R.string.bot_api_optional_title),
            style = MaterialTheme.typography.titleMedium
        )
        OutlinedTextField(
            value = botToken,
            onValueChange = { botToken = it },
            label = { Text(context.getString(R.string.settings_bot_token_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        OutlinedTextField(
            value = chatId,
            onValueChange = { chatId = it },
            label = { Text(context.getString(R.string.settings_chat_id_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(
            onClick = {
                TelegramConfig.save(context, botToken, chatId)
                Toast.makeText(
                    context,
                    context.getString(R.string.osint_bot_saved_toast),
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(context.getString(R.string.settings_save))
        }
    }
}
