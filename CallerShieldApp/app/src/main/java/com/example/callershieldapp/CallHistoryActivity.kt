package com.example.callershieldapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.ui.components.CallHistoryRow
import com.example.callershieldapp.ui.theme.CallerShieldAppTheme

class CallHistoryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CallerShieldAppTheme {
                val history by IncomingCallCoordinator.callHistory.collectAsState()
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(onClick = ::finish) { Text(stringResource(R.string.back)) }
                        Text(stringResource(R.string.call_history_title), style = MaterialTheme.typography.headlineSmall)
                        if (history.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.call_history_empty))
                            }
                        } else {
                            LazyColumn {
                                itemsIndexed(history, key = { _, call -> call.id }) { index, call ->
                                    if (index > 0) HorizontalDivider()
                                    CallHistoryRow(call) { number ->
                                        startActivity(CallNotifications.checkIntent(this@CallHistoryActivity, number))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        IncomingCallCoordinator.reconcile(this)
    }
}
