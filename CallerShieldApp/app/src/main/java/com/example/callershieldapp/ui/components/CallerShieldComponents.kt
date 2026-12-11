package com.example.callershieldapp.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.OsintReportParser
import com.example.callershieldapp.R
import com.example.callershieldapp.ui.theme.DataMonoStyle
import com.example.callershieldapp.ui.theme.LocalSemanticColors
import com.example.callershieldapp.ui.theme.PhoneMonoStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SignalNodeState {
    READY,
    WARN,
    OFFLINE
}

@Composable
fun ShieldMark(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.24f)
            lineTo(w * 0.84f, h * 0.58f)
            cubicTo(w * 0.78f, h * 0.78f, w * 0.62f, h * 0.89f, w * 0.5f, h * 0.94f)
            cubicTo(w * 0.38f, h * 0.89f, w * 0.22f, h * 0.78f, w * 0.16f, h * 0.58f)
            lineTo(w * 0.12f, h * 0.24f)
            close()
        }
        drawPath(
            path = path,
            color = accentColor.copy(alpha = 0.2f)
        )
        drawPath(
            path = path,
            color = accentColor,
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = accentColor,
            start = Offset(w * 0.36f, h * 0.51f),
            end = Offset(w * 0.47f, h * 0.62f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accentColor,
            start = Offset(w * 0.47f, h * 0.62f),
            end = Offset(w * 0.66f, h * 0.39f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun SignalChainCard(
    callReady: Boolean,
    overlayReady: Boolean,
    serverHealthy: Boolean?,
    telegramLoggedIn: Boolean,
    activeBot: String,
    isCheckingHealth: Boolean,
    onRefreshHealth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val allReady = callReady && overlayReady && serverHealthy == true && telegramLoggedIn

    val callState = if (callReady && overlayReady) SignalNodeState.READY else SignalNodeState.WARN
    val serverState = when (serverHealthy) {
        true -> SignalNodeState.READY
        null -> SignalNodeState.WARN
        false -> SignalNodeState.OFFLINE
    }
    val botState = when {
        serverHealthy == true && telegramLoggedIn -> SignalNodeState.READY
        serverHealthy == true && !telegramLoggedIn -> SignalNodeState.WARN
        else -> SignalNodeState.OFFLINE
    }

    val statusText = when {
        allReady -> "Пост активен"
        serverHealthy == null -> "Проверка связи…"
        serverHealthy == false -> "Нет связи с сервером"
        !telegramLoggedIn -> "Требуется вход в Telegram"
        else -> "Требуются разрешения"
    }
    val shieldAccent = if (allReady) sem.safeSignal else sem.warningSignal

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = sem.heroContainer,
        contentColor = sem.onHeroContainer,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShieldMark(accentColor = shieldAccent)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CallerShield",
                        style = MaterialTheme.typography.titleLarge,
                        color = sem.onHeroContainer
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.heroMuted
                    )
                }
                IconButton(
                    onClick = onRefreshHealth,
                    enabled = !isCheckingHealth
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить статус сервера",
                        tint = sem.onHeroContainer
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Фирменная линия статуса «Звонок → Сервер → Бот» с фиксированными ячейками
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SignalNodeCell(
                    label = "Звонок",
                    detail = if (overlayReady) "Поп-ап" else "Без поп-апа",
                    state = callState,
                    modifier = Modifier.weight(1f)
                )
                SignalConnector(
                    active = callState == SignalNodeState.READY && serverState == SignalNodeState.READY
                )
                SignalNodeCell(
                    label = "Сервер",
                    detail = when (serverHealthy) {
                        true -> "Онлайн"
                        null -> "Проверка…"
                        false -> "Офлайн"
                    },
                    state = serverState,
                    modifier = Modifier.weight(1f)
                )
                SignalConnector(
                    active = serverState == SignalNodeState.READY && botState == SignalNodeState.READY
                )
                SignalNodeCell(
                    label = "Бот",
                    detail = if (activeBot.isNotBlank()) "@$activeBot" else "По умолч.",
                    state = botState,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SignalNodeCell(
    label: String,
    detail: String,
    state: SignalNodeState,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val dotColor = when (state) {
        SignalNodeState.READY -> sem.safeSignal
        SignalNodeState.WARN -> sem.warningSignal
        SignalNodeState.OFFLINE -> sem.dangerSignal
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = sem.heroNodeBg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.onHeroContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = sem.heroMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SignalConnector(active: Boolean) {
    val sem = LocalSemanticColors.current
    Box(
        modifier = Modifier
            .width(12.dp)
            .height(2.dp)
            .background(
                if (active) sem.safeSignal.copy(alpha = 0.85f)
                else sem.heroMuted.copy(alpha = 0.35f)
            )
    )
}

@Composable
fun RiskBadge(
    riskLevel: OsintReportParser.RiskLevel,
    interestCount: Int?
) {
    val sem = LocalSemanticColors.current
    val context = LocalContext.current

    val (label, bg, fg) = when (riskLevel) {
        OsintReportParser.RiskLevel.HIGH -> Triple(
            interestCount?.let { context.getString(R.string.overlay_badge_high_interest, it) }
                ?: context.getString(R.string.risk_high_label),
            sem.dangerContainer,
            sem.onDangerContainer
        )
        OsintReportParser.RiskLevel.CAUTION -> Triple(
            interestCount?.let { context.getString(R.string.overlay_badge_caution_interest, it) }
                ?: context.getString(R.string.risk_caution_label),
            sem.warningContainer,
            sem.onWarningContainer
        )
        OsintReportParser.RiskLevel.LOW -> Triple(
            context.getString(R.string.risk_low_label),
            sem.safeContainer,
            sem.onSafeContainer
        )
        OsintReportParser.RiskLevel.UNKNOWN -> Triple(
            context.getString(R.string.risk_unknown_label),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        contentColor = fg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParsedDossierCard(
    report: OsintReportParser.ParsedCallerReport,
    sourceLabel: String = "",
    timestampMs: Long = 0L,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryTitle = report.displayName?.takeIf { it.isNotBlank() }
        ?: report.carrier?.takeIf { it.isNotBlank() }
        ?: report.phone.ifBlank { "Неизвестный номер" }

    val metaLine = listOfNotNull(
        report.carrier?.takeIf { it.isNotBlank() && it != primaryTitle },
        report.region?.takeIf { it.isNotBlank() },
        report.ageOrDob?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RiskBadge(
                    riskLevel = report.riskLevel,
                    interestCount = report.interestCount
                )
                if (timestampMs > 0L) {
                    Text(
                        text = formatTimestamp(timestampMs),
                        style = DataMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = primaryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (report.phone.isNotBlank() && report.phone != primaryTitle) {
                    Text(
                        text = report.phone,
                        style = PhoneMonoStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (report.phonebookTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.phonebookTags.take(4).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    report.extraNamesCount?.takeIf { it > 0 }?.let { extra ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "+$extra",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else if (report.summaryPairs.isEmpty() && report.rawText.isNotBlank()) {
                Text(
                    text = report.rawText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (sourceLabel.isNotBlank()) {
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DossierDetailSheet(
    report: OsintReportParser.ParsedCallerReport,
    sourceLabel: String,
    onDismiss: () -> Unit,
    onCopied: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RiskBadge(
                    riskLevel = report.riskLevel,
                    interestCount = report.interestCount
                )
                if (sourceLabel.isNotBlank()) {
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = report.displayName?.takeIf { it.isNotBlank() }
                    ?: report.phone.ifBlank { "Отчёт по номеру" },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (report.phone.isNotBlank()) {
                Text(
                    text = report.phone,
                    style = PhoneMonoStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (report.summaryPairs.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.summaryPairs.forEach { (key, value) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(116.dp)
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (report.rawText.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Полный текст ответа",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = report.rawText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Закрыть")
                }
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("CallerShield report", report.rawText))
                        onCopied()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Скопировать")
                }
            }
        }
    }
}

@Composable
fun PermissionStatusRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onActionClick: (() -> Unit)? = null,
    actionLabel: String = "Разрешить"
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = if (granted) sem.safeContainer else sem.warningContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = if (granted) "Разрешено" else "Не разрешено",
                    tint = if (granted) sem.onSafeContainer else sem.onWarningContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!granted && onActionClick != null) {
            OutlinedButton(
                onClick = onActionClick,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

private fun formatTimestamp(ts: Long): String {
    if (ts <= 0L) return ""
    return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(ts))
}
