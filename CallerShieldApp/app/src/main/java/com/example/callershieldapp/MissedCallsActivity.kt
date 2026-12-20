package com.example.callershieldapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.callershieldapp.ui.theme.CallerShieldAppTheme

class MissedCallsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CallerShieldAppTheme {
                val missed by IncomingCallCoordinator.missedNumbers.collectAsState()
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(onClick = ::finish) { Text(stringResource(R.string.back)) }
                        Text(
                            stringResource(R.string.notification_missed_overflow_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        if (missed.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.missed_calls_empty))
                            }
                        } else {
                            LazyColumn {
                                items(missed, key = { it.key }) { item ->
                                    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                        Text(CallNotifications.missedLabel(this@MissedCallsActivity, item))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = {
                                                startActivity(CallNotifications.checkIntent(this@MissedCallsActivity, item.number))
                                            }) {
                                                Text(stringResource(R.string.notification_action_check))
                                            }
                                            TextButton(onClick = {
                                                IncomingCallCoordinator.dismissMissed(
                                                    this@MissedCallsActivity, item.key, item.latestId
                                                )
                                            }) {
                                                Text(stringResource(R.string.missed_calls_dismiss))
                                            }
                                        }
                                        HorizontalDivider()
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
