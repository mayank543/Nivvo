package com.example.scout.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.example.scout.data.ingestion.NotificationDiagnostics
import com.example.scout.data.ingestion.NotificationDiagnosticsState
import com.example.scout.domain.learning.PreferenceEvent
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
    val preferenceEvents by viewModel.preferenceEvents.collectAsStateWithLifecycle()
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
        val granted = NotificationAccessHelper.isAccessGranted(context)
        listenerAccessGranted = granted
        postNotificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (granted && !diagnosticsState.isListenerConnected) {
            NotificationAccessHelper.requestRebind(context)
        }
    }

    SettingsScreen(
        preferences = uiState,
        notificationAccessGranted = listenerAccessGranted,
        postNotificationsAllowed = postNotificationsAllowed,
        diagnosticsState = diagnosticsState,
        onOpenNotificationSettings = {
            NotificationAccessHelper.openNotificationListenerSettings(context)
        },
        onOpenAppInfo = {
            NotificationAccessHelper.openAppInfoSettings(context)
        },
        onReconnectListener = {
            NotificationAccessHelper.requestRebind(context)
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
        onToggleHideWomensAndKids = viewModel::setHideWomensAndKids,
        onToggleHideUnrelated = viewModel::setHideUnrelatedCategories,
        onToggleApp = viewModel::setPackageMonitored,
        onClearDiagnostics = diagnostics::clear,
        preferenceEvents = preferenceEvents,
        onTogglePreferenceLearning = viewModel::setPreferenceLearningEnabled,
        onDeletePreferenceEvent = viewModel::deletePreferenceEvent,
        onClearPreferenceEvents = viewModel::clearPreferenceEvents,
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
    onOpenAppInfo: () -> Unit,
    onReconnectListener: () -> Unit,
    onToggleNotificationIngestion: (Boolean) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onSelectAlertThreshold: (AlertThreshold) -> Unit,
    onToggleHideWomensAndKids: (Boolean) -> Unit,
    onToggleHideUnrelated: (Boolean) -> Unit,
    onToggleApp: (packageName: String, monitored: Boolean) -> Unit,
    onClearDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
    preferenceEvents: List<PreferenceEvent> = emptyList(),
    onTogglePreferenceLearning: (Boolean) -> Unit = {},
    onDeletePreferenceEvent: (String) -> Unit = {},
    onClearPreferenceEvents: () -> Unit = {}
) {
    var showEventLogSheet by remember { mutableStateOf(false) }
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
                ListenerSetupAndDiagnosticsCard(
                    notificationAccessGranted = notificationAccessGranted,
                    captureToggleEnabled = preferences.notificationIngestionEnabled,
                    state = diagnosticsState,
                    onEnableAccess = onOpenNotificationSettings,
                    onOpenAppInfo = onOpenAppInfo,
                    onReconnect = onReconnectListener,
                    onClear = onClearDiagnostics,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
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
                    headlineContent = { Text(text = stringResource(R.string.settings_hide_womens_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_hide_womens_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.hideWomensAndKids,
                            onCheckedChange = onToggleHideWomensAndKids
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_hide_appliances_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_hide_appliances_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.hideUnrelatedCategories,
                            onCheckedChange = onToggleHideUnrelated
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_currency_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_currency_value)) }
                )
            }
            item {
                SectionHeader(text = stringResource(R.string.settings_learning_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_learning_toggle_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_learning_toggle_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.preferenceLearningEnabled,
                            onCheckedChange = onTogglePreferenceLearning
                        )
                    }
                )
                ListItem(
                    headlineContent = {
                        Text(text = stringResource(R.string.settings_learning_log_title, preferenceEvents.size))
                    },
                    supportingContent = { Text(text = stringResource(R.string.settings_learning_log_subtitle)) },
                    trailingContent = {
                        TextButton(onClick = { showEventLogSheet = true }) {
                            Text(text = stringResource(R.string.home_show_details))
                        }
                    }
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

    if (showEventLogSheet) {
        PreferenceEventLogSheet(
            events = preferenceEvents,
            onDeleteEvent = onDeletePreferenceEvent,
            onClearAll = onClearPreferenceEvents,
            onDismiss = { showEventLogSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreferenceEventLogSheet(
    events: List<PreferenceEvent>,
    onDeleteEvent: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_learning_log_title, events.size),
                    style = MaterialTheme.typography.titleMedium
                )
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text(stringResource(R.string.settings_learning_clear_all))
                    }
                }
            }
            if (events.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_learning_log_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(items = events, key = { it.id }) { event ->
                        val time = remember(event.createdAtEpochMillis) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(event.createdAtEpochMillis))
                        }
                        val rankText = event.rankAtEvent?.let { " · #$it" }.orEmpty()
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${event.eventType.name} (${event.signalStrength.name.lowercase()} · ${event.intentScope.name.lowercase()})$rankText",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$time · ${event.metadataJson}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteEvent(event.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete_outline),
                                        contentDescription = stringResource(R.string.action_delete),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListenerSetupAndDiagnosticsCard(
    notificationAccessGranted: Boolean,
    captureToggleEnabled: Boolean,
    state: NotificationDiagnosticsState,
    onEnableAccess: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onReconnect: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                !notificationAccessGranted -> {
                    Text(
                        text = stringResource(R.string.listener_setup_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.listener_setup_step_1),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.listener_setup_step_2),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onEnableAccess) {
                            Text(stringResource(R.string.listener_enable_button))
                        }
                        OutlinedButton(onClick = onOpenAppInfo) {
                            Text(stringResource(R.string.listener_app_info_button))
                        }
                    }
                }
                !state.isListenerConnected -> {
                    Text(
                        text = stringResource(R.string.listener_reconnect_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.listener_reconnect_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onReconnect) {
                            Text(stringResource(R.string.listener_reconnect_button))
                        }
                        TextButton(onClick = onEnableAccess) {
                            Text(stringResource(R.string.listener_review_access_button))
                        }
                    }
                }
                else -> {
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
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = stringResource(R.string.diagnostics_connected),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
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

                    if (!captureToggleEnabled) {
                        Text(
                            text = stringResource(R.string.listener_capture_off_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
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
private fun SettingsScreenSetupNeededPreview() {
    ScoutTheme(dynamicColor = false) {
        SettingsScreen(
            preferences = UserPreferences(),
            notificationAccessGranted = false,
            postNotificationsAllowed = false,
            diagnosticsState = NotificationDiagnosticsState(),
            onOpenNotificationSettings = {},
            onOpenAppInfo = {},
            onReconnectListener = {},
            onToggleNotificationIngestion = {},
            onToggleAlerts = {},
            onSelectAlertThreshold = {},
            onToggleHideWomensAndKids = {},
            onToggleHideUnrelated = {},
            onToggleApp = { _, _ -> },
            onClearDiagnostics = {}
        )
    }
}
