package com.example.callershieldapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
                text = "Telegram-аккаунт, без сервера",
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
    autoLookupOnCall: Boolean,
    overlayEnabled: Boolean,
    botToken: String,
    chatId: String,
    phoneStateGranted: Boolean,
    callLogGranted: Boolean,
    notificationsGranted: Boolean,
    callScreeningGranted: Boolean,
    overlayPermissionGranted: Boolean,
    onAutoLookupChange: (Boolean) -> Unit,
    onOverlayEnabledChange: (Boolean) -> Unit,
    onSaveLegacyBotApi: (token: String, chatId: String) -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestCallScreening: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onShowTestNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tokenInput by remember(botToken) { mutableStateOf(botToken) }
    var chatIdInput by remember(chatId) { mutableStateOf(chatId) }
    var advancedExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Настройки",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        UserSessionSection()

        // Секция 1: Поведение поп-апа поверх звонка
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Поп-ап при входящем звонке",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Плавающий поп-ап поверх звонка",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Показывать карточку с информацией во время вызова",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayEnabled,
                        onCheckedChange = onOverlayEnabledChange
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Автопроверка при звонке",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (autoLookupOnCall) {
                                "Сразу отправляет номер боту от вашего аккаунта"
                            } else {
                                "Показывает кнопку «Проверить» в поп-апе для экономии запросов"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoLookupOnCall,
                        onCheckedChange = onAutoLookupChange
                    )
                }
            }
        }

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
                    title = "Поверх других окон",
                    subtitle = "Показ плавающего поп-апа во время звонка",
                    granted = overlayPermissionGranted,
                    onActionClick = onRequestOverlayPermission
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                    title = "Журнал вызовов",
                    subtitle = "Резервное чтение номера звонящего",
                    granted = callLogGranted,
                    onActionClick = onRequestRuntimePermissions
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionStatusRow(
                    title = "Уведомления",
                    subtitle = "Оповещения с отчётом и кнопкой проверки",
                    granted = notificationsGranted,
                    onActionClick = onRequestRuntimePermissions
                )
            }
        }

        // Секция 4: Дополнительно (свернуто по умолчанию)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { advancedExpanded = !advancedExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Дополнительно",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Резервный Bot API (DEF/MNP) и тест уведомления",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (advancedExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = advancedExpanded) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("Токен бота (@BotFather)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = chatIdInput,
                            onValueChange = { chatIdInput = it },
                            label = { Text("Chat ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onShowTestNotification,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Тест уведомления")
                            }
                            Button(
                                onClick = { onSaveLegacyBotApi(tokenInput, chatIdInput) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Сохранить")
                            }
                        }
                    }
                }
            }
        }
    }
}
