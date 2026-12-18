package com.example.callershieldapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.TelegramConfig
import com.example.callershieldapp.TelegramUserClient
import com.example.callershieldapp.ui.components.PermissionStatusRow

@Composable
private fun UserSessionSection() {
    val context = LocalContext.current
    var apiId by remember { mutableStateOf(TelegramConfig.getUserApiId(context).takeIf { it > 0 }?.toString().orEmpty()) }
    var apiHash by remember { mutableStateOf(TelegramConfig.getUserApiHash(context)) }
    var phone by remember { mutableStateOf(TelegramConfig.getUserPhone(context)) }
    var bot by remember { mutableStateOf(TelegramConfig.getUserBotUsername(context)) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val authStatus by TelegramUserClient.authStatus.collectAsState()
    val ready by TelegramUserClient.isReady.collectAsState()

    LaunchedEffect(Unit) {
        if (TelegramConfig.hasUserSessionConfigured(context)) {
            TelegramUserClient.start(context)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Telegram-аккаунт",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Свои api_id и api_hash с my.telegram.org. Сессия хранится на телефоне и пишет OSINT-боту напрямую.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = apiId,
                onValueChange = { apiId = it.filter { ch -> ch.isDigit() } },
                label = { Text("api_id") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = apiHash,
                onValueChange = { apiHash = it },
                label = { Text("api_hash") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bot,
                onValueChange = { bot = it },
                label = { Text("Username OSINT-бота") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    TelegramConfig.saveUserSession(context, apiId, apiHash, phone, bot)
                    TelegramUserClient.start(context)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Сохранить ключи")
            }
            Text(
                text = authStatus + if (ready) " ✓" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Телефон") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    TelegramConfig.saveUserSession(context, apiId, apiHash, phone, bot)
                    TelegramUserClient.submitPhone(context, phone)
                },
                enabled = phone.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Отправить код")
            }
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Код из Telegram") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { TelegramUserClient.submitCode(code) },
                enabled = code.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Подтвердить код")
            }
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Облачный пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { TelegramUserClient.submitPassword(password) },
                enabled = password.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Подтвердить пароль")
            }
        }
    }
}

@Composable
fun SettingsScreen(
    phoneStateGranted: Boolean,
    notificationsGranted: Boolean,
    callScreeningGranted: Boolean,
    onRequestRuntimePermissions: () -> Unit,
    onRequestCallScreening: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        UserSessionSection()

        // Системные разрешения
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Системные разрешения",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                PermissionStatusRow(
                    title = "Фильтрация звонков",
                    subtitle = "Надёжное определение номера на Android 10+",
                    granted = callScreeningGranted,
                    onActionClick = onRequestCallScreening
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionStatusRow(
                    title = "Состояние телефона",
                    subtitle = "Отслеживание входящего вызова",
                    granted = phoneStateGranted,
                    onActionClick = onRequestRuntimePermissions
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionStatusRow(
                    title = "Уведомления",
                    subtitle = "Карточка звонка с кнопкой «Проверить»",
                    granted = notificationsGranted,
                    onActionClick = onRequestRuntimePermissions
                )
            }
        }
    }
}
