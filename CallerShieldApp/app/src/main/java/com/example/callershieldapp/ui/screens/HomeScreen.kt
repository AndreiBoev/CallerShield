package com.example.callershieldapp.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.CallHistoryEntry
import com.example.callershieldapp.R
import com.example.callershieldapp.TelegramConfig
import com.example.callershieldapp.TelegramUserClient
import com.example.callershieldapp.ui.components.CallHistoryRow
import com.example.callershieldapp.ui.components.InternationalPhoneField
import com.example.callershieldapp.ui.components.PermissionStatusRow
import com.example.callershieldapp.ui.components.SignalChainCard
import com.example.callershieldapp.ui.components.rememberInternationalPhoneInput

@Composable
internal fun HomeScreen(
    callReady: Boolean,
    notificationsReady: Boolean,
    sessionReady: Boolean,
    activeBot: String,
    isLookupInProgress: Boolean,
    phoneStateGranted: Boolean,
    callScreeningGranted: Boolean,
    contactChecksSupported: Boolean,
    checksContacts: Boolean,
    contactsPermissionDenied: Boolean,
    onChecksContactsChange: (Boolean) -> Unit,
    hasMissedCalls: Boolean,
    onOpenMissedCalls: () -> Unit,
    recentCalls: List<CallHistoryEntry>,
    onOpenCallHistory: () -> Unit,
    onCheckHistoryNumber: (String) -> Unit,
    onFixPermissions: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestCallScreening: () -> Unit,
    onSessionSaved: () -> Unit,
    onLookup: (String) -> Unit,
    onTestNotification: (String) -> Unit,
    modifier: Modifier = Modifier
) {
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

        if (hasMissedCalls) {
            OutlinedButton(onClick = onOpenMissedCalls, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.notification_missed_overflow_title))
            }
        }

        SectionCard(title = stringResource(R.string.call_history_title)) {
            if (recentCalls.isEmpty()) {
                Text(stringResource(R.string.call_history_empty), style = MaterialTheme.typography.bodyMedium)
            }
            recentCalls.forEachIndexed { index, call ->
                if (index > 0) HorizontalDivider()
                CallHistoryRow(call, onCheckHistoryNumber)
            }
            OutlinedButton(onClick = onOpenCallHistory, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.call_history_all))
            }
        }

        ContactChecksCard(
            checked = checksContacts,
            supported = contactChecksSupported,
            permissionDenied = contactsPermissionDenied,
            screeningGranted = callScreeningGranted,
            onCheckedChange = onChecksContactsChange
        )

        LookupSection(
            isLookupInProgress = isLookupInProgress,
            onLookup = onLookup,
            onTestNotification = onTestNotification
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
            onFixPermissions = onFixPermissions,
            onRequestRuntimePermissions = onRequestRuntimePermissions,
            onRequestCallScreening = onRequestCallScreening
        )
    }
}

@Composable
private fun ContactChecksCard(
    checked: Boolean,
    supported: Boolean,
    permissionDenied: Boolean,
    screeningGranted: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val switchScale = remember { Animatable(1f) }
    var previousChecked by remember { mutableStateOf(checked) }

    LaunchedEffect(checked) {
        if (previousChecked != checked) {
            previousChecked = checked
            switchScale.snapTo(0.86f)
            switchScale.animateTo(1f, keyframes {
                durationMillis = 320
                1.17f at 120
                0.98f at 245
            })
        }
    }

    HomeCard(
        borderColor = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = supported,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = onCheckedChange
                )
                .heightIn(min = 48.dp)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(stringResource(R.string.check_contacts_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(
                        when {
                            !supported -> R.string.check_contacts_unsupported
                            permissionDenied -> R.string.check_contacts_permission_denied
                            checked && !screeningGranted -> R.string.check_contacts_needs_screening
                            checked -> R.string.check_contacts_enabled
                            else -> R.string.check_contacts_disabled
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                enabled = supported,
                onCheckedChange = null,
                modifier = Modifier.graphicsLayer {
                    scaleX = switchScale.value
                    scaleY = switchScale.value
                }
            )
        }
    }
}

@Composable
private fun LookupSection(
    isLookupInProgress: Boolean,
    onLookup: (String) -> Unit,
    onTestNotification: (String) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var phoneInput by rememberInternationalPhoneInput()
    val canLookup = !isLookupInProgress && phoneInput.text.length > 1
    val submitLookup = {
        if (canLookup) {
            keyboard?.hide()
            onLookup(phoneInput.text)
        }
    }

    SectionCard(
        title = "Проверка номера",
        subtitle = "Во время звонка тот же запрос уходит по кнопке «Проверить» в уведомлении."
    ) {
        InternationalPhoneField(
            value = phoneInput,
            onValueChange = { phoneInput = it },
            label = stringResource(R.string.lookup_phone_label),
            imeAction = ImeAction.Search,
            keyboardActions = KeyboardActions(onSearch = { submitLookup() })
        )
        Button(
            onClick = submitLookup,
            enabled = canLookup,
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
            onClick = {
                keyboard?.hide()
                onTestNotification(phoneInput.text)
            },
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
    val savedPhone = remember(context) { TelegramConfig.getUserPhone(context) }
    var phone by rememberInternationalPhoneInput(savedPhone)
    val accountPhone = phone.text.takeIf { it.length > 1 }.orEmpty()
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
                    TelegramConfig.saveUserSession(context, apiId, apiHash, accountPhone, bot)
                    TelegramUserClient.start(context)
                    onSessionSaved()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("Сохранить ключи")
            }
            InternationalPhoneField(
                value = phone,
                onValueChange = { phone = it },
                label = stringResource(R.string.telegram_phone_label)
            )
            OutlinedButton(
                onClick = {
                    TelegramConfig.saveUserSession(context, apiId, apiHash, accountPhone, bot)
                    onSessionSaved()
                    codeRequested = true
                    TelegramUserClient.submitPhone(context, accountPhone)
                },
                enabled = accountPhone.isNotBlank(),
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
            granted = notificationsReady,
            onActionClick = onRequestRuntimePermissions
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    HomeCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Composable
private fun HomeCard(
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        content = content
    )
}
