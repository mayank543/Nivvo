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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.data.ingestion.NotificationAccessHelper
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.MonitoredApp
import com.example.scout.domain.model.UserPreferences
import com.example.scout.ui.theme.ScoutTheme

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    notificationAccessGranted: Boolean,
    postNotificationsAllowed: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onToggleNotificationIngestion: (Boolean) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onSelectAlertThreshold: (AlertThreshold) -> Unit,
    onToggleApp: (packageName: String, monitored: Boolean) -> Unit,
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
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
    ScoutTheme(dynamicColor = false) {
        SettingsScreen(
            preferences = UserPreferences(
                notificationIngestionEnabled = true,
                alertsEnabled = true
            ),
            notificationAccessGranted = true,
            postNotificationsAllowed = true,
            onOpenNotificationSettings = {},
            onToggleNotificationIngestion = {},
            onToggleAlerts = {},
            onSelectAlertThreshold = {},
            onToggleApp = { _, _ -> }
        )
    }
}
