package com.example.callershieldapp.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.ui.theme.LocalSemanticColors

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
    notificationsReady: Boolean,
    sessionReady: Boolean,
    activeBot: String,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val allReady = callReady && notificationsReady && sessionReady && activeBot.isNotBlank()

    val callState = if (callReady && notificationsReady) SignalNodeState.READY else SignalNodeState.WARN
    val sessionState = if (sessionReady) SignalNodeState.READY else SignalNodeState.WARN
    val botState = when {
        sessionReady && activeBot.isNotBlank() -> SignalNodeState.READY
        sessionReady -> SignalNodeState.WARN
        else -> SignalNodeState.OFFLINE
    }

    val statusText = when {
        allReady -> "Пост активен"
        !sessionReady -> "Требуется вход в Telegram"
        activeBot.isBlank() -> "Укажите бота в настройках"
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
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SignalNodeCell(
                    label = "Звонок",
                    detail = if (notificationsReady) "Уведомление" else "Нет доступа",
                    state = callState,
                    modifier = Modifier.weight(1f)
                )
                SignalConnector(
                    active = callState == SignalNodeState.READY && sessionState == SignalNodeState.READY
                )
                SignalNodeCell(
                    label = "Сессия",
                    detail = if (sessionReady) "В сети" else "Нет входа",
                    state = sessionState,
                    modifier = Modifier.weight(1f)
                )
                SignalConnector(
                    active = sessionState == SignalNodeState.READY && botState == SignalNodeState.READY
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
