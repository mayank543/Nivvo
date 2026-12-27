package com.example.scout.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.data.ingestion.DiagnosticStatus
import com.example.scout.data.ingestion.NotificationAccessHelper
import com.example.scout.data.ingestion.NotificationDiagnosticEvent
import com.example.scout.data.ingestion.NotificationDiagnostics
import com.example.scout.data.ingestion.NotificationDiagnosticsState
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.MonitoredApp
import com.example.scout.domain.model.UserPreferences
import com.example.scout.ui.theme.ScoutTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    diagnostics: NotificationDiagnostics,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val diagnosticsState by diagnostics.state.collectAsStateWithLifecycle()
    var listenerAccessGranted by remember {
        mutableStateOf(NotificationAccessHelper.isAccessGranted(context))
    }
    var postNotificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotificationsAllowed = granted
        if (granted) {
            viewModel.setAlertsEnabled(true)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerAccessGranted = NotificationAccessHelper.isAccessGranted(context)
        postNotificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    SettingsScreen(
        preferences = uiState,
        notificationAccessGranted = listenerAccessGranted,
        postNotificationsAllowed = postNotificationsAllowed,
        diagnosticsState = diagnosticsState,
        onOpenNotificationSettings = {
            runCatching {
                context.startActivity(NotificationAccessHelper.createSettingsIntent())
            }
        },
        onToggleNotificationIngestion = viewModel::setNotificationIngestionEnabled,
        onToggleAlerts = { enabled ->
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !postNotificationsAllowed) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setAlertsEnabled(enabled)
            }
        },
        onSelectAlertThreshold = viewModel::setAlertThreshold,
        onToggleApp = viewModel::setPackageMonitored,
        onClearDiagnostics = diagnostics::clear,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    notificationAccessGranted: Boolean,
    postNotificationsAllowed: Boolean,
    diagnosticsState: NotificationDiagnosticsState,
    onOpenNotificationSettings: () -> Unit,
    onToggleNotificationIngestion: (Boolean) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onSelectAlertThreshold: (AlertThreshold) -> Unit,
    onToggleApp: (packageName: String, monitored: Boolean) -> Unit,
    onClearDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                SectionHeader(text = stringResource(R.string.settings_sources_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_notifications_title)) },
                    supportingContent = {
                        Text(
                            text = stringResource(
                                if (notificationAccessGranted) R.string.settings_notifications_granted
                                else R.string.settings_notifications_missing
                            ),
                            color = if (notificationAccessGranted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    },
                    modifier = Modifier.clickable(onClick = onOpenNotificationSettings)
                )
                if (!notificationAccessGranted) {
                    Text(
                        text = stringResource(R.string.settings_restricted_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_capture_toggle_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_capture_toggle_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.notificationIngestionEnabled,
                            onCheckedChange = onToggleNotificationIngestion
                        )
                    }
                )
                ListenerDiagnosticsCard(
                    state = diagnosticsState,
                    onClear = onClearDiagnostics,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                SectionHeader(text = stringResource(R.string.settings_alerts_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_send_alerts_title)) },
                    supportingContent = {
                        Text(
                            text = stringResource(
                                if (postNotificationsAllowed) R.string.settings_send_alerts_subtitle
                                else R.string.settings_send_alerts_permission_note
                            )
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = preferences.alertsEnabled,
                            onCheckedChange = onToggleAlerts
                        )
                    }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    FilterChip(
                        selected = preferences.alertThreshold == AlertThreshold.BUY_NOW_ONLY,
                        onClick = { onSelectAlertThreshold(AlertThreshold.BUY_NOW_ONLY) },
                        label = { Text(stringResource(R.string.settings_threshold_buy_now)) }
                    )
                    FilterChip(
                        selected = preferences.alertThreshold == AlertThreshold.BUY_NOW_AND_WORTH_CONSIDERING,
                        onClick = { onSelectAlertThreshold(AlertThreshold.BUY_NOW_AND_WORTH_CONSIDERING) },
                        label = { Text(stringResource(R.string.settings_threshold_worth_considering)) }
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                SectionHeader(text = stringResource(R.string.settings_retailers_title))
            }
            MonitoredApp.entries.forEach { app ->
                item(key = app.packageName) {
                    val isMonitored = app.packageName in preferences.monitoredPackages
                    ListItem(
                        headlineContent = { Text(text = app.displayName) },
                        supportingContent = { Text(text = app.packageName) },
                        trailingContent = {
                            Switch(
                                checked = isMonitored,
                                onCheckedChange = { checked ->
                                    onToggleApp(app.packageName, checked)
                                }
                            )
                        }
                    )
                }
            }
            item {
                SectionHeader(text = stringResource(R.string.settings_preferences_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_currency_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_currency_value)) }
                )
            }
            item {
                SectionHeader(text = stringResource(R.string.settings_data_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_storage_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_storage_subtitle)) }
                )
            }
        }
    }
}

@Composable
private fun ListenerDiagnosticsCard(
    state: NotificationDiagnosticsState,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = if (state.isListenerConnected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = stringResource(
                                if (state.isListenerConnected) R.string.diagnostics_connected
                                else R.string.diagnostics_disconnected
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isListenerConnected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.diagnostics_counters,
                            state.totalSeen,
                            state.totalCaptured
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.recentEvents.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.diagnostics_clear))
                    }
                }
            }

            if (state.recentEvents.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                state.recentEvents.take(5).forEach { event ->
                    val timeLabel = remember(event.timestampEpochMillis) {
                        DateFormat.getTimeInstance(DateFormat.SHORT)
                            .format(Date(event.timestampEpochMillis))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${event.appLabel} • $timeLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = event.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = when (event.status) {
                                DiagnosticStatus.CAPTURED -> stringResource(R.string.diagnostics_status_captured)
                                DiagnosticStatus.DUPLICATE -> stringResource(R.string.diagnostics_status_duplicate)
                                DiagnosticStatus.IGNORED -> stringResource(R.string.diagnostics_status_ignored)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (event.status == DiagnosticStatus.CAPTURED) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    val sampleEvents = listOf(
        NotificationDiagnosticEvent(1L, "Telegram", "org.telegram.messenger", DiagnosticStatus.CAPTURED, "Saved to Home", 1_766_820_000_000L),
        NotificationDiagnosticEvent(2L, "Myntra", "com.myntra.android", DiagnosticStatus.DUPLICATE, "Duplicate skipped", 1_766_819_900_000L),
        NotificationDiagnosticEvent(3L, "Telegram", "org.telegram.messenger", DiagnosticStatus.IGNORED, "No link or deal signal (personal chat)", 1_766_819_800_000L)
    )
    ScoutTheme(dynamicColor = false) {
        SettingsScreen(
            preferences = UserPreferences(
                notificationIngestionEnabled = true,
                alertsEnabled = true
            ),
            notificationAccessGranted = true,
            postNotificationsAllowed = true,
            diagnosticsState = NotificationDiagnosticsState(
                isListenerConnected = true,
                totalSeen = 3,
                totalCaptured = 1,
                recentEvents = sampleEvents
            ),
            onOpenNotificationSettings = {},
            onToggleNotificationIngestion = {},
            onToggleAlerts = {},
            onSelectAlertThreshold = {},
            onToggleApp = { _, _ -> },
            onClearDiagnostics = {}
        )
    }
}
