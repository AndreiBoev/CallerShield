package com.example.callershieldapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.OsintReportParser
import com.example.callershieldapp.TelegramConfig
import com.example.callershieldapp.ui.components.DossierDetailSheet
import com.example.callershieldapp.ui.components.ParsedDossierCard
import com.example.callershieldapp.ui.components.SignalChainCard
import com.example.callershieldapp.ui.theme.LocalSemanticColors

@Composable
fun ProtectionScreen(
    callReady: Boolean,
    overlayReady: Boolean,
    serverHealthy: Boolean?,
    telegramLoggedIn: Boolean,
    activeBot: String,
    isCheckingHealth: Boolean,
    isManualLookupInProgress: Boolean,
    latestEntry: TelegramConfig.RequestEntry?,
    lastBotResult: String,
    onRefreshHealth: () -> Unit,
    onFixPermissions: () -> Unit,
    onSimulateIncomingCall: (String) -> Unit,
    onManualLookup: (String) -> Unit,
    onCopiedReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    var phoneInput by remember { mutableStateOf("+79991234567") }
    var showDetailSheet by remember { mutableStateOf(false) }

    val latestReport = remember(latestEntry, lastBotResult) {
        when {
            latestEntry != null -> OsintReportParser.parse(latestEntry.phone, latestEntry.response)
            lastBotResult.isNotBlank() -> OsintReportParser.parse("", lastBotResult)
            else -> null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SignalChainCard(
            callReady = callReady,
            overlayReady = overlayReady,
            serverHealthy = serverHealthy,
            telegramLoggedIn = telegramLoggedIn,
            activeBot = activeBot,
            isCheckingHealth = isCheckingHealth,
            onRefreshHealth = onRefreshHealth
        )

        if (!callReady || !overlayReady) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = sem.warningContainer,
                contentColor = sem.onWarningContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (!overlayReady) {
                                "Нужно разрешение «Поверх других окон»"
                            } else {
                                "Не все разрешения звонков активны"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (!overlayReady) {
                                "Без него поп-ап не появится поверх входящего звонка"
                            } else {
                                "Включите чтение звонков и фильтрацию в настройках"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedButton(
                        onClick = onFixPermissions,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Открыть")
                    }
                }
            }
        }

        Button(
            onClick = { onSimulateIncomingCall(phoneInput) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Тест поп-апа звонка")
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
                    text = "Быстрая проверка номера",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Номер телефона") },
                    placeholder = { Text("+7 999 123-45-67") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            if (!isManualLookupInProgress) onManualLookup(phoneInput)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = !isManualLookupInProgress,
                    onClick = {
                        keyboard?.hide()
                        onManualLookup(phoneInput)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isManualLookupInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Запрос на сервер…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Проверить в приложении")
                    }
                }
            }
        }

        Text(
            text = "Последняя проверка",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 4.dp)
        )

        if (latestReport != null) {
            ParsedDossierCard(
                report = latestReport,
                sourceLabel = latestEntry?.link.orEmpty(),
                timestampMs = latestEntry?.timestampMs ?: 0L,
                onClick = { showDetailSheet = true }
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Проверок ещё не было",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Нажмите «Тест поп-апа звонка» или проверьте номер вручную, чтобы увидеть структурированное досье.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showDetailSheet && latestReport != null) {
        DossierDetailSheet(
            report = latestReport,
            sourceLabel = latestEntry?.link.orEmpty(),
            onDismiss = { showDetailSheet = false },
            onCopied = onCopiedReport
        )
    }
}
