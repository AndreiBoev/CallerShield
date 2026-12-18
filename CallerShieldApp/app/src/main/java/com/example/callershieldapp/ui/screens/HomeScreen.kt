package com.example.callershieldapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.TelegramConfig
import com.example.callershieldapp.TelegramUserClient
import com.example.callershieldapp.ui.components.PermissionStatusRow
import com.example.callershieldapp.ui.components.SignalChainCard

@Composable
fun HomeScreen(
    callReady: Boolean,
    notificationsReady: Boolean,
    sessionReady: Boolean,
    activeBot: String,
    isLookupInProgress: Boolean,
    phoneStateGranted: Boolean,
    callScreeningGranted: Boolean,
    onFixPermissions: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestCallScreening: () -> Unit,
    onSessionSaved: () -> Unit,
    onLookup: (String) -> Unit,
    onTestNotification: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var phoneInput by remember {
        mutableStateOf(TelegramConfig.getUserPhone(context).ifBlank { "+79991234567" })
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SignalChainCard(
            callReady = callReady,
            notificationsReady = notificationsReady,
            sessionReady = sessionReady,
            activeBot = activeBot
        )

        LookupSection(
            phoneInput = phoneInput,
            onPhoneChange = { phoneInput = it },
            isLookupInProgress = isLookupInProgress,
            onLookup = {
                keyboard?.hide()
                onLookup(phoneInput)
            },
            onTestNotification = {
                keyboard?.hide()
                onTestNotification(phoneInput)
            }
        )

        AccountSection(
            sessionReady = sessionReady,
            activeBot = activeBot,
            onSessionSaved = onSessionSaved
        )

        PermissionsSection(
            callReady = callReady,
            notificationsReady = notificationsReady,
            phoneStateGranted = phoneStateGranted,
            callScreeningGranted = callScreeningGranted,
            notificationsGranted = notificationsReady,
            onFixPermissions = onFixPermissions,
            onRequestRuntimePermissions = onRequestRuntimePermissions,
            onRequestCallScreening = onRequestCallScreening
        )
    }
}

@Composable
private fun LookupSection(
    phoneInput: String,
    onPhoneChange: (String) -> Unit,
    isLookupInProgress: Boolean,
    onLookup: () -> Unit,
    onTestNotification: () -> Unit
) {
    SectionCard(
        title = "Проверка номера",
        subtitle = "Во время звонка тот же запрос уходит по кнопке «Проверить» в уведомлении."
    ) {
        OutlinedTextField(
            value = phoneInput,
            onValueChange = onPhoneChange,
            label = { Text("Номер") },
            placeholder = { Text("+7 999 123-45-67") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(
                onSearch = { if (!isLookupInProgress) onLookup() }
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = onLookup,
            enabled = !isLookupInProgress,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            if (isLookupInProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
                Text("Запрос в Telegram…")
            } else {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Проверить")
            }
        }
        OutlinedButton(
            onClick = onTestNotification,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Notifications,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Тест уведомления")
        }
    }
}

@Composable
private fun AccountSection(
    sessionReady: Boolean,
    activeBot: String,
    onSessionSaved: () -> Unit
) {
    val context = LocalContext.current
    var apiId by remember {
        mutableStateOf(TelegramConfig.getUserApiId(context).takeIf { it > 0 }?.toString().orEmpty())
    }
    var apiHash by remember { mutableStateOf(TelegramConfig.getUserApiHash(context)) }
    var phone by remember { mutableStateOf(TelegramConfig.getUserPhone(context)) }
    var bot by remember { mutableStateOf(TelegramConfig.getUserBotUsername(context)) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var codeRequested by remember { mutableStateOf(false) }
    var editing by remember(sessionReady) { mutableStateOf(!sessionReady) }
    val authStatus by TelegramUserClient.authStatus.collectAsState()
    val askForCode = codeRequested ||
        authStatus.startsWith("Введите код") ||
        authStatus.startsWith("Код отправлен") ||
        authStatus.startsWith("Проверяем код") ||
        authStatus.startsWith("Ошибка кода")
    val askForPassword = authStatus.contains("парол", ignoreCase = true)

    LaunchedEffect(Unit) {
        if (TelegramConfig.hasUserSessionConfigured(context)) {
            TelegramUserClient.start(context)
        }
    }

    SectionCard(
        title = "Telegram-аккаунт",
        subtitle = authStatus
    ) {
        if (!editing && sessionReady) {
            Text(
                text = if (activeBot.isBlank()) "Бот не указан" else "@$activeBot",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = { editing = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Изменить")
            }
        } else {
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
                label = { Text("Username бота") },
                placeholder = { Text("без @") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    TelegramConfig.saveUserSession(context, apiId, apiHash, phone, bot)
                    TelegramUserClient.start(context)
                    onSessionSaved()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Сохранить ключи")
            }
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Телефон") },
                placeholder = { Text("+79991234567") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    TelegramConfig.saveUserSession(context, apiId, apiHash, phone, bot)
                    onSessionSaved()
                    codeRequested = true
                    TelegramUserClient.submitPhone(context, phone)
                },
                enabled = phone.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Отправить код")
            }
            if (askForCode) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Код из Telegram") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { TelegramUserClient.submitCode(code) },
                    enabled = code.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Подтвердить код")
                }
            }
            if (askForPassword) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Облачный пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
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
}

@Composable
private fun PermissionsSection(
    callReady: Boolean,
    notificationsReady: Boolean,
    phoneStateGranted: Boolean,
    callScreeningGranted: Boolean,
    notificationsGranted: Boolean,
    onFixPermissions: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestCallScreening: () -> Unit
) {
    SectionCard(
        title = "Разрешения",
        subtitle = when {
            callReady && notificationsReady -> "Звонок будет виден в уведомлениях"
            !notificationsReady -> "Без уведомлений карточка звонка не появится"
            else -> "Нужны состояние телефона и фильтрация звонков"
        }
    ) {
        if (!callReady || !notificationsReady) {
            Button(
                onClick = onFixPermissions,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Выдать недостающие")
            }
        }
        PermissionStatusRow(
            title = "Фильтрация звонков",
            subtitle = "Номер на Android 10+",
            granted = callScreeningGranted,
            onActionClick = onRequestCallScreening
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PermissionStatusRow(
            title = "Состояние телефона",
            subtitle = "Начало и конец звонка",
            granted = phoneStateGranted,
            onActionClick = onRequestRuntimePermissions
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PermissionStatusRow(
            title = "Уведомления",
            subtitle = "Карточка с кнопкой «Проверить»",
            granted = notificationsGranted,
            onActionClick = onRequestRuntimePermissions
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}
