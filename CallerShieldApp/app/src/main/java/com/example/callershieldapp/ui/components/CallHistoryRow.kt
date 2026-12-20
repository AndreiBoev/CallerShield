package com.example.callershieldapp.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.CallHistoryEntry
import com.example.callershieldapp.CallOutcome
import com.example.callershieldapp.R
import java.util.Date

@Composable
internal fun CallHistoryRow(call: CallHistoryEntry, onCheck: (String) -> Unit) {
    val context = LocalContext.current
    val timestamp = remember(context, call.startedAtMs) {
        val date = Date(call.startedAtMs)
        "${DateFormat.getDateFormat(context).format(date)} ${DateFormat.getTimeFormat(context).format(date)}"
    }
    val status = stringResource(when (call.outcome) {
        CallOutcome.RINGING -> R.string.call_history_ringing
        CallOutcome.ANSWERED -> R.string.call_history_answered
        CallOutcome.MISSED -> R.string.call_history_missed
        CallOutcome.UNKNOWN -> R.string.call_history_unknown_outcome
    })
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(call.number)
            call.contactName?.let { name ->
                Text(name, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(R.string.call_history_metadata, timestamp, status),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = { onCheck(call.number) }) {
            Text(stringResource(R.string.notification_action_check))
        }
    }
}
